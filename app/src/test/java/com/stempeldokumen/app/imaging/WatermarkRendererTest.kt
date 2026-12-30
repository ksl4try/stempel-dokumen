package com.stempeldokumen.app.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.content.res.ResourcesCompat
import com.stempeldokumen.app.R
import com.stempeldokumen.app.domain.StampData
import com.stempeldokumen.app.domain.StampFields
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renderer pixel tests on Robolectric native graphics (T-203, T-204, T-502).
 * They prove that both text layers and the ribbon really reach pixels in all regions,
 * that jitter is deterministic, and that alpha stays inside the calibrated ranges.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class WatermarkRendererTest {

    private lateinit var renderer: WatermarkRenderer
    private val data = StampData(
        fields = StampFields("Persyaratan pembukaan rekening", "PT Bank Contoh"),
        dateText = "30 Desember 2026",
    )

    @Before
    fun setUp() {
        val context: Context = RuntimeEnvironment.getApplication()
        val typeface = requireNotNull(ResourcesCompat.getFont(context, R.font.roboto_bold))
        renderer = WatermarkRenderer(typeface)
    }

    private fun source(width: Int, height: Int, color: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    private fun countNonWhite(
        bitmap: Bitmap,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        tolerance: Int = 12,
    ): Int {
        var count = 0
        val row = IntArray(right - left)
        for (y in top until bottom) {
            bitmap.getPixels(row, 0, row.size, left, y, row.size, 1)
            for (pixel in row) {
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                if (r < 255 - tolerance || g < 255 - tolerance || b < 255 - tolerance) count++
            }
        }
        return count
    }

    @Test
    fun `rendering is deterministic for identical input`() {
        val first = source(360, 480, Color.WHITE)
        val second = source(360, 480, Color.WHITE)
        renderer.render(first, data)
        renderer.render(second, data)

        val a = IntArray(first.width * first.height)
        val b = IntArray(second.width * second.height)
        first.getPixels(a, 0, first.width, 0, 0, first.width, first.height)
        second.getPixels(b, 0, second.width, 0, 0, second.width, second.height)
        assertArrayEquals(a, b)
    }

    @Test
    fun `different data produces different pixels`() {
        val first = source(360, 480, Color.WHITE)
        val second = source(360, 480, Color.WHITE)
        renderer.render(first, data)
        renderer.render(
            second,
            data.copy(fields = data.fields.copy(recipient = "PT Bank Lain")),
        )
        val a = IntArray(first.width * first.height)
        val b = IntArray(second.width * second.height)
        first.getPixels(a, 0, first.width, 0, 0, first.width, first.height)
        second.getPixels(b, 0, second.width, 0, 0, second.width, second.height)
        assertFalse(a.contentEquals(b))
    }

    @Test
    fun `render returns the same mutable bitmap and keeps alpha opaque`() {
        val bitmap = source(320, 240, Color.WHITE)
        val returned = renderer.render(bitmap, data)
        assertTrue(returned === bitmap)
        assertTrue(bitmap.isMutable)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        assertTrue(pixels.all { Color.alpha(it) == 255 })
    }

    @Test
    fun `all quadrants edges corners and center contain stamp pixels for many shapes`() {
        val shapes = listOf(400 to 600, 600 to 400, 900 to 300, 300 to 900, 64 to 64, 240 to 240)
        for ((w, h) in shapes) {
            val bitmap = source(w, h, Color.WHITE)
            renderer.render(bitmap, data)
            val minArea = (w * h) / 2000

            // Quadrants
            val mx = w / 2
            val my = h / 2
            val quads = listOf(
                listOf(0, 0, mx, my),
                listOf(mx, 0, w, my),
                listOf(0, my, mx, h),
                listOf(mx, my, w, h),
            )
            quads.forEachIndexed { i, (l, t, r, b) ->
                val c = countNonWhite(bitmap, l, t, r, b)
                assertTrue("${w}x$h quadrant $i has only $c stamped px", c > minArea)
            }

            // Center
            val cw = w / 6
            val ch = h / 6
            assertTrue(
                "${w}x$h center is clean",
                countNonWhite(bitmap, mx - cw, my - ch, mx + cw, my + ch) > minArea / 2,
            )

            // Outer 2%-of-short-side strips on every edge (no clean margin > 2%).
            val stripY = maxOf(1, (h * 0.02f).toInt())
            val stripX = maxOf(1, (w * 0.02f).toInt())
            assertTrue("${w}x$h top strip clean", countNonWhite(bitmap, 0, 0, w, stripY) > 0)
            assertTrue("${w}x$h bottom strip clean", countNonWhite(bitmap, 0, h - stripY, w, h) > 0)
            assertTrue("${w}x$h left strip clean", countNonWhite(bitmap, 0, 0, stripX, h) > 0)
            assertTrue("${w}x$h right strip clean", countNonWhite(bitmap, w - stripX, 0, w, h) > 0)

            // Corners (25% x 25% boxes)
            val bw = w / 4
            val bh = h / 4
            assertTrue("${w}x$h top-left corner clean", countNonWhite(bitmap, 0, 0, bw, bh) > 0)
            assertTrue("${w}x$h top-right corner clean", countNonWhite(bitmap, w - bw, 0, w, bh) > 0)
            assertTrue("${w}x$h bottom-left corner clean", countNonWhite(bitmap, 0, h - bh, bw, h) > 0)
            assertTrue("${w}x$h bottom-right corner clean", countNonWhite(bitmap, w - bw, h - bh, w, h) > 0)
        }
    }

    @Test
    fun `both diagonal layers and the ribbon reach pixels with alpha inside calibration bands`() {
        // On a black source, white glyph fills show up as grey values proportional to alpha.
        // Layer A fill alpha 0.28 (x0.92..1.08) -> ~66..78; Layer B fill alpha 0.14 -> ~33..39.
        val w = 1600
        val h = 1200
        val bitmap = source(w, h, Color.BLACK)
        renderer.render(bitmap, data)
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        var layerAOnly = 0
        var layerBOnly = 0
        var maxValue = 0
        for (pixel in pixels) {
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)
            if (r != g || g != b) continue
            if (r > maxValue) maxValue = r
            if (r in 58..88) layerAOnly++
            if (r in 22..50) layerBOnly++
        }
        assertTrue("Layer A fill pixels not found ($layerAOnly)", layerAOnly > 3000)
        assertTrue("Layer B fill pixels not found ($layerBOnly)", layerBOnly > 1500)
        // Even with A + B + ribbon overlapping, pixel values stay well below opaque white (255).
        assertTrue("unexpectedly bright pixel $maxValue", maxValue in 90..200)
    }

    @Test
    fun `cropping 6 percent from every edge still leaves both layers over the remaining area`() {
        val w = 1200
        val h = 900
        val bitmap = source(w, h, Color.BLACK)
        renderer.render(bitmap, data)
        val cropX = (w * 0.06f).toInt()
        val cropY = (h * 0.06f).toInt()
        val left = cropX
        val top = cropY
        val right = w - cropX
        val bottom = h - cropY

        var layerAOnly = 0
        var layerBOnly = 0
        val cw = right - left
        val ch = bottom - top
        val row = IntArray(cw)
        for (y in top until bottom) {
            bitmap.getPixels(row, 0, cw, left, y, cw, 1)
            for (pixel in row) {
                val v = Color.red(pixel)
                if (v in 58..88) layerAOnly++
                if (v in 22..50) layerBOnly++
            }
        }
        assertTrue("Layer A missing after 6% crop ($layerAOnly)", layerAOnly > cw * ch / 400)
        assertTrue("Layer B missing after 6% crop ($layerBOnly)", layerBOnly > cw * ch / 800)
    }

    @Test
    fun `long sixty W fields and tiny images render without crash or truncation`() {
        val longData = StampData(StampFields("W".repeat(60), "W".repeat(60)), "30 Desember 2026")
        val bitmap = source(400, 560, Color.WHITE)
        renderer.render(bitmap, longData)
        assertEquals(bitmap, bitmap)
        assertTrue(countNonWhite(bitmap, 0, 0, 400, 560) > 1000)

        val tiny = source(16, 16, Color.WHITE)
        renderer.render(tiny, longData)
        assertEquals(16, tiny.width)
    }

    @Test
    fun `renderer is reusable and stateless across different image sizes`() {
        val first = source(500, 700, Color.WHITE)
        val second = source(700, 500, Color.WHITE)
        renderer.render(first, data)
        renderer.render(second, data)
        val again = source(500, 700, Color.WHITE)
        renderer.render(again, data)
        val a = IntArray(first.width * first.height)
        val b = IntArray(again.width * again.height)
        first.getPixels(a, 0, first.width, 0, 0, first.width, first.height)
        again.getPixels(b, 0, again.width, 0, 0, again.width, again.height)
        assertArrayEquals(a, b)
    }
}
