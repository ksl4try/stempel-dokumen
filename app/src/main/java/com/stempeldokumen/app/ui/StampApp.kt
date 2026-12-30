package com.stempeldokumen.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Root composable wiring the in-memory [StampViewModel] state machine to the three surfaces:
 * Home, Editor and the non-dismissible success sheet (plus the discard dialog).
 *
 * [picker] is injected so UI tests can substitute a fake; production uses the system Photo Picker.
 */
@Composable
fun StampApp(
    viewModel: StampViewModel,
    picker: PhotoPickerLauncher,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // Runs right after each recomposition is applied: bitmaps retired while producing the state we
    // just applied are no longer part of the composition and can be recycled without racing a draw.
    SideEffect {
        viewModel.onUiStateApplied()
    }

    // "Buat Lagi" resets the session and requests one immediate picker launch.
    LaunchedEffect(state.pendingPickerRequest) {
        if (state.pendingPickerRequest) {
            viewModel.onPickerRequestConsumed()
            if (viewModel.tryBeginPicker()) {
                picker.launch()
            }
        }
    }

    // System back: only intercepted in the editor while the success sheet is not showing.
    // While saving the ViewModel ignores the event (F-12); on Home back exits the app.
    BackHandler(enabled = state.screen == StampScreen.EDITOR && state.savedStamp == null) {
        viewModel.onBackFromEditor()
    }

    when (state.screen) {
        StampScreen.HOME -> HomeScreen(
            photoError = state.photoError,
            onPickPhoto = {
                if (viewModel.tryBeginPicker()) picker.launch()
            },
        )

        StampScreen.EDITOR -> EditorScreen(
            state = state,
            onBack = viewModel::onBackFromEditor,
            onChangePhoto = {
                if (viewModel.tryBeginPicker()) picker.launch()
            },
            onPurposeChange = viewModel::onPurposeChange,
            onRecipientChange = viewModel::onRecipientChange,
            onPurposeFocusLost = viewModel::onPurposeFocusLost,
            onRecipientFocusLost = viewModel::onRecipientFocusLost,
            onSave = viewModel::onSaveClick,
            onRetrySave = viewModel::onRetrySave,
            onRetryPreview = viewModel::onRetryPreview,
        )
    }

    state.savedStamp?.let { saved ->
        SuccessSheet(
            saved = saved,
            onAgain = viewModel::onCreateAnother,
            onDone = viewModel::onDone,
        )
    }

    if (state.showDiscardDialog) {
        DiscardDialog(
            onStay = viewModel::onDiscardStay,
            onDiscard = viewModel::onDiscardLeave,
        )
    }
}
