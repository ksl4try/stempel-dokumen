package com.stempeldokumen.app.qa

import android.content.Context
import android.graphics.Bitmap
import androidx.core.content.res.ResourcesCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.stempeldokumen.app.R
import com.stempeldokumen.app.domain.StampData
import com.stempeldokumen.app.domain.StampFields
import com.stempeldokumen.app.imaging.ImagePipeline
import com.stempeldokumen.app.imaging.ImageSource
import com.stempeldokumen.app.imaging.JpegEncoder
import com.stempeldokumen.app.imaging.StampExporter
import com.stempeldokumen.app.imaging.WatermarkRenderer
import com.stempeldokumen.app.storage.MediaStoreStampSaver
import com.stempeldokumen.app.testing.SampleAssets
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * T-206 / T-505 calibration harness. NOT a pass/fail gate by itself: it renders every synthetic
 * sample through the production decode -> WatermarkRenderer -> JPEG 92 path (and the preview path)
 * and writes the artifacts to the app's external files dir so the QA contact sheets and gate
 * evidence in docs/qa/kalibrasi-stempel.md can be built from real renderer output.
 *
 *   adb shell content call ... / adb pull /sdcard/Android/data/com.stempeldokumen.app/files/qa
 *
 * Everything here uses synthetic "CONTOH" documents from testdata/samples only.
 */
@RunWith(AndroidJUnit4::class)
class QaCalibrationHarnessTest {

    private data class Case(val id: String, val sample: String, val fields: StampFields)

    private val date = "30 Desember 2026"
    private val normal = StampFields("Persyaratan pembukaan rekening", "PT Bank Contoh")
    private val sixtyW = StampFields("W".repeat(60), "W".repeat(60))
    private val punctuation = StampFields(
        "Konfirmasi: \"Tagihan\" (listrik/air) - No. 12/34",
        "PT. Maju/Jaya & Rekan (Cabang 2)",
    )

    private fun cases(): List<Case> {
        val readable = SampleAssets.all().filter { it != SampleAssets.CORRUPT }
        val list = readable.map { name ->
            // Keep png/webp variants distinct (transparan_png vs transparan_webp).
            Case(name.replace('.', '_'), name, normal)
        }.toMutableList()
        list += Case("panjang_60W_ktp", SampleAssets.KTP, sixtyW)
        list += Case("tanda_baca_kk", SampleAssets.KK, punctuation)
        return list
    }

    @Test
    fun generateCalibrationArtifacts() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context: Context = instrumentation.targetContext
        val typeface = requireNotNull(ResourcesCompat.getFont(context, R.font.roboto_bold))
        val pipeline = ImagePipeline(context.contentResolver)
        val renderer = WatermarkRenderer(typeface)

        val root = File(context.getExternalFilesDir(null), "qa")
        if (root.exists()) root.deleteRecursively()
        val exports = File(root, "exports").apply { mkdirs() }
        val previews = File(root, "previews").apply { mkdirs() }

        val manifest = StringBuilder("id;sample;exportW;exportH;exportBytes;previewW;previewH\n")

        for (case in cases()) {
            val uri = SampleAssets.uri(context, case.sample)
            val data = StampData(case.fields, date)

            // Export path: <=4096 px decode, production renderer, JPEG quality 92.
            var exportBitmap: Bitmap? = null
            try {
                exportBitmap = pipeline.decodeForExport(uri, ImageSource.EXPORT_MAX_DIMENSION)
                val stamped = renderer.render(exportBitmap, data)
                val jpeg = JpegEncoder.Default.encode(stamped, 92)
                File(exports, "${case.id}.jpg").writeBytes(jpeg)
                manifest.append("${case.id};${case.sample};${stamped.width};${stamped.height};${jpeg.size};")
            } finally {
                exportBitmap?.let { if (!it.isRecycled) it.recycle() }
            }

            // Preview path: <=1600 px decode, same renderer, stored losslessly to judge legibility.
            var previewBitmap: Bitmap? = null
            try {
                previewBitmap = pipeline.decodeForPreview(uri)
                val stamped = renderer.render(previewBitmap, data)
                FileOutputStream(File(previews, "${case.id}.png")).use { out ->
                    assertTrue("PNG compress failed for ${case.id}", stamped.compress(Bitmap.CompressFormat.PNG, 100, out))
                }
                manifest.append("${stamped.width};${stamped.height}\n")
            } finally {
                previewBitmap?.let { if (!it.isRecycled) it.recycle() }
            }
        }

