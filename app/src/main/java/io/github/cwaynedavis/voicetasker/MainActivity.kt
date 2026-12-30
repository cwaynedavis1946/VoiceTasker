package io.github.cwaynedavis.voicetasker

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.MotionEvent
import android.widget.Toast
import java.util.Locale

/**
 * Invisible launcher activity. Tapping the app icon opens it; pressing and holding the icon offers
 * the settings screen.
 *
 * It beeps, listens for one command (trying again, and saying so, if nothing is heard), then broadcasts the
 * recognised text to Tasker (only Tasker, via setPackage). In Tasker,
 * catch it with Event > System > Intent Received (see docs/TASKER.md).
 *
 * Playback controls (pause, next, volume ...) can be done here instead (see PhoneControl.kt). By default
 * they are, because it works on any connection; Plexamp refuses commands from the PC when not on Wi-Fi.
 */
class MainActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var settings: Settings
    private lateinit var log: AppLog
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingAfterSpeech: (() -> Unit)? = null
    private var currentUtterance: String? = null
    private var attempt = 0
    private var finished = false
    private var focusRequest: AudioFocusRequest? = null
    private var startedAt = 0L
    private var lastPartial = ""         // what the recognizer had so far, in case it then gives up
    private var micOpenAt = 0L           // when the current try started to listen
    private var quickRestarts = 0        // how often this try has started again by itself
    private var lastChance = false       // it has answered (with the list, say) and is listening one more time

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        log = AppLog(this)
        startSession()
    }

    /**
     * Launching the app again while an earlier run is still open (for example "Hey Google, open Voice
     * Tasker" twice in a row) brings the existing run to the front instead of starting a new one, so
     * start over cleanly here.
     */
    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (finished) return
        if (intent != null) setIntent(intent)
        resetSession()
        settings = Settings(this)
        startSession()
    }

    private fun resetSession() {
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
        pendingAfterSpeech = null
        currentUtterance = null
        attempt = 0
        lastChance = false
        releaseAudioFocus()
    }

    private fun startSession() {
        startedAt = SystemClock.elapsedRealtime()
        message?.cancel()              // left over from the last time
        if (!taskerInstalled()) {
            toastLong(R.string.no_tasker)
            finishNow()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toastLong(R.string.no_recognizer)
            finishNow()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_AUDIO)
        } else {
            begin()
        }
    }

    /** Tapping the screen closes the app. The first moments are ignored so a double tap on the icon does not. */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN &&
            SystemClock.elapsedRealtime() - startedAt > IGNORE_TOUCH_MS && !finished) {
            log.add("closed by a touch on the screen")
            quit()
        }
        return true
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_AUDIO && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            begin()
        } else {
            toastLong(R.string.no_mic_permission)
            finishNow()
        }
    }

    /** Listens at once: a spoken prompt first only made people start talking before the microphone was open. */
    private fun begin() {
        log.add("--- opened, version ${BuildConfig.VERSION_NAME}, " +
            (if (PhoneControl.onWifi(this)) "Wi-Fi" else "no Wi-Fi") +
            ", controls on the ${if (controlsOnPhone()) "phone" else "PC"}")
        armGlobalTimeout(FIRST_RUN_TIMEOUT_MS)              // never stay on screen for long
        takeAudioFocus()                                    // pause any music until we are done
        startListening()
        if (!settings.speak) return
        // Gets the speech engine ready meanwhile, for "Try again." and the replies.
        tts = TextToSpeech(this) { status ->
            runOnUiThread {
                if (!finished && status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    tts?.setOnUtteranceProgressListener(speechListener)
                }
            }
        }
    }

    // ---- timeouts -----------------------------------------------------------------------------

    private val globalTimeout: Runnable = Runnable {
        log.add("closed: open too long")
        finishNow()
    }

    private fun armGlobalTimeout(ms: Long) {
        handler.removeCallbacks(globalTimeout)
        handler.postDelayed(globalTimeout, ms)
    }

    /** If the recognizer never answers, treat it as "nothing heard" instead of hanging. */
    private val attemptTimeout: Runnable = Runnable {
        if (!finished) listener.onError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
    }

    /** The recognizer has heard "quit" and nothing more: close without waiting for it to make up its mind. */
    private val quitHeard: Runnable = Runnable {
        log.add("heard: $lastPartial (closing)")
        quit()
    }

    // ---- speaking -----------------------------------------------------------------------------

    private val speechListener: UtteranceProgressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {}

        override fun onDone(utteranceId: String?) {
            runOnUiThread { if (utteranceId != null) runPending(utteranceId) }
        }

        // Required by the abstract class (deprecated, but still the one that is called).
        @Suppress("OVERRIDE_DEPRECATION")
        override fun onError(utteranceId: String?) {
            runOnUiThread { if (utteranceId != null) runPending(utteranceId) }
        }
    }

    /** Speak a string, then run [then]. Without a working speech engine, just run [then]. */
    private fun speakThen(res: Int, then: () -> Unit) = speakThen(getString(res), then)

    private fun speakThen(sentence: String, then: () -> Unit) {
        val engine = tts
        if (!ttsReady || engine == null) {
            then()
            return
        }
        val id = "u" + System.nanoTime()
        currentUtterance = id
        pendingAfterSpeech = then
        engine.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        if (engine.speak(sentence, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) {
            runPending(id)
            return
        }
        handler.postDelayed({ runPending(id) }, SPEECH_TIMEOUT_MS + sentence.length * SPEECH_MS_PER_LETTER)   // in case "done" never arrives
    }

    private fun runPending(id: String) {
        if (finished || currentUtterance != id) return
        currentUtterance = null
        val action = pendingAfterSpeech
        pendingAfterSpeech = null
        action?.invoke()
    }

    // ---- listening ----------------------------------------------------------------------------

    private val listener: RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            micOpenAt = SystemClock.elapsedRealtime()
            if (attempt == 1) toast(R.string.listening)
        }

        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {
            val soFar = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
            if (soFar.isNullOrBlank()) return
            lastPartial = soFar
            handler.removeCallbacks(quitHeard)
            if (isQuitPhrase(soFar)) handler.postDelayed(quitHeard, QUIT_WAIT_MS)
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onResults(results: Bundle?) {
            if (finished) return
            handler.removeCallbacks(attemptTimeout)
            handler.removeCallbacks(quitHeard)
            val guesses = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                .orEmpty()
            val text = guesses.firstOrNull()
            if (text.isNullOrBlank()) {
                onError(SpeechRecognizer.ERROR_NO_MATCH)
                return
            }
            handleSpeech(text, guesses)
        }

        override fun onError(error: Int) {
            if (finished) return
            handler.removeCallbacks(attemptTimeout)
            handler.removeCallbacks(quitHeard)
            val listened = (SystemClock.elapsedRealtime() - micOpenAt) / 1000.0
            log.add("nothing usable heard: code $error" +
                (if (micOpenAt == 0L) ", microphone never opened" else String.format(Locale.US, ", after %.1f s", listened)) +
                if (lastPartial.isEmpty()) "" else ", had so far: $lastPartial")
            if (isQuitPhrase(lastPartial)) {   // it heard "quit" but then gave up on such a short phrase
                quit()
                return
            }
            val nothingHeard = error == SpeechRecognizer.ERROR_NO_MATCH ||
                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT

            // Giving up this soon means it heard some noise, not that nobody spoke (that takes about 5 seconds).
            // The person is probably just starting to talk, so carry on listening without a word.
            if (error == SpeechRecognizer.ERROR_NO_MATCH && lastPartial.isEmpty() && micOpenAt != 0L &&
                listened < TOO_SOON_SECONDS && quickRestarts < MAX_QUICK_RESTARTS) {
                quickRestarts++
                recognizer?.cancel()
                handler.postDelayed(openMicrophone, QUICK_RESTART_MS)
                return
            }
            if (nothingHeard && attempt < MAX_ATTEMPTS) {
                recognizer?.cancel()
                toast(R.string.didnt_catch)
                // Short on purpose: nothing you say is heard until it has finished speaking.
                speakThen(R.string.spoken_try_again) { startListening() }
            } else if (nothingHeard && lastChance) {
                quit()                         // it only had the list or a question to answer
            } else if (nothingHeard) {
                toastLong(R.string.nothing_heard_code, error)   // the number helps when reporting a problem
                speakThen(R.string.nothing_heard) { finishNow() }
            } else {
                toastLong(R.string.recognizer_error, error)
                finishNow()
            }
        }
    }

    /** Decides what to do with the words that were heard. */
    private fun handleSpeech(first: String, guesses: List<String>) {
        if (meansQuit(first, guesses)) {
            log.add("heard: $first (closing)")
            quit()
            return
        }
        val text = if (settings.serverAddress.isEmpty()) first else bestGuess(first, guesses)
        if (settings.showHeard) toast(R.string.heard, text)
        // With the Plex server the app knows what a command looks like, so it can answer at once and listen again.
        // Without it, someone's own Tasker tasks decide what the words mean.
        if (settings.serverAddress.isNotEmpty()) {
            val answer = when (ControlParser.kindOf(text)) {
                ControlParser.Kind.HELP -> R.string.say_list
                ControlParser.Kind.PLAY_WHAT -> R.string.play_what
                ControlParser.Kind.VOLUME_WHAT -> R.string.volume_what
                ControlParser.Kind.UNKNOWN -> if (lastChance) R.string.still_not_understood else R.string.not_understood
                else -> null
            }
            if (answer != null) {
                answerAndListen(text, answer)
                return
            }
        }
        val control = if (controlsOnPhone()) ControlParser.parse(text) else null
        if (control != null) {
            runOnPhone(text, control)
            return
        }
        if (Settings.isTailscaleAddress(settings.serverAddress) && !PhoneControl.vpnOn(this)) {
            // Without this check Tasker would try for 20 seconds before saying anything.
            log.add("heard: $text (not sent: Tailscale is off)")
            recognizer?.cancel()
            toastLong(R.string.tailscale_off)
            speakThen(R.string.tailscale_off) { finishNow() }
            return
        }
        log.add("heard: $text (sent to Tasker)")
        sendToTasker(text)
        finishNow()
    }

    /** The recognizer sends up to five guesses, likeliest first. Takes the first one that is a command. */
    private fun bestGuess(first: String, guesses: List<String>): String {
        val good = guesses.map { ControlParser.repair(it) }.firstOrNull {
            when (ControlParser.kindOf(it)) {
                ControlParser.Kind.CONTROL, ControlParser.Kind.PLAY, ControlParser.Kind.HELP -> true
                else -> false
            }
        }
        if (good == null) {
            if (guesses.size > 1) log.add("other guesses: ${guesses.drop(1).joinToString(" / ")}")
            return first
        }
        if (good != first) log.add("first guess: $first")
        return good
    }

    /** Says something about words that cannot be acted on, then listens one more time (only once). */
    private fun answerAndListen(text: String, answer: Int) {
        val again = !lastChance
        lastChance = true
        log.add("heard: $text (answered: ${getString(answer)}${if (again) "" else " Closing."})")
        recognizer?.cancel()
        toastLong(answer)
        armGlobalTimeout(FIRST_RUN_TIMEOUT_MS)
        speakThen(answer) {
            if (again) {
                attempt = MAX_ATTEMPTS - 1       // so this is the last try
                startListening()
            } else {
                finishNow()
            }
        }
    }

    /** Whether pause, next, volume and so on are done here or by the PC (see "Playback controls" in the settings). */
    private fun controlsOnPhone(): Boolean = when (settings.controlMode) {
        Settings.CONTROL_PHONE -> true
        Settings.CONTROL_PC -> false
        // Plexamp accepts commands from the PC only while the phone is on Wi-Fi. Without a PC address the
        // app is being used with someone's own Tasker tasks, which should get every command.
        else -> settings.serverAddress.isNotEmpty() && !PhoneControl.onWifi(this)
    }

    /** Lets the music come back from the listening pause first, so that the command has something to act on. */
    private fun runOnPhone(text: String, control: Control) {
        recognizer?.cancel()
        releaseAudioFocus()
        handler.postDelayed({
            if (!finished) {
                val said = PhoneControl(this).run(control)
                log.add("heard: $text (done on the phone: $said)")
                if (!ttsReady) show(said, Toast.LENGTH_SHORT)
                speakThen(said) { finishNow() }
            }
        }, MUSIC_RETURN_MS)
    }

    /**
     * Plays the sound first and opens the microphone as it ends. The other way round, the microphone hears the
     * sound (above all from car speakers), takes it for speech and gives up about two seconds later.
     */
    private fun startListening() {
        if (finished) return
        attempt++
        quickRestarts = 0
        handler.removeCallbacks(openMicrophone)
        val lasts = Sounds.listening(settings.sound, settings.loudness)
        val late = if (soundIsWireless()) WIRELESS_DELAY_MS else WIRED_DELAY_MS
        handler.postDelayed(openMicrophone, (lasts + late - MIC_START_MS).coerceAtLeast(0L))
    }

    /** Bluetooth speakers, such as the car's, play everything a moment later. */
    private fun soundIsWireless(): Boolean =
        (getSystemService(AUDIO_SERVICE) as AudioManager).getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == TYPE_HEARING_AID ||
                it.type == TYPE_BLE_HEADSET || it.type == TYPE_BLE_SPEAKER
        }

    private val openMicrophone: Runnable = Runnable { listen() }

    private fun listen() {
        if (finished) return
        lastPartial = ""
        micOpenAt = 0L
        handler.removeCallbacks(quitHeard)
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also {
            it.setRecognitionListener(listener)
            recognizer = it
        }
        val silence = settings.silenceTenths * 100L
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)      // see bestGuess() and meansQuit()
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            // How long it waits after you stop talking. Android treats these as hints.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, silence)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, silence)
        }
        // Words to listen for. A hint only, for Android 13 and later; the recognizer may ignore it.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && settings.serverAddress.isNotEmpty()) {
            intent.putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(HINTS))
        }
        handler.removeCallbacks(attemptTimeout)
        handler.postDelayed(attemptTimeout, ATTEMPT_TIMEOUT_MS)
        r.startListening(intent)
    }

    // ---- closing ------------------------------------------------------------------------------

    /** Closes the app because the user asked to, with a short tone so you know it heard you. */
    private fun quit() {
        if (finished) return
        Sounds.closing(settings.sound, settings.loudness)
        message?.cancel()
        finishNow()
    }

    /**
     * True for "quit" and similar. A single short word is easily misheard ("quick"), so when the first
     * guess is one or two words and is not a command, the recognizer's other guesses count too.
     */
    private fun meansQuit(text: String, guesses: List<String>): Boolean {
        if (isQuitPhrase(text)) return true
        if (text.trim().split(Regex("\\s+")).size > 2 || looksLikeCommand(text)) return false
        return guesses.any { isQuitPhrase(it) || it.lowercase().trim() in SOUNDS_LIKE_QUIT }
    }

    private fun isQuitPhrase(text: String): Boolean {
        val t = text.lowercase().replace(Regex("[^a-z ]"), "").trim()
        return t in QUIT_PHRASES
    }

    /** True if the speech has a word we would expect in a command (so it is not taken for a misheard "quit"). */
    private fun looksLikeCommand(text: String): Boolean {
        val spoken = text.lowercase().replace(Regex("[^a-z ]"), " ")
        if (spoken.split(Regex("\\s+")).any { it in COMMAND_WORDS }) return true
        return COMMAND_PHRASES.any { spoken.contains(it) }
    }

    // ---- helpers ------------------------------------------------------------------------------

    @Suppress("DEPRECATION")
    private fun taskerInstalled(): Boolean = try {
        packageManager.getPackageInfo(TASKER_PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    private fun sendToTasker(text: String) {
        val i = Intent(ACTION_VOICE_COMMAND).apply {
            setPackage(TASKER_PACKAGE)          // only Tasker can receive this
            putExtra("text", text)              // -> %text in Tasker
            // Set on the settings screen; left out when empty (the app can be used without the Plex server).
            if (settings.serverAddress.isNotEmpty()) putExtra("server_address", settings.serverAddress)
            if (settings.serverKey.isNotEmpty()) putExtra("server_key", settings.serverKey)
            if (settings.testLog) putExtra("test_log", "1")
            if (BuildConfig.TASKER_TOKEN.isNotEmpty()) {
                putExtra("token", BuildConfig.TASKER_TOKEN)   // -> %token in Tasker
            }
        }
        sendBroadcast(i)
    }

    /** Asks other apps (such as Plexamp) to lower their volume while we listen. */
    /**
     * Asks for silence, not just for lower volume: otherwise the music comes back every time the microphone
     * closes between two tries, and drowns out the next one.
     */
    private fun takeAudioFocus() {
        if (!settings.duckMusic || focusRequest != null) return
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs)
                .build()
            am.requestAudioFocus(request)
            focusRequest = request
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        }
    }

    private fun releaseAudioFocus() {
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { am.abandonAudioFocusRequest(it) }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(null)
        }
    }

    private fun toast(res: Int, vararg args: Any) = show(getString(res, *args), Toast.LENGTH_SHORT)

    private fun toastLong(res: Int, vararg args: Any) = show(getString(res, *args), Toast.LENGTH_LONG)

    /** One message at a time. Android otherwise shows them one after another, long after the app has closed. */
    private fun show(text: String, length: Int) {
        message?.cancel()
        message = Toast.makeText(applicationContext, text, length).also { it.show() }
        messageStays = length == Toast.LENGTH_LONG
    }

    private fun finishNow() {
        if (finished) return
        finished = true
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        releaseAudioFocus()
        if (!messageStays) message?.cancel()     // "Heard: ..." goes when the app does; error messages stay to be read
        finishAndRemoveTask()
    }

    override fun onDestroy() {
        if (!finished && !isChangingConfigurations) log.add("closed with Back, or by the phone")
        finished = true
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
        tts?.shutdown()
        tts = null
        releaseAudioFocus()
        super.onDestroy()
    }

    companion object {
        private var message: Toast? = null              // what is on the screen now, also after the app has closed
        private var messageStays = false

        const val ACTION_VOICE_COMMAND = "io.github.cwaynedavis.voicetasker.VOICE_COMMAND"
        // Tasker's package name. If yours differs, change it here AND in AndroidManifest.xml (<queries>).
        const val TASKER_PACKAGE = "net.dinglisch.android.taskerm"

        private const val REQ_AUDIO = 1
        private const val MAX_ATTEMPTS = 3              // listens up to 3 times before giving up
        private const val ATTEMPT_TIMEOUT_MS = 12_000L  // gives up on one listen after this long
        // Moves on after this long if "finished speaking" never arrives.
        private const val SPEECH_TIMEOUT_MS = 4_000L
        private const val SPEECH_MS_PER_LETTER = 100L
        private const val FIRST_RUN_TIMEOUT_MS = 60_000L // a command never takes longer than this
        // The microphone opens when the sound has ended: its length, plus how late the speaker is, minus the time
        // the microphone needs to start.
        private const val WIRED_DELAY_MS = 50L
        private const val WIRELESS_DELAY_MS = 250L
        private const val MIC_START_MS = 200L

        private const val TOO_SOON_SECONDS = 3.0
        private const val MAX_QUICK_RESTARTS = 2
        private const val QUICK_RESTART_MS = 100L

        // AudioDeviceInfo has names for these only in newer Android versions.
        private const val TYPE_HEARING_AID = 23
        private const val TYPE_BLE_HEADSET = 26
        private const val TYPE_BLE_SPEAKER = 27

        private val HINTS = listOf(
            "play", "shuffle", "play playlist", "play some", "pause", "resume", "stop", "next", "previous", "start over",
            "louder", "quieter", "volume", "list commands", "quit"
        )

        private const val QUIT_WAIT_MS = 700L           // after "quit", in case more words follow
        private const val MUSIC_RETURN_MS = 800L        // for the music to come back before a control is done
        private const val IGNORE_TOUCH_MS = 1_500L

        private val QUIT_PHRASES = setOf(
            "quit", "done", "exit", "cancel", "goodbye", "good bye", "thats all", "that is all",
            "stop listening", "im done", "i am done", "never mind", "nevermind", "close",
            "quit voice tasker", "close voice tasker", "stop voice tasker", "exit voice tasker"
        )

        private val SOUNDS_LIKE_QUIT = setOf("quick", "quite", "quits")

        // Words we expect in a command, so that a short one is not taken for a misheard "quit".
        private val COMMAND_WORDS = setOf(
            "play", "shuffle", "pause", "resume", "continue", "unpause", "stop", "next", "skip",
            "previous", "back", "volume", "louder", "quieter", "softer", "lower", "higher", "restart",
            "rewind", "replay", "again", "music", "song", "track", "album", "playlist", "artist",
            "list", "help", "commands", "listen", "hear", "start", "wait", "hold", "please"
        )
        private val COMMAND_PHRASES = listOf("turn it", "turn up", "turn down", "what can i", "put on", "start over")
    }
}
