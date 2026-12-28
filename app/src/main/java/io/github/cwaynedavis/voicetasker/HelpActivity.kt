package io.github.cwaynedavis.voicetasker

import android.app.Activity
import android.os.Bundle
import android.util.TypedValue
import android.widget.ScrollView
import android.widget.TextView

/** The help text. Reached by pressing and holding the icon, or from the settings screen. */
class HelpActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = getString(R.string.help_title, BuildConfig.VERSION_NAME)
        val pad = (20 * resources.displayMetrics.density).toInt()
        setContentView(ScrollView(this).apply {
            addView(TextView(context).apply {
                setText(R.string.help_text)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setPadding(pad, pad, pad, pad)
            })
        })
    }
}
