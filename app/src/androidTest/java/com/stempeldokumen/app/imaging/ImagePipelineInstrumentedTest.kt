package com.stempeldokumen.app.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.stempeldokumen.app.testing.SampleAssets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/**
 * T-301 / T-502: ImageDecoder pipeline on the real Android 16 emulator using the synthetic
 * fixtures from T-205: EXIF orientation, transparent flattening, 4096/1600 limits, no upscale,
 * first animation frame, corrupt input, and untouched source files.
 */
@RunWith(AndroidJUnit4::class)
class ImagePipelineInstrumentedTest {

    private lateinit var context: Context
    private lateinit var pipeline: ImagePipeline

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        pipeline = ImagePipeline(context.contentResolver)
    }

    private fun meanBrightness(bitmap: Bitmap, x0: Int, y0: Int, x1: Int, y1: Int): Double {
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

    @Test
    fun exifOrientationsAreAppliedSoEveryVariantIsUpright() {
        val expectations = mapOf(
            // Upright camera photo: ExifInterface reports 0/undefined when no orientation tag exists.
            SampleAssets.CAMERA to setOf(ExifInterface.ORIENTATION_UNDEFINED, ExifInterface.ORIENTATION_NORMAL),
            SampleAssets.EXIF_90 to setOf(ExifInterface.ORIENTATION_ROTATE_90),
            SampleAssets.EXIF_180 to setOf(ExifInterface.ORIENTATION_ROTATE_180),
            SampleAssets.EXIF_270 to setOf(ExifInterface.ORIENTATION_ROTATE_270),
        )
        for ((name, expectedTags) in expectations) {
            val file = SampleAssets.copyToCache(context, name)
            val rawOrientation = ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
            assertTrue("fixture $name EXIF orientation was $rawOrientation", rawOrientation in expectedTags)

            val bitmap = pipeline.decodeForPreview(Uri.fromFile(file))
            assertEquals("$name width after orientation", 1600, bitmap.width)
            assertEquals("$name height after orientation", 1200, bitmap.height)

            // The scene is brighter at the top-left (glow) than at the bottom-right,
            // so a wrong or double rotation fails this check.
            val tl = meanBrightness(bitmap, 80, 60, 400, 300)
            val br = meanBrightness(bitmap, 1200, 840, 1520, 1080)
            assertTrue("$name should be upright: top-left=$tl bottom-right=$br", tl > br + 15.0)
        }
    }

    @Test
    fun exportDecodeOfExifVariantsIsAlsoUpright() {
        for (name in listOf(SampleAssets.EXIF_90, SampleAssets.EXIF_180, SampleAssets.EXIF_270)) {
            val bitmap = pipeline.decodeForExport(SampleAssets.uri(context, name), ImageSource.EXPORT_MAX_DIMENSION)
            assertEquals(name, 1600, bitmap.width)
            assertEquals(name, 1200, bitmap.height)
            val tl = meanBrightness(bitmap, 80, 60, 400, 300)
            val br = meanBrightness(bitmap, 1200, 840, 1520, 1080)
            assertTrue("$name export not upright: $tl vs $br", tl > br + 15.0)
        }
    }

    @Test
    fun transparentPngAndWebpAreFlattenedOntoOpaqueWhite() {
        for (name in listOf(SampleAssets.PNG_TRANSPARENT, SampleAssets.WEBP_TRANSPARENT)) {
            val bitmap = pipeline.decodeForPreview(SampleAssets.uri(context, name))
            assertEquals(name, 900, bitmap.width)
            assertEquals(name, 1200, bitmap.height)
            assertEquals("$name config", Bitmap.Config.ARGB_8888, bitmap.config)
            assertTrue("$name must be mutable", bitmap.isMutable)

            // Transparent margin corner becomes opaque white.
            val corner = bitmap.getPixel(10, 10)
            assertEquals("$name corner alpha", 255, Color.alpha(corner))
            assertEquals("$name corner R", 255, Color.red(corner))
            assertEquals("$name corner G", 255, Color.green(corner))
            assertEquals("$name corner B", 255, Color.blue(corner))

            // Transparent hole inside the card also becomes white.
            val hole = bitmap.getPixel(450, 860)
            assertEquals("$name hole alpha", 255, Color.alpha(hole))
            assertEquals("$name hole white", Color.WHITE, hole)

            // Opaque card colour survives.
            val card = bitmap.getPixel(200, 260)
            assertEquals("$name card alpha", 255, Color.alpha(card))
            assertTrue("$name card should stay teal", Color.green(card) > Color.red(card) + 40)

            // The semi-transparent white badge is blended over the card and ends opaque.
            val badge = bitmap.getPixel(350, 930)
            assertEquals("$name badge alpha", 255, Color.alpha(badge))
            assertTrue("$name badge must be blended, not raw teal", Color.red(badge) > 120 && Color.green(badge) > 140)
            assertFalse("$name badge must not be pure white", Color.red(badge) == 255 && Color.green(badge) == 255)
        }
    }

    @Test
    fun largeImageIsSampledTo1600ForPreviewAnd4096ForExport() {
        val uri = SampleAssets.uri(context, SampleAssets.LARGE_8000)

        val preview = pipeline.decodeForPreview(uri)
        assertEquals(1600, preview.width)
        assertEquals(1200, preview.height)

        val export = pipeline.decodeForExport(uri, ImageSource.EXPORT_MAX_DIMENSION)
        assertEquals(4096, export.width)
        assertEquals(3072, export.height)
        assertEquals(Bitmap.Config.ARGB_8888, export.config)
        assertTrue(export.isMutable)
        assertEquals(255, Color.alpha(export.getPixel(5, 5)))

        val fallback = pipeline.decodeForExport(uri, ImageSource.EXPORT_FALLBACK_MAX_DIMENSION)
        assertEquals(3072, fallback.width)
        assertEquals(2304, fallback.height)
    }

    @Test
    fun smallImagesAreNeverUpscaled() {
        val small = pipeline.decodeForPreview(SampleAssets.uri(context, SampleAssets.SMALL_800))
        assertEquals(800, small.width)
        assertEquals(600, small.height)

        val smallExport = pipeline.decodeForExport(SampleAssets.uri(context, SampleAssets.SMALL_800), 4096)
        assertEquals(800, smallExport.width)
        assertEquals(600, smallExport.height)

        val square = pipeline.decodeForPreview(SampleAssets.uri(context, SampleAssets.SQUARE_1000))
        assertEquals(1000, square.width)
        assertEquals(1000, square.height)

        val tinyPreview = pipeline.decodeForPreview(SampleAssets.uri(context, SampleAssets.TINY_64))
        assertEquals(64, tinyPreview.width)
        assertEquals(64, tinyPreview.height)

        val tinyExport = pipeline.decodeForExport(SampleAssets.uri(context, SampleAssets.TINY_64), 4096)
        assertEquals(64, tinyExport.width)
        assertEquals(64, tinyExport.height)
    }

    @Test
    fun extremeAspectRatiosScaleProportionallyAndStayWithinLimits() {
        val widePreview = pipeline.decodeForPreview(SampleAssets.uri(context, SampleAssets.WIDE_3_1))
        assertEquals(1600, widePreview.width)
        assertEquals(533, widePreview.height)

        val wideExport = pipeline.decodeForExport(SampleAssets.uri(context, SampleAssets.WIDE_3_1), 4096)
        assertEquals(3000, wideExport.width)
        assertEquals(1000, wideExport.height)
        assertTrue(maxOf(wideExport.width, wideExport.height) <= 4096)

        val tallPreview = pipeline.decodeForPreview(SampleAssets.uri(context, SampleAssets.TALL_1_3))
        assertEquals(533, tallPreview.width)
        assertEquals(1600, tallPreview.height)

        val tallExport = pipeline.decodeForExport(SampleAssets.uri(context, SampleAssets.TALL_1_3), 4096)
        assertEquals(1000, tallExport.width)
        assertEquals(3000, tallExport.height)
        assertTrue(maxOf(tallExport.width, tallExport.height) <= 4096)
    }

    @Test
    fun animatedGifUsesTheFirstFrame() {
        val bitmap = pipeline.decodeForPreview(SampleAssets.uri(context, SampleAssets.GIF))
        assertEquals(480, bitmap.width)
        assertEquals(360, bitmap.height)
        // Frame 1 background is red (220,70,70); frame 2 is blue (70,140,220).
        val corner = bitmap.getPixel(8, 8)
        assertTrue("first frame must be red, got ${Color.red(corner)},${Color.green(corner)},${Color.blue(corner)}", Color.red(corner) > 170)
        assertTrue("first frame must not be the blue second frame", Color.blue(corner) < 120)
        // The white inner panel from frame 1 is present too.
        val panel = bitmap.getPixel(120, 70)
        assertTrue(Color.red(panel) > 230 && Color.green(panel) > 230 && Color.blue(panel) > 230)
    }

    @Test
    fun corruptAndUnreadableSourcesRaiseImageDecodeException() {
        val corruptFile = SampleAssets.copyToCache(context, SampleAssets.CORRUPT)
        val corruptUri = Uri.fromFile(corruptFile)
        for (call in listOf<() -> Bitmap>(
            { pipeline.decodeForPreview(corruptUri) },
            { pipeline.decodeForExport(corruptUri, 4096) },
            { pipeline.decodeForPreview(Uri.fromFile(java.io.File(context.cacheDir, "does-not-exist.jpg"))) },
            { pipeline.decodeForPreview(Uri.fromFile(context.cacheDir)) },
            { pipeline.decodeForPreview(Uri.parse("content://com.stempeldokumen.app.test.nope/images/1")) },
        )) {
            try {
                call()
                throw AssertionError("expected ImageDecodeException")
            } catch (expected: ImageDecodeException) {
                assertTrue(expected.cause != null)
            }
        }
    }

    @Test
    fun decodingNeverModifiesTheSourceFile() {
        for (name in listOf(SampleAssets.KTP, SampleAssets.EXIF_90, SampleAssets.LARGE_8000)) {
            val file = SampleAssets.copyToCache(context, name)
            val before = SampleAssets.sha256(file)
            val preview = pipeline.decodeForPreview(Uri.fromFile(file))
            val export = pipeline.decodeForExport(Uri.fromFile(file), 4096)
            val after = SampleAssets.sha256(file)
            assertEquals("$name source hash must be unchanged", before, after)
            assertEquals("$name bytes", file.length(), file.length())
            preview.recycle()
            export.recycle()
        }
    }

    @Test
    fun decodingTheSameFileTwiceIsDeterministic() {
        val uri = SampleAssets.uri(context, SampleAssets.KTP)
        val first = pipeline.decodeForPreview(uri)
        val second = pipeline.decodeForPreview(uri)
        assertEquals(first.width, second.width)
        assertEquals(first.height, second.height)
        val rowA = IntArray(first.width)
        val rowB = IntArray(second.width)
        for (y in 0 until first.height step 37) {
            first.getPixels(rowA, 0, first.width, 0, y, first.width, 1)
            second.getPixels(rowB, 0, second.width, 0, y, second.width, 1)
            assertTrue("row $y differs", rowA.contentEquals(rowB))
        }
        assertTrue(abs(first.width - second.width) == 0)
    }
}
