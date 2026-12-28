package io.github.cwaynedavis.voicetasker

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Shows the app's log, newest entry first, in the phone's own light or dark colors. */
class LogActivity : Activity() {

    private lateinit var log: AppLog
    private lateinit var view: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.log_title)
        log = AppLog(this)
        val pad = (16 * resources.displayMetrics.density).toInt()

        val buttons = LinearLayout(this)
        buttons.addView(Button(this).apply {
            setText(R.string.btn_share_log)
            setOnClickListener { share() }
        })
        buttons.addView(Button(this).apply {
            setText(R.string.btn_clear_log)
            setOnClickListener { confirmClear() }
        })
        view = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTextIsSelectable(true)
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            addView(buttons)
            addView(view)
        }
        setContentView(ScrollView(this).apply { addView(column) })
    }

    override fun onResume() {
        super.onResume()
        show()
    }

    private fun show() {
        val text = log.read().trimEnd()
        view.text = if (text.isEmpty()) getString(R.string.log_empty)
        else text.lines().asReversed().joinToString("\n\n")
    }

    private fun share() {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, log.read())
        }
        startActivity(Intent.createChooser(send, getString(R.string.btn_share_log)))
    }

    private fun confirmClear() {
        AlertDialog.Builder(this)
            .setMessage(R.string.clear_log_question)
            .setPositiveButton(R.string.btn_clear_log) { _, _ -> log.clear(); show() }
            .setNegativeButton(R.string.btn_keep_log, null)
            .show()
    }
}
