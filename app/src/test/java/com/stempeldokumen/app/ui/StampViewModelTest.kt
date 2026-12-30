package com.stempeldokumen.app.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModelStore
import com.stempeldokumen.app.domain.SavedStamp
import com.stempeldokumen.app.domain.StampData
import com.stempeldokumen.app.domain.StampFields
import com.stempeldokumen.app.imaging.ExportException
import com.stempeldokumen.app.imaging.ImageDecodeException
import com.stempeldokumen.app.imaging.PreviewRenderState
import com.stempeldokumen.app.testing.FakeDateTimeProvider
import com.stempeldokumen.app.testing.FakeExporter
import com.stempeldokumen.app.testing.FakeImageSource
import com.stempeldokumen.app.testing.MainDispatcherRule
import com.stempeldokumen.app.testing.RecordingRenderer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime

/** T-401: StateFlow state machine transitions, async guards, cleanup and error recovery. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StampViewModelTest {

    @get:Rule
    val mainRule = MainDispatcherRule()

    // Fresh fakes per harness so "process death" tests get a completely independent instance.
    private var clock = FakeDateTimeProvider()
    private var imageSource = FakeImageSource()
    private var renderer = RecordingRenderer()
    private var exporter = FakeExporter()

    private val uriA: Uri = Uri.parse("content://test/photo/a")
    private val uriB: Uri = Uri.parse("content://test/photo/b")

    private class Harness(
        val vm: StampViewModel,
        val imageSource: FakeImageSource,
        val renderer: RecordingRenderer,
        val exporter: FakeExporter,
        val clock: FakeDateTimeProvider,
    )

    private fun TestScope.newHarness(debounceMs: Long = 0L): Harness {
        clock = FakeDateTimeProvider()
        imageSource = FakeImageSource()
        renderer = RecordingRenderer()
        exporter = FakeExporter()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val vm = StampViewModel(
            imageSource = imageSource,
            stampRenderer = renderer,
            exporter = exporter,
            dateTimeProvider = clock,
            workDispatcher = dispatcher,
            debounceMs = debounceMs,
        )
        return Harness(vm, imageSource, renderer, exporter, clock)
    }

    private val Harness.state: StampUiState get() = vm.state.value

    /** Simulates the root composable's SideEffect after it has applied the latest state. */
    private fun Harness.uiApplied() = vm.onUiStateApplied()

    /** Picks [uri] through the picker flow and drains decoding + preview rendering. */
    private fun TestScope.pick(h: Harness, uri: Uri?) {
        assertTrue(h.vm.tryBeginPicker())
        h.vm.onPhotoPicked(uri)
        advanceUntilIdle()
    }

    private fun TestScope.fillValid(h: Harness) {
        h.vm.onPurposeChange("Persyaratan pembukaan rekening")
        h.vm.onRecipientChange("PT Bank Contoh")
        advanceUntilIdle()
    }

    private fun TestScope.openReadyEditor(h: Harness, uri: Uri = uriA) {
        pick(h, uri)
        fillValid(h)
    }

    // ------------------------------------------------------------------ Initial state & picker

    @Test
    fun `initial state is a clean home with today's date and nothing saveable`() = runTest {
        val h = newHarness()
        val s = h.state
        assertEquals(StampScreen.HOME, s.screen)
        assertNull(s.photoUri)
        assertNull(s.basePreview)
        assertEquals(PreviewRenderState.Idle, s.previewState)
        assertEquals("", s.purposeRaw)
        assertEquals("", s.recipientRaw)
        assertEquals("30 Desember 2026", s.dateText)
        assertFalse(s.isDecodingPhoto)
        assertFalse(s.isSaving)
        assertFalse(s.canSave)
        assertFalse(s.showDiscardDialog)
        assertFalse(s.isPickerOpen)
        assertFalse(s.pendingPickerRequest)
    }

    @Test
    fun `picker can only be opened once at a time and cancel leaves the session untouched`() = runTest {
        val h = newHarness()
        assertTrue(h.vm.tryBeginPicker())
        assertTrue(h.state.isPickerOpen)
        assertFalse("double tap must not open a second picker", h.vm.tryBeginPicker())

        h.vm.onPhotoPicked(null)
        advanceUntilIdle()
        assertEquals(StampScreen.HOME, h.state.screen)
        assertFalse(h.state.isPickerOpen)
        assertNull(h.state.photoUri)
        assertNull(h.state.photoError)
        assertTrue(h.imageSource.previewCalls.isEmpty())

        // After cancel the button works again.
        assertTrue(h.vm.tryBeginPicker())
    }

    @Test
    fun `choosing a photo opens the editor decodes the base preview and starts with empty fields`() = runTest {
        val h = newHarness(debounceMs = 150L)
        h.vm.onPhotoPicked(uriA)
        // Before the decode coroutine runs the editor is already showing a loading state.
        assertEquals(StampScreen.EDITOR, h.state.screen)
        assertTrue(h.state.isDecodingPhoto)
        assertFalse(h.state.isPickerOpen)

        advanceUntilIdle()
        val s = h.state
        assertEquals(StampScreen.EDITOR, s.screen)
        assertFalse(s.isDecodingPhoto)
        assertEquals(uriA, s.photoUri)
        assertNotNull(s.basePreview)
        assertFalse(s.basePreview!!.isRecycled)
        assertEquals(PreviewRenderState.Idle, s.previewState)
        assertFalse(s.fieldsValid)
        assertFalse(s.canSave)
        assertEquals(listOf(uriA), h.imageSource.previewCalls)
        assertTrue("no render before both fields are filled", h.renderer.calls.isEmpty())
    }

    @Test
    fun `decode failure on first pick returns home with decode error and allows picking again`() = runTest {
        val h = newHarness()
        imageSource.previewBehavior = { throw ImageDecodeException(IOException("corrupt")) }
        pick(h, uriA)

        assertEquals(StampScreen.HOME, h.state.screen)
        assertEquals(PhotoError.PICK, h.state.photoError)
        assertNull(h.state.photoUri)
        assertNull(h.state.basePreview)
        assertFalse(h.state.isDecodingPhoto)

        // Choosing another photo clears the error and opens the editor.
        imageSource.previewBehavior = { Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888) }
        pick(h, uriB)
        assertEquals(StampScreen.EDITOR, h.state.screen)
        assertNull(h.state.photoError)
        assertEquals(uriB, h.state.photoUri)
    }

    // ------------------------------------------------------------------ Replace photo

    @Test
    fun `successful replace swaps photo keeps fields recycles the old base and rerenders`() = runTest {
        val h = newHarness()
        openReadyEditor(h)
        val oldBase = h.state.basePreview!!
        val oldPreview = (h.state.previewState as PreviewRenderState.Ready).bitmap

        h.vm.onPhotoPicked(uriB)
        advanceUntilIdle()

        val s = h.state
        assertEquals(uriB, s.photoUri)
        assertEquals("Persyaratan pembukaan rekening", s.purposeRaw)
        assertEquals("PT Bank Contoh", s.recipientRaw)
        assertNull(s.photoError)
        // Retired when replaced, but kept alive until the UI has applied the new state: Compose may
        // still draw the previous frame's composition.
        assertFalse("old base preview must stay alive until the UI applies the new state", oldBase.isRecycled)
        assertFalse("old rendered preview must stay alive until the UI applies the new state", oldPreview.isRecycled)
        h.uiApplied()
        assertTrue("old base preview must be recycled once the UI applied the new state", oldBase.isRecycled)
        assertTrue("old rendered preview must be recycled once the UI applied the new state", oldPreview.isRecycled)
        assertFalse(s.basePreview!!.isRecycled)
        val ready = s.previewState as PreviewRenderState.Ready
        assertEquals(StampFields("Persyaratan pembukaan rekening", "PT Bank Contoh"), ready.data.fields)
        assertEquals(2, h.renderer.calls.size)
        assertTrue(s.canSave)
    }

    @Test
    fun `cancelled replace keeps photo fields and preview intact`() = runTest {
        val h = newHarness()
        openReadyEditor(h)
        val base = h.state.basePreview!!
        val preview = (h.state.previewState as PreviewRenderState.Ready).bitmap

        assertTrue(h.vm.tryBeginPicker())
        h.vm.onPhotoPicked(null)
        advanceUntilIdle()

        val s = h.state
        assertEquals(uriA, s.photoUri)
        assertSame(base, s.basePreview)
        assertSame(preview, (s.previewState as PreviewRenderState.Ready).bitmap)
        assertFalse(base.isRecycled)
        assertFalse(preview.isRecycled)
        assertEquals("Persyaratan pembukaan rekening", s.purposeRaw)
        assertEquals("PT Bank Contoh", s.recipientRaw)
        assertNull(s.photoError)
        assertEquals(1, h.renderer.calls.size)
    }

    @Test
    fun `failed replace keeps old photo fields shows error banner and re-renders the old photo`() = runTest {
        val h = newHarness(debounceMs = 150L)
        openReadyEditor(h)
        val base = h.state.basePreview!!
        val oldPreview = (h.state.previewState as PreviewRenderState.Ready).bitmap

        imageSource.previewBehavior = { uri ->
            if (uri == uriB) throw ImageDecodeException(IOException("corrupt"))
            Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888)
        }
        h.vm.onPhotoPicked(uriB)
        advanceUntilIdle()

        val s = h.state
        assertEquals(StampScreen.EDITOR, s.screen)
        assertEquals(uriA, s.photoUri)
        assertSame(base, s.basePreview)
        assertFalse(base.isRecycled)
        assertFalse(s.isDecodingPhoto)
        assertEquals(PhotoError.REPLACE, s.photoError)
        assertEquals("Persyaratan pembukaan rekening", s.purposeRaw)
        assertEquals("PT Bank Contoh", s.recipientRaw)
        // The previously delivered preview was retired when the replacement started, then the
        // old photo was stamped again with the same fields. It is recycled only after the UI has
        // applied the state without it.
        assertFalse("old preview must stay alive until the UI applies the new state", oldPreview.isRecycled)
        h.uiApplied()
        assertTrue(oldPreview.isRecycled)
        val ready = s.previewState as PreviewRenderState.Ready
        assertEquals(StampFields("Persyaratan pembukaan rekening", "PT Bank Contoh"), ready.data.fields)
        assertFalse(ready.bitmap.isRecycled)
        assertTrue("session stays saveable after failed replace", s.canSave)
        assertEquals(2, h.renderer.calls.size)
    }

    @Test
    fun `while a replacement is being decoded the old photo stays and saving and picker are blocked`() = runTest {
        val h = newHarness()
        openReadyEditor(h)
        val base = h.state.basePreview!!
        val preview = (h.state.previewState as PreviewRenderState.Ready).bitmap

        imageSource.previewBehavior = { uri ->
            if (uri == uriB) throw ImageDecodeException(IOException("corrupt"))
            Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888)
        }
        h.vm.onPhotoPicked(uriB)
        // Coroutine has not run yet: state is already in the decoding-replacement gate.
        assertEquals(StampScreen.EDITOR, h.state.screen)
        assertEquals("old photo retained while replacement decodes", uriA, h.state.photoUri)
        assertTrue(h.state.isDecodingPhoto)
        assertSame(base, h.state.basePreview)
        assertFalse(base.isRecycled)
        assertEquals(PreviewRenderState.Idle, h.state.previewState)
        assertFalse("superseded preview is retired, not recycled before the UI applied Idle", preview.isRecycled)
        h.uiApplied()
        assertTrue("superseded preview released while replacement decodes", preview.isRecycled)
        assertFalse(h.state.canSave)
        assertFalse("picker cannot open while decoding", h.vm.tryBeginPicker())
        h.vm.onBackFromEditor()
        assertTrue(h.state.showDiscardDialog)
        h.vm.onDiscardStay()

        advanceUntilIdle()

        assertFalse(h.state.isDecodingPhoto)
        assertEquals(PhotoError.REPLACE, h.state.photoError)
        assertEquals(uriA, h.state.photoUri)
        assertSame(base, h.state.basePreview)
        assertTrue(h.state.canSave)
        val ready = h.state.previewState as PreviewRenderState.Ready
        assertEquals(StampFields("Persyaratan pembukaan rekening", "PT Bank Contoh"), ready.data.fields)
        assertFalse(ready.bitmap.isRecycled)
    }

    // ------------------------------------------------------------------ Fields & preview

    @Test
    fun `field input is filtered canonicalized and drives the preview render`() = runTest {
        val h = newHarness()
        pick(h, uriA)

        h.vm.onPurposeChange("  Persyaratan\uD83D\uDE00  pembukaan   rekening ")
        assertEquals("  Persyaratan  pembukaan   rekening ", h.state.purposeRaw)
        h.vm.onRecipientChange("PT Bank\tContoh\n")
        assertEquals("PT BankContoh", h.state.recipientRaw)
        advanceUntilIdle()

        val s = h.state
        assertTrue(s.fieldsValid)
        assertTrue(s.canSave)
        val ready = s.previewState as PreviewRenderState.Ready
        assertEquals("Persyaratan pembukaan rekening", ready.data.fields.purpose)
        assertEquals("PT BankContoh", ready.data.fields.recipient)
        assertEquals("30 Desember 2026", ready.data.dateText)
    }

    @Test
    fun `cannot save with whitespace-only fields and touching reveals error flags`() = runTest {
        val h = newHarness()
        pick(h, uriA)
        h.vm.onPurposeChange("   ")
        h.vm.onRecipientChange("PT Bank Contoh")
        advanceUntilIdle()

        assertFalse(h.state.fieldsValid)
        assertFalse(h.state.canSave)
        assertTrue(h.state.purposeCanonicalEmpty)
        assertFalse(h.state.recipientCanonicalEmpty)
        assertFalse(h.state.purposeTouched)
        assertFalse(h.state.recipientTouched)
        assertEquals("preview cleared while invalid", PreviewRenderState.Idle, h.state.previewState)

        h.vm.onPurposeFocusLost()
        h.vm.onRecipientFocusLost()
        assertTrue(h.state.purposeTouched)
        assertTrue(h.state.recipientTouched)

        // Valid input makes Save available.
        h.vm.onPurposeChange("Keperluan")
        advanceUntilIdle()
        assertTrue(h.state.canSave)
        assertTrue(h.state.previewState is PreviewRenderState.Ready)
    }

    @Test
    fun `too many characters are capped at 60 and rapid typing coalesces to the latest render`() = runTest {
        val h = newHarness(debounceMs = 150L)
        pick(h, uriA)
        val expected = "W".repeat(60)
        for (i in 1..80) {
            h.vm.onPurposeChange("W".repeat(i))
        }
        h.vm.onRecipientChange("PT Bank Contoh")
        assertEquals(60, h.state.purposeRaw.length)
        assertEquals(expected, h.state.purposeRaw)

        advanceUntilIdle()
        assertEquals(listOf(StampFields(expected, "PT Bank Contoh")), h.renderer.calls.map { it.fields })
        assertTrue(h.state.previewState is PreviewRenderState.Ready)
        assertTrue(h.state.canSave)
    }

    @Test
    fun `preview error disables saving until retry succeeds and keeps fields`() = runTest {
        val h = newHarness()
        pick(h, uriA)
        renderer.failWith = OutOfMemoryError("simulated")
        fillValid(h)

        assertEquals(PreviewRenderState.Error, h.state.previewState)
        assertFalse(h.state.canSave)
        assertEquals("Persyaratan pembukaan rekening", h.state.purposeRaw)
        assertEquals("PT Bank Contoh", h.state.recipientRaw)

        renderer.failWith = null
        h.vm.onRetryPreview()
        advanceUntilIdle()
        assertTrue(h.state.previewState is PreviewRenderState.Ready)
        assertTrue(h.state.canSave)
    }

    @Test
    fun `resume refreshes the date and re-renders with the new date after midnight`() = runTest {
        val h = newHarness()
        openReadyEditor(h)
        assertEquals("30 Desember 2026", (h.state.previewState as PreviewRenderState.Ready).data.dateText)

        clock.set(LocalDate.of(2026, 12, 31), LocalDateTime.of(2026, 12, 31, 0, 0, 5))
        h.vm.onResume()
        advanceUntilIdle()

        assertEquals("31 Desember 2026", h.state.dateText)
        val ready = h.state.previewState as PreviewRenderState.Ready
        assertEquals("31 Desember 2026", ready.data.dateText)
        assertEquals(2, h.renderer.calls.size)
        assertEquals("30 Desember 2026", h.renderer.calls.first().dateText)
    }

    @Test
    fun `resume refresh also works on a new year and leaves home untouched`() = runTest {
        clock.set(LocalDate.of(2026, 12, 31), LocalDateTime.of(2026, 12, 31, 23, 50, 0))
        val h = newHarness()
        clock.set(LocalDate.of(2027, 1, 1), LocalDateTime.of(2027, 1, 1, 0, 0, 1))
        h.vm.onResume()
        assertEquals(StampScreen.HOME, h.state.screen)
        assertEquals("1 Januari 2027", h.state.dateText)
        assertTrue(h.renderer.calls.isEmpty())
    }

    // ------------------------------------------------------------------ Save flow

    @Test
    fun `save passes canonical fields fresh date and timestamp name then shows success`() = runTest {
        val h = newHarness()
        openReadyEditor(h)
        clock.set(LocalDate.of(2026, 12, 31), LocalDateTime.of(2026, 12, 31, 23, 59, 58))

        val gate = CompletableDeferred<Unit>()
        exporter.gate = gate
        h.vm.onSaveClick()

        assertTrue(h.state.isSaving)
        assertFalse(h.state.canSave)
        assertEquals("31 Desember 2026", h.state.dateText)
        assertNull(h.state.savedStamp)

        // Double tap and other inputs are ignored while saving.
        h.vm.onSaveClick()
        h.vm.onRetrySave()
        h.vm.onPurposeChange("Diubah saat menyimpan")
        h.vm.onBackFromEditor()
        h.vm.onDiscardLeave()
        assertFalse(h.vm.tryBeginPicker())
        advanceTimeBy(500)
        runCurrent()

        assertEquals("duplicate save must not start a second export", 1, exporter.calls.size)
        assertEquals("Persyaratan pembukaan rekening", h.state.purposeRaw)
        assertFalse(h.state.showDiscardDialog)
        assertFalse(h.state.savedStamp != null)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, exporter.calls.size)
        val call = exporter.calls.single()
        assertEquals(uriA, call.uri)
        assertEquals(StampData(StampFields("Persyaratan pembukaan rekening", "PT Bank Contoh"), "31 Desember 2026"), call.data)
        assertEquals("Stempel_20261231_235958", call.baseName)

        val s = h.state
        assertFalse(s.isSaving)
        assertEquals("Stempel_20261231_235958.jpg", s.savedStamp!!.displayName)
        assertEquals("Pictures/StempelDokumen", s.savedStamp!!.relativePath)
        assertFalse("session cannot be saved again while sheet shows", s.canSave)
        // The saved sheet covers the editor; the last rendered preview keeps the date it was drawn with.
        assertEquals("30 Desember 2026", (s.previewState as PreviewRenderState.Ready).data.dateText)
    }

    @Test
    fun `save failure kinds map to the right error keeps inputs and retry succeeds with fresh date`() = runTest {
        val h = newHarness()
        openReadyEditor(h)
        val base = h.state.basePreview!!
        val preview = (h.state.previewState as PreviewRenderState.Ready).bitmap

        val cases = listOf(
            ExportException.Storage(IOException("disk full")) to SaveError.STORAGE,
            ExportException.Memory(OutOfMemoryError()) to SaveError.MEMORY,
            ExportException.Unexpected(IllegalStateException("boom")) to SaveError.UNEXPECTED,
            OutOfMemoryError("raw") to SaveError.MEMORY,
            IllegalStateException("raw unexpected") to SaveError.UNEXPECTED,
        )
        var clockMinute = 5
        for ((failure, expected) in cases) {
            exporter.behavior = { throw failure }
            clock.set(LocalDate.of(2026, 12, 30), LocalDateTime.of(2026, 12, 30, 9, clockMinute++, 7))
            h.vm.onSaveClick()
            advanceUntilIdle()

            val s = h.state
            assertFalse("isSaving must reset after $failure", s.isSaving)
            assertEquals(expected, s.saveError)
            assertNull(s.savedStamp)
            assertEquals(uriA, s.photoUri)
            assertSame(base, s.basePreview)
            assertSame(preview, (s.previewState as PreviewRenderState.Ready).bitmap)
            assertEquals("Persyaratan pembukaan rekening", s.purposeRaw)
            assertEquals("PT Bank Contoh", s.recipientRaw)
            assertFalse(base.isRecycled)
            assertFalse(preview.isRecycled)
            assertTrue("retry must be possible", s.canSave)
        }

        // Retry after the cause is fixed and the date has rolled over.
        exporter.behavior = { call ->
            SavedStamp(
                uri = Uri.parse("content://media/external/images/media/7"),
                displayName = call.baseName + ".jpg",
                relativePath = "Pictures/StempelDokumen",
            )
        }
        clock.set(LocalDate.of(2026, 12, 31), LocalDateTime.of(2026, 12, 31, 0, 1, 2))
        h.vm.onRetrySave()
        advanceUntilIdle()

        val s = h.state
        assertFalse(s.isSaving)
        assertNull(s.saveError)
        assertEquals("31 Desember 2026", s.dateText)
        assertEquals("Stempel_20261231_000102.jpg", s.savedStamp!!.displayName)
        assertEquals("31 Desember 2026", exporter.calls.last().data.dateText)
        assertFalse(s.canSave)
    }

    // ------------------------------------------------------------------ Success: Buat Lagi / Selesai

    @Test
    fun `done clears the session recycles bitmaps and returns to a clean home`() = runTest {
        val h = newHarness()
        openReadyEditor(h)
        h.vm.onSaveClick()
        advanceUntilIdle()
        val saved = h.state.savedStamp
        assertNotNull(saved)
        val base = h.state.basePreview!!
        val preview = (h.state.previewState as PreviewRenderState.Ready).bitmap
        assertFalse(base.isRecycled)
        assertFalse(preview.isRecycled)

        // Back is ignored while the sheet is showing.
        h.vm.onBackFromEditor()
        assertFalse(h.state.showDiscardDialog)
        assertNotNull(h.state.savedStamp)

        h.vm.onDone()
        advanceUntilIdle()

        val s = h.state
        assertEquals(StampScreen.HOME, s.screen)
        assertNull(s.photoUri)
        assertNull(s.basePreview)
        assertNull(s.savedStamp)
        assertEquals(PreviewRenderState.Idle, s.previewState)
        assertEquals("", s.purposeRaw)
        assertEquals("", s.recipientRaw)
        assertFalse(s.purposeTouched)
        assertFalse(s.recipientTouched)
        assertFalse(s.isSaving)
        assertFalse(s.pendingPickerRequest)
        assertFalse("bitmaps stay alive until the UI applies the reset", base.isRecycled)
        assertFalse("bitmaps stay alive until the UI applies the reset", preview.isRecycled)
        h.uiApplied()
        assertTrue("base preview must be recycled after done", base.isRecycled)
        assertTrue("rendered preview must be recycled after done", preview.isRecycled)
        // Fresh date from the clock at reset time.
        assertEquals("30 Desember 2026", s.dateText)
    }

    @Test
    fun `create another clears the session requests the picker and cancel ends on clean home`() = runTest {
        val h = newHarness()
        openReadyEditor(h)
        h.vm.onSaveClick()
        advanceUntilIdle()
        val base = h.state.basePreview!!
        val preview = (h.state.previewState as PreviewRenderState.Ready).bitmap

        h.vm.onCreateAnother()
        val afterReset = h.state
        assertEquals(StampScreen.HOME, afterReset.screen)
        assertTrue(afterReset.pendingPickerRequest)
        assertNull(afterReset.photoUri)
        assertNull(afterReset.basePreview)
        assertNull(afterReset.savedStamp)
        assertEquals("", afterReset.purposeRaw)
        assertFalse("bitmaps stay alive until the UI applies the reset", base.isRecycled)
        assertFalse("bitmaps stay alive until the UI applies the reset", preview.isRecycled)
        h.uiApplied()
        assertTrue(base.isRecycled)
        assertTrue(preview.isRecycled)

        // StampApp consumes the request then opens the picker; cancelling leaves Home clean.
        h.vm.onPickerRequestConsumed()
        assertFalse(h.state.pendingPickerRequest)
        assertTrue(h.vm.tryBeginPicker())
        h.vm.onPhotoPicked(null)
        advanceUntilIdle()
        assertEquals(StampScreen.HOME, h.state.screen)
        assertNull(h.state.photoError)
        assertNull(h.state.photoUri)
        assertFalse(h.state.isPickerOpen)
        assertFalse(h.state.pendingPickerRequest)
    }

    @Test
    fun `create another followed by a successful pick opens a fresh editor`() = runTest {
        val h = newHarness()
        openReadyEditor(h)
        h.vm.onSaveClick()
        advanceUntilIdle()
        val oldBase = h.state.basePreview!!

        h.vm.onCreateAnother()
        h.vm.onPickerRequestConsumed()
        assertTrue(h.vm.tryBeginPicker())
        h.vm.onPhotoPicked(uriB)
        advanceUntilIdle()

        val s = h.state
        assertEquals(StampScreen.EDITOR, s.screen)
        assertEquals(uriB, s.photoUri)
        assertEquals("", s.purposeRaw)
        assertEquals("", s.recipientRaw)
        assertFalse(s.fieldsValid)
        assertNull(s.savedStamp)
        assertFalse(s.isSaving)
        h.uiApplied()
        assertTrue(oldBase.isRecycled)
        assertFalse(s.basePreview!!.isRecycled)
    }

    // ------------------------------------------------------------------ Back & discard

    @Test
    fun `back with no photo and no text returns straight home without a dialog`() = runTest {
        val h = newHarness()
        h.vm.onBackFromEditor() // on Home: ignored
        assertEquals(StampScreen.HOME, h.state.screen)
        assertFalse(h.state.showDiscardDialog)
    }

    @Test
    fun `back in editor asks before discarding and stay keeps the whole session`() = runTest {
        val h = newHarness()
        openReadyEditor(h)
        val base = h.state.basePreview!!
        val preview = (h.state.previewState as PreviewRenderState.Ready).bitmap

        h.vm.onBackFromEditor()
        assertTrue(h.state.showDiscardDialog)
        assertEquals(StampScreen.EDITOR, h.state.screen)

        h.vm.onDiscardStay()
        val s = h.state
        assertFalse(s.showDiscardDialog)
        assertEquals(StampScreen.EDITOR, s.screen)
        assertEquals(uriA, s.photoUri)
        assertSame(base, s.basePreview)
        assertSame(preview, (s.previewState as PreviewRenderState.Ready).bitmap)
        assertEquals("Persyaratan pembukaan rekening", s.purposeRaw)
        assertTrue(s.canSave)
        assertFalse(base.isRecycled)
        assertFalse(preview.isRecycled)
    }

    @Test
    fun `discard leaves to a clean home and recycles every bitmap`() = runTest {
        val h = newHarness()
        openReadyEditor(h)
        val base = h.state.basePreview!!
        val preview = (h.state.previewState as PreviewRenderState.Ready).bitmap

        h.vm.onBackFromEditor()
        h.vm.onDiscardLeave()
        advanceUntilIdle()

        val s = h.state
        assertEquals(StampScreen.HOME, s.screen)
        assertFalse(s.showDiscardDialog)
        assertNull(s.photoUri)
        assertNull(s.basePreview)
        assertEquals(PreviewRenderState.Idle, s.previewState)
        assertEquals("", s.purposeRaw)
        assertEquals("", s.recipientRaw)
        assertFalse(s.purposeTouched)
        assertFalse(s.recipientTouched)
        assertFalse("bitmaps stay alive until the UI applies the reset", base.isRecycled)
        assertFalse("bitmaps stay alive until the UI applies the reset", preview.isRecycled)
        h.uiApplied()
        assertTrue(base.isRecycled)
        assertTrue(preview.isRecycled)
        assertTrue("no render may be triggered after discard", h.renderer.calls.size == 1)
    }

    @Test
    fun `back with only text typed and no valid preview still asks before discarding`() = runTest {
        val h = newHarness()
        pick(h, uriA)
        h.vm.onPurposeChange("Hanya")
        advanceUntilIdle()
        h.vm.onBackFromEditor()
        assertTrue(h.state.showDiscardDialog)
        h.vm.onDiscardLeave()
        assertEquals(StampScreen.HOME, h.state.screen)
        assertEquals("", h.state.purposeRaw)
    }

    @Test
    fun `back inside editor with photo but nothing else never leaves silently`() = runTest {
        val h = newHarness()
        pick(h, uriA)
        h.vm.onBackFromEditor()
        assertTrue(h.state.showDiscardDialog)
        assertEquals(StampScreen.EDITOR, h.state.screen)
    }

    // ------------------------------------------------------------------ Process death & clearing

    @Test
    fun `a new ViewModel after simulated process death starts from a clean home`() = runTest {
        val first = newHarness()
        openReadyEditor(first)
        first.vm.onSaveClick()
        advanceUntilIdle()
        assertNotNull(first.state.savedStamp)

        // Process death: nothing is persisted, a brand new ViewModel has no session.
        val second = newHarness()
        val s = second.state
        assertEquals(StampScreen.HOME, s.screen)
        assertNull(s.photoUri)
        assertNull(s.basePreview)
        assertNull(s.savedStamp)
        assertEquals("", s.purposeRaw)
        assertEquals("", s.recipientRaw)
        assertTrue(second.renderer.calls.isEmpty())
        assertTrue(second.exporter.calls.isEmpty())
    }

    @Test
    fun `clearing the ViewModel cancels work and releases preview bitmaps`() = runTest {
        val h = newHarness()
        openReadyEditor(h)
        val base = h.state.basePreview!!
        val preview = (h.state.previewState as PreviewRenderState.Ready).bitmap
        // Start another render so there is also pending work at clear time.
        h.vm.onPurposeChange("Keperluan baru")

        val store = ViewModelStore()
        store.put("stamp", h.vm)
        store.clear()
        advanceUntilIdle()

        assertTrue(base.isRecycled)
        assertTrue(preview.isRecycled)
        assertEquals("no further render after clear", 1, h.renderer.calls.size)
    }

    @Test
    fun `picked photo during saving or while success sheet is visible is ignored`() = runTest {
        val h = newHarness()
        openReadyEditor(h)
        val gate = CompletableDeferred<Unit>()
        exporter.gate = gate
        h.vm.onSaveClick()
        advanceTimeBy(10)
        runCurrent()

        h.vm.onPhotoPicked(uriB)
        advanceTimeBy(10)
        runCurrent()
        assertEquals("photo must not change while saving", uriA, h.state.photoUri)
        assertTrue(h.state.isSaving)

        gate.complete(Unit)
        advanceUntilIdle()
        assertNotNull(h.state.savedStamp)

        // While the sheet is open no picker request can begin and a stray result is ignored.
        h.vm.onPhotoPicked(uriB)
        advanceUntilIdle()
        assertEquals(uriA, h.state.photoUri)
        assertNotNull(h.state.savedStamp)
        assertFalse(h.vm.tryBeginPicker())
    }

    @Test
    fun `resume does not render while saving decoding or showing the success sheet`() = runTest {
        val h = newHarness()
        openReadyEditor(h)
        val gate = CompletableDeferred<Unit>()
        exporter.gate = gate
        h.vm.onSaveClick()
        advanceTimeBy(10)
        runCurrent()
        clock.set(LocalDate.of(2026, 12, 31), LocalDateTime.of(2026, 12, 31, 8, 0, 0))

        h.vm.onResume()
        advanceTimeBy(10)
        runCurrent()
        assertEquals("31 Desember 2026", h.state.dateText)
        assertEquals("no rerender while saving", 1, h.renderer.calls.size)
        gate.complete(Unit)
        advanceUntilIdle()
        assertNotNull(h.state.savedStamp)
    }
}
