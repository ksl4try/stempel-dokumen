package com.stempeldokumen.app.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.res.ResourcesCompat
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.stempeldokumen.app.R
import com.stempeldokumen.app.domain.SavedStamp
import com.stempeldokumen.app.domain.StampData
import com.stempeldokumen.app.domain.StampFields
import com.stempeldokumen.app.storage.MediaStoreStampSaver
import com.stempeldokumen.app.testing.SampleAssets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.math.abs

/**
 * T-502 / T-505 on the emulator: preview/export parity, and the real export pipeline
 * (ImagePipeline -> WatermarkRenderer -> JPEG 92 -> MediaStoreStampSaver) on the synthetic samples.
 * Hardening gates (two diagonal layers, 6% crop, 4-edge ribbon) are verified on the final saved
 * JPEG, not only on a harness bitmap.
 */
@RunWith(AndroidJUnit4::class)
class StempelExportInstrumentedTest {

    private lateinit var context: Context
    private lateinit var pipeline: ImagePipeline
    private lateinit var renderer: WatermarkRenderer
    private lateinit var saver: MediaStoreStampSaver
    private lateinit var exporter: StampExporter
    private val created = mutableListOf<Uri>()
    private lateinit var prefix: String

    private val data = StampData(
        fields = StampFields("Persyaratan pembukaan rekening", "PT Bank Contoh"),
        dateText = "30 Desember 2026",
    )

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        context = instrumentation.targetContext
        val typeface = requireNotNull(ResourcesCompat.getFont(context, R.font.roboto_bold))
        pipeline = ImagePipeline(context.contentResolver)
        renderer = WatermarkRenderer(typeface)
        saver = MediaStoreStampSaver(context.contentResolver)
        exporter = StampExporter(
            decode = pipeline::decodeForExport,
            renderer = renderer,
            saver = saver,
            cpuDispatcher = Dispatchers.Default,
        )
        prefix = "UjiEkspor_${System.currentTimeMillis()}"
    }

    @After
    fun tearDown() {
        for (uri in created) {
            try {
                context.contentResolver.delete(uri, null, null)
            } catch (_: Exception) {
            }
        }
        try {
            context.contentResolver.delete(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
                arrayOf("$prefix%"),
            )
        } catch (_: Exception) {
        }
    }

    private fun readFileBytes(saved: SavedStamp): ByteArray =
        context.contentResolver.openInputStream(saved.uri)!!.use { it.readBytes() }

    private fun pixels(bitmap: Bitmap): IntArray =
        IntArray(bitmap.width * bitmap.height).also {
            bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        }

    private fun assertNoMetadata(bytes: ByteArray, label: String) {
        assertTrue("$label must start with JPEG SOI", bytes.size > 4 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte())
        assertTrue("$label must end with JPEG EOI", bytes[bytes.size - 2] == 0xFF.toByte() && bytes[bytes.size - 1] == 0xD9.toByte())
        val ascii = String(bytes, Charsets.ISO_8859_1)
        assertFalse("$label must have no Exif segment", ascii.contains("Exif\u0000\u0000"))
        assertFalse("$label must have no XMP packet", ascii.contains("http://ns.adobe.com/xap"))
        assertFalse("$label must have no Photoshop IRB", ascii.contains("Photoshop 3.0"))
        val exif = ExifInterface(ByteArrayInputStream(bytes))
        assertNull("$label MAKE", exif.getAttribute(ExifInterface.TAG_MAKE))
        assertNull("$label MODEL", exif.getAttribute(ExifInterface.TAG_MODEL))
        assertNull("$label DATETIME", exif.getAttribute(ExifInterface.TAG_DATETIME))
        assertNull("$label GPS latitude", exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertNull("$label GPS longitude", exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
        assertNull("$label XMP", exif.getAttribute(ExifInterface.TAG_XMP))
        assertNull("$label software", exif.getAttribute(ExifInterface.TAG_SOFTWARE))
        val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED)
        assertTrue("$label orientation must be absent/normal, was $orientation", orientation == ExifInterface.ORIENTATION_UNDEFINED || orientation == ExifInterface.ORIENTATION_NORMAL)
    }

    // ------------------------------------------------------------------ parity

    @Test
    fun previewAndExportArePixelIdenticalForSourcesUpTo1600Px() = runBlocking {
        for (name in listOf(SampleAssets.KTP, SampleAssets.KK, SampleAssets.PNG_TRANSPARENT, SampleAssets.GIF)) {
            val uri = SampleAssets.uri(context, name)
            val preview = pipeline.decodeForPreview(uri)
            val export = pipeline.decodeForExport(uri, ImageSource.EXPORT_MAX_DIMENSION)
            assertEquals("$name preview width", export.width, preview.width)
            assertEquals("$name preview height", export.height, preview.height)

            renderer.render(preview, data)
            renderer.render(export, data)
            val a = pixels(preview)
            val b = pixels(export)
            var diff = 0
            for (i in a.indices) if (a[i] != b[i]) diff++
            assertEquals("$name preview and export stamp must be identical at the same size", 0, diff)
            preview.recycle()
            export.recycle()
        }
    }

    @Test
    fun largeSourcePreviewAndExportMatchProportionally() {
        val uri = SampleAssets.uri(context, SampleAssets.LARGE_8000)
        val preview = pipeline.decodeForPreview(uri)
        assertEquals(1600, preview.width)
        assertEquals(1200, preview.height)

        val export = pipeline.decodeForExport(uri, ImageSource.EXPORT_MAX_DIMENSION)
        assertEquals(4096, export.width)
        assertEquals(3072, export.height)

        renderer.render(preview, data)
        val previewPixels = pixels(preview)

        renderer.render(export, data)
        val scaledSame = Bitmap.createScaledBitmap(export, 1600, 1200, true)
        val samePixels = pixels(scaledSame)
        scaledSame.recycle()

        // Control: same photo but different text produces a clearly different stamp.
        val exportOther = pipeline.decodeForExport(uri, ImageSource.EXPORT_MAX_DIMENSION)
        renderer.render(exportOther, data.copy(fields = data.fields.copy(recipient = "PT Bank Lain Sekali")))
        val scaledOther = Bitmap.createScaledBitmap(exportOther, 1600, 1200, true)
        val otherPixels = pixels(scaledOther)
        scaledOther.recycle()

        fun darkness(p: Int): Int = 765 - (Color.red(p) + Color.green(p) + Color.blue(p))
        var sumSame = 0.0
        var sumOther = 0.0
        var corrNum = 0.0
        var corrDenA = 0.0
        var corrDenB = 0.0
        for (i in previewPixels.indices) {
            val dp = darkness(previewPixels[i]).toDouble()
            val ds = darkness(samePixels[i]).toDouble()
            val d0 = darkness(otherPixels[i]).toDouble()
            sumSame += abs(dp - ds)
            sumOther += abs(dp - d0)
            corrNum += dp * ds
            corrDenA += dp * dp
            corrDenB += ds * ds
        }
        val n = previewPixels.size * 3.0
        val maeSame = sumSame / n
        val maeOther = sumOther / n
        val correlation = corrNum / kotlin.math.sqrt(corrDenA * corrDenB)
        Log.i(TAG, "parity MAE same=$maeSame MAE other=$maeOther correlation=$correlation")
        assertTrue("proportional parity MAE too high: $maeSame", maeSame < 6.0)
        assertTrue("same-data preview/export must correlate > 0.9, was $correlation", correlation > 0.9)
        assertTrue("different data must diverge more than same data ($maeOther vs $maeSame)", maeOther > maeSame * 1.3)

        preview.recycle()
        export.recycle()
        exportOther.recycle()
    }

    // ------------------------------------------------------------------ hardening on final exported JPEG

    private fun createSolidGreySource(): Uri {
        val dir = File(context.cacheDir, "test-generated").apply { mkdirs() }
        val file = File(dir, "kanvas_abu_1200x1600.png")
        val bitmap = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(128, 128, 128))
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return Uri.fromFile(file)
    }

    @Test
    fun finalExportedJpegCarriesBothLayersRibbonOnAllEdgesAndSurvivesSixPercentCrop() = runBlocking {
        val sourceUri = createSolidGreySource()
        val before = SampleAssets.sha256(File(sourceUri.path!!))
        val saved = exporter.export(sourceUri, data, "${prefix}_G")
        created += saved.uri
        assertEquals(before, SampleAssets.sha256(File(sourceUri.path!!)))

        val bytes = readFileBytes(saved)
        assertNoMetadata(bytes, "grey canvas export")
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertNotNull(bitmap)
        assertEquals(1200, bitmap.width)
        assertEquals(1600, bitmap.height)

        val w = bitmap.width
        val h = bitmap.height
        val px = pixels(bitmap)
        assertTrue("output must be fully opaque", px.all { Color.alpha(it) == 255 })

        fun isNeutral(p: Int, tolerance: Int = 5): Boolean =
            abs(Color.red(p) - Color.green(p)) <= tolerance && abs(Color.green(p) - Color.blue(p)) <= tolerance

        // Grey levels over a mid-grey (128) canvas computed from the locked WatermarkStyle alphas:
        // A fill 0.28*k -> 161..166, B fill 0.14*k -> 144..147, A stroke -> 90..95, B stroke -> 112..114.
        fun classify(p: Int): Int {
            if (!isNeutral(p)) return 0
            val v = (Color.red(p) + Color.green(p) + Color.blue(p)) / 3
            return when (v) {
                in 154..169 -> 1 // Layer A fill
                in 138..150 -> 2 // Layer B fill
                in 84..102 -> 3 // Layer A stroke (and ribbon stroke 97)
                in 108..118 -> 4 // Layer B stroke
                in 170..184 -> 5 // ribbon fill (176)
                else -> 0
            }
        }

        fun count(x0: Int, y0: Int, x1: Int, y1: Int, cls: Int): Int {
            var c = 0
            for (y in y0 until y1) {
                val base = y * w
                for (x in x0 until x1) {
                    if (classify(px[base + x]) == cls) c++
                }
            }
            return c
        }

        val area = w * h
        val layerA = count(0, 0, w, h, 1)
        val layerB = count(0, 0, w, h, 2)
        val strokeA = count(0, 0, w, h, 3)
        val strokeB = count(0, 0, w, h, 4)
        Log.i(TAG, "export classes A_fill=$layerA B_fill=$layerB A_stroke=$strokeA B_stroke=$strokeB area=$area")
        assertTrue("Layer A fill pixels in final JPEG: $layerA", layerA > area * 0.002)
        assertTrue("Layer B fill pixels in final JPEG: $layerB", layerB > area * 0.0008)
        assertTrue("Layer A/B stroke pixels in final JPEG: $strokeA / $strokeB", strokeA > area * 0.001 && strokeB > area * 0.0004)

        // Both layers in every quadrant (four corners of the frame).
        val quads = listOf(
            intArrayOf(0, 0, w / 2, h / 2),
            intArrayOf(w / 2, 0, w, h / 2),
            intArrayOf(0, h / 2, w / 2, h),
            intArrayOf(w / 2, h / 2, w, h),
        )
        quads.forEachIndexed { i, q ->
            val a = count(q[0], q[1], q[2], q[3], 1)
            val b = count(q[0], q[1], q[2], q[3], 2)
            assertTrue("quadrant $i Layer A=$a", a > 100)
            assertTrue("quadrant $i Layer B=$b", b > 50)
        }

        // 6% crop on every edge still leaves both layers over the remaining area.
        val cropX = (w * 0.06f).toInt()
        val cropY = (h * 0.06f).toInt()
        val cropW = w - 2 * cropX
        val cropH = h - 2 * cropY
        val cropArea = cropW * cropH
        val cropA = count(cropX, cropY, w - cropX, h - cropY, 1)
        val cropB = count(cropX, cropY, w - cropX, h - cropY, 2)
        Log.i(TAG, "6% crop A=$cropA B=$cropB cropArea=$cropArea")
        assertTrue("Layer A after 6% crop: $cropA", cropA > cropArea * 0.0015)
        assertTrue("Layer B after 6% crop: $cropB", cropB > cropArea * 0.0006)

        // Ribbon: band is 0.055 * shortest side = 66 px on this canvas; check all four edges and corners.
        val band = (WatermarkStyle.RIBBON_WIDTH_FACTOR * 1200f).toInt()
        val edgeInset = (w * 0.2f).toInt()
        val top = count(edgeInset, 0, w - edgeInset, band, 5)
        val bottom = count(edgeInset, h - band, w - edgeInset, h, 5)
        val left = count(0, edgeInset, band, h - edgeInset, 5)
        val right = count(w - band, edgeInset, w, h - edgeInset, 5)
        Log.i(TAG, "ribbon fill px top=$top bottom=$bottom left=$left right=$right")
        assertTrue("top ribbon band", top > 200)
        assertTrue("bottom ribbon band", bottom > 200)
        assertTrue("left ribbon band", left > 200)
        assertTrue("right ribbon band", right > 200)
        val cornerBox = band
        assertTrue("top-left corner ribbon", count(0, 0, cornerBox, cornerBox, 5) > 30)
        assertTrue("top-right corner ribbon", count(w - cornerBox, 0, w, cornerBox, 5) > 30)
        assertTrue("bottom-left corner ribbon", count(0, h - cornerBox, cornerBox, h, 5) > 30)
        assertTrue("bottom-right corner ribbon", count(w - cornerBox, h - cornerBox, w, h, 5) > 30)
        bitmap.recycle()
    }

    // ------------------------------------------------------------------ full pipeline over sample classes

    private data class SampleExpectation(
        val name: String,
        val width: Int,
        val height: Int,
        val checks: (Bitmap) -> Unit = {},
    )

    @Test
    fun realExportPipelineHandlesEverySampleClassWithCleanMetadataAndUntouchedSources() = runBlocking {
        val expectations = listOf(
            SampleExpectation(SampleAssets.KTP, 1200, 1600),
            SampleExpectation(SampleAssets.KK, 1600, 1100),
            SampleExpectation(SampleAssets.DARK, 1200, 1600),
            SampleExpectation(SampleAssets.WHITE, 1200, 1600),
            SampleExpectation(SampleAssets.EXIF_90, 1600, 1200) { bitmap ->
                // Upright: the top-left glow makes that corner much brighter than the bottom-right.
                val tl = meanLuma(bitmap, 80, 60, 400, 300)
                val br = meanLuma(bitmap, 1200, 840, 1520, 1080)
                assertTrue("EXIF 90 export must be upright: $tl vs $br", tl > br + 15.0)
            },
            SampleExpectation(SampleAssets.EXIF_180, 1600, 1200) { bitmap ->
                val tl = meanLuma(bitmap, 80, 60, 400, 300)
                val br = meanLuma(bitmap, 1200, 840, 1520, 1080)
                assertTrue("EXIF 180 export must be upright: $tl vs $br", tl > br + 15.0)
            },
            SampleExpectation(SampleAssets.EXIF_270, 1600, 1200) { bitmap ->
                val tl = meanLuma(bitmap, 80, 60, 400, 300)
                val br = meanLuma(bitmap, 1200, 840, 1520, 1080)
                assertTrue("EXIF 270 export must be upright: $tl vs $br", tl > br + 15.0)
            },
            SampleExpectation(SampleAssets.PNG_TRANSPARENT, 900, 1200) { bitmap ->
                val corner = bitmap.getPixel(6, 6)
                assertTrue("transparent PNG export corner must be white, was $corner", Color.red(corner) > 240 && Color.green(corner) > 240 && Color.blue(corner) > 240)
            },
            SampleExpectation(SampleAssets.WEBP_TRANSPARENT, 900, 1200) { bitmap ->
                val corner = bitmap.getPixel(6, 6)
                assertTrue("transparent WEBP export corner must be white, was $corner", Color.red(corner) > 240 && Color.green(corner) > 240 && Color.blue(corner) > 240)
            },
            SampleExpectation(SampleAssets.SMALL_800, 800, 600),
            SampleExpectation(SampleAssets.SQUARE_1000, 1000, 1000),
            SampleExpectation(SampleAssets.LARGE_8000, 4096, 3072),
            SampleExpectation(SampleAssets.WIDE_3_1, 3000, 1000),
            SampleExpectation(SampleAssets.TALL_1_3, 1000, 3000),
            SampleExpectation(SampleAssets.TINY_64, 64, 64),
            SampleExpectation(SampleAssets.GIF, 480, 360) { bitmap ->
                val corner = bitmap.getPixel(8, 8)
                assertTrue("GIF export must use the red first frame", Color.red(corner) > 150 && Color.blue(corner) < 130)
            },
        )

        for ((index, exp) in expectations.withIndex()) {
            val file = SampleAssets.copyToCache(context, exp.name)
            val hashBefore = SampleAssets.sha256(file)
            val saved = exporter.export(Uri.fromFile(file), data, "${prefix}_S$index")
            created += saved.uri

            assertEquals("${exp.name} source file must be untouched", hashBefore, SampleAssets.sha256(file))
            assertEquals("${prefix}_S$index.jpg", saved.displayName)
            assertEquals("Pictures/StempelDokumen", saved.relativePath)

            // MediaStore row is published and points at the Stempel folder.
            context.contentResolver.query(
                saved.uri,
                arrayOf(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    MediaStore.MediaColumns.MIME_TYPE,
                    MediaStore.MediaColumns.IS_PENDING,
                    MediaStore.MediaColumns.SIZE,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                assertTrue("${exp.name} row exists", cursor.moveToFirst())
                assertEquals("${exp.name} relative path", "Pictures/StempelDokumen/", cursor.getString(0))
                assertEquals("${exp.name} mime", "image/jpeg", cursor.getString(1))
                assertEquals("${exp.name} published", 0, cursor.getInt(2))
                assertTrue("${exp.name} non-empty", cursor.getLong(3) > 500)
            } ?: throw AssertionError("${exp.name}: no MediaStore row")

            val bytes = readFileBytes(saved)
            assertNoMetadata(bytes, exp.name)
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            assertNotNull("${exp.name} must decode", decoded)
            assertEquals("${exp.name} width", exp.width, decoded.width)
            assertEquals("${exp.name} height", exp.height, decoded.height)
            val pixels = IntArray(decoded.width * decoded.height)
            decoded.getPixels(pixels, 0, decoded.width, 0, 0, decoded.width, decoded.height)
            assertTrue("${exp.name} must be opaque", pixels.all { Color.alpha(it) == 255 })
            exp.checks(decoded)
            decoded.recycle()
            Log.i(TAG, "export ok: ${exp.name} ${exp.width}x${exp.height} bytes=${bytes.size}")
        }
    }

    private fun meanLuma(bitmap: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): Double {
        var sum = 0.0
        var count = 0
        val row = IntArray(x1 - x0)
        var y = y0
        while (y < y1) {
            bitmap.getPixels(row, 0, row.size, x0, y, row.size, 1)
            var x = 0
            while (x < row.size) {
                val p = row[x]
                sum += (Color.red(p) + Color.green(p) + Color.blue(p)) / 3.0
                count++
                x += 5
            }
            y += 5
        }
        return sum / count
    }

    companion object {
        private const val TAG = "StempelExportTest"
    }
}
