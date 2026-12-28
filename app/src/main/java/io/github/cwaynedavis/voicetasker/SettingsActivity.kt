package io.github.cwaynedavis.voicetasker

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.text.method.PasswordTransformationMethod
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/**
 * The settings screen. Reached by pressing and holding the Voice Tasker icon and choosing
 * "Voice Tasker settings". The views are built in code so the screen needs no layout files.
 */
class SettingsActivity : Activity() {

    private lateinit var settings: Settings
    private lateinit var silenceField: EditText
    private lateinit var controlChoice: RadioGroup
    private var controlShown = Settings.CONTROL_PHONE
    private lateinit var duckSwitch: Switch
    private lateinit var speakSwitch: Switch
    private lateinit var heardSwitch: Switch
    private lateinit var addressField: EditText
    private lateinit var keyField: EditText
    private lateinit var logSwitch: Switch

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        title = getString(R.string.settings_label)

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(24))
        }

        column.addView(button(R.string.btn_save) { save(true) })
        column.addView(text(R.string.settings_intro, 16f))
        column.addView(button(R.string.btn_help) { startActivity(Intent(this, HelpActivity::class.java)) })

        controlChoice = choice(
            column, R.string.set_control,
            Settings.CONTROL_PHONE to R.string.control_phone,
            Settings.CONTROL_AUTO to R.string.control_auto,
            Settings.CONTROL_PC to R.string.control_pc
        )
        silenceField = numberField(column, R.string.set_silence, "2.0")
        duckSwitch = switchRow(column, R.string.set_duck)
        speakSwitch = switchRow(column, R.string.set_speak)
        heardSwitch = switchRow(column, R.string.set_heard)

        column.addView(text(R.string.server_heading, 20f))
        column.addView(text(R.string.server_intro, 16f))
        addressField = textField(column, R.string.set_address, R.string.hint_address)
        keyField = textField(column, R.string.set_key, R.string.hint_key)
        keyField.transformationMethod = PasswordTransformationMethod.getInstance()
        switchRow(column, R.string.show_key).setOnCheckedChangeListener { _, show ->
            keyField.transformationMethod = if (show) null else PasswordTransformationMethod.getInstance()
        }

        column.addView(text(R.string.log_heading, 20f))
        logSwitch = switchRow(column, R.string.set_log)
        column.addView(button(R.string.btn_view_log) { startActivity(Intent(this, LogActivity::class.java)) })

        column.addView(button(R.string.btn_defaults) {
            settings.restoreDefaults()
            load()
            Toast.makeText(this, R.string.defaults_restored, Toast.LENGTH_SHORT).show()
        })
        column.addView(text(R.string.settings_quit_hint, 16f))

        setContentView(ScrollView(this).apply { addView(column) })
        load()
    }

    override fun onPause() {
        save(false)          // whatever is on the screen is kept when you leave it
        super.onPause()
    }

    private fun load() {
        silenceField.setText(String.format(java.util.Locale.US, "%.1f", settings.silenceTenths / 10.0))
        showControl()
        duckSwitch.isChecked = settings.duckMusic
        speakSwitch.isChecked = settings.speak
        heardSwitch.isChecked = settings.showHeard
        addressField.setText(settings.serverAddress)
        keyField.setText(settings.serverKey)
        logSwitch.isChecked = settings.testLog
    }

    private fun showControl() {
        controlShown = settings.controlMode
        controlChoice.check(CHOICE_ID + controlShown)
    }

    private fun save(announce: Boolean) {
        val silence = inRange(silenceField, Settings.MIN_SILENCE / 10.0, Settings.MAX_SILENCE / 10.0)
        settings.silenceTenths = if (silence == null) Settings.DEFAULT_SILENCE else Math.round(silence * 10).toInt()
        // Kept only when it was changed, because the default depends on whether there is a PC address.
        val control = controlChoice.checkedRadioButtonId - CHOICE_ID
        if (control != controlShown && control in Settings.CONTROL_AUTO..Settings.CONTROL_PC) settings.controlMode = control
        settings.duckMusic = duckSwitch.isChecked
        settings.speak = speakSwitch.isChecked
        settings.showHeard = heardSwitch.isChecked
        settings.serverAddress = addressField.text.toString()
        showControl()
        settings.serverKey = keyField.text.toString()
        settings.testLog = logSwitch.isChecked
        if (announce) {
            load()   // show the values as they were actually kept
            val corrected = silence == null
            Toast.makeText(
                this, if (corrected) R.string.saved_corrected else R.string.saved,
                if (corrected) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
            ).show()
        }
    }

    /** The number in the box, or null when it is empty, not a number, or outside the range. */
    private fun inRange(field: EditText, min: Double, max: Double): Double? =
        field.text.toString().trim().toDoubleOrNull()?.takeIf { it in min..max }

    // ---- small view helpers --------------------------------------------------------------------

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun text(res: Int, sizeSp: Float): TextView = TextView(this).apply {
        setText(res)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setPadding(0, dp(12), 0, dp(4))
    }

    private fun button(label: Int, onClick: () -> Unit): Button = Button(this).apply {
        setText(label)
        setOnClickListener { onClick() }
    }

    /** A question with one answer. Each button's id is CHOICE_ID plus the value it stands for. */
    private fun choice(parent: LinearLayout, label: Int, vararg options: Pair<Int, Int>): RadioGroup {
        parent.addView(text(label, 18f))
        val group = RadioGroup(this)
        for ((value, name) in options) {
            group.addView(RadioButton(this).apply {
                id = CHOICE_ID + value
                setText(name)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setPadding(paddingLeft, dp(8), 0, dp(8))
            })
        }
        parent.addView(group)
        return group
    }

    private fun numberField(parent: LinearLayout, label: Int, hint: String): EditText {
        parent.addView(text(label, 18f))
        val field = EditText(this).apply {
            this.hint = hint
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            layoutParams = LinearLayout.LayoutParams(dp(120), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        parent.addView(field)
        return field
    }

    /** A one-line box for an address or key: no spelling corrections and no automatic capitals. */
    private fun textField(parent: LinearLayout, label: Int, hintText: Int): EditText {
        parent.addView(text(label, 18f))
        val field = EditText(this).apply {
            setHint(hintText)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        }
        parent.addView(field)
        return field
    }

    private fun switchRow(parent: LinearLayout, label: Int): Switch {
        val row = Switch(this).apply {
            setText(label)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setPadding(0, dp(14), 0, dp(14))
        }
        parent.addView(row)
        return row
    }

    private companion object { const val CHOICE_ID = 1000 }
}