        File(root, "manifest.csv").writeText(manifest.toString())
        assertTrue("export artifacts missing", File(exports, "ktp_contoh_jpg.jpg").isFile)
        assertTrue("preview artifacts missing", File(previews, "ktp_contoh_jpg.png").isFile)
        assertTrue("png and webp variants must not overwrite each other", File(exports, "transparan_png.jpg").isFile && File(exports, "transparan_webp.jpg").isFile)
    }

    /**
     * T-505: the SAME matrix, but written through the real production exporter and MediaStore saver
     * (decode <= 4096 -> WatermarkRenderer -> JPEG 92 -> MediaStoreStampSaver -> Pictures/StempelDokumen).
     * Each final file is read back from its MediaStore URI, checked, copied to qa/final for pulling,
     * and the MediaStore row is removed again so the QA run leaves no exports behind on the device.
     */
    @Test
    fun exportEverySampleThroughProductionSaverForFinalQa() = kotlinx.coroutines.runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context: Context = instrumentation.targetContext
        val typeface = requireNotNull(ResourcesCompat.getFont(context, R.font.roboto_bold))
        val pipeline = ImagePipeline(context.contentResolver)
        val renderer = WatermarkRenderer(typeface)
        val saver = MediaStoreStampSaver(context.contentResolver)
        val exporter = StampExporter(
            decode = pipeline::decodeForExport,
            renderer = renderer,
            saver = saver,
            cpuDispatcher = kotlinx.coroutines.Dispatchers.Default,
        )

        val root = File(context.getExternalFilesDir(null), "qa")
        val finalDir = File(root, "final").apply { mkdirs() }
        val prefix = "FinalQa_${System.currentTimeMillis()}_"
        val manifest = StringBuilder("id;sample;displayName;relativePath;width;height;bytes\n")

        for (case in cases()) {
            val file = SampleAssets.copyToCache(context, case.sample)
            val sourceHash = SampleAssets.sha256(file)
            val saved = exporter.export(android.net.Uri.fromFile(file), StampData(case.fields, date), prefix + case.id)
            try {
                org.junit.Assert.assertEquals("source must be untouched: ${case.sample}", sourceHash, SampleAssets.sha256(file))
                org.junit.Assert.assertEquals("${prefix}${case.id}.jpg", saved.displayName)
                org.junit.Assert.assertEquals("Pictures/StempelDokumen", saved.relativePath)

                var rowPath = ""
                context.contentResolver.query(
                    saved.uri,
                    arrayOf(android.provider.MediaStore.MediaColumns.RELATIVE_PATH),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) rowPath = cursor.getString(0) ?: ""
                }
                org.junit.Assert.assertEquals("${case.id} MediaStore relative path", "Pictures/StempelDokumen/", rowPath)

                val bytes = context.contentResolver.openInputStream(saved.uri)!!.use { it.readBytes() }
                File(finalDir, "${case.id}.jpg").writeBytes(bytes)
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                manifest.append("${case.id};${case.sample};${saved.displayName};$rowPath;${bounds.outWidth};${bounds.outHeight};${bytes.size}\n")
            } finally {
                try {
                    context.contentResolver.delete(saved.uri, null, null)
                } catch (_: Exception) {
                }
            }
        }

        File(root, "manifest-final.csv").writeText(manifest.toString())
        assertTrue("final exports missing", File(finalDir, "ktp_contoh_jpg.jpg").isFile)
        assertTrue("final 60-char export missing", File(finalDir, "panjang_60W_ktp.jpg").isFile)
        assertTrue("final punctuation export missing", File(finalDir, "tanda_baca_kk.jpg").isFile)
    }
}
