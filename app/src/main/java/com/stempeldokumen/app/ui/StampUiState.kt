package com.stempeldokumen.app.ui

import android.graphics.Bitmap
import android.net.Uri
import com.stempeldokumen.app.domain.SavedStamp
import com.stempeldokumen.app.domain.StampFields
import com.stempeldokumen.app.domain.StampTextRules
import com.stempeldokumen.app.imaging.PreviewRenderState

enum class StampScreen { HOME, EDITOR }

enum class PhotoError { PICK, REPLACE }

enum class SaveError { STORAGE, MEMORY, UNEXPECTED }

/**
 * In-memory session state. Never persisted (no SavedStateHandle, no disk).
 * Bitmaps are owned by the ViewModel/PreviewRenderController and recycled on reset.
 */
data class StampUiState(
    val screen: StampScreen = StampScreen.HOME,
    val photoUri: Uri? = null,
    val basePreview: Bitmap? = null,
    val previewState: PreviewRenderState = PreviewRenderState.Idle,
    val purposeRaw: String = "",
    val recipientRaw: String = "",
    val purposeTouched: Boolean = false,
    val recipientTouched: Boolean = false,
    val dateText: String = "",
    val isDecodingPhoto: Boolean = false,
    val photoError: PhotoError? = null,
    val isSaving: Boolean = false,
    val saveError: SaveError? = null,
    val savedStamp: SavedStamp? = null,
    val showDiscardDialog: Boolean = false,
    val isPickerOpen: Boolean = false,
    val pendingPickerRequest: Boolean = false,
) {
    val fields: StampFields
        get() = StampTextRules.toFields(purposeRaw, recipientRaw)

    val fieldsValid: Boolean
        get() = fields.isValid

    val purposeCanonicalEmpty: Boolean
        get() = StampTextRules.canonicalize(purposeRaw).isEmpty()

    val recipientCanonicalEmpty: Boolean
        get() = StampTextRules.canonicalize(recipientRaw).isEmpty()

    val canSave: Boolean
        get() = screen == StampScreen.EDITOR &&
            photoUri != null &&
            fieldsValid &&
            !isDecodingPhoto &&
            !isSaving &&
            savedStamp == null &&
            previewState !is PreviewRenderState.Error
}
