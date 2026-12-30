package com.stempeldokumen.app.ui

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import com.stempeldokumen.app.domain.SavedStamp
import com.stempeldokumen.app.domain.StampData
import com.stempeldokumen.app.domain.StampFields
import com.stempeldokumen.app.imaging.ExportException
import com.stempeldokumen.app.imaging.ImageDecodeException
import com.stempeldokumen.app.imaging.PreviewRenderState
import com.stempeldokumen.app.testing.ExportCall
import com.stempeldokumen.app.testing.FakeDateTimeProvider
import com.stempeldokumen.app.testing.FakeExporter
import com.stempeldokumen.app.testing.FakeImageSource
import com.stempeldokumen.app.testing.RecordingRenderer
import com.stempeldokumen.app.ui.theme.StempelTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/**
 * T-503: Compose UI tests on the real AVD using fake picker, fakes for image source / renderer /
 * exporter and a fixed clock. Every user-visible text asserted here is the Indonesian copy from
 * strings.xml.
 */
@RunWith(AndroidJUnit4::class)
class StampAppUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<TestHostActivity>()

    private lateinit var viewModel: StampViewModel
    private lateinit var picker: FakePicker
    private lateinit var imageSource: FakeImageSource
    private lateinit var renderer: RecordingRenderer
    private lateinit var exporter: FakeExporter
    private lateinit var clock: FakeDateTimeProvider

    private val uriA: Uri = Uri.parse("content://test/photo/a")
    private val uriB: Uri = Uri.parse("content://test/photo/b")

    private val purpose = "Persyaratan pembukaan rekening"
    private val recipient = "PT Bank Contoh"
    private val expectedData = StampData(
        fields = StampFields(purpose, recipient),
        dateText = "30 Desember 2026",
    )

    class FakePicker : PhotoPickerLauncher {
        var launches = 0
        override fun launch() {
            launches++
        }
    }

    @After
    fun tearDown() {
        try {
            composeRule.activityRule.scenario.onActivity {
                it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        } catch (_: Throwable) {
            // Activity already finishing/closed; nothing to restore.
        }
    }

    // ------------------------------------------------------------------ harness

    private fun launch(fontScale: Float = 1f) {
        clock = FakeDateTimeProvider()
        imageSource = FakeImageSource()
        renderer = RecordingRenderer()
        exporter = FakeExporter()
        picker = FakePicker()
        viewModel = StampViewModel(
            imageSource = imageSource,
            stampRenderer = renderer,
            exporter = exporter,
            dateTimeProvider = clock,
            workDispatcher = Dispatchers.Default,
            debounceMs = 0L,
        )
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale),
            ) {
                StempelTheme(darkTheme = false) {
                    StampApp(viewModel = viewModel, picker = picker)
                }
            }
        }
    }

    private fun waitTag(tag: String) {
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag(tag, useUnmergedTree = true)
                .fetchSemanticsNodes(atLeastOneRootRequired = false)
                .isNotEmpty()
        }
    }

    private fun waitNoTag(tag: String) {
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag(tag, useUnmergedTree = true)
                .fetchSemanticsNodes(atLeastOneRootRequired = false)
                .isEmpty()
        }
    }

    private fun waitText(text: String) {
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText(text, substring = true, useUnmergedTree = true)
                .fetchSemanticsNodes(atLeastOneRootRequired = false)
                .isNotEmpty()
        }
    }

    private fun waitState(condition: () -> Boolean) {
        composeRule.waitUntil(TIMEOUT) { condition() }
    }

    private fun waitContentDescription(description: String) {
        composeRule.waitUntil(TIMEOUT) { hasContentDescription(description) }
    }

    /**
     * Real system back press. On Android the first back press only closes the soft keyboard when it is
     * open, so hide the IME first and wait until it is gone; the back press then reaches the app.
     */
    private fun pressSystemBack() {
        composeRule.runOnUiThread {
            val activity = composeRule.activity
            val view = activity.window.decorView
            val imm = activity.getSystemService(InputMethodManager::class.java)
            imm?.hideSoftInputFromWindow(view.windowToken, 0)
            view.clearFocus()
        }
        composeRule.waitUntil(TIMEOUT) {
            val insets = ViewCompat.getRootWindowInsets(composeRule.activity.window.decorView)
            insets?.isVisible(WindowInsetsCompat.Type.ime()) != true
        }
        composeRule.waitForIdle()
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        composeRule.waitForIdle()
    }

    /** Real touch tap on a text field, like a user tapping it; asserts the field actually gained focus. */
    private fun tapField(tagName: String) {
        tag(tagName).performScrollTo()
        tag(tagName).performTouchInput { click() }
        composeRule.waitForIdle()
        tag(tagName).assertIsFocused()
    }

    private fun tag(tag: String) = composeRule.onNodeWithTag(tag)

    private fun text(text: String, substring: Boolean = true) =
        composeRule.onNodeWithText(text, substring = substring, useUnmergedTree = true)

    private fun hasText(text: String, substring: Boolean = true): Boolean =
        composeRule.onAllNodesWithText(text, substring = substring, useUnmergedTree = true)
            .fetchSemanticsNodes(atLeastOneRootRequired = false)
            .isNotEmpty()

    private fun hasContentDescription(description: String): Boolean =
        composeRule.onAllNodesWithContentDescription(description, useUnmergedTree = true)
            .fetchSemanticsNodes(atLeastOneRootRequired = false)
            .isNotEmpty()

    private fun clickCta() {
        waitTag(UiTags.HOME_CTA)
        tag(UiTags.HOME_CTA).performClick()
    }

    private fun pickPhoto(uri: Uri = uriA) {
        clickCta()
        viewModel.onPhotoPicked(uri)
        waitTag(UiTags.EDITOR_PURPOSE)
    }

    private fun typeInto(tagName: String, value: String) {
        tag(tagName).performScrollTo()
        tag(tagName).performClick()
        tag(tagName).performTextInput(value)
    }

    private fun replaceIn(tagName: String, value: String) {
        tag(tagName).performScrollTo()
        tag(tagName).performClick()
        tag(tagName).performTextReplacement(value)
    }

    /** Fills both fields on the editor and waits until the stamp preview is Ready and save enabled. */
    private fun fillValidFieldsAndWaitForPreview() {
        typeInto(UiTags.EDITOR_PURPOSE, purpose)
        typeInto(UiTags.EDITOR_RECIPIENT, recipient)
        waitState {
            viewModel.state.value.previewState is PreviewRenderState.Ready && viewModel.state.value.canSave
        }
        waitTag(UiTags.EDITOR_PREVIEW_IMAGE)
    }

    private fun saveAndWaitForSheet() {
        tag(UiTags.EDITOR_SAVE).performScrollTo()
        tag(UiTags.EDITOR_SAVE).performClick()
        waitTag(UiTags.SUCCESS_SHEET)
    }

    // ------------------------------------------------------------------ Home & picker

    @Test
    fun homeShowsIndonesianCopyAndCtaOpensPickerExactlyOnceUntilResult() {
        launch()
        waitTag(UiTags.HOME_CTA)

        text("Stempel Dokumen", substring = false).assertExists()
        text("Stempel foto dokumen sebelum dikirim.", substring = false).assertExists()
        text("Untuk KTP, KK, NPWP, dan dokumen penting lain.", substring = false).assertExists()
        text("100% offline · Tanpa izin internet", substring = false).assertExists()
        text("Semua diproses di HP ini. Foto tidak pernah dikirim ke mana pun.", substring = false).assertExists()
        text("1. Pilih foto", substring = false).assertExists()
        text("2. Isi keperluan & penerima", substring = false).assertExists()
        text("3. Simpan hasil", substring = false).assertExists()
        text("Stempel dirancang sulit dihapus tanpa merusak dokumen.", substring = false).assertExists()
        text("Pilih Foto", substring = false).assertExists()

        tag(UiTags.HOME_CTA).performClick()
        assertEquals("first CTA tap opens exactly one picker", 1, picker.launches)
        assertTrue(viewModel.state.value.isPickerOpen)
        assertEquals(StampScreen.HOME, viewModel.state.value.screen)

        // A second tap before the picker returns must not open a second picker.
        tag(UiTags.HOME_CTA).performClick()
        assertEquals("double tap must be ignored while picker is open", 1, picker.launches)

        // Cancelling releases the guard; the next tap opens the picker again.
        viewModel.onPhotoPicked(null)
        waitState { !viewModel.state.value.isPickerOpen }
        tag(UiTags.HOME_CTA).performClick()
        assertEquals(2, picker.launches)
        assertTrue(viewModel.state.value.isPickerOpen)
        assertFalse("cancel never leaves Home", viewModel.state.value.savedStamp != null)
        assertEquals(StampScreen.HOME, viewModel.state.value.screen)
    }

    @Test
    fun cancellingPickerKeepsHomeCleanAndNextPickOpensEditorWithHint() {
        launch()
        clickCta()
        assertEquals(1, picker.launches)
        viewModel.onPhotoPicked(null)
        waitState { !viewModel.state.value.isPickerOpen && viewModel.state.value.photoUri == null }
        waitTag(UiTags.HOME_CTA)
        assertTrue("no error banner after cancel", hasText("Foto tidak dapat dibuka", substring = true).not())
        assertNull(viewModel.state.value.photoError)
        assertTrue(imageSource.previewCalls.isEmpty())
        assertTrue(exporter.calls.isEmpty())

        // Try again and get a photo: editor opens with the preview hint and save disabled.
        clickCta()
        assertEquals(2, picker.launches)
        viewModel.onPhotoPicked(uriA)
        waitTag(UiTags.EDITOR_PURPOSE)
        waitText("Isi kedua kolom untuk melihat pratinjau stempel.")
        assertEquals(StampScreen.EDITOR, viewModel.state.value.screen)
        assertEquals(listOf(uriA), imageSource.previewCalls)
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun undecodableFirstPhotoShowsHomeErrorAndStaysHomeThenRetryWorks() {
        launch()
        imageSource.previewBehavior = { throw ImageDecodeException(IOException("rusak")) }
        clickCta()
        viewModel.onPhotoPicked(uriA)
        waitTag(UiTags.HOME_ERROR)
        text("Foto tidak dapat dibuka. Coba pilih foto lain.", substring = false).assertExists()
        assertEquals(StampScreen.HOME, viewModel.state.value.screen)
        assertNull(viewModel.state.value.photoUri)
        assertEquals(PhotoError.PICK, viewModel.state.value.photoError)
        assertFalse(viewModel.state.value.isDecodingPhoto)

        // Picking a good photo next clears the error and enters the editor.
        imageSource.previewBehavior = { Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888) }
        clickCta()
        assertEquals(2, picker.launches)
        viewModel.onPhotoPicked(uriB)
        waitTag(UiTags.EDITOR_PURPOSE)
        waitNoTag(UiTags.HOME_ERROR)
        assertEquals(uriB, viewModel.state.value.photoUri)
        assertNull(viewModel.state.value.photoError)
    }

    // ------------------------------------------------------------------ Editor fields & preview

    @Test
    fun editorRequiresBothFieldsAndRendersTheRealStampPreviewWithAutomaticDate() {
        launch()
        pickPhoto()

        // Hint while both fields are empty, date auto-filled, save disabled.
        waitText("Isi kedua kolom untuk melihat pratinjau stempel.")
        text("30 Desember 2026", substring = false).assertExists()
        text("Otomatis mengikuti tanggal hari ini", substring = false).assertExists()
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsNotEnabled()
        assertTrue(renderer.calls.isEmpty())

        // Only purpose filled: still invalid, hint stays.
        typeInto(UiTags.EDITOR_PURPOSE, purpose)
        composeRule.waitForIdle()
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsNotEnabled()
        assertTrue(renderer.calls.isEmpty())
        assertTrue(hasText("Isi kedua kolom untuk melihat pratinjau stempel."))

        // Counter shows the raw length while the canonical value is what gets rendered.
        waitState { hasContentDescription("30/60") }

        // Recipient filled: preview becomes Ready with real renderer data, save enabled.
        typeInto(UiTags.EDITOR_RECIPIENT, "  $recipient  ")
        waitState { viewModel.state.value.previewState is PreviewRenderState.Ready && viewModel.state.value.canSave }
        waitContentDescription("Pratinjau foto dengan stempel")
        composeRule.onNodeWithContentDescription("Pratinjau foto dengan stempel").assertExists()
        // Counter reflects the raw field content including the two leading and two trailing spaces.
        composeRule.waitUntil(TIMEOUT) { hasContentDescription("18/60") }
        assertEquals("  $recipient  ", viewModel.state.value.recipientRaw)
        assertEquals(recipient, viewModel.state.value.fields.recipient)
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsEnabled()
        assertEquals(expectedData, renderer.calls.last())
        assertFalse("hint disappears once the preview is ready", hasText("Isi kedua kolom untuk melihat pratinjau stempel."))
        assertTrue(exporter.calls.isEmpty())
    }

    @Test
    fun fieldsFilterForbiddenCharactersEnforceSixtyLimitAndShowEmptyErrorAfterFocusLost() {
        launch()
        pickPhoto()
        waitText("Isi kedua kolom untuk melihat pratinjau stempel.")

        // Focus purpose then move to recipient without typing: purpose error appears.
        tapField(UiTags.EDITOR_PURPOSE)
        tapField(UiTags.EDITOR_RECIPIENT)
        // Purpose lost focus while empty -> its error shows; recipient is still focused, so not touched yet.
        waitState { viewModel.state.value.purposeTouched }
        assertFalse(viewModel.state.value.recipientTouched)
        waitText("Kolom ini wajib diisi.")
        text("Kolom ini wajib diisi.", substring = false).assertExists()
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsNotEnabled()

        // Forbidden characters (markup, emoji, newline) are dropped per character.
        tapField(UiTags.EDITOR_PURPOSE)
        tag(UiTags.EDITOR_PURPOSE).performTextInput("A<b>😀\nC")
        waitState { viewModel.state.value.purposeRaw == "AbC" }
        assertEquals("AbC", viewModel.state.value.purposeRaw)
        // Purpose is non-empty now: only the recipient's error remains.
        assertTrue(hasText("Kolom ini wajib diisi."))
        composeRule.onAllNodesWithText("Kolom ini wajib diisi.", substring = false, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .let { assertEquals("only the still-empty recipient shows the error", 1, it.size) }

        // The 60-character limit is enforced after filtering.
        replaceIn(UiTags.EDITOR_PURPOSE, "A".repeat(70))
        waitState { viewModel.state.value.purposeRaw.length == 60 }
        assertEquals(60, viewModel.state.value.purposeRaw.length)
        waitState { hasContentDescription("60/60") }

        // Whitespace-only recipient is still invalid (canonical empty) and keeps the error.
        replaceIn(UiTags.EDITOR_RECIPIENT, "   ")
        composeRule.waitForIdle()
        assertTrue(viewModel.state.value.recipientRaw == "   ")
        assertTrue(viewModel.state.value.recipientCanonicalEmpty)
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsNotEnabled()
        assertTrue(hasText("Kolom ini wajib diisi."))

        // A canonical recipient clears the error, enables save and triggers the preview.
        replaceIn(UiTags.EDITOR_RECIPIENT, recipient)
        waitState { viewModel.state.value.fieldsValid && viewModel.state.value.previewState is PreviewRenderState.Ready }
        waitTag(UiTags.EDITOR_PREVIEW_IMAGE)
        assertFalse(hasText("Kolom ini wajib diisi."))
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsEnabled()
        assertEquals("A".repeat(60), renderer.calls.last().fields.purpose)
        assertEquals(recipient, renderer.calls.last().fields.recipient)

        // Fun fact check: the rendered data uses the canonical recipient (trimmed).
        assertEquals("PT Bank Contoh", viewModel.state.value.fields.recipient)
    }

    @Test
    fun previewFailureShowsRetryAndDisablesSaveUntilRetrySucceeds() {
        launch()
        pickPhoto()
        renderer.failWith = IllegalStateException("canvas failure")
        typeInto(UiTags.EDITOR_PURPOSE, purpose)
        typeInto(UiTags.EDITOR_RECIPIENT, recipient)
        waitState { viewModel.state.value.previewState is PreviewRenderState.Error }
        waitText("Pratinjau tidak dapat dibuat. Coba pilih foto lain.")
        waitTag(UiTags.EDITOR_RETRY_PREVIEW)
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsNotEnabled()
        assertFalse(viewModel.state.value.canSave)

        renderer.failWith = null
        tag(UiTags.EDITOR_RETRY_PREVIEW).performScrollTo().performClick()
        waitState { viewModel.state.value.previewState is PreviewRenderState.Ready && viewModel.state.value.canSave }
        waitContentDescription("Pratinjau foto dengan stempel")
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsEnabled()
        assertEquals(expectedData, renderer.calls.last())
        assertFalse("error card must be gone", hasText("Pratinjau tidak dapat dibuat"))
    }

    // ------------------------------------------------------------------ Save: success / errors / saving

    @Test
    fun saveShowsNonDismissibleSuccessSheetWithExactCopyAndBuatLagiResetsAndReopensPicker() {
        launch()
        pickPhoto()
        val baseA = viewModel.state.value.basePreview
        assertNotNull(baseA)
        fillValidFieldsAndWaitForPreview()

        saveAndWaitForSheet()
        assertEquals(
            listOf(ExportCall(uriA, expectedData, "Stempel_20261230_090507")),
            exporter.calls,
        )
        assertEquals(1, picker.launches)

        // Sheet content (F-08 copy).
        text("Stempel tersimpan", substring = false).assertExists()
        text("Tersimpan di Galeri (Pictures/StempelDokumen)", substring = false).assertExists()
        text("Nama file: Stempel_20261230_090507.jpg", substring = false).assertExists()
        tag(UiTags.SUCCESS_AGAIN).assertIsDisplayed()
        tag(UiTags.SUCCESS_DONE).assertIsDisplayed()
        text("Buat Lagi", substring = false).assertExists()
        text("Selesai", substring = false).assertExists()
        assertNotNull(viewModel.state.value.savedStamp)
        assertEquals(StampScreen.EDITOR, viewModel.state.value.screen)
        assertFalse("session cannot be saved again while the sheet is showing", viewModel.state.value.canSave)

        // Back must not dismiss the success sheet.
        pressSystemBack()
        waitTag(UiTags.SUCCESS_SHEET)
        assertNotNull("back must not dismiss the success sheet", viewModel.state.value.savedStamp)
        assertEquals(StampScreen.EDITOR, viewModel.state.value.screen)
        assertEquals(1, exporter.calls.size)

        // "Buat Lagi": clears session, recycles the bitmap, returns Home and opens the picker once.
        val previewBitmap = (viewModel.state.value.previewState as PreviewRenderState.Ready).bitmap
        tag(UiTags.SUCCESS_AGAIN).performClick()
        waitState { picker.launches == 2 }
        waitNoTag(UiTags.SUCCESS_SHEET)
        waitTag(UiTags.HOME_CTA)
        // The picker is now open (the fake does not return by itself), request was consumed once.
        waitState { viewModel.state.value.isPickerOpen && !viewModel.state.value.pendingPickerRequest }
        val reset = viewModel.state.value
        assertEquals(StampScreen.HOME, reset.screen)
        assertNull(reset.savedStamp)
        assertNull(reset.photoUri)
        assertNull(reset.basePreview)
        assertEquals("", reset.purposeRaw)
        assertEquals("", reset.recipientRaw)
        assertTrue("base preview bitmap must be recycled on reset", baseA!!.isRecycled)
        assertTrue("stamped preview bitmap must be recycled on reset", previewBitmap.isRecycled)
        assertEquals(2, picker.launches)

        // Simulate the user cancelling that picker, then pick a new photo through the CTA.
        viewModel.onPhotoPicked(null)
        waitState { !viewModel.state.value.isPickerOpen }
        clickCta()
        assertEquals(3, picker.launches)
        viewModel.onPhotoPicked(uriB)
        waitTag(UiTags.EDITOR_PURPOSE)
        waitText("Isi kedua kolom untuk melihat pratinjau stempel.")
        assertEquals(StampScreen.EDITOR, viewModel.state.value.screen)
        assertEquals(uriB, viewModel.state.value.photoUri)
        assertEquals("", viewModel.state.value.purposeRaw)
        assertEquals("", viewModel.state.value.recipientRaw)
        assertFalse("old fields must not leak into the new session", viewModel.state.value.fieldsValid)
        assertNull(viewModel.state.value.savedStamp)
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsNotEnabled()
        assertTrue(renderer.calls.size == 1)
    }

    @Test
    fun selesaiClosesSheetReturnsToCleanHomeWithoutReopeningPicker() {
        launch()
        pickPhoto()
        val baseA = viewModel.state.value.basePreview
        fillValidFieldsAndWaitForPreview()
        saveAndWaitForSheet()
        assertEquals(1, picker.launches)

        tag(UiTags.SUCCESS_DONE).performClick()
        waitNoTag(UiTags.SUCCESS_SHEET)
        waitTag(UiTags.HOME_CTA)
        waitState { viewModel.state.value.screen == StampScreen.HOME && viewModel.state.value.savedStamp == null }

        val state = viewModel.state.value
        assertNull(state.savedStamp)
        assertNull(state.photoUri)
        assertNull(state.basePreview)
        assertEquals("", state.purposeRaw)
        assertEquals("", state.recipientRaw)
        assertTrue(baseA!!.isRecycled)
        assertEquals("Selesai must not reopen the picker", 1, picker.launches)
        assertFalse(state.isPickerOpen)

        // The CTA still works afterwards and starts a brand new session.
        clickCta()
        assertEquals(2, picker.launches)
        viewModel.onPhotoPicked(uriB)
        waitTag(UiTags.EDITOR_PURPOSE)
        waitText("Isi kedua kolom untuk melihat pratinjau stempel.")
        assertFalse(viewModel.state.value.fieldsValid)
    }

    @Test
    fun saveErrorsShowExactMessageAndCobaLagiRecovers() {
        launch()
        pickPhoto()
        fillValidFieldsAndWaitForPreview()

        exporter.behavior = { throw ExportException.Storage(IOException("disk full")) }
        tag(UiTags.EDITOR_SAVE).performScrollTo().performClick()
        waitTag(UiTags.EDITOR_SAVE_ERROR)
        text("Gagal menyimpan. Pastikan ruang penyimpanan cukup, lalu coba lagi.", substring = false).assertExists()
        waitTag(UiTags.EDITOR_RETRY_SAVE)
        text("Coba Lagi", substring = false).assertExists()
        waitState { viewModel.state.value.saveError == SaveError.STORAGE && !viewModel.state.value.isSaving }
        assertTrue("no success sheet on failure", !hasText("Stempel tersimpan", substring = false))
        assertEquals(1, exporter.calls.size)
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsEnabled()

        exporter.behavior = { throw ExportException.Memory(OutOfMemoryError("too big")) }
        tag(UiTags.EDITOR_RETRY_SAVE).performScrollTo().performClick()
        waitText("Foto terlalu besar untuk diproses di perangkat ini. Coba foto lain.")
        waitState { viewModel.state.value.saveError == SaveError.MEMORY && !viewModel.state.value.isSaving }
        assertEquals(2, exporter.calls.size)

        exporter.behavior = { throw ExportException.Unexpected(IllegalStateException("weird")) }
        tag(UiTags.EDITOR_RETRY_SAVE).performScrollTo().performClick()
        waitText("Terjadi kesalahan saat menyimpan. Silakan coba lagi.")
        waitState { viewModel.state.value.saveError == SaveError.UNEXPECTED && !viewModel.state.value.isSaving }
        assertEquals(3, exporter.calls.size)
        assertNaNlessNoSheet()

        // Retry with a healthy saver succeeds; fields were never lost.
        exporter.behavior = { call ->
            SavedStamp(
                uri = Uri.parse("content://media/external/images/media/77"),
                displayName = call.baseName + ".jpg",
                relativePath = "Pictures/StempelDokumen",
            )
        }
        assertEquals(purpose, viewModel.state.value.fields.purpose)
        assertEquals(recipient, viewModel.state.value.fields.recipient)
        tag(UiTags.EDITOR_RETRY_SAVE).performScrollTo().performClick()
        waitTag(UiTags.SUCCESS_SHEET)
        waitNoTag(UiTags.EDITOR_SAVE_ERROR)
        assertEquals(4, exporter.calls.size)
        assertNull(viewModel.state.value.saveError)
        text("Stempel tersimpan", substring = false).assertExists()
        text("Nama file: Stempel_20261230_090507.jpg", substring = false).assertExists()
    }

    private fun assertNaNlessNoSheet() {
        assertFalse("success sheet must not exist after a failed save", hasText("Stempel tersimpan", substring = false))
        assertNull(viewModel.state.value.savedStamp)
    }

    @Test
    fun savingStateShowsMenyimpanBlocksInputsBackAndPickerAndKeepsSingleExport() {
        launch()
        pickPhoto()
        fillValidFieldsAndWaitForPreview()

        val gate = CompletableDeferred<Unit>()
        exporter.gate = gate
        tag(UiTags.EDITOR_SAVE).performScrollTo().performClick()
        waitState { viewModel.state.value.isSaving && exporter.calls.size == 1 }
        waitText("Menyimpan…")

        // While saving: inputs, back, change photo and save are disabled.
        tag(UiTags.EDITOR_PURPOSE).performScrollTo().assertIsNotEnabled()
        tag(UiTags.EDITOR_RECIPIENT).performScrollTo().assertIsNotEnabled()
        tag(UiTags.EDITOR_CHANGE_PHOTO).performScrollTo().assertIsNotEnabled()
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsNotEnabled()
        tag(UiTags.EDITOR_BACK).assertIsNotEnabled()
        assertFalse(viewModel.state.value.canSave)

        // Back during saving is ignored: no discard dialog, still saving.
        pressSystemBack()
        assertTrue("back while saving must not open the discard dialog", !hasText("Buang perubahan?", substring = false))
        assertTrue(viewModel.state.value.isSaving)
        assertEquals(1, exporter.calls.size)
        assertEquals(StampScreen.EDITOR, viewModel.state.value.screen)

        // Picker also refuses to open while saving.
        assertFalse(viewModel.tryBeginPicker())
        viewModel.onPhotoPicked(uriB) // ignored while saving
        composeRule.waitForIdle()
        assertEquals(uriA, viewModel.state.value.photoUri)
        assertEquals(1, picker.launches)

        gate.complete(Unit)
        waitTag(UiTags.SUCCESS_SHEET)
        waitState { !viewModel.state.value.isSaving && viewModel.state.value.savedStamp != null }
        assertEquals("export must run exactly once", 1, exporter.calls.size)
        assertFalse("no duplicate save after success", viewModel.state.value.canSave)
        text("Stempel tersimpan", substring = false).assertExists()
    }

    // ------------------------------------------------------------------ Discard flow

    @Test
    fun backOpensDiscardDialogStayKeepsSessionAndBuangResetsEverything() {
        launch()
        pickPhoto()
        val baseA = viewModel.state.value.basePreview
        fillValidFieldsAndWaitForPreview()
        val previewBitmap = (viewModel.state.value.previewState as PreviewRenderState.Ready).bitmap
        val renderCallsBefore = renderer.calls.size

        // Toolbar back opens the dialog with exact F-12 copy.
        tag(UiTags.EDITOR_BACK).performClick()
        waitTag(UiTags.DISCARD_DIALOG)
        text("Buang perubahan?", substring = false).assertExists()
        text("Foto dan isian ini tidak disimpan.", substring = false).assertExists()
        text("Tetap di Sini", substring = false).assertExists()
        text("Buang", substring = false).assertExists()

        // Safe action keeps everything intact.
        tag(UiTags.DISCARD_STAY).performClick()
        waitNoTag(UiTags.DISCARD_DIALOG)
        val afterStay = viewModel.state.value
        assertEquals(StampScreen.EDITOR, afterStay.screen)
        assertEquals(uriA, afterStay.photoUri)
        assertEquals(purpose, afterStay.purposeRaw)
        assertEquals(recipient, afterStay.recipientRaw)
        assertTrue(afterStay.fieldsValid)
        assertFalse(baseA!!.isRecycled)
        assertFalse(previewBitmap.isRecycled)
        assertEquals(renderCallsBefore, renderer.calls.size)
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsEnabled()

        // System back triggers the same dialog; "Buang" clears and recycles everything.
        pressSystemBack()
        waitTag(UiTags.DISCARD_DIALOG)
        text("Buang perubahan?", substring = false).assertExists()
        tag(UiTags.DISCARD_LEAVE).performClick()
        waitNoTag(UiTags.DISCARD_DIALOG)
        waitTag(UiTags.HOME_CTA)

        val reset = viewModel.state.value
        assertEquals(StampScreen.HOME, reset.screen)
        assertNull(reset.photoUri)
        assertNull(reset.basePreview)
        assertEquals("", reset.purposeRaw)
        assertEquals("", reset.recipientRaw)
        assertFalse(reset.purposeTouched)
        assertFalse(reset.recipientTouched)
        assertTrue("base preview must be recycled after discard", baseA.isRecycled)
        assertTrue("stamped preview must be recycled after discard", previewBitmap.isRecycled)
        assertTrue(exporter.calls.isEmpty())

        // No stale state leaks into the next session.
        clickCta()
        assertEquals(2, picker.launches)
        viewModel.onPhotoPicked(uriB)
        waitTag(UiTags.EDITOR_PURPOSE)
        waitText("Isi kedua kolom untuk melihat pratinjau stempel.")
        assertEquals(uriB, viewModel.state.value.photoUri)
        assertEquals("", viewModel.state.value.purposeRaw)
        assertEquals("", viewModel.state.value.recipientRaw)
        waitState { !viewModel.state.value.isDecodingPhoto }
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsNotEnabled()
    }

    // ------------------------------------------------------------------ Replace photo

    @Test
    fun failedReplacementKeepsOldPhotoFieldsShowsBannerAndStillAllowsSave() {
        launch()
        pickPhoto(uriA)
        fillValidFieldsAndWaitForPreview()
        val baseA = viewModel.state.value.basePreview

        imageSource.previewBehavior = { uri ->
            if (uri == uriB) throw ImageDecodeException(IOException("rusak"))
            Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888)
        }
        tag(UiTags.EDITOR_CHANGE_PHOTO).performScrollTo().performClick()
        assertEquals(2, picker.launches)
        viewModel.onPhotoPicked(uriB)

        waitTag(UiTags.EDITOR_PHOTO_ERROR)
        text("Foto tidak dapat dibuka. Coba pilih foto lain.", substring = false).assertExists()
        waitState { viewModel.state.value.photoError == PhotoError.REPLACE && !viewModel.state.value.isDecodingPhoto && viewModel.state.value.canSave }
        waitState { viewModel.state.value.previewState is PreviewRenderState.Ready && viewModel.state.value.canSave }
        waitTag(UiTags.EDITOR_PREVIEW_IMAGE)

        val state = viewModel.state.value
        assertEquals(StampScreen.EDITOR, state.screen)
        assertEquals("old photo must stay", uriA, state.photoUri)
        assertFalse(state.basePreview!!.isRecycled)
        assertTrue("old base preview instance must be reused", state.basePreview === baseA)
        assertEquals(purpose, state.purposeRaw)
        assertEquals(recipient, state.recipientRaw)
        assertTrue(state.fieldsValid)
        assertEquals(expectedData, renderer.calls.last())

        // Save still exports the old, valid photo.
        saveAndWaitForSheet()
        assertEquals(uriA, exporter.calls.single().uri)
        assertEquals(expectedData, exporter.calls.single().data)
        text("Stempel tersimpan", substring = false).assertExists()
    }

    @Test
    fun changePhotoReplacesImageRecyclesOldBitmapKeepsFieldsAndClearsBanner() {
        launch()
        pickPhoto(uriA)
        fillValidFieldsAndWaitForPreview()
        val baseA = viewModel.state.value.basePreview
        val rendersBefore = renderer.calls.size

        // First a failed replacement to raise the banner, then a successful one to clear it.
        imageSource.previewBehavior = { uri ->
            if (uri == uriB) throw ImageDecodeException(IOException("rusak"))
            Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888)
        }
        tag(UiTags.EDITOR_CHANGE_PHOTO).performScrollTo().performClick()
        viewModel.onPhotoPicked(uriB)
        waitTag(UiTags.EDITOR_PHOTO_ERROR)
        waitState { viewModel.state.value.photoError == PhotoError.REPLACE && viewModel.state.value.canSave }
        waitState { viewModel.state.value.previewState is PreviewRenderState.Ready }

        val replacement = Bitmap.createBitmap(24, 18, Bitmap.Config.ARGB_8888)
        imageSource.previewBehavior = { replacement }
        tag(UiTags.EDITOR_CHANGE_PHOTO).performScrollTo().performClick()
        assertEquals(3, picker.launches)
        viewModel.onPhotoPicked(uriB)
        waitState { viewModel.state.value.photoUri == uriB && !viewModel.state.value.isDecodingPhoto }
        waitState { viewModel.state.value.previewState is PreviewRenderState.Ready && viewModel.state.value.canSave }

        waitNoTag(UiTags.EDITOR_PHOTO_ERROR)
        val state = viewModel.state.value
        assertNull(state.photoError)
        assertTrue("new base preview is used", state.basePreview === replacement)
        assertTrue("previous base preview bitmap must be recycled", baseA!!.isRecycled)
        assertEquals(purpose, state.purposeRaw)
        assertEquals(recipient, state.recipientRaw)
        assertEquals(expectedData, renderer.calls.last())
        assertTrue("preview must be re-rendered for the new photo", renderer.calls.size > rendersBefore + 1)

        // The export now uses the replacement URI.
        saveAndWaitForSheet()
        assertEquals(uriB, exporter.calls.single().uri)
        assertTrue(exporter.calls.single().data == expectedData)
    }

    // ------------------------------------------------------------------ Accessibility smoke: 200% font & landscape

    @Test
    fun fontScale200KeepsHomeEditorWithErrorsAndSuccessSheetReachable() {
        launch(fontScale = 2f)
        waitTag(UiTags.HOME_CTA)
        // Home: CTA reachable by scrolling at 200%.
        tag(UiTags.HOME_CTA).performScrollTo().assertIsDisplayed()
        text("Stempel foto dokumen sebelum dikirim.", substring = false).assertExists()
        tag(UiTags.HOME_CTA).performClick()
        viewModel.onPhotoPicked(uriA)
        waitTag(UiTags.EDITOR_PURPOSE)

        // Editor with field error at 200%.
        tapField(UiTags.EDITOR_PURPOSE)
        tapField(UiTags.EDITOR_RECIPIENT)
        waitState { viewModel.state.value.purposeTouched }
        tag(UiTags.EDITOR_PURPOSE).performScrollTo()
        text("Kolom ini wajib diisi.", substring = false).assertExists()

        // Discard dialog at 200% (buttons reachable).
        tag(UiTags.EDITOR_BACK).performClick()
        waitTag(UiTags.DISCARD_DIALOG)
        tag(UiTags.DISCARD_STAY).assertIsDisplayed().performClick()
        waitNoTag(UiTags.DISCARD_DIALOG)

        // Fill both fields, render and trigger a save error: retry reachable by scroll.
        tag(UiTags.EDITOR_PURPOSE).performScrollTo().assertIsDisplayed()
        tapField(UiTags.EDITOR_PURPOSE)
        tag(UiTags.EDITOR_PURPOSE).performTextInput(purpose)
        tapField(UiTags.EDITOR_RECIPIENT)
        tag(UiTags.EDITOR_RECIPIENT).performTextInput(recipient)
        waitState { viewModel.state.value.previewState is PreviewRenderState.Ready && viewModel.state.value.canSave }

        exporter.behavior = { throw ExportException.Storage(IOException("full")) }
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsDisplayed().performClick()
        waitTag(UiTags.EDITOR_SAVE_ERROR)
        tag(UiTags.EDITOR_RETRY_SAVE).performScrollTo().assertIsDisplayed()

        exporter.behavior = { call ->
            SavedStamp(
                uri = Uri.parse("content://media/external/images/media/88"),
                displayName = call.baseName + ".jpg",
                relativePath = "Pictures/StempelDokumen",
            )
        }
        tag(UiTags.EDITOR_RETRY_SAVE).performScrollTo().performClick()
        waitTag(UiTags.SUCCESS_SHEET)
        // Success sheet: all content and both actions visible at 200%.
        text("Stempel tersimpan", substring = false).assertExists()
        text("Nama file: Stempel_20261230_090507.jpg", substring = false).assertExists()
        tag(UiTags.SUCCESS_AGAIN).assertIsDisplayed()
        tag(UiTags.SUCCESS_DONE).assertIsDisplayed()
        tag(UiTags.SUCCESS_DONE).performClick()
        waitTag(UiTags.HOME_CTA)
        waitNoTag(UiTags.SUCCESS_SHEET)
    }

    @Test
    fun landscapeHomeUsesWideLayoutAndEditorShowsPreviewBesideFormThroughSuccess() {
        launch()
        composeRule.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        composeRule.waitUntil(ROTATE_TIMEOUT) {
            composeRule.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
        waitTag(UiTags.HOME_CTA)

        // Home in landscape uses the two-pane layout: hero left, actions right; CTA reachable by scroll.
        tag(UiTags.HOME_CTA).performScrollTo().assertIsDisplayed()
        val titleBounds = text("Stempel foto dokumen sebelum dikirim.", substring = false).getUnclippedBoundsInRoot()
        val ctaBounds = tag(UiTags.HOME_CTA).getUnclippedBoundsInRoot()
        assertTrue(
            "landscape Home must place the CTA in the right-hand column (title right=${titleBounds.right}, cta left=${ctaBounds.left})",
            titleBounds.right <= ctaBounds.left + 1.dp,
        )
        text("100% offline · Tanpa izin internet", substring = false).assertExists()
        clickCta()
        viewModel.onPhotoPicked(uriA)
        waitTag(UiTags.EDITOR_PURPOSE)

        // Editor side-by-side: preview pane is left of the form pane.
        val previewBounds = tag(UiTags.EDITOR_PREVIEW).getUnclippedBoundsInRoot()
        val purposeBounds = tag(UiTags.EDITOR_PURPOSE).getUnclippedBoundsInRoot()
        assertTrue(
            "preview (right=${previewBounds.right}) must sit left of form (left=${purposeBounds.left})",
            previewBounds.right <= purposeBounds.left + 1.dp,
        )
        assertTrue("preview pane must be visible in landscape", previewBounds.bottom > previewBounds.top)
        tag(UiTags.EDITOR_PURPOSE).performScrollTo().assertIsDisplayed()

        // The whole flow still works: fill, save, sheet, done.
        typeInto(UiTags.EDITOR_PURPOSE, purpose)
        typeInto(UiTags.EDITOR_RECIPIENT, recipient)
        waitState { viewModel.state.value.previewState is PreviewRenderState.Ready && viewModel.state.value.canSave }
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsDisplayed()
        tag(UiTags.EDITOR_SAVE).performClick()
        waitTag(UiTags.SUCCESS_SHEET)
        tag(UiTags.SUCCESS_DONE).assertIsDisplayed()
        text("Stempel tersimpan", substring = false).assertExists()
        tag(UiTags.SUCCESS_DONE).performClick()
        waitTag(UiTags.HOME_CTA)
        waitNoTag(UiTags.SUCCESS_SHEET)
        assertEquals(StampScreen.HOME, viewModel.state.value.screen)
        assertNull(viewModel.state.value.photoUri)
        assertEquals(1, exporter.calls.size)
    }

    @Test
    fun landscapeWith200PercentFontStillReachesFieldsSaveAndSheet() {
        launch(fontScale = 2f)
        composeRule.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        composeRule.waitUntil(ROTATE_TIMEOUT) {
            composeRule.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        }
        waitTag(UiTags.HOME_CTA)
        tag(UiTags.HOME_CTA).performScrollTo().assertIsDisplayed()
        clickCta()
        viewModel.onPhotoPicked(uriA)
        waitTag(UiTags.EDITOR_PURPOSE)

        // Even at 200% + landscape, the form stays scrollable and every control reachable.
        tag(UiTags.EDITOR_PURPOSE).performScrollTo().assertIsDisplayed().performClick()
        tag(UiTags.EDITOR_PURPOSE).performTextInput(purpose)
        tag(UiTags.EDITOR_RECIPIENT).performScrollTo().assertIsDisplayed().performClick()
        tag(UiTags.EDITOR_RECIPIENT).performTextInput(recipient)
        waitState { viewModel.state.value.previewState is PreviewRenderState.Ready && viewModel.state.value.canSave }
        tag(UiTags.EDITOR_SAVE).performScrollTo().assertIsDisplayed()
        tag(UiTags.EDITOR_SAVE).performClick()
        waitTag(UiTags.SUCCESS_SHEET)
        tag(UiTags.SUCCESS_AGAIN).assertIsDisplayed()
        tag(UiTags.SUCCESS_DONE).assertIsDisplayed()
        tag(UiTags.SUCCESS_AGAIN).performClick()
        waitState { picker.launches == 2 }
        waitNoTag(UiTags.SUCCESS_SHEET)
        assertEquals(StampScreen.HOME, viewModel.state.value.screen)
        assertNull(viewModel.state.value.photoUri)
        assertEquals(expectedData, exporter.calls.single().data)
    }

    companion object {
        private const val TIMEOUT = 10_000L
        private const val ROTATE_TIMEOUT = 15_000L
    }
}
