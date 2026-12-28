package io.github.cwaynedavis.voicetasker

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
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
 * It beeps, listens for one command (trying again, and saying so, if nothing is heard), then broadcasts the recognised text to Tasker (only Tasker, via setPackage). In Tasker,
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
        releaseAudioFocus()
    }

    private fun startSession() {
        startedAt = SystemClock.elapsedRealtime()
        if (!taskerInstalled()) {
            toast(R.string.no_tasker)
            finishNow()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toast(R.string.no_recognizer)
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
            toast(R.string.no_mic_permission)
            finishNow()
        }
    }

    /** Listens at once: a spoken prompt first only made people start talking before the microphone was open. */
    private fun begin() {
        log.add("--- opened, version ${BuildConfig.VERSION_NAME}, " +
            (if (PhoneControl.onWifi(this)) "Wi-Fi" else "no Wi-Fi") +
            ", controls on the ${if (controlsOnPhone()) "phone" else "PC"}")
        armGlobalTimeout(FIRST_RUN_TIMEOUT_MS)              // never stay on screen for long
        takeAudioFocus()                                    // quiet any music while we listen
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
        if (engine.speak(sentence, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) {
            runPending(id)
            return
        }
        handler.postDelayed({ runPending(id) }, SPEECH_TIMEOUT_MS)   // in case "done" never arrives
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
            beep()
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

            if (nothingHeard && attempt < MAX_ATTEMPTS) {
                recognizer?.cancel()
                toast(R.string.didnt_catch)
                // Short on purpose: nothing you say is heard until it has finished speaking.
                speakThen(R.string.spoken_try_again) { startListening() }
            } else if (nothingHeard) {
                toast(R.string.nothing_heard_code, error)   // the number helps when reporting a problem
                speakThen(R.string.nothing_heard) { finishNow() }
            } else {
                toast(R.string.recognizer_error, error)
                finishNow()
            }
        }
    }

    /** Decides what to do with the words that were heard. */
    private fun handleSpeech(text: String, guesses: List<String>) {
        if (meansQuit(text, guesses)) {
            log.add("heard: $text (closing)")
            quit()
            return
        }
        if (settings.showHeard) toast(R.string.heard, text)
        val control = if (controlsOnPhone()) ControlParser.parse(text) else null
        if (control != null) {
            runOnPhone(text, control)
            return
        }
        if (Settings.isTailscaleAddress(settings.serverAddress) && !PhoneControl.vpnOn(this)) {
            // Without this check Tasker would try for 20 seconds before saying anything.
            log.add("heard: $text (not sent: Tailscale is off)")
            recognizer?.cancel()
            Toast.makeText(this, R.string.tailscale_off, Toast.LENGTH_LONG).show()
            speakThen(R.string.tailscale_off) { finishNow() }
            return
        }
        log.add("heard: $text (sent to Tasker)")
        sendToTasker(text)
        finishNow()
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
                if (!ttsReady) Toast.makeText(this, said, Toast.LENGTH_SHORT).show()
                speakThen(said) { finishNow() }
            }
        }, MUSIC_RETURN_MS)
    }

    private fun startListening() {
        if (finished) return
        attempt++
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
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)      // the first is used; the rest help to catch "quit"
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            // How long it waits after you stop talking. Android treats these as hints.
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, silence)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, silence)
        }
        handler.removeCallbacks(attemptTimeout)
        handler.postDelayed(attemptTimeout, ATTEMPT_TIMEOUT_MS)
        r.startListening(intent)
    }

    // ---- closing ------------------------------------------------------------------------------

    /** Closes the app because the user asked to, with a short tone so you know it heard you. */
    private fun quit() {
        if (finished) return
        beep(ToneGenerator.TONE_PROP_ACK)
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
    private fun takeAudioFocus() {
        if (!settings.duckMusic || focusRequest != null) return
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs)
                .build()
            am.requestAudioFocus(request)
            focusRequest = request
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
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

    private fun beep(tone: Int = ToneGenerator.TONE_PROP_BEEP) {
        try {
            val generator = ToneGenerator(AudioManager.STREAM_MUSIC, 70)
            generator.startTone(tone, 120)
            // its own handler, so the clean-up also happens when the app is closing
            Handler(Looper.getMainLooper()).postDelayed({ generator.release() }, 500)
        } catch (e: RuntimeException) {
            // no beep is fine
        }
    }

    private fun toast(res: Int, vararg args: Any) {
        Toast.makeText(this, getString(res, *args), Toast.LENGTH_SHORT).show()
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
        const val ACTION_VOICE_COMMAND = "io.github.cwaynedavis.voicetasker.VOICE_COMMAND"
        // Tasker's package name. If yours differs, change it here AND in AndroidManifest.xml (<queries>).
        const val TASKER_PACKAGE = "net.dinglisch.android.taskerm"

        private const val REQ_AUDIO = 1
        private const val MAX_ATTEMPTS = 3              // listens up to 3 times before giving up
        private const val ATTEMPT_TIMEOUT_MS = 12_000L  // gives up on one listen after this long
        private const val SPEECH_TIMEOUT_MS = 6_000L    // move on if "finished speaking" never arrives
        private const val FIRST_RUN_TIMEOUT_MS = 60_000L // a command never takes longer than this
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
