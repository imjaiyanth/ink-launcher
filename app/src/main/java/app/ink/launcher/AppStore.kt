package app.ink.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import java.text.Collator
import java.text.Normalizer

class AppEntry(
    val key: String,
    val component: ComponentName,
    val user: UserHandle,
    val info: LauncherActivityInfo,
    val originalLabel: String,
    val isWork: Boolean,
) {
    var label: String = originalLabel
    var searchKey: String = ""
    var initials: String = ""
    val packageName: String get() = component.packageName
}

object AppStore {
    /** Last loaded list (all apps, including hidden ones). */
    @Volatile
    var apps: List<AppEntry> = emptyList()
        private set

    fun load(context: Context): List<AppEntry> {
        val la = context.getSystemService(LauncherApps::class.java)
        val um = context.getSystemService(UserManager::class.java)
        val prefs = Prefs(context)
        val me = Process.myUserHandle()
        val out = ArrayList<AppEntry>()
        for (user in um.userProfiles) {
            val serial = um.getSerialNumberForUser(user)
            val list = try {
                la.getActivityList(null, user)
            } catch (t: Throwable) {
                emptyList()
            }
            for (info in list) {
                val cn = info.componentName
                if (cn.packageName == context.packageName) continue
                val key = "${cn.flattenToString()}#$serial"
                val base = info.label?.toString()?.trim().orEmpty().ifEmpty { cn.packageName }
                val e = AppEntry(key, cn, user, info, base, user != me)
                applyLabel(e, prefs)
                out += e
            }
        }
        sort(out)
        apps = out
        return out
    }

    fun applyLabel(e: AppEntry, prefs: Prefs) {
        val name = prefs.rename(e.key) ?: e.originalLabel
        e.label = if (e.isWork) "$name ·" else name
        e.searchKey = normalize(name)
        e.initials = e.searchKey.split(' ', '-', '.', '_').filter { it.isNotEmpty() }
            .joinToString("") { it.substring(0, 1) }
    }

    fun sort(list: MutableList<AppEntry>) {
        val col = Collator.getInstance().apply { strength = Collator.PRIMARY }
        list.sortWith { a, b -> col.compare(a.label, b.label) }
    }

    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .trim()

    /** Ranked search: name starts with query, then a word starts with it, then contains / initials. */
    fun filter(all: List<AppEntry>, query: String): List<AppEntry> {
        val q = normalize(query)
        if (q.isEmpty()) return all
        val starts = ArrayList<AppEntry>()
        val words = ArrayList<AppEntry>()
        val other = ArrayList<AppEntry>()
        for (e in all) {
            val n = e.searchKey
            when {
                n.startsWith(q) -> starts += e
                n.split(' ', '-', '.', '_').any { it.startsWith(q) } -> words += e
                n.contains(q) -> other += e
                q.length >= 2 && e.initials.startsWith(q) -> other += e
            }
        }
        return starts + words + other
    }
}
