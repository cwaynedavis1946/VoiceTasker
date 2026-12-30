package io.github.cwaynedavis.voicetasker

import android.content.Context

/** The choices made on the settings screen, kept on the phone. */
class Settings(context: Context) {

    private val prefs = context.getSharedPreferences("voicetasker", Context.MODE_PRIVATE)

    /** How long to wait after you stop talking, in tenths of a second. */
    var silenceTenths: Int
        get() = prefs.getInt(K_SILENCE, DEFAULT_SILENCE).coerceIn(MIN_SILENCE, MAX_SILENCE)
        set(value) = prefs.edit().putInt(K_SILENCE, value.coerceIn(MIN_SILENCE, MAX_SILENCE)).apply()

    /**
     * Who does pause, next, volume and so on: CONTROL_AUTO, CONTROL_PHONE or CONTROL_PC. Until one is chosen it is
     * the phone, except without a PC address: the app is then used with someone's own Tasker tasks, which should
     * get every command, and that is what CONTROL_AUTO does.
     */
    var controlMode: Int
        get() = prefs.getInt(K_CONTROL, if (serverAddress.isEmpty()) CONTROL_AUTO else CONTROL_PHONE)
        set(value) = prefs.edit().putInt(K_CONTROL, value).apply()

    var duckMusic: Boolean
        get() = prefs.getBoolean(K_DUCK, true)
        set(value) = prefs.edit().putBoolean(K_DUCK, value).apply()

    var speak: Boolean
        get() = prefs.getBoolean(K_SPEAK, true)
        set(value) = prefs.edit().putBoolean(K_SPEAK, value).apply()

    var showHeard: Boolean
        get() = prefs.getBoolean(K_HEARD, true)
        set(value) = prefs.edit().putBoolean(K_HEARD, value).apply()

    /** Which sound means "listening" (SOUND_...), and how loud it is (LOUDNESS_...). */
    var sound: Int
        get() = prefs.getInt(K_SOUND, SOUND_DING).coerceIn(SOUND_DING, SOUND_KNOCK)
        set(value) = prefs.edit().putInt(K_SOUND, value).apply()

    var loudness: Int
        get() = prefs.getInt(K_LOUDNESS, LOUDNESS_MEDIUM).coerceIn(LOUDNESS_SOFT, LOUDNESS_LOUD)
        set(value) = prefs.edit().putInt(K_LOUDNESS, value).apply()

    // ---- the Plex server, sent to Tasker with each command. Empty = not sent. ----

    /** The PC's Tailscale address or name, without http:// or the port. */
    var serverAddress: String
        get() = prefs.getString(K_ADDRESS, "") ?: ""
        set(value) = prefs.edit().putString(K_ADDRESS, cleanAddress(value)).apply()

    /** The same text as VOICE_KEY on the PC. */
    var serverKey: String
        get() = prefs.getString(K_KEY, "") ?: ""
        set(value) = prefs.edit().putString(K_KEY, value.trim()).apply()

    /** Keep a log in the app (see AppLog), and ask the Tasker task to write the PC's replies to a file. */
    var testLog: Boolean
        get() = prefs.getBoolean(K_LOG, false)
        set(value) = prefs.edit().putBoolean(K_LOG, value).apply()

    /** Puts everything back except the server address and key, which have no default to go back to. */
    fun restoreDefaults() {
        val address = serverAddress
        val key = serverKey
        prefs.edit().clear().putString(K_ADDRESS, address).putString(K_KEY, key).apply()
    }

    companion object {
        const val DEFAULT_SILENCE = 20
        const val MIN_SILENCE = 10
        const val MAX_SILENCE = 50

        const val CONTROL_AUTO = 0       // the PC on Wi-Fi, the phone otherwise
        const val CONTROL_PHONE = 1
        const val CONTROL_PC = 2

        const val SOUND_DING = 0
        const val SOUND_TWO = 1
        const val SOUND_LOW = 2
        const val SOUND_KNOCK = 3

        const val LOUDNESS_SOFT = 0
        const val LOUDNESS_MEDIUM = 1
        const val LOUDNESS_LOUD = 2

        private const val K_SILENCE = "silence_tenths"
        private const val K_CONTROL = "control_mode"
        private const val K_DUCK = "duck_music"
        private const val K_SPEAK = "speak"
        private const val K_HEARD = "show_heard"
        private const val K_SOUND = "sound"
        private const val K_LOUDNESS = "loudness"
        private const val K_ADDRESS = "server_address"
        private const val K_KEY = "server_key"
        private const val K_LOG = "test_log"

        /** "http://100.1.2.3:5055/" -> "100.1.2.3", because the Tasker task adds those parts itself. */
        fun cleanAddress(value: String): String = value.trim()
            .replace(Regex("^https?://", RegexOption.IGNORE_CASE), "")
            .substringBefore('/')
            .replace(Regex("^([^:]*):\\d*$"), "$1")
            .trim()

        /** True for an address that only works while Tailscale is on: 100.64.x.x to 100.127.x.x, or a name in .ts.net. */
        fun isTailscaleAddress(address: String): Boolean {
            if (address.endsWith(".ts.net", ignoreCase = true)) return true
            val parts = address.split('.').map { it.toIntOrNull() ?: return false }
            return parts.size == 4 && parts[0] == 100 && parts[1] in 64..127
        }
    }
}
