package com.stempeldokumen.app.imaging

import android.graphics.Bitmap
import android.net.Uri
import com.stempeldokumen.app.domain.SavedStamp
import com.stempeldokumen.app.domain.StampData
import com.stempeldokumen.app.domain.StampFields
import com.stempeldokumen.app.storage.StampSaver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.Executors

/** T-302: export pipeline, quality-92 encode in memory, 4096 -> 3072 single fallback, error mapping. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StampExporterTest {

    private val uri: Uri = Uri.parse("content://test/photo/a")
    private val data = StampData(
        fields = StampFields("Persyaratan pembukaan rekening", "PT Bank Contoh"),
        dateText = "30 Desember 2026",
    )

    private class RecordingSaver : StampSaver {
        val calls = mutableListOf<Pair<ByteArray, String>>()
        var behavior: (ByteArray, String) -> SavedStamp = { bytes, baseName ->
            SavedStamp(
                uri = Uri.parse("content://media/external/images/media/1"),
                displayName = "$baseName.jpg",
                relativePath = "Pictures/StempelDokumen",
            )
        }

        override suspend fun save(jpegBytes: ByteArray, baseName: String): SavedStamp {
            calls += jpegBytes to baseName
            return behavior(jpegBytes, baseName)
        }
    }

    private class RecordingEncoder : JpegEncoder {
        val calls = mutableListOf<Pair<Bitmap, Int>>()
        var behavior: (Bitmap, Int) -> ByteArray = { bitmap, quality ->
            byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), quality.toByte())
        }

        override fun encode(bitmap: Bitmap, quality: Int): ByteArray {
            calls += bitmap to quality
            return behavior(bitmap, quality)
        }
    }

    private fun bitmap(w: Int = 40, h: Int = 30): Bitmap =
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }

    private fun exporter(
        decode: (Uri, Int) -> Bitmap,
        renderer: StampRenderer,
        encoder: JpegEncoder,
        saver: StampSaver,
        dispatcher: CoroutineDispatcher,
    ) = StampExporter(decode = decode, renderer = renderer, encoder = encoder, saver = saver, cpuDispatcher = dispatcher)

    private fun <T> withSingleThread(block: (CoroutineDispatcher) -> T): T {
        val executor = Executors.newSingleThreadExecutor()
        try {
            return block(executor.asCoroutineDispatcher())
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun `export decodes at 4096 renders encodes at quality 92 saves and releases the bitmap`() = withSingleThread { dispatcher ->
        val decoded = bitmap(240, 180)
        val decodeCalls = mutableListOf<Pair<Uri, Int>>()
        val encoder = RecordingEncoder()
        val saver = RecordingSaver()
        var renderedData: StampData? = null
        val exporter = exporter(
            decode = { u, max -> decodeCalls += u to max; decoded },
            renderer = StampRenderer { source, d -> renderedData = d; source },
            encoder = encoder,
            saver = saver,
            dispatcher = dispatcher,
        )

        val saved = runBlocking { exporter.export(uri, data, "Stempel_20261230_090507") }

        assertEquals(listOf(uri to ImageSource.EXPORT_MAX_DIMENSION), decodeCalls)
        assertEquals(4096, decodeCalls.single().second)
        assertEquals(data, renderedData)
        assertEquals(1, encoder.calls.size)
        assertEquals("quality 92 is required by F-07", 92, encoder.calls.single().second)
        assertEquals(1, saver.calls.size)
        assertEquals("Stempel_20261230_090507", saver.calls.single().second)
        assertEquals(92.toByte(), saver.calls.single().first.last())
        assertEquals("Stempel_20261230_090507.jpg", saved.displayName)
        assertEquals("Pictures/StempelDokumen", saved.relativePath)
        assertTrue("decoded/export bitmap must be released after encoding", decoded.isRecycled)
    }

    @Test
    fun `first allocation out of memory falls back once to 3072 and succeeds`() = withSingleThread { dispatcher ->
        val decodeCalls = mutableListOf<Int>()
        val second = bitmap()
        val encoder = RecordingEncoder()
        val saver = RecordingSaver()
        var renderCount = 0
        val exporter = exporter(
            decode = { _, max ->
                decodeCalls += max
                if (max == 4096) throw OutOfMemoryError("4096 allocation failed")
                second
            },
            renderer = StampRenderer { source, _ -> renderCount++; source },
            encoder = encoder,
            saver = saver,
            dispatcher = dispatcher,
        )

        val saved = runBlocking { exporter.export(uri, data, "Stempel_20261230_090507") }

        assertEquals(listOf(4096, 3072), decodeCalls)
        assertEquals(1, renderCount)
        assertEquals(1, saver.calls.size)
        assertTrue(second.isRecycled)
        assertNotNull(saved)
    }

    @Test
    fun `out of memory during render releases the 4096 bitmap then retries once at 3072`() = withSingleThread { dispatcher ->
        val decodeCalls = mutableListOf<Int>()
        val first = bitmap(100, 80)
        val second = bitmap(80, 64)
        val encoder = RecordingEncoder()
        val saver = RecordingSaver()
        var renderCount = 0
        val exporter = exporter(
            decode = { _, max ->
                decodeCalls += max
                if (max == 4096) first else second
            },
            renderer = StampRenderer { source, _ ->
                renderCount++
                if (renderCount == 1) throw OutOfMemoryError("render OOM")
                source
            },
            encoder = encoder,
            saver = saver,
            dispatcher = dispatcher,
        )

        val saved = runBlocking { exporter.export(uri, data, "Stempel_20261230_090507") }

        assertEquals(listOf(4096, 3072), decodeCalls)
        assertEquals(2, renderCount)
        assertEquals("first-pass bitmap must be released before fallback", true, first.isRecycled)
        assertTrue("fallback bitmap must be released after encoding", second.isRecycled)
        assertEquals(1, encoder.calls.size)
        assertTrue(encoder.calls.single().first === second)
        assertEquals("Stempel_20261230_090507.jpg", saved.displayName)
    }

    @Test
    fun `out of memory during first encode also falls back once to 3072`() = withSingleThread { dispatcher ->
        val decodeCalls = mutableListOf<Int>()
        val first = bitmap(50, 50)
        val second = bitmap(40, 40)
        val encoder = RecordingEncoder()
        var encodeCount = 0
        encoder.behavior = { _, quality ->
            encodeCount++
            if (encodeCount == 1) throw OutOfMemoryError("encode OOM")
            byteArrayOf(quality.toByte())
        }
        val saver = RecordingSaver()
        val exporter = exporter(
            decode = { _, max -> decodeCalls += max; if (max == 4096) first else second },
            renderer = StampRenderer { source, _ -> source },
            encoder = encoder,
            saver = saver,
            dispatcher = dispatcher,
        )

        runBlocking { exporter.export(uri, data, "Stempel_20261230_090507") }

        assertEquals(listOf(4096, 3072), decodeCalls)
        assertEquals(2, encoder.calls.size)
        assertEquals(92, encoder.calls.first().second)
        assertEquals(92, encoder.calls.last().second)
        assertTrue(first.isRecycled)
        assertTrue(second.isRecycled)
        assertEquals(1, saver.calls.size)
    }

    @Test
    fun `repeated out of memory reports a memory error and never touches the saver`() = withSingleThread { dispatcher ->
        val decodeCalls = mutableListOf<Int>()
        val b1 = bitmap()
        val saver = RecordingSaver()
        val exporter = exporter(
            decode = { _, max -> decodeCalls += max; if (max == 4096) b1 else throw OutOfMemoryError("still too big") },
            renderer = StampRenderer { _, _ -> throw OutOfMemoryError("render also out of memory") },
            encoder = RecordingEncoder(),
            saver = saver,
            dispatcher = dispatcher,
        )

        try {
            runBlocking { exporter.export(uri, data, "Stempel_20261230_090507") }
            fail("expected ExportException.Memory")
        } catch (e: ExportException.Memory) {
            // expected
        }
        assertEquals(listOf(4096, 3072), decodeCalls)
        assertTrue(b1.isRecycled)
        assertTrue("no partial file may be handed to the saver", saver.calls.isEmpty())
    }

    @Test
    fun `decode failure is reported as unexpected without fallback and without saving`() = withSingleThread { dispatcher ->
        val decodeCalls = mutableListOf<Int>()
        val saver = RecordingSaver()
        val exporter = exporter(
            decode = { _, max -> decodeCalls += max; throw ImageDecodeException(IOException("corrupt")) },
            renderer = StampRenderer { source, _ -> source },
            encoder = RecordingEncoder(),
            saver = saver,
            dispatcher = dispatcher,
        )
        try {
            runBlocking { exporter.export(uri, data, "name") }
            fail("expected ExportException.Unexpected")
        } catch (e: ExportException.Unexpected) {
            assertTrue(e.cause is ImageDecodeException)
        }
        assertEquals(listOf(4096), decodeCalls)
        assertTrue(saver.calls.isEmpty())
    }

    @Test
    fun `encoder failure is unexpected and releases the bitmap`() = withSingleThread { dispatcher ->
        val decoded = bitmap()
        val saver = RecordingSaver()
        val exporter = exporter(
            decode = { _, _ -> decoded },
            renderer = StampRenderer { source, _ -> source },
            encoder = JpegEncoder { _, _ -> throw IOException("encode failed") },
            saver = saver,
            dispatcher = dispatcher,
        )
        try {
            runBlocking { exporter.export(uri, data, "name") }
            fail("expected ExportException.Unexpected")
        } catch (e: ExportException.Unexpected) {
            // expected
        }
        assertTrue(decoded.isRecycled)
        assertTrue(saver.calls.isEmpty())
    }

    @Test
    fun `saver io failure maps to storage and saver oom maps to memory`() = withSingleThread { dispatcher ->
        val saver = RecordingSaver()
        val exporter = exporter(
            decode = { _, _ -> bitmap() },
            renderer = StampRenderer { source, _ -> source },
            encoder = RecordingEncoder(),
            saver = saver,
            dispatcher = dispatcher,
        )

        saver.behavior = { _, _ -> throw IOException("disk full") }
        try {
            runBlocking { exporter.export(uri, data, "name") }
            fail("expected ExportException.Storage")
        } catch (e: ExportException.Storage) {
            assertTrue(e.cause is IOException)
        }

        saver.behavior = { _, _ -> throw OutOfMemoryError("no room") }
        try {
            runBlocking { exporter.export(uri, data, "name") }
            fail("expected ExportException.Memory")
        } catch (e: ExportException.Memory) {
            // expected
        }

        saver.behavior = { _, _ -> throw IllegalStateException("weird provider") }
        try {
            runBlocking { exporter.export(uri, data, "name") }
            fail("expected ExportException.Unexpected")
        } catch (e: ExportException.Unexpected) {
            assertTrue(e.cause is IllegalStateException)
        }
    }

    @Test
    fun `export passes the exact bytes from the encoder to the saver and base name through`() = withSingleThread { dispatcher ->
        val payload = byteArrayOf(1, 2, 3, 4, 5)
        val encoder = RecordingEncoder().apply { behavior = { _, _ -> payload } }
        val saver = RecordingSaver()
        val exporter = exporter(
            decode = { _, _ -> bitmap() },
            renderer = StampRenderer { source, _ -> source },
            encoder = encoder,
            saver = saver,
            dispatcher = dispatcher,
        )
        runBlocking { exporter.export(uri, data, "Stempel_20261231_235959") }
        assertArrayEquals(payload, saver.calls.single().first)
        assertEquals("Stempel_20261231_235959", saver.calls.single().second)
        assertFalse(saver.calls.single().first.isEmpty())
    }
}
