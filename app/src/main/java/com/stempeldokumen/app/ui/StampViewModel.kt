package com.stempeldokumen.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.stempeldokumen.app.R
import com.stempeldokumen.app.domain.DateTimeProvider
import com.stempeldokumen.app.domain.FileNames
import com.stempeldokumen.app.domain.IndonesianDate
import com.stempeldokumen.app.domain.SavedStamp
import com.stempeldokumen.app.domain.StampData
import com.stempeldokumen.app.domain.StampTextRules
import com.stempeldokumen.app.domain.SystemDateTimeProvider
import com.stempeldokumen.app.imaging.BitmapReclaimer
import com.stempeldokumen.app.imaging.ExportException
import com.stempeldokumen.app.imaging.ImagePipeline
import com.stempeldokumen.app.imaging.ImageSource
import com.stempeldokumen.app.imaging.PreviewRenderController
import com.stempeldokumen.app.imaging.PreviewRenderState
import com.stempeldokumen.app.imaging.StampExport
import com.stempeldokumen.app.imaging.StampExporter
import com.stempeldokumen.app.imaging.StampRenderer
import com.stempeldokumen.app.imaging.WatermarkRenderer
import com.stempeldokumen.app.storage.MediaStoreStampSaver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Single source of truth for the session (T-401). Holds the photo, preview bitmaps, raw text,
 * date, async statuses and navigation state in memory only. No SavedStateHandle for session data:
 * process death returns the user to a clean Home.
 */
