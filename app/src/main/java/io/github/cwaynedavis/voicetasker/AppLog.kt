package io.github.cwaynedavis.voicetasker

import android.content.Context
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * What the app heard and did, one line each, kept in the app's private storage and limited in size.
 * Written only while the log switch in the settings is on. The voice key is never written.
 */
class AppLog(context: Context) {

    private val file = File(context.filesDir, "voicetasker.log")
    private val settings = Settings(context)

    fun add(line: String) {
        if (!settings.testLog) return
        try {
            if (file.length() > MAX_BYTES) {               // drop the older half
                val lines = file.readLines()
                file.writeText(lines.drop(lines.size / 2).joinToString("\n", postfix = "\n"))
            }
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            file.appendText("$time  ${line.replace('\n', ' ')}\n")
        } catch (e: IOException) {
            // a log problem must never stop a command
        }
    }

    fun read(): String = try { if (file.exists()) file.readText() else "" } catch (e: IOException) { "" }

    fun clear() { file.delete() }

    private companion object { const val MAX_BYTES = 100_000L }
}
