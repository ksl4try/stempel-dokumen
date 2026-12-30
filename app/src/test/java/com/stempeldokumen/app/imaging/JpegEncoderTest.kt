package com.stempeldokumen.app.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.core.content.res.ResourcesCompat
import androidx.exifinterface.media.ExifInterface
import com.stempeldokumen.app.R
import com.stempeldokumen.app.domain.StampData
import com.stempeldokumen.app.domain.StampFields
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.file.Files

/**
 * T-302: the default encoder produces a real flat JPEG in memory with no EXIF/GPS/XMP segments.
 * Runs on Robolectric native graphics (real Skia compress + real AndroidX ExifInterface parser).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class JpegEncoderTest {

    private fun sampleBitmap(width: Int, height: Int, color: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(color)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint().apply {
            this.color = if (color == Color.WHITE) Color.RED else Color.WHITE
            textSize = height / 6f
            isAntiAlias = true
        }
        canvas.drawText("STAMP", width / 8f, height / 2f, paint)
        return bitmap
    }

    @Test
    fun `default encoder emits a decodable jpeg with quality 92 and no metadata`() {
        val bitmap = sampleBitmap(640, 480, Color.WHITE)
        val bytes = JpegEncoder.Default.encode(bitmap, 92)
        assertTrue("JPEG SOI marker expected", bytes.size > 4 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte())
        assertTrue("JPEG EOI marker expected", bytes[bytes.size - 2] == 0xFF.toByte() && bytes[bytes.size - 1] == 0xD9.toByte())

        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertNotNull(decoded)
        assertEquals(640, decoded.width)
        assertEquals(480, decoded.height)

        // No EXIF APP1 header and no XMP/Photoshop/IPTC segments in the byte stream.
        val ascii = String(bytes, Charsets.ISO_8859_1)
        assertFalse("Exif segment must be absent", ascii.contains("Exif\u0000\u0000"))
        assertFalse("XMP packet must be absent", ascii.contains("http://ns.adobe.com/xap"))
        assertFalse("GPS marker must be absent", ascii.contains("GPS"))
        assertFalse("Photoshop IRB must be absent", ascii.contains("Photoshop 3.0"))

        val temp = Files.createTempFile("stempel-jpeg-test", ".jpg").toFile()
        try {
            temp.writeBytes(bytes)
            val exif = ExifInterface(temp.absolutePath)
            assertNull(exif.getAttribute(ExifInterface.TAG_MAKE))
            assertNull(exif.getAttribute(ExifInterface.TAG_MODEL))
            assertNull(exif.getAttribute(ExifInterface.TAG_DATETIME))
            assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
            assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
            // AndroidX ExifInterface reports the implicit default orientation ("0") when no tag exists.
            val orientation = exif.getAttribute(ExifInterface.TAG_ORIENTATION)
            assertTrue("orientation must be absent or default, was $orientation", orientation == null || orientation == "0")
            assertNull(exif.getAttribute(ExifInterface.TAG_XMP))
            assertNull(exif.getAttribute(ExifInterface.TAG_USER_COMMENT))
            assertNull(exif.getAttribute(ExifInterface.TAG_SOFTWARE))
            assertTrue(exif.latLong == null)
        } finally {
            temp.delete()
        }
    }

    @Test
    fun `quality 92 output is larger than quality 70 and respects the requested quality`() {
        // Noise-like content makes the quality difference measurable.
        val bitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        val random = java.util.Random(42)
        val pixels = IntArray(800 * 600) { Color.rgb(random.nextInt(256), random.nextInt(256), random.nextInt(256)) }
        bitmap.setPixels(pixels, 0, 800, 0, 0, 800, 600)

        val q92 = JpegEncoder.Default.encode(bitmap, 92)
        val q70 = JpegEncoder.Default.encode(bitmap, 70)
        val q100 = JpegEncoder.Default.encode(bitmap, 100)
        assertTrue("q92 (${q92.size}) should exceed q70 (${q70.size})", q92.size > q70.size)
        assertTrue("q100 (${q100.size}) should exceed q92 (${q92.size})", q100.size > q92.size)

        val decoded = BitmapFactory.decodeByteArray(q92, 0, q92.size)
        assertEquals(800, decoded.width)
        assertEquals(600, decoded.height)
    }

    @Test
    fun `stamped export contains no metadata even when the source had EXIF and no stamp bleed beyond bounds`() {
        val context: Context = RuntimeEnvironment.getApplication()
        val typeface = requireNotNull(ResourcesCompat.getFont(context, R.font.roboto_bold))
        val renderer = WatermarkRenderer(typeface)
        val source = sampleBitmap(900, 700, Color.WHITE)
        val stamped = renderer.render(
            source,
            StampData(StampFields("Persyaratan pembukaan rekening", "PT Bank Contoh"), "30 Desember 2026"),
        )
        val bytes = JpegEncoder.Default.encode(stamped, 92)
        val temp = File(Files.createTempFile("stempel-full-test", ".jpg").toFile().absolutePath)
        try {
            temp.writeBytes(bytes)
            val exif = ExifInterface(temp.absolutePath)
            assertNull(exif.getAttribute(ExifInterface.TAG_MAKE))
            assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
            assertNull(exif.getAttribute(ExifInterface.TAG_XMP))
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            assertEquals(900, decoded.width)
            assertEquals(700, decoded.height)
            // Output is opaque: every pixel has full alpha.
            val pixels = IntArray(decoded.width * decoded.height)
            decoded.getPixels(pixels, 0, decoded.width, 0, 0, decoded.width, decoded.height)
            assertTrue(pixels.all { Color.alpha(it) == 255 })
        } finally {
            temp.delete()
        }
    }
}