class StampViewModel(
    private val imageSource: ImageSource,
    private val stampRenderer: StampRenderer,
    private val exporter: StampExport,
    private val dateTimeProvider: DateTimeProvider = SystemDateTimeProvider(),
    private val workDispatcher: CoroutineDispatcher = Dispatchers.Default,
    debounceMs: Long = PreviewRenderController.DEFAULT_DEBOUNCE_MS,
) : ViewModel() {

    private val _state = MutableStateFlow(freshState())
    val state: StateFlow<StampUiState> = _state.asStateFlow()

    /** Holds bitmaps that left the published state until the UI has applied their replacement. */
    private val bitmapReclaimer = BitmapReclaimer()

    private val previewController = PreviewRenderController(
        scope = viewModelScope,
        decodePreview = { uri -> imageSource.decodeForPreview(uri) },
        stampRenderer = stampRenderer,
        dateTimeProvider = dateTimeProvider,
        onStateChange = ::onPreviewStateChanged,
        bitmapReclaimer = bitmapReclaimer,
        workDispatcher = workDispatcher,
        debounceMs = debounceMs,
    )

    private var decodeJob: Job? = null
    private var saveJob: Job? = null
    private var sessionToken = 0L

    private fun todayText(): String = IndonesianDate.format(dateTimeProvider.today())

    private fun freshState(): StampUiState = StampUiState(dateText = todayText())

    private fun onPreviewStateChanged(previewState: PreviewRenderState) {
        _state.update { current ->
            when (previewState) {
                is PreviewRenderState.Ready -> current.copy(
                    previewState = previewState,
                    dateText = previewState.data.dateText,
                )
                else -> current.copy(previewState = previewState)
            }
        }
    }

    // ---------------------------------------------------------------- Photo picker

    /** Returns true exactly once per picker opening; guards against double-tap opening two pickers. */
    fun tryBeginPicker(): Boolean {
        val current = _state.value
        if (current.isPickerOpen || current.isSaving || current.isDecodingPhoto || current.savedStamp != null) {
            return false
        }
        _state.update { it.copy(isPickerOpen = true, pendingPickerRequest = false) }
        return true
    }

    fun onPickerRequestConsumed() {
        _state.update { it.copy(pendingPickerRequest = false) }
    }

    /** Photo Picker result (null = cancelled). Cancelling never changes the session. */
    fun onPhotoPicked(uri: Uri?) {
        _state.update { it.copy(isPickerOpen = false, pendingPickerRequest = false) }
        if (uri == null) return

        val current = _state.value
        if (current.isSaving || current.savedStamp != null) return

        val isReplacement = current.photoUri != null
        val token = ++sessionToken
        decodeJob?.cancel()
        previewController.clear()
        _state.update {
            it.copy(
                screen = StampScreen.EDITOR,
                isDecodingPhoto = true,
                photoError = null,
                saveError = null,
                showDiscardDialog = false,
                dateText = todayText(),
            )
        }

        decodeJob = viewModelScope.launch {
            try {
                val decoded = withContext(workDispatcher) { imageSource.decodeForPreview(uri) }
                if (token != sessionToken) {
                    if (!decoded.isRecycled) decoded.recycle()
                    return@launch
                }
                val previousBase = _state.value.basePreview
                _state.update {
                    it.copy(
                        photoUri = uri,
                        basePreview = decoded,
                        isDecodingPhoto = false,
                        photoError = null,
                    )
                }
                if (previousBase != null && previousBase !== decoded) {
                    bitmapReclaimer.retire(previousBase)
                }
                refreshPreview()
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                if (token != sessionToken) return@launch
                if (isReplacement) {
                    // Old photo, base preview, fields and (re-rendered) preview stay usable.
                    _state.update { it.copy(isDecodingPhoto = false, photoError = PhotoError.REPLACE) }
                    refreshPreview()
                } else {
                    _state.update {
                        it.copy(
                            screen = StampScreen.HOME,
                            isDecodingPhoto = false,
                            photoError = PhotoError.PICK,
                            dateText = todayText(),
                        )
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- Form fields

    fun onPurposeChange(value: String) = onTextFieldChange(isPurpose = true, value = value)

    fun onRecipientChange(value: String) = onTextFieldChange(isPurpose = false, value = value)

    private fun onTextFieldChange(isPurpose: Boolean, value: String) {
        val current = _state.value
        if (current.isSaving || current.savedStamp != null) return
        val filtered = StampTextRules.filterInput(value)
        val previous = if (isPurpose) current.purposeRaw else current.recipientRaw
        if (filtered == previous) return
        _state.update {
            if (isPurpose) it.copy(purposeRaw = filtered) else it.copy(recipientRaw = filtered)
        }
        refreshPreview()
    }

    fun onPurposeFocusLost() {
        _state.update { it.copy(purposeTouched = true) }
    }

    fun onRecipientFocusLost() {
        _state.update { it.copy(recipientTouched = true) }
    }

    /** Refresh the date on ON_RESUME and re-render the preview with the newest date. */
    fun onResume() {
        val today = todayText()
        val current = _state.value
        _state.update { it.copy(dateText = today) }
        if (current.screen == StampScreen.EDITOR &&
            current.photoUri != null &&
            current.fieldsValid &&
            !current.isDecodingPhoto &&
            !current.isSaving &&
            current.savedStamp == null
        ) {
            previewController.submit(current.photoUri, current.fields)
        }
    }

    /** Retry preview rendering after [PreviewRenderState.Error] without touching the fields. */
    fun onRetryPreview() {
        refreshPreview()
    }

    private fun refreshPreview() {
        val current = _state.value
        val uri = current.photoUri
        if (uri != null && current.fieldsValid && !current.isDecodingPhoto && current.savedStamp == null) {
            previewController.submit(uri, current.fields)
        } else {
            previewController.clear()
        }
    }

    // ---------------------------------------------------------------- Save

    fun onSaveClick() = startSave()

    fun onRetrySave() = startSave()

    private fun startSave() {
        val current = _state.value
        if (!current.canSave) return
        val uri = current.photoUri ?: return
        val fields = current.fields
        val dateText = todayText()
        val baseName = FileNames.baseName(dateTimeProvider.now())
        val token = sessionToken

        _state.update { it.copy(isSaving = true, saveError = null, dateText = dateText) }

        saveJob = viewModelScope.launch {
            try {
                val saved = exporter.export(uri, StampData(fields, dateText), baseName)
                if (token != sessionToken) return@launch
                _state.update { it.copy(isSaving = false, savedStamp = saved, saveError = null) }
            } catch (c: CancellationException) {
                throw c
            } catch (_: ExportException.Memory) {
                failSave(token, SaveError.MEMORY)
            } catch (_: ExportException.Storage) {
                failSave(token, SaveError.STORAGE)
            } catch (_: OutOfMemoryError) {
                failSave(token, SaveError.MEMORY)
            } catch (_: Throwable) {
                failSave(token, SaveError.UNEXPECTED)
            }
        }
    }

    private fun failSave(token: Long, error: SaveError) {
        if (token != sessionToken) return
        _state.update { it.copy(isSaving = false, saveError = error) }
    }

    // ---------------------------------------------------------------- Back / discard / success

    /** Back from the editor: ignored while saving or while the success sheet is showing. */
    fun onBackFromEditor() {
        val current = _state.value
        if (current.screen != StampScreen.EDITOR) return
        if (current.isSaving || current.savedStamp != null) return
        if (current.photoUri != null || current.purposeRaw.isNotEmpty() || current.recipientRaw.isNotEmpty()) {
            _state.update { it.copy(showDiscardDialog = true) }
        } else {
            resetSession()
        }
    }

    fun onDiscardStay() {
        _state.update { it.copy(showDiscardDialog = false) }
    }

    fun onDiscardLeave() {
        val current = _state.value
        if (current.isSaving || current.savedStamp != null) return
        resetSession()
    }

    fun onCreateAnother() {
        if (_state.value.savedStamp == null) return
        resetSession { it.copy(pendingPickerRequest = true) }
    }

    fun onDone() {
        if (_state.value.savedStamp == null) return
        resetSession()
    }

    /** Clears the whole session: cancels work, retires bitmaps, returns to a clean Home. */
    private fun resetSession(extra: (StampUiState) -> StampUiState = { it }) {
        sessionToken++
        decodeJob?.cancel()
        decodeJob = null
        saveJob?.cancel()
        saveJob = null
        previewController.clear()
        val oldBase = _state.value.basePreview
        _state.value = extra(freshState())
        if (oldBase != null) bitmapReclaimer.retire(oldBase)
    }

    /**
     * Called by the root composable from a `SideEffect`: the latest state has been applied to the
     * composition, so retired bitmaps are no longer drawn and can be recycled safely.
     */
    fun onUiStateApplied() {
        bitmapReclaimer.reclaimAll()
    }

    override fun onCleared() {
        sessionToken++
        decodeJob?.cancel()
        saveJob?.cancel()
        previewController.release()
        _state.value.basePreview?.let { bitmapReclaimer.retire(it) }
        // No UI is left to apply state, so nothing will ever draw these bitmaps again.
        bitmapReclaimer.reclaimAll()
        super.onCleared()
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appContext = context.applicationContext
                val resolver = appContext.contentResolver
                val pipeline = ImagePipeline(resolver)
                val typeface = requireNotNull(ResourcesCompat.getFont(appContext, R.font.roboto_bold))
                val renderer = WatermarkRenderer(typeface)
                val saver = MediaStoreStampSaver(resolver)
                val exporter = StampExporter(
                    decode = pipeline::decodeForExport,
                    renderer = renderer,
                    saver = saver,
                )
                StampViewModel(
                    imageSource = pipeline,
                    stampRenderer = renderer,
                    exporter = exporter,
                    dateTimeProvider = SystemDateTimeProvider(),
                )
            }
        }
    }
}
