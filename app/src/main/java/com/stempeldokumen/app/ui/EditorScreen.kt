package com.stempeldokumen.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stempeldokumen.app.R
import com.stempeldokumen.app.imaging.PreviewRenderState

/** Dark neutral backdrop so photos of any brightness are framed consistently in light and dark themes. */
private val PreviewBackground = Color(0xFF101614)

/**
 * Editor (F-03, F-04, F-05, F-10; T-404): WYSIWYG preview pane plus the two validated fields,
 * read-only date, **Ganti Foto** and **Simpan Hasil**. Portrait stacks and scrolls; landscape
 * shows preview and form side by side, with the form scrolling independently.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    state: StampUiState,
    onBack: () -> Unit,
    onChangePhoto: () -> Unit,
    onPurposeChange: (String) -> Unit,
    onRecipientChange: (String) -> Unit,
    onPurposeFocusLost: () -> Unit,
    onRecipientFocusLost: () -> Unit,
    onSave: () -> Unit,
    onRetrySave: () -> Unit,
    onRetryPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.editor_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        enabled = !state.isSaving,
                        modifier = Modifier.testTag(UiTags.EDITOR_BACK),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
        ) {
            val sideBySide = maxWidth > maxHeight && maxWidth >= 600.dp
            if (sideBySide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    PreviewPane(
                        state = state,
                        onRetryPreview = onRetryPreview,
                        modifier = Modifier
                            .weight(1.1f)
                            .fillMaxHeight(),
                    )
                    FormPane(
                        state = state,
                        onPurposeChange = onPurposeChange,
                        onRecipientChange = onRecipientChange,
                        onPurposeFocusLost = onPurposeFocusLost,
                        onRecipientFocusLost = onRecipientFocusLost,
                        onChangePhoto = onChangePhoto,
                        onSave = onSave,
                        onRetrySave = onRetrySave,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                ) {
                    Spacer(Modifier.height(8.dp))
                    PreviewPane(
                        state = state,
                        onRetryPreview = onRetryPreview,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp, max = 360.dp)
                            .aspectRatio(4f / 3f),
                    )
                    Spacer(Modifier.height(16.dp))
                    FormPane(
                        state = state,
                        onPurposeChange = onPurposeChange,
                        onRecipientChange = onRecipientChange,
                        onPurposeFocusLost = onPurposeFocusLost,
                        onRecipientFocusLost = onRecipientFocusLost,
                        onChangePhoto = onChangePhoto,
                        onSave = onSave,
                        onRetrySave = onRetrySave,
                    )
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- Preview pane

@Composable
private fun PreviewPane(
    state: StampUiState,
    onRetryPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    Surface(
        modifier = modifier.testTag(UiTags.EDITOR_PREVIEW),
        shape = shape,
        color = PreviewBackground,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape),
            contentAlignment = Alignment.Center,
        ) {
            val preview = state.previewState
            val imageBitmap: ImageBitmap? = when (preview) {
                is PreviewRenderState.Ready -> preview.bitmap.asImageBitmap()
                is PreviewRenderState.Rendering -> (preview.previous ?: state.basePreview)?.asImageBitmap()
                else -> state.basePreview?.asImageBitmap()
            }
            val imageDescription = if (preview is PreviewRenderState.Ready) {
                stringResource(R.string.preview_content_description)
            } else {
                stringResource(R.string.photo_content_description)
            }
            if (imageBitmap != null) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = imageDescription,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(UiTags.EDITOR_PREVIEW_IMAGE),
                )
            } else if (preview !is PreviewRenderState.Error && !state.isDecodingPhoto) {
                Icon(
                    painter = painterResource(R.drawable.ic_photo),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(48.dp),
                )
            }
            PreviewOverlay(state = state, onRetryPreview = onRetryPreview)
        }
    }
}

@Composable
private fun BoxScope.PreviewOverlay(
    state: StampUiState,
    onRetryPreview: () -> Unit,
) {
    val preview = state.previewState
    val loadingPhoto = stringResource(R.string.loading_photo)
    val loadingPreview = stringResource(R.string.loading_preview)
    val hint = stringResource(R.string.preview_hint)

    when {
        state.isDecodingPhoto -> ScrimMessage(text = loadingPhoto, showProgress = true)

        preview is PreviewRenderState.Error -> PreviewErrorCard(onRetryPreview = onRetryPreview)

        preview is PreviewRenderState.Rendering -> {
            if (preview.previous != null) {
                // Old stamped preview stays visible; only a small progress badge signals the update.
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(36.dp)
                        .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                        .testTag(UiTags.EDITOR_PREVIEW_OVERLAY),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(20.dp)
                            .clearAndSetSemantics { contentDescription = loadingPreview },
                        color = Color.White,
                        strokeWidth = 2.dp,
                    )
                }
            } else if (state.fieldsValid) {
                ScrimMessage(text = loadingPreview, showProgress = true)
            } else {
                ScrimMessage(text = hint, showProgress = false)
            }
        }

        preview is PreviewRenderState.Idle -> {
            when {
                state.basePreview != null && state.fieldsValid ->
                    ScrimMessage(text = loadingPreview, showProgress = true)
                state.basePreview != null ->
                    ScrimMessage(text = hint, showProgress = false)
                state.photoUri != null ->
                    ScrimMessage(text = loadingPhoto, showProgress = true)
                else -> Unit
            }
        }

        else -> Unit
    }
}

@Composable
private fun ScrimMessage(text: String, showProgress: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
            .padding(20.dp)
            .testTag(UiTags.EDITOR_PREVIEW_OVERLAY),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (showProgress) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(32.dp)
                        .clearAndSetSemantics { contentDescription = text },
                    color = Color.White,
                    strokeWidth = 3.dp,
                )
                Spacer(Modifier.height(12.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

@Composable
private fun PreviewErrorCard(onRetryPreview: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.padding(16.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(16.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive },
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_error),
                contentDescription = null,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.error_preview),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = onRetryPreview,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(UiTags.EDITOR_RETRY_PREVIEW),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_refresh),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(text = stringResource(R.string.action_retry))
            }
        }
    }
}

// ---------------------------------------------------------------------------- Form pane

@Composable
private fun FormPane(
    state: StampUiState,
    onPurposeChange: (String) -> Unit,
    onRecipientChange: (String) -> Unit,
    onPurposeFocusLost: () -> Unit,
    onRecipientFocusLost: () -> Unit,
    onChangePhoto: () -> Unit,
    onSave: () -> Unit,
    onRetrySave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val recipientFocus = remember { FocusRequester() }
    val savingText = stringResource(R.string.status_saving)

    Column(modifier = modifier.fillMaxWidth()) {
        if (state.photoError == PhotoError.REPLACE) {
            ErrorBanner(
                text = stringResource(R.string.error_decode),
                tag = UiTags.EDITOR_PHOTO_ERROR,
            )
            Spacer(Modifier.height(12.dp))
        }

        StampField(
            value = state.purposeRaw,
            onValueChange = onPurposeChange,
            label = stringResource(R.string.field_purpose_label),
            placeholder = stringResource(R.string.field_purpose_placeholder),
            showEmptyError = state.purposeTouched && state.purposeCanonicalEmpty,
            imeAction = ImeAction.Next,
            onImeAction = { recipientFocus.requestFocus() },
            onFocusLost = onPurposeFocusLost,
            enabled = !state.isSaving,
            tag = UiTags.EDITOR_PURPOSE,
        )
        Spacer(Modifier.height(12.dp))
        StampField(
            value = state.recipientRaw,
            onValueChange = onRecipientChange,
            label = stringResource(R.string.field_recipient_label),
            placeholder = stringResource(R.string.field_recipient_placeholder),
            showEmptyError = state.recipientTouched && state.recipientCanonicalEmpty,
            imeAction = ImeAction.Done,
            onImeAction = {
                // Done only dismisses the keyboard; it never saves (F-03).
                focusManager.clearFocus()
            },
            onFocusLost = onRecipientFocusLost,
            enabled = !state.isSaving,
            tag = UiTags.EDITOR_RECIPIENT,
            modifier = Modifier.focusRequester(recipientFocus),
        )
        Spacer(Modifier.height(16.dp))

        DateRow(dateText = state.dateText)
        Spacer(Modifier.height(16.dp))

        if (state.saveError != null) {
            SaveErrorCard(
                error = state.saveError,
                retryEnabled = !state.isSaving,
                onRetry = onRetrySave,
            )
            Spacer(Modifier.height(12.dp))
        }

        OutlinedButton(
            onClick = onChangePhoto,
            enabled = !state.isSaving && !state.isDecodingPhoto,
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag(UiTags.EDITOR_CHANGE_PHOTO),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_photo),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(text = stringResource(R.string.action_change_photo))
        }
        Spacer(Modifier.height(10.dp))

        Button(
            onClick = onSave,
            enabled = state.canSave,
            shape = RoundedCornerShape(18.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .testTag(UiTags.EDITOR_SAVE),
        ) {
            if (state.isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(20.dp)
                        .clearAndSetSemantics { contentDescription = savingText },
                    strokeWidth = 2.dp,
                    color = LocalContentColor.current,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = savingText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            } else {
                Text(
                    text = stringResource(R.string.action_save),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun StampField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    showEmptyError: Boolean,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    onFocusLost: () -> Unit,
    enabled: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
) {
    var hadFocus by remember { mutableStateOf(false) }
    val supportingDefault = stringResource(R.string.field_supporting)
    val supportingError = stringResource(R.string.field_error_required)
    val counterText = stringResource(R.string.field_counter, value.length)
    val fieldShape = RoundedCornerShape(14.dp)

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .testTag(tag)
            .onFocusChanged { focusState ->
                if (focusState.isFocused) {
                    hadFocus = true
                } else if (hadFocus) {
                    hadFocus = false
                    onFocusLost()
                }
            },
        enabled = enabled,
        label = { Text(text = label) },
        placeholder = { Text(text = placeholder) },
        isError = showEmptyError,
        supportingText = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (showEmptyError) supportingError else supportingDefault,
                    color = if (showEmptyError) MaterialTheme.colorScheme.error else Color.Unspecified,
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            if (showEmptyError) liveRegion = LiveRegionMode.Assertive
                        },
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = counterText,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.semantics { contentDescription = counterText },
                )
            }
        },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Text,
            imeAction = imeAction,
        ),
        keyboardActions = KeyboardActions(
            onNext = { onImeAction() },
            onDone = { onImeAction() },
            onGo = { onImeAction() },
            onSend = { onImeAction() },
        ),
        maxLines = 3,
        shape = fieldShape,
    )
}

@Composable
private fun DateRow(dateText: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .testTag(UiTags.EDITOR_DATE),
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_calendar),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.editor_date_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.editor_date_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ErrorBanner(text: String, tag: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag(tag),
    ) {
        Row(
            modifier = Modifier
                .padding(14.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_error),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SaveErrorCard(
    error: SaveError,
    retryEnabled: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val message = stringResource(
        when (error) {
            SaveError.STORAGE -> R.string.error_save_storage
            SaveError.MEMORY -> R.string.error_save_memory
            SaveError.UNEXPECTED -> R.string.error_save_unexpected
        },
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag(UiTags.EDITOR_SAVE_ERROR),
    ) {
        Column(
            modifier = Modifier
                .padding(start = 14.dp, end = 8.dp, top = 14.dp, bottom = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Assertive },
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    painter = painterResource(R.drawable.ic_error),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = onRetry,
                    enabled = retryEnabled,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(UiTags.EDITOR_RETRY_SAVE),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(text = stringResource(R.string.action_retry))
                }
            }
        }
    }
}
