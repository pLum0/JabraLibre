package com.plum0.jabralibre

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat

/** Button mapping and in-ear detection. Shows only what the buds confirmed. */
class EarbudSettingsActivity : AppCompatActivity() {

    private companion object {
        const val KEY_SITUATION = "situation"
        const val STALE_ALPHA = 0.45f
    }

    private var situation = Situation.MEDIA
    private lateinit var tabs: Map<Situation, TextView>
    private lateinit var rows: Map<Pair<Side, Presses>, View>
    private lateinit var inEarRow: View
    private lateinit var inEarSwitch: SwitchCompat

    private val onManagerChanged: () -> Unit = { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_earbud_settings)
        JabraManager.init(this)
        situation = Situation.entries[savedInstanceState?.getInt(KEY_SITUATION) ?: 0]

        findViewById<View>(R.id.back).setOnClickListener { finish() }
        inEarRow = findViewById(R.id.inEarRow)
        inEarSwitch = findViewById(R.id.inEarSwitch)
        inEarRow.setOnClickListener { JabraManager.inEar?.let { JabraManager.setInEar(!it) } }

        val tabBox = findViewById<LinearLayout>(R.id.tabs)
        val dp = resources.displayMetrics.density
        tabs = Situation.entries.associateWith { s ->
            TextView(this).apply {
                setText(s.label)
                textSize = 14f
                gravity = Gravity.CENTER
                minHeight = (48 * dp).toInt()
                setBackgroundResource(R.drawable.tab_bg)
                setOnClickListener { situation = s; render() }
                tabBox.addView(this, LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
                ).apply { if (s.ordinal > 0) marginStart = (8 * dp).toInt() })
            }
        }

        rows = Side.entries.flatMap { side ->
            val box = findViewById<LinearLayout>(
                if (side == Side.LEFT) R.id.leftSlots else R.id.rightSlots
            )
            Presses.entries.map { presses ->
                val row = layoutInflater.inflate(R.layout.item_button_slot, box, false)
                row.findViewById<TextView>(R.id.slotTitle).setText(presses.label)
                row.setOnClickListener { chooseAction(ButtonSlot(situation, side, presses)) }
                box.addView(row)
                (side to presses) to row
            }
        }.toMap()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_SITUATION, situation.ordinal)
    }

    override fun onResume() {
        super.onResume()
        JabraManager.addListener(onManagerChanged)
        JabraManager.readSettings()     // may have been changed elsewhere, e.g. in Sound+
        render()
    }

    override fun onPause() {
        JabraManager.removeListener(onManagerChanged)
        super.onPause()
    }

    private fun render() {
        val live = JabraManager.isConnected
        findViewById<View>(R.id.offline).visibility = if (live) View.GONE else View.VISIBLE

        val buttons = JabraManager.buttons
        findViewById<View>(R.id.buttonSection).visibility =
            if (buttons.isEmpty()) View.GONE else View.VISIBLE
        tabs.forEach { (s, tab) ->
            tab.isActivated = s == situation
            tab.isSelected = s == situation
            tab.setTextColor(
                if (s == situation) 0xFFFFFFFF.toInt()
                else ContextCompat.getColor(this, R.color.text_primary)
            )
        }
        rows.forEach { (key, row) ->
            val slot = ButtonSlot(situation, key.first, key.second)
            val wire = buttons[slot]
            row.findViewById<TextView>(R.id.slotAction).text = when {
                wire == null -> getString(R.string.bat_unknown)
                else -> ButtonAction.of(wire)?.let { getString(it.label) }
                    ?: getString(R.string.button_unknown, wire)
            }
            val ready = live && wire != null && slot != JabraManager.pendingButton
            row.isEnabled = ready
            row.alpha = if (ready) 1f else STALE_ALPHA
        }

        val inEar = JabraManager.inEar
        inEarRow.visibility = if (inEar == null) View.GONE else View.VISIBLE
        inEarSwitch.isChecked = inEar == true
        val ready = live && !JabraManager.pendingInEar
        inEarRow.isEnabled = ready
        inEarRow.alpha = if (ready) 1f else STALE_ALPHA
    }

    private fun chooseAction(slot: ButtonSlot) {
        val actions = slot.situation.actions
        val current = actions.indexOfFirst { it.wire == JabraManager.buttons[slot] }
        val side = getString(if (slot.side == Side.LEFT) R.string.side_left else R.string.side_right)
        AlertDialog.Builder(this)
            .setTitle("$side · ${getString(slot.presses.label)}")
            .setSingleChoiceItems(actions.map { getString(it.label) }.toTypedArray(), current) { d, i ->
                d.dismiss()
                if (i != current) JabraManager.setButton(slot, actions[i])
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
