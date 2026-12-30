package com.stempeldokumen.app.qa

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.res.ResourcesCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.stempeldokumen.app.R
import com.stempeldokumen.app.domain.StampData
import com.stempeldokumen.app.domain.StampFields
import com.stempeldokumen.app.domain.SystemDateTimeProvider
import com.stempeldokumen.app.imaging.BitmapReclaimer
import com.stempeldokumen.app.imaging.ImagePipeline
import com.stempeldokumen.app.imaging.PreviewRenderController
import com.stempeldokumen.app.imaging.PreviewRenderState
import com.stempeldokumen.app.imaging.StampExporter
import com.stempeldokumen.app.imaging.WatermarkRenderer
import com.stempeldokumen.app.storage.MediaStoreStampSaver
import com.stempeldokumen.app.testing.SampleAssets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import kotlin.system.measureNanoTime

/**
 * T-603 performance harness (NFR-05). NOT part of the regular pass/fail suite gate: it measures
 * the production preview and export pipelines on a synthetic 12 MP (3000x4000) "CONTOH" JPEG
 * built from testdata/samples/ktp_contoh.jpg, and writes the numbers to qa/perf.txt so they can be
 * cited in docs/qa/uji-rilis.md.
 *
 * The numbers come from the debug build on the reference AVD; the release build was additionally
 * measured end-to-end through the UI in uji-rilis.md (tap -> success sheet incl. UiAutomator dump).
 */
@RunWith(AndroidJUnit4::class)
class QaPerformanceHarnessTest {

    private val fields = StampFields("Persyaratan pembukaan rekening", "PT Bank Contoh")
    private val data = StampData(fields, "30 Desember 2026")

    @Test
    fun measurePreviewAndExportOn12MegapixelPhoto() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context: Context = instrumentation.targetContext
        val typeface = requireNotNull(ResourcesCompat.getFont(context, R.font.roboto_bold))
        val pipeline = ImagePipeline(context.contentResolver)
        val renderer = WatermarkRenderer(typeface)

        // Build a 12 MP synthetic document (12,000,000 px) from the CONTOH KTP sample.
        val source = File(context.cacheDir, "perf_12mp.jpg")
        build12MegapixelSample(context, source)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        assertEquals(3000, bounds.outWidth)
        assertEquals(4000, bounds.outHeight)
        val uri = Uri.fromFile(source)

        val results = StringBuilder()
        results.appendLine("synthetic_12mp=${bounds.outWidth}x${bounds.outHeight}")
        results.appendLine("target_preview_ms=300")
        results.appendLine("target_export_ms=5000")

        // Warm-up (fonts, JIT, ImageDecoder codec init) — not recorded.
        repeat(1) {
            val preview = pipeline.decodeForPreview(uri)
            val stamped = renderer.render(preview, data)
            stamped.recycle()
            preview.recycle()
        }

        // Preview render: decodeForPreview (<=1600 px) + WatermarkRenderer (what happens after debounce).
        val previewMs = ArrayList<Double>()
        repeat(5) {
            var preview: Bitmap? = null
            var stamped: Bitmap? = null
            try {
                val ns = measureNanoTime {
                    preview = pipeline.decodeForPreview(uri)
                    stamped = renderer.render(preview!!, data)
                }
                previewMs += ns / 1_000_000.0
                stamped!!.recycle()
                preview!!.recycle()
            } finally {
                if (preview != null && !preview!!.isRecycled) preview!!.recycle()
                if (stamped != null && !stamped!!.isRecycled) stamped!!.recycle()
            }
        }
        results.appendLine("preview_ms=" + previewMs.joinToString(",") { "%.1f".format(it) })
        val previewMedian = previewMs.sorted()[previewMs.size / 2]
        results.appendLine("preview_median_ms=%.1f".format(previewMedian))

        // Full debounced preview controller path: submit -> Ready (includes the 150 ms debounce).
        val controllerMs = ArrayList<Double>()
        repeat(3) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val reclaimer = BitmapReclaimer()
            val ready = java.util.concurrent.CountDownLatch(1)
            var readyBitmap: Bitmap? = null
            val controller = PreviewRenderController(
                scope = scope,
                decodePreview = pipeline::decodeForPreview,
                stampRenderer = renderer,
                dateTimeProvider = SystemDateTimeProvider(),
                onStateChange = { state ->
                    if (state is PreviewRenderState.Ready) {
                        readyBitmap = state.bitmap
                        ready.countDown()
                    }
                },
                bitmapReclaimer = reclaimer,
            )
            val ns = measureNanoTime {
                controller.submit(uri, fields)
                ready.await()
            }
            controllerMs += ns / 1_000_000.0
            controller.release()
            reclaimer.reclaimAll()
            if (readyBitmap != null && !readyBitmap!!.isRecycled) readyBitmap!!.recycle()
            scope.cancel()
        }
        results.appendLine("preview_controller_ms=" + controllerMs.joinToString(",") { "%.1f".format(it) })
        results.appendLine("preview_controller_median_ms=%.1f".format(controllerMs.sorted()[controllerMs.size / 2]))

        // Export + save through the real production exporter and MediaStore saver.
        val saver = MediaStoreStampSaver(context.contentResolver)
        val exporter = StampExporter(
            decode = pipeline::decodeForExport,
            renderer = renderer,
            saver = saver,
            cpuDispatcher = Dispatchers.Default,
        )
        val exportMs = ArrayList<Double>()
        repeat(5) { i ->
            lateinit var saved: com.stempeldokumen.app.domain.SavedStamp
            val ns = measureNanoTime {
                saved = exporter.export(uri, data, "PerfQa_${System.currentTimeMillis()}_$i")
            }
            exportMs += ns / 1_000_000.0
            try {
                context.contentResolver.delete(saved.uri, null, null)
            } catch (_: Exception) {
            }
        }
        results.appendLine("export_ms=" + exportMs.joinToString(",") { "%.1f".format(it) })
        val exportMedian = exportMs.sorted()[exportMs.size / 2]
        results.appendLine("export_median_ms=%.1f".format(exportMedian))

        val root = File(context.getExternalFilesDir(null), "qa").apply { mkdirs() }
        File(root, "perf.txt").writeText(results.toString())
        source.delete()

        assertTrue("preview median %.1f ms exceeds 300 ms".format(previewMedian), previewMedian <= 300.0)
        assertTrue("export median %.1f ms exceeds 5000 ms".format(exportMedian), exportMedian <= 5000.0)
    }

    private fun build12MegapixelSample(context: Context, target: File) {
        val assetUri = SampleAssets.uri(context, SampleAssets.KTP)
        val pipeline = ImagePipeline(context.contentResolver)
        var small: Bitmap? = null
        var large: Bitmap? = null
        try {
            small = pipeline.decodeForExport(assetUri, 4096)
            large = Bitmap.createScaledBitmap(small, 3000, 4000, true)
            FileOutputStream(target).use { out ->
                assertTrue("cannot write 12 MP sample", large.compress(Bitmap.CompressFormat.JPEG, 90, out))
            }
        } finally {
            if (large != null && !large.isRecycled && large !== small) large.recycle()
            if (small != null && !small.isRecycled) small.recycle()
        }
    }
}
