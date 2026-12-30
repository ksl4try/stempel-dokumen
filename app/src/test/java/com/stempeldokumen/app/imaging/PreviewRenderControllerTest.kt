package com.stempeldokumen.app.imaging

import android.graphics.Bitmap
import android.net.Uri
import com.stempeldokumen.app.domain.StampData
import com.stempeldokumen.app.domain.StampFields
import com.stempeldokumen.app.testing.FakeDateTimeProvider
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate

/** T-304: debounced, cancellable, leak-free preview rendering. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PreviewRenderControllerTest {

    private val uri1: Uri = Uri.parse("content://test/photo/1")
    private val fields1 = StampFields("Persyaratan pembukaan rekening", "PT Bank Contoh")
    private val fields2 = StampFields("Persyaratan pembukaan rekening baru", "PT Bank Contoh")

    private class Harness(scope: TestScope, dispatcher: kotlinx.coroutines.CoroutineDispatcher) {
        val clock = FakeDateTimeProvider()
        val states = mutableListOf<PreviewRenderState>()
        val decodeCalls = mutableListOf<Uri>()
        val decoded = mutableListOf<Bitmap>()
        val rendered = mutableListOf<StampData>()
        val renderedOutputs = mutableListOf<Bitmap>()
        val reclaimer = BitmapReclaimer()
        var decodeError: Throwable? = null
        var renderError: Throwable? = null

        val controller = PreviewRenderController(
            scope = scope,
            decodePreview = { uri ->
                decodeCalls += uri
                decodeError?.let { throw it }
                Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888).also { decoded += it }
            },
            stampRenderer = StampRenderer { source, data ->
                renderError?.let { throw it }
                rendered += data
                Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888).also {
                    renderedOutputs += it
                    source.recycle()
                }
            },
            dateTimeProvider = clock,
            onStateChange = { states += it },
            bitmapReclaimer = reclaimer,
            workDispatcher = dispatcher,
            debounceMs = 150L,
        )
    }

    @Test
    fun `debounces 150 ms then renders and emits ready with the current date`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val h = Harness(this, dispatcher)

        h.controller.submit(uri1, fields1)
        assertTrue(h.states.single() is PreviewRenderState.Rendering)
        assertEquals(null, (h.states.single() as PreviewRenderState.Rendering).previous)

        advanceTimeBy(149)
        runCurrent()
        assertTrue("must not render before debounce elapses", h.rendered.isEmpty())
        assertTrue(h.states.none { it is PreviewRenderState.Ready })

        advanceTimeBy(1)
        advanceUntilIdle()

        assertEquals(1, h.decodeCalls.size)
        assertEquals(1, h.rendered.size)
        assertEquals(StampData(fields1, "30 Desember 2026"), h.rendered.single())
        val ready = h.states.last() as PreviewRenderState.Ready
        assertEquals(StampData(fields1, "30 Desember 2026"), ready.data)
        assertSame(h.renderedOutputs.single(), ready.bitmap)
        assertFalse(ready.bitmap.isRecycled)
    }

    @Test
    fun `rapid typing cancels and coalesces work into a single latest render`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val h = Harness(this, dispatcher)

        h.controller.submit(uri1, fields1)
        advanceTimeBy(50)
        h.controller.submit(uri1, StampFields("Persya", "PT"))
        advanceTimeBy(50)
        h.controller.submit(uri1, fields2)
        advanceUntilIdle()

        assertEquals("only the latest submit may render", 1, h.rendered.size)
        assertEquals(StampData(fields2, "30 Desember 2026"), h.rendered.single())
        assertEquals(1, h.decodeCalls.size)
        val ready = h.states.last() as PreviewRenderState.Ready
        assertEquals(fields2, ready.data.fields)
        // Rendering states were emitted for every submit, never a stale Ready before the final one.
        assertEquals(3, h.states.count { it is PreviewRenderState.Rendering })
        assertEquals(1, h.states.count { it is PreviewRenderState.Ready })
    }

    @Test
    fun `previous preview stays visible during rerender and is recycled after replacement`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val h = Harness(this, dispatcher)

        h.controller.submit(uri1, fields1)
        advanceUntilIdle()
        val first = (h.states.last() as PreviewRenderState.Ready).bitmap

        h.controller.submit(uri1, fields2)
        val rendering = h.states.last() as PreviewRenderState.Rendering
        assertSame("old preview must stay visible", first, rendering.previous)
        assertNotNull(rendering.previousData)
        assertFalse("old preview must not be recycled while still shown", first.isRecycled)

        advanceUntilIdle()
        val second = (h.states.last() as PreviewRenderState.Ready).bitmap
        // The replaced preview is only retired: the UI may still draw the previous composition
        // until it has applied the Ready state, so the bitmap must stay alive until then.
        assertFalse("replaced preview must stay alive until the UI applies the new state", first.isRecycled)
        assertEquals(1, h.reclaimer.pendingCount)
        h.reclaimer.reclaimAll() // what the root composable's SideEffect does after applying Ready
        assertTrue("replaced preview must be recycled once the UI applied the new state", first.isRecycled)
        assertEquals(0, h.reclaimer.pendingCount)
        assertFalse(second.isRecycled)
        assertFalse(first === second)
        assertEquals(2, h.rendered.size)
        // Reclaiming again is a harmless no-op.
        h.reclaimer.reclaimAll()
        assertTrue(first.isRecycled)
    }

    @Test
    fun `decode failure emits error and retires the old preview until the UI applies the error`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val h = Harness(this, dispatcher)

        h.controller.submit(uri1, fields1)
        advanceUntilIdle()
        val first = (h.states.last() as PreviewRenderState.Ready).bitmap

        h.decodeError = IOException("corrupt")
        h.controller.submit(uri1, fields2)
        advanceUntilIdle()

        assertEquals(PreviewRenderState.Error, h.states.last())
        assertFalse("old preview must stay alive until the UI applies the Error state", first.isRecycled)
        assertEquals(1, h.reclaimer.pendingCount)
        h.reclaimer.reclaimAll()
        assertTrue(first.isRecycled)
        assertEquals(1, h.rendered.size)

        // Recover: next submit renders again.
        h.decodeError = null
        h.controller.submit(uri1, fields2)
        advanceUntilIdle()
        val ready = h.states.last() as PreviewRenderState.Ready
        assertFalse(ready.bitmap.isRecycled)
        assertEquals(fields2, ready.data.fields)
    }

    @Test
    fun `out of memory during render is reported as error and does not crash`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val h = Harness(this, dispatcher)

        h.renderError = OutOfMemoryError("simulated")
        h.controller.submit(uri1, fields1)
        advanceUntilIdle()

        assertEquals(PreviewRenderState.Error, h.states.last())
        assertTrue(h.renderedOutputs.isEmpty())
        assertTrue("decoded source must be recycled on failure", h.decoded.single().isRecycled)

        h.renderError = null
        h.controller.submit(uri1, fields1)
        advanceUntilIdle()
        assertEquals(StampFields("Persyaratan pembukaan rekening", "PT Bank Contoh"), (h.states.last() as PreviewRenderState.Ready).data.fields)
    }

    @Test
    fun `date is read at render time so midnight rollover is reflected`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val h = Harness(this, dispatcher)
        h.clock.set(LocalDate.of(2026, 12, 30), java.time.LocalDateTime.of(2026, 12, 30, 23, 59, 59))

        h.controller.submit(uri1, fields1)
        advanceTimeBy(100)
        // Midnight passes while the debounce is still pending.
        h.clock.set(LocalDate.of(2026, 12, 31), java.time.LocalDateTime.of(2026, 12, 31, 0, 0, 1))
        advanceUntilIdle()

        val ready = h.states.last() as PreviewRenderState.Ready
        assertEquals("31 Desember 2026", ready.data.dateText)
        assertEquals("31 Desember 2026", h.rendered.single().dateText)
    }

    @Test
    fun `clear cancels pending work recycles the delivered preview and emits idle`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val h = Harness(this, dispatcher)

        h.controller.submit(uri1, fields1)
        advanceUntilIdle()
        val delivered = (h.states.last() as PreviewRenderState.Ready).bitmap

        h.controller.submit(uri1, fields2)
        h.controller.clear()
        advanceUntilIdle()

        assertEquals(PreviewRenderState.Idle, h.states.last())
        assertFalse("delivered preview must stay alive until the UI applies Idle", delivered.isRecycled)
        h.reclaimer.reclaimAll()
        assertTrue(delivered.isRecycled)
        assertEquals(1, h.rendered.size)
        assertEquals(1, h.decodeCalls.size)
    }

    @Test
    fun `release cancels work and recycles resources without emitting new state`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val h = Harness(this, dispatcher)

        h.controller.submit(uri1, fields1)
        advanceUntilIdle()
        val delivered = (h.states.last() as PreviewRenderState.Ready).bitmap
        val stateCountBefore = h.states.size

        h.controller.submit(uri1, fields2)
        val countWithRendering = h.states.size
        h.controller.release()
        advanceUntilIdle()

        // release() does not emit state; the owner (ViewModel.onCleared) reclaims immediately because
        // no UI is left to apply anything.
        assertFalse("release retires without emitting state", delivered.isRecycled)
        h.reclaimer.reclaimAll()
        assertTrue(delivered.isRecycled)
        assertEquals(countWithRendering, h.states.size)
        assertTrue(h.states.size >= stateCountBefore)
        assertEquals(1, h.rendered.size)
    }

    @Test
    fun `state after error stays error until next submit and clear still emits idle`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val h = Harness(this, dispatcher)
        h.decodeError = IOException("bad")

        h.controller.submit(uri1, fields1)
        advanceUntilIdle()
        assertEquals(PreviewRenderState.Error, h.states.last())

        h.controller.clear()
        assertEquals(PreviewRenderState.Idle, h.states.last())
    }
}
