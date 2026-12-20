package app.ink.launcher

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.view.Window

object Ui {
    fun isDark(context: Context, prefs: Prefs): Boolean = when (prefs.theme) {
        Prefs.THEME_DARK -> true
        Prefs.THEME_SYSTEM ->
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        else -> false
    }

    /** Call before super.onCreate(). Returns whether the dark theme was applied. */
    fun applyTheme(activity: Activity, prefs: Prefs): Boolean {
        val dark = isDark(activity, prefs)
        activity.setTheme(if (dark) R.style.Theme_Ink_Dark else R.style.Theme_Ink)
        return dark
    }

    fun color(context: Context, attr: Int): Int {
        val a = context.obtainStyledAttributes(intArrayOf(attr))
        val c = a.getColor(0, 0)
        a.recycle()
        return c
    }

    fun fg(context: Context) = color(context, android.R.attr.textColorPrimary)
    fun secondary(context: Context) = color(context, android.R.attr.textColorSecondary)

    fun dp(context: Context, v: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics).toInt()

    @Suppress("DEPRECATION")
    fun edgeToEdge(window: Window) {
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        } else {
            val d = window.decorView
            d.systemUiVisibility = d.systemUiVisibility or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
        if (Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
    }
}
