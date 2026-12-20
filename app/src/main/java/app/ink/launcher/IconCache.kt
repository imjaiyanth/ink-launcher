package app.ink.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors

/** Monochrome icon masks, kept in memory and on disk so the launcher opens instantly. */
class IconCache private constructor(context: Context) {
    private val app = context.applicationContext
    private val mem = HashMap<String, Bitmap>()
    private val dir = File(app.cacheDir, "mono_icons").apply { mkdirs() }
    private val exec = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun get(key: String): Bitmap? = synchronized(mem) { mem[key] }

    fun loadAll(entries: List<AppEntry>, onProgress: () -> Unit) {
        val todo = entries.filter { get(it.key) == null }
        if (todo.isEmpty()) return
        exec.execute {
            var batch = 0
            for (e in todo) {
                if (get(e.key) != null) continue
                val bmp = loadOne(e) ?: continue
                synchronized(mem) { mem[e.key] = bmp }
                if (++batch >= 16) {
                    batch = 0
                    main.post(onProgress)
                }
            }
            main.post(onProgress)
        }
    }

    private fun loadOne(e: AppEntry): Bitmap? {
        val stamp = try {
            app.packageManager.getPackageInfo(e.packageName, 0).lastUpdateTime
        } catch (t: Throwable) {
            e.info.firstInstallTime
        }
        val file = File(dir, sha1("${e.key}|$stamp|${MonoIcon.VERSION}") + ".png")
        if (file.exists()) {
            BitmapFactory.decodeFile(file.path)?.let { return it }
        }
        val drawable = try {
            e.info.getIcon(app.resources.displayMetrics.densityDpi)
        } catch (t: Throwable) {
            null
        } ?: return null
        val bmp = MonoIcon.createMask(drawable)
        try {
            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } catch (_: Throwable) {
        }
        return bmp
    }

    fun forgetPackage(pkg: String) {
        synchronized(mem) { mem.keys.removeAll { it.startsWith("$pkg/") } }
    }

    fun clear() {
        synchronized(mem) { mem.clear() }
        exec.execute { dir.listFiles()?.forEach { it.delete() } }
    }

    private fun sha1(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        @Volatile
        private var instance: IconCache? = null

        fun get(context: Context): IconCache =
            instance ?: synchronized(this) { instance ?: IconCache(context).also { instance = it } }
    }
}
