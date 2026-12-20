package app.ink.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Turns any app icon into a single-colour logo mask (black pixels with alpha).
 * The mask is tinted at draw time, so it works for both black-on-white and white-on-black.
 *
 * Strategy, best first:
 *  1. Android 13+ "themed icon" monochrome layer, designed by the app itself.
 *  2. Adaptive icon: keep the parts of the foreground that differ from the background colour.
 *  3. Legacy icon: if it sits on a solid plate, keep what differs from the plate; else its silhouette.
 * Every result is trimmed and re-fitted so all logos have the same visual size.
 */
object MonoIcon {
    const val VERSION = 3
    const val OUT = 144
    private const val VIS = 256           // visible area of an adaptive icon (72dp)
    private const val FULL = VIS * 3 / 2  // full adaptive layer (108dp)

    fun createMask(src: Drawable): Bitmap {
        val alpha: IntArray = try {
            when {
                Build.VERSION.SDK_INT >= 33 && src is AdaptiveIconDrawable && src.monochrome != null ->
                    fromMonochrome(src.monochrome!!)
                src is AdaptiveIconDrawable -> fromAdaptive(src)
                else -> fromLegacy(src)
            }
        } catch (t: Throwable) {
            IntArray(0)
        }
        return fit(alpha)
    }

    private fun drawLayers(vararg layers: Drawable?): IntArray {
        val bmp = Bitmap.createBitmap(FULL, FULL, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        for (l in layers) {
            if (l == null) continue
            l.setBounds(0, 0, FULL, FULL)
            l.draw(c)
        }
        val px = IntArray(VIS * VIS)
        val off = (FULL - VIS) / 2
        bmp.getPixels(px, 0, VIS, off, off, VIS, VIS)
        bmp.recycle()
        return px
    }

    private fun fromMonochrome(d: Drawable): IntArray {
        val px = drawLayers(d)
        return IntArray(px.size) { px[it] ushr 24 }
    }

    private fun fromAdaptive(d: AdaptiveIconDrawable): IntArray {
        val fg = drawLayers(d.foreground)
        val comp = drawLayers(d.background, d.foreground)
        val n = fg.size
        var opaque = 0
        var r = 0L; var g = 0L; var b = 0L; var cnt = 0
        for (i in 0 until n) {
            val a = fg[i] ushr 24
            if (a > 200) opaque++
            if (a == 0) {
                val c = comp[i]
                if ((c ushr 24) > 200) {
                    r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; cnt++
                }
            }
        }
        val silhouette = IntArray(n) { fg[it] ushr 24 }
        val fullBleed = opaque > n * 0.92
        val bg: IntArray? = if (fullBleed || cnt < n * 0.02) borderPalette(comp)
        else intArrayOf(rgb((r / cnt).toInt(), (g / cnt).toInt(), (b / cnt).toInt()))
        if (bg == null) return silhouette

        val ink = IntArray(n) { i ->
            val c = comp[i]
            val w = if (fullBleed) (c ushr 24) else (fg[i] ushr 24)
            if (w == 0) 0 else (w * strength(dist(c, bg))).toInt()
        }
        return if (enoughInk(ink)) ink else silhouette
    }

    private fun fromLegacy(d: Drawable): IntArray {
        val bmp = Bitmap.createBitmap(VIS, VIS, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, VIS, VIS)
        d.draw(Canvas(bmp))
        val px = IntArray(VIS * VIS)
        bmp.getPixels(px, 0, VIS, 0, 0, VIS, VIS)
        bmp.recycle()
        val n = px.size
        val silhouette = IntArray(n) { px[it] ushr 24 }
        val bg = platePalette(px) ?: return silhouette
        val ink = IntArray(n) { i ->
            val a = px[i] ushr 24
            if (a == 0) 0 else (a * strength(dist(px[i], bg))).toInt()
        }
        return if (enoughInk(ink)) ink else silhouette
    }

    /**
     * Colours found on the ring just inside the edges (deduplicated), or null if that ring
     * is not opaque. Comparing against every one of them copes with gradient backgrounds.
     */
    private fun borderPalette(px: IntArray): IntArray? {
        val k = VIS * 6 / 100
        val seen = HashSet<Int>()
        val out = ArrayList<Int>()
        var ok = 0; var total = 0
        var i = k
        while (i < VIS - k) {
            for ((x, y) in arrayOf(i to k, i to VIS - 1 - k, k to i, VIS - 1 - k to i)) {
                val c = px[y * VIS + x]
                total++
                if ((c ushr 24) > 220) {
                    ok++
                    if (seen.add(quant(c))) out += c or (0xFF shl 24)
                }
            }
            i += 4
        }
        if (ok == 0 || ok < total * 0.6) return null
        return out.toIntArray()
    }

    /** For legacy icons: sample points that lie inside a circle, square or squircle plate. */
    private fun platePalette(px: IntArray): IntArray? {
        val e = (VIS * 0.12f).toInt()
        val d = (VIS * 0.25f).toInt()
        val m = VIS / 2
        val pts = arrayOf(
            m to e, m to VIS - 1 - e, e to m, VIS - 1 - e to m,
            d to d, VIS - 1 - d to d, d to VIS - 1 - d, VIS - 1 - d to VIS - 1 - d,
        )
        val out = ArrayList<Int>()
        for ((x, y) in pts) {
            val c = px[y * VIS + x]
            if ((c ushr 24) > 220) out += c
        }
        return if (out.size < 6) null else out.toIntArray()
    }

    private fun quant(c: Int) = ((c shr 20) and 0xF shl 8) or ((c shr 12) and 0xF shl 4) or ((c shr 4) and 0xF)

    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    /** Distance (0..1) from colour [c] to the closest background colour. */
    private fun dist(c: Int, bg: IntArray): Float {
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        var best = Int.MAX_VALUE
        for (p in bg) {
            val dr = r - ((p shr 16) and 0xFF)
            val dg = g - ((p shr 8) and 0xFF)
            val db = b - (p and 0xFF)
            val d = dr * dr + dg * dg + db * db
            if (d < best) best = d
        }
        return sqrt(best.toFloat()) / 441.673f
    }

    private fun strength(d: Float): Float {
        val t = ((d - 0.10f) / 0.22f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun enoughInk(ink: IntArray): Boolean {
        var sum = 0L; var strong = 0
        for (a in ink) { sum += a; if (a > 128) strong++ }
        return sum > ink.size * 255L * 4 / 1000 && strong > ink.size * 3 / 1000
    }

    private fun fit(alpha: IntArray): Bitmap {
        val out = Bitmap.createBitmap(OUT, OUT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (alpha.size != VIS * VIS) return fallback(canvas, paint, out)

        var l = VIS; var t = VIS; var r = -1; var b = -1
        for (y in 0 until VIS) {
            val row = y * VIS
            for (x in 0 until VIS) {
                if (alpha[row + x] > 28) {
                    if (x < l) l = x
                    if (x > r) r = x
                    if (y < t) t = y
                    if (y > b) b = y
                }
            }
        }
        if (r < 0) return fallback(canvas, paint, out)

        val w = r - l + 1
        val h = b - t + 1
        var sum = 0L
        val crop = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val a = alpha[(t + y) * VIS + l + x].coerceIn(0, 255)
            sum += a
            crop[y * w + x] = a shl 24
        }
        // Solid, blocky logos look heavier than thin ones: shrink them a little.
        val fill = sum / (255.0 * w * h)
        val scale = OUT * 0.86f / max(w, h) * (1f - 0.16f * fill.toFloat())
        val src = Bitmap.createBitmap(crop, w, h, Bitmap.Config.ARGB_8888)
        val dw = w * scale
        val dh = h * scale
        canvas.drawBitmap(src, null, RectF((OUT - dw) / 2, (OUT - dh) / 2, (OUT + dw) / 2, (OUT + dh) / 2), paint)
        src.recycle()
        return out
    }

    private fun fallback(canvas: Canvas, paint: Paint, out: Bitmap): Bitmap {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = OUT * 0.08f
        paint.color = 0xFF000000.toInt()
        canvas.drawCircle(OUT / 2f, OUT / 2f, OUT * 0.32f, paint)
        return out
    }
}
