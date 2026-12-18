package io.github.cwaynedavis.voicetasker

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast

/**
 * Invisible launcher activity: shows the system voice prompt, then broadcasts
 * the recognised text to Tasker (only Tasker, via setPackage).
 * In Tasker, catch it with Event > System > Intent Received (see docs/TASKER.md).
 */
class MainActivity : Activity() {

    private val reqSpeech = 1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!taskerInstalled()) {
            Toast.makeText(this, R.string.no_tasker, Toast.LENGTH_LONG).show()
            finish()
            return
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.prompt))
        }
        try {
            startActivityForResult(intent, reqSpeech)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.no_recognizer, Toast.LENGTH_LONG).show()
            finish()
        }
    }

    @Deprecated("Fine for a tiny launcher activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == reqSpeech && resultCode == RESULT_OK) {
            val text = data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!text.isNullOrBlank()) sendToTasker(text)
        }
        finish()
    }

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
            if (BuildConfig.TASKER_TOKEN.isNotEmpty()) {
                putExtra("token", BuildConfig.TASKER_TOKEN)   // -> %token in Tasker
            }
        }
        sendBroadcast(i)
    }

    companion object {
        const val ACTION_VOICE_COMMAND = "io.github.cwaynedavis.voicetasker.VOICE_COMMAND"
        // Tasker's package name. If yours differs, change it here AND in AndroidManifest.xml (<queries>).
        const val TASKER_PACKAGE = "net.dinglisch.android.taskerm"
    }
}
