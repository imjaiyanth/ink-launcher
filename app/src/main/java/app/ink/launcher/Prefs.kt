package app.ink.launcher

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("ink", Context.MODE_PRIVATE)

    var theme: Int
        get() = sp.getInt("theme", THEME_LIGHT)
        set(v) = sp.edit().putInt("theme", v).apply()

    var showIcons: Boolean
        get() = sp.getBoolean("show_icons", true)
        set(v) = sp.edit().putBoolean("show_icons", v).apply()

    var showBattery: Boolean
        get() = sp.getBoolean("show_battery", true)
        set(v) = sp.edit().putBoolean("show_battery", v).apply()

    var autoKeyboard: Boolean
        get() = sp.getBoolean("auto_keyboard", true)
        set(v) = sp.edit().putBoolean("auto_keyboard", v).apply()

    var autoLaunch: Boolean
        get() = sp.getBoolean("auto_launch", true)
        set(v) = sp.edit().putBoolean("auto_launch", v).apply()

    var sideSwipes: Boolean
        get() = sp.getBoolean("side_swipes", true)
        set(v) = sp.edit().putBoolean("side_swipes", v).apply()

    var swipeDownNotifications: Boolean
        get() = sp.getBoolean("swipe_down", true)
        set(v) = sp.edit().putBoolean("swipe_down", v).apply()

    var showDockIcons: Boolean
        get() = sp.getBoolean("dock_icons", true)
        set(v) = sp.edit().putBoolean("dock_icons", v).apply()

    var seenHint: Boolean
        get() = sp.getBoolean("seen_hint", false)
        set(v) = sp.edit().putBoolean("seen_hint", v).apply()

    var favorites: List<String>
        get() = sp.getString("favorites", "")!!.split(SEP).filter { it.isNotEmpty() }
        set(v) = sp.edit().putString("favorites", v.joinToString(SEP)).apply()

    var hidden: Set<String>
        get() = sp.getStringSet("hidden", emptySet())!!.toSet()
        set(v) = sp.edit().putStringSet("hidden", v).apply()

    fun rename(key: String): String? = sp.getString("rename:$key", null)

    fun setRename(key: String, name: String?) {
        if (name.isNullOrBlank()) sp.edit().remove("rename:$key").apply()
        else sp.edit().putString("rename:$key", name.trim()).apply()
    }

    companion object {
        const val THEME_LIGHT = 0
        const val THEME_DARK = 1
        const val THEME_SYSTEM = 2
        const val MAX_FAVORITES = 10
        private const val SEP = "\u001F"
    }
}
