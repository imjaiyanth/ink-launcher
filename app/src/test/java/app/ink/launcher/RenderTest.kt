package app.ink.launcher

import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** A drawable that runs arbitrary drawing code on a 0..1 coordinate space. */
class Painted(private val block: (Canvas, Float, Paint) -> Unit) : Drawable() {
    override fun draw(c: Canvas) {
        val s = bounds.width().toFloat()
        c.save(); c.translate(bounds.left.toFloat(), bounds.top.toFloat())
        block(c, s, Paint(Paint.ANTI_ALIAS_FLAG)); c.restore()
    }
    override fun setAlpha(a: Int) {}
    override fun setColorFilter(cf: ColorFilter?) {}
    @Deprecated("") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class RenderTest {
    private val out = File(System.getProperty("user.dir"), "../docs").apply { mkdirs() }

    private fun save(b: Bitmap, name: String) =
        File(out, name).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    private fun samples(): List<Pair<String, Drawable>> {
        val res = RuntimeEnvironment.getApplication().resources
        // adaptive layers are drawn on a 108-unit canvas; visible area is 18..90
        fun u(s: Float, v: Float) = s * v / 108f
        val maps = AdaptiveIconDrawable(ColorDrawable(Color.WHITE), Painted { c, s, p ->
            p.color = Color.rgb(52, 168, 83); c.drawCircle(u(s, 54f), u(s, 50f), u(s, 18f), p)
            p.color = Color.WHITE; c.drawCircle(u(s, 54f), u(s, 50f), u(s, 7f), p)
            p.color = Color.rgb(234, 67, 53)
            val path = Path().apply { moveTo(u(s, 38f), u(s, 56f)); lineTo(u(s, 54f), u(s, 80f)); lineTo(u(s, 70f), u(s, 56f)); close() }
            c.drawPath(path, p)
        })
        val social = AdaptiveIconDrawable(ColorDrawable(Color.rgb(24, 119, 242)), Painted { c, s, p ->
            p.color = Color.WHITE
            c.drawRect(u(s, 50f), u(s, 36f), u(s, 58f), u(s, 82f), p)
            c.drawRect(u(s, 44f), u(s, 50f), u(s, 66f), u(s, 57f), p)
            c.drawRoundRect(RectF(u(s, 50f), u(s, 32f), u(s, 70f), u(s, 40f)), u(s, 4f), u(s, 4f), p)
        })
        val chat = AdaptiveIconDrawable(ColorDrawable(Color.rgb(37, 211, 102)), Painted { c, s, p ->
            p.color = Color.WHITE; p.style = Paint.Style.STROKE; p.strokeWidth = u(s, 4f)
            c.drawCircle(u(s, 54f), u(s, 54f), u(s, 20f), p)
            p.style = Paint.Style.FILL
            c.drawCircle(u(s, 54f), u(s, 54f), u(s, 7f), p)
        })
        val legacyVideo = BitmapDrawable(res, Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = Color.WHITE; c.drawRoundRect(RectF(8f, 8f, 184f, 184f), 40f, 40f, p)
            p.color = Color.RED; c.drawRoundRect(RectF(36f, 56f, 156f, 136f), 24f, 24f, p)
            p.color = Color.WHITE
            c.drawPath(Path().apply { moveTo(84f, 74f); lineTo(84f, 118f); lineTo(120f, 96f); close() }, p)
        })
        val legacyCutout = BitmapDrawable(res, Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888).also { b ->
            val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = Color.rgb(255, 152, 0); c.drawCircle(96f, 110f, 60f, p)
            p.color = Color.rgb(76, 175, 80); c.drawOval(RectF(80f, 20f, 140f, 60f), p)
        })
        val gradientPhoto = AdaptiveIconDrawable(ColorDrawable(Color.BLACK), Painted { c, s, p ->
            for (i in 0 until 40) {
                p.color = Color.rgb(250 - i * 3, 120 + i * 2, 80 + i * 4)
                c.drawRect(0f, s * i / 40f, s, s * (i + 1) / 40f, p)
            }
            p.color = Color.WHITE; p.style = Paint.Style.STROKE; p.strokeWidth = u(s, 5f)
            c.drawRoundRect(RectF(u(s, 36f), u(s, 36f), u(s, 72f), u(s, 72f)), u(s, 10f), u(s, 10f), p)
            p.style = Paint.Style.FILL; c.drawCircle(u(s, 54f), u(s, 54f), u(s, 7f), p)
        })
        val list = mutableListOf(
            "Maps" to maps, "Social" to social, "Chat" to chat,
            "Video" to legacyVideo, "Fruit" to legacyCutout, "Photos" to gradientPhoto,
        )
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val mono = Painted { c, s, p ->
                p.color = Color.BLACK
                c.drawPath(Path().apply {
                    moveTo(u(s, 54f), u(s, 34f)); lineTo(u(s, 74f), u(s, 74f)); lineTo(u(s, 34f), u(s, 74f)); close()
                }, p)
            }
            list += "Themed" to AdaptiveIconDrawable(ColorDrawable(Color.MAGENTA), ColorDrawable(Color.YELLOW), mono)
        }
        return list
    }

    @Test
    fun iconsGrid() {
        val s = samples()
        val cell = 200
        val grid = Bitmap.createBitmap(cell * s.size, cell * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(grid); c.drawColor(Color.WHITE)
        val p = Paint(Paint.FILTER_BITMAP_FLAG)
        s.forEachIndexed { i, (_, d) ->
            d.setBounds(i * cell + 28, 28, i * cell + cell - 28, cell - 28); d.draw(c)
            val m = MonoIcon.createMask(d)
            c.drawBitmap(m, null, RectF(i * cell + 40f, cell + 40f, i * cell + cell - 40f, 2f * cell - 40f), p)
        }
        save(grid, "icons_before_after.png")
    }

    @Test
    fun drawerPreview() {
        val app = RuntimeEnvironment.getApplication()
        app.setTheme(R.style.Theme_Ink)
        val col = LinearLayout(app).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE) }
        val tint = ColorStateList.valueOf(Color.BLACK)
        col.addView(TextView(app).apply { text = "Search apps"; textSize = 26f; setTextColor(Color.GRAY); setPadding(84, 120, 84, 40) })
        for ((name, d) in samples().sortedBy { it.first }) {
            val row = LayoutInflater.from(app).inflate(R.layout.item_app, col, false)
            row.findViewById<TextView>(R.id.label).text = name
            row.findViewById<ImageView>(R.id.icon).apply { imageTintList = tint; setImageBitmap(MonoIcon.createMask(d)) }
            col.addView(row)
        }
        val w = 1200
        col.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        col.layout(0, 0, w, col.measuredHeight)
        val b = Bitmap.createBitmap(w, col.measuredHeight, Bitmap.Config.ARGB_8888)
        col.draw(Canvas(b))
        save(b, "drawer_preview.png")
    }

    @Test
    fun homeScreen() {
        val ctl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = ctl.get()
        val root = a.window.decorView
        val b = Bitmap.createBitmap(root.width.coerceAtLeast(1), root.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        root.draw(Canvas(b))
        save(b, "home.png")
        // Swipe-up equivalent: open the drawer through its public path and back.
        ctl.pause().stop().destroy()
    }

    @Test
    fun settingsScreen() {
        val ctl = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val root = ctl.get().window.decorView
        val b = Bitmap.createBitmap(root.width.coerceAtLeast(1), root.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        root.draw(Canvas(b))
        save(b, "settings.png")
    }
}
