package io.github.cwaynedavis.voicetasker

import android.content.Context
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent

/** A playback command the phone can do by itself, without the PC. [level] is only used by VOLUME. */
data class Control(val action: Action, val level: Int = 0) {
    enum class Action { PAUSE, RESUME, STOP, NEXT, PREVIOUS, RESTART, LOUDER, QUIETER, VOLUME }
}

/**
 * Works out whether the spoken words are a playback control. The wordings are the same as in
 * server/voicetasker_server.py (_CONTROLS), so a command means the same thing wherever it is done.
 * If you change one, change the other.
 */
object ControlParser {

    private const val THE = "(?:the |this |that )?"
    private const val THING = "(?:music|song|track|playback|playing|it|this)"

    private val LEAD = Regex(
        "^(?:(?:hey|ok|okay) google |(?:hey|ok|okay) |please |just |" +
            "(?:can|could|would|will) you (?:please )?|i(?:d| would) like (?:you )?to |" +
            "i want (?:you )?to |i wanna |lets |go ahead and )+"
    )
    private val TRAIL = Regex("(?: (?:please|thanks|thank you|now|for me))+$")

    private val CONTROLS = listOf(
        Control.Action.PAUSE to Regex("(?:pause|hold on|wait)(?: (?:the )?$THING)?"),
        Control.Action.RESUME to Regex(
            "(?:resume|continue|unpause|keep playing|carry on)(?: (?:the )?$THING)?|" +
                "play (?:the )?(?:music|song|track|playback)|(?:start|turn on) (?:the )?music(?: again)?"
        ),
        Control.Action.STOP to Regex(
            "(?:stop|turn off)(?: (?:the )?$THING)?|turn (?:it|the music) off|thats enough|enough"
        ),
        Control.Action.NEXT to Regex(
            "(?:next|skip|forward)(?: $THE(?:song|track|one|it))?|" +
                "play (?:the )?next(?: (?:song|track|one))?|go to (?:the )?next(?: (?:song|track))?"
        ),
        Control.Action.PREVIOUS to Regex(
            "(?:previous|back|go back|last)(?: (?:to )?$THE(?:(?:previous|last) )?(?:song|track|one|it))?|" +
                "play (?:the )?(?:previous|last)(?: (?:song|track|one))?|" +
                "go to (?:the )?(?:previous|last)(?: (?:song|track))?"
        ),
        Control.Action.RESTART to Regex(
            "(?:rewind|restart|start over|replay|again|repeat)(?: $THE(?:song|track|one|it))?|" +
                "(?:play|do) (?:it|that|this|this song|the song|that song) again|" +
                "(?:start|play) (?:it|this|the song|this song|that song|the track|this track) " +
                "(?:over|from the (?:beginning|start))"
        ),
        Control.Action.LOUDER to Regex(
            "(?:a (?:bit|little) |much )?(?:louder|higher)|" +
                "(?:turn|make) (?:it|the music|the volume) (?:a (?:bit|little) )?(?:up|louder)|" +
                "(?:turn )?(?:the )?volume up|turn up the (?:music|volume)|(?:raise|increase) the (?:volume|music)"
        ),
        Control.Action.QUIETER to Regex(
            "(?:a (?:bit|little) |much )?(?:quieter|softer|lower)|" +
                "(?:turn|make) (?:it|the music|the volume) (?:a (?:bit|little) )?(?:down|quieter|softer)|" +
                "(?:turn )?(?:the )?volume down|turn down the (?:music|volume)|" +
                "(?:lower|reduce|decrease) the (?:volume|music)"
        )
    )
    private val VOLUME = Regex(
        "(?:set )?(?:the )?volume (?:to |at )?(?:(\\d{1,3})(?: ?percent)?|(max|maximum|full|half))"
    )

    private val NUMBERS: Map<String, Int> = (
        ("zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen " +
            "sixteen seventeen eighteen nineteen").split(" ").withIndex().associate { it.value to it.index }
        ) + mapOf(
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50,
        "sixty" to 60, "seventy" to 70, "eighty" to 80, "ninety" to 90
    )

    /** What kind of request it is. The rules are the same as in interpret() in server/voicetasker_server.py. */
    enum class Kind { CONTROL, PLAY, HELP, PLAY_WHAT, VOLUME_WHAT, UNKNOWN }

    private val HELP = Regex(
        "(?:list|help|show)(?: (?:my |the )?(?:commands?|cmds?))?|commands?|" +
            "(?:this|these|look|last|least|lists) (?:commands?|cmds?)|" +       // "list commands", misheard
            "what can i (?:say|do)|what can you do|how do i use this"
    )
    private val MISHEARD_PLAY = Regex("^(?:press|played|plays|playing) (?=\\S)")
    private val PLAY_VERB = Regex("^(?:play|put on|listen to|hear|turn on|throw on|start|shuffle)(?: |$)")
    private val SHUFFLE = Regex("(?:^| )shuffle(?= |$)")
    private val PLAY_AFTER = Regex("^(?:me )?(?:some )?(?:(?:music|songs?|tunes) (?:by|from) )?")

    fun kindOf(spoken: String): Kind {
        val t = tidy(spoken, "[^\\p{L}\\p{N} ]").replace(MISHEARD_PLAY, "play ")
        return when {
            HELP.matches(t) -> Kind.HELP
            parse(t) != null -> Kind.CONTROL
            t == "volume" || t == "the volume" -> Kind.VOLUME_WHAT
            PLAY_VERB.containsMatchIn(t) || SHUFFLE.containsMatchIn(t) -> {
                val name = t.replace(PLAY_VERB, "").replace(SHUFFLE, "").trim().replace(PLAY_AFTER, "")
                if (name.isBlank()) Kind.PLAY_WHAT else Kind.PLAY
            }
            else -> Kind.UNKNOWN
        }
    }

