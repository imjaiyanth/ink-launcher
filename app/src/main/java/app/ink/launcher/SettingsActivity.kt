package app.ink.launcher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var col: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = Prefs(this)
        Ui.applyTheme(this, prefs)
        super.onCreate(savedInstanceState)
        Ui.edgeToEdge(window)

        val scroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false }
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(col)
        setContentView(scroll)

        @Suppress("DEPRECATION")
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val (t, b) = if (Build.VERSION.SDK_INT >= 30) {
                val i = insets.getInsets(WindowInsets.Type.systemBars()); i.top to i.bottom
            } else insets.systemWindowInsetTop to insets.systemWindowInsetBottom
            v.setPadding(0, t, 0, b + dp(16))
            insets
        }
        build()
    }

    private fun build() {
        col.removeAllViews()
        col.addView(TextView(this).apply {
            text = "Settings"
            textSize = 34f
            typeface = android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL)
            setTextColor(Ui.fg(context))
            setPadding(dp(28), dp(28), dp(28), dp(12))
        })

        section("Look")
        action("Theme", themeName()) {
            prefs.theme = (prefs.theme + 1) % 3
            recreate()
        }
        toggle("App logos", "Show every app's logo in one colour", prefs.showIcons) { prefs.showIcons = it }
        toggle("Phone & camera shortcuts", "Small icons at the bottom of the home screen", prefs.showDockIcons) {
            prefs.showDockIcons = it
        }
        toggle("Battery", "Show battery level next to the date", prefs.showBattery) { prefs.showBattery = it }

        section("App list")
        toggle("Open keyboard", "Start typing as soon as the app list opens", prefs.autoKeyboard) {
            prefs.autoKeyboard = it
        }
        toggle("Auto-open single match", "Launch an app as soon as it's the only search result", prefs.autoLaunch) {
            prefs.autoLaunch = it
        }
        val hiddenCount = prefs.hidden.size
        action("Hidden apps", if (hiddenCount == 0) "None" else "$hiddenCount hidden") { hiddenDialog() }

        section("Gestures")
        toggle("Swipe down", "Pull down the notifications", prefs.swipeDownNotifications) {
            prefs.swipeDownNotifications = it
        }
        toggle("Swipe left / right", "Right opens the phone, left opens the camera", prefs.sideSwipes) {
            prefs.sideSwipes = it
        }

        section("System")
        action("Default home app", "Choose Ink as your launcher") {
            try { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) } catch (_: Throwable) {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            }
        }
        action("Rebuild logos", "Regenerate all monochrome icons") {
            IconCache.get(this).clear()
            Toast.makeText(this, "Logos will be rebuilt", Toast.LENGTH_SHORT).show()
        }
        action("Grayscale screen tip", "Make the whole phone black & white too") {
            AlertDialog.Builder(this)
                .setTitle("Go fully grayscale")
                .setMessage(
                    "For even fewer distractions, turn the whole screen black & white:\n\n" +
                        "Settings → Digital Wellbeing → Bedtime mode → Grayscale\n\n" +
                        "or Settings → Accessibility → Color correction → Grayscale."
                )
                .setPositiveButton("OK", null)
                .show()
        }

        col.addView(TextView(this).apply {
            text = "Ink launcher 1.0\nHold the home screen to come back here."
            textSize = 13f
            gravity = Gravity.START
            setTextColor(Ui.secondary(context))
            setPadding(dp(28), dp(28), dp(28), dp(12))
        })
    }

    private fun themeName() = when (prefs.theme) {
        Prefs.THEME_DARK -> "Dark — white logos on black"
        Prefs.THEME_SYSTEM -> "Follow system"
        else -> "Light — black logos on white"
    }

    private fun hiddenDialog() {
        val hidden = prefs.hidden.toList()
        if (hidden.isEmpty()) {
            Toast.makeText(this, "No hidden apps. Long-press an app in the list to hide it.", Toast.LENGTH_LONG).show()
            return
        }
        val byKey = AppStore.apps.associateBy { it.key }
        val names = hidden.map { byKey[it]?.label ?: it.substringBefore('/') }.toTypedArray()
        val keep = BooleanArray(hidden.size) { true }
        AlertDialog.Builder(this)
            .setTitle("Untick to unhide")
            .setMultiChoiceItems(names, keep) { _, which, checked -> keep[which] = checked }
            .setPositiveButton("Done") { _, _ ->
                prefs.hidden = hidden.filterIndexed { i, _ -> keep[i] }.toSet()
                build()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ------------------------------------------------------------ row builders

    private fun section(title: String) {
        col.addView(TextView(this).apply {
            text = title.uppercase()
            textSize = 12f
            letterSpacing = 0.12f
            setTextColor(Ui.secondary(context))
            setPadding(dp(28), dp(26), dp(28), dp(6))
        })
    }

    private fun rowBase(title: String, subtitle: String?): Pair<LinearLayout, LinearLayout> {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(64)
            setPadding(dp(28), dp(10), dp(24), dp(10))
            val a = obtainStyledAttributes(intArrayOf(android.R.attr.selectableItemBackground))
            background = a.getDrawable(0)
            a.recycle()
            isClickable = true
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply {
            text = title
            textSize = 18f
            setTextColor(Ui.fg(context))
        })
        if (subtitle != null) texts.addView(TextView(this).apply {
            text = subtitle
            textSize = 14f
            setTextColor(Ui.secondary(context))
            setPadding(0, dp(2), 0, 0)
        })
        row.addView(texts, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        col.addView(row)
        return row to texts
    }

    private fun action(title: String, subtitle: String?, onClick: () -> Unit) {
        val (row, _) = rowBase(title, subtitle)
        row.setOnClickListener { onClick() }
    }

    private fun toggle(title: String, subtitle: String?, value: Boolean, onChange: (Boolean) -> Unit) {
        val (row, _) = rowBase(title, subtitle)
        val sw = Switch(this).apply {
            isChecked = value
            isClickable = false
            isFocusable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        row.addView(sw)
        row.setOnClickListener {
            sw.isChecked = !sw.isChecked
            onChange(sw.isChecked)
        }
    }

    private fun dp(v: Int) = Ui.dp(this, v.toFloat())
}