    /** Lower case, without punctuation and polite filler ("hey google", "can you ... please"). */
    private fun tidy(spoken: String, drop: String): String = spoken.lowercase()
        .replace("%", " percent")
        .replace(Regex("['\u2019]"), "")
        .replace(Regex(drop), " ")
        .replace(Regex("\\s+"), " ").trim()
        .replace(LEAD, "").replace(TRAIL, "").trim()

    /**
     * Small repairs to what was heard: a control said twice ("quieter quieter") counts once, and "playlist jazz"
     * has lost its "play".
     */
    fun repair(spoken: String): String {
        val once = Regex("^(.+?)(?: \\1)+$").matchEntire(spoken.trim().lowercase())?.groupValues?.get(1)
        return when {
            once != null && parse(once) != null -> once
            Regex("^playlist \\S.*", RegexOption.IGNORE_CASE).matches(spoken.trim()) -> "play " + spoken.trim()
            else -> spoken
        }
    }

    /** The control that was asked for, or null when the words are something else (such as a play request). */
    fun parse(spoken: String): Control? {
        var t = tidy(spoken, "[^a-z0-9 ]")
        if ("volume" in t) t = numberize(t)

        CONTROLS.firstOrNull { it.second.matches(t) }?.let { return Control(it.first) }
        val m = VOLUME.matchEntire(t) ?: return null
        val digits = m.groupValues[1]
        val level = when {
            digits.isNotEmpty() -> digits.toInt().coerceAtMost(100)
            m.groupValues[2] == "half" -> 50
            else -> 100
        }
        return Control(Control.Action.VOLUME, level)
    }

    /** "volume twenty five" -> "volume 25" */
    private fun numberize(text: String): String {
        val out = mutableListOf<String>()
        var value = 0
        var have = false
        for (word in text.replace("a hundred", "hundred").split(" ")) {
            val n = NUMBERS[word]
            when {
                n != null -> { value += n; have = true }
                word == "hundred" -> { value = (if (value == 0) 1 else value) * 100; have = true }
                else -> {
                    if (have) out.add(value.toString())
                    value = 0
                    have = false
                    out.add(word)
                }
            }
        }
        if (have) out.add(value.toString())
        return out.joinToString(" ")
    }
}

/**
 * Does playback controls on the phone itself, by sending the same signals as the buttons on a Bluetooth
 * headset and by changing the phone's media volume. Android gives the button presses to whichever app
 * played music last. No connection of any kind is needed.
 */
class PhoneControl(private val context: Context) {

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    // its own handler, so a second key press still goes out when the app is closing
    private val handler = Handler(Looper.getMainLooper())

    /** Does it and returns the sentence to speak. */
    fun run(control: Control): String = when (control.action) {
        Control.Action.PAUSE, Control.Action.STOP -> {
            // Sent twice on purpose: Plexamp may only just be resuming after the microphone closed,
            // and a second "pause" does nothing when it is already paused.
            press(KeyEvent.KEYCODE_MEDIA_PAUSE)
            handler.postDelayed({ press(KeyEvent.KEYCODE_MEDIA_PAUSE) }, SECOND_PRESS_MS)
            context.getString(R.string.said_paused)
        }
        Control.Action.RESUME -> {
            press(KeyEvent.KEYCODE_MEDIA_PLAY)
            context.getString(R.string.said_resumed)
        }
        Control.Action.NEXT -> {
            press(KeyEvent.KEYCODE_MEDIA_NEXT)
            context.getString(R.string.said_next)
        }
        Control.Action.PREVIOUS -> {
            // One press only restarts the song that is playing; the second goes to the song before.
            press(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            handler.postDelayed({ press(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }, SECOND_PRESS_MS)
            context.getString(R.string.said_previous)
        }
        Control.Action.RESTART -> {
            press(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            context.getString(R.string.said_restart)
        }
        Control.Action.LOUDER -> setVolume(volumePercent() + VOLUME_STEP)
        Control.Action.QUIETER -> setVolume(volumePercent() - VOLUME_STEP)
        Control.Action.VOLUME -> setVolume(control.level)
    }

    private fun press(key: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
    }

    private fun maxVolume() = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

    private fun volumePercent(): Int =
        Math.round(audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / maxVolume())

    private fun setVolume(percent: Int): String {
        val level = percent.coerceIn(0, 100)
        return try {
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(level * maxVolume() / 100f), 0)
            context.getString(R.string.said_volume, level)
        } catch (e: SecurityException) {          // Android refuses this in some Do Not Disturb modes
            context.getString(R.string.said_volume_refused)
        }
    }

    companion object {
        private const val SECOND_PRESS_MS = 700L
        private const val VOLUME_STEP = 10

        /** True when a VPN is on. Android does not say which one, so this can only rule Tailscale out. */
        @Suppress("DEPRECATION")
        fun vpnOn(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            return cm.allNetworks.any {
                cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
        }

        /** True when the phone is on Wi-Fi (or a cable), whether or not Tailscale is running on top of it. */
        @Suppress("DEPRECATION")
        fun onWifi(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            return cm.allNetworks.any { network ->
                val caps = cm.getNetworkCapabilities(network)
                caps != null &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
            }
        }
    }
}
