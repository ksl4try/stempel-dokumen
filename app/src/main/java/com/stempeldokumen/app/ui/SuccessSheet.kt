package com.stempeldokumen.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.stempeldokumen.app.R
import com.stempeldokumen.app.domain.SavedStamp

/**
 * Non-dismissible success sheet (F-08, T-405). Back, outside taps and swipes never close it;
 * only **Buat Lagi** or **Selesai** do.
 */
@Composable
fun SuccessSheet(
    saved: SavedStamp,
    onAgain: () -> Unit,
    onDone: () -> Unit,
) {
    Dialog(
        onDismissRequest = { /* intentionally ignored: sheet is non-dismissible */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .testTag(UiTags.SUCCESS_SHEET),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check_circle),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.success_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics {
                            heading()
                            liveRegion = LiveRegionMode.Assertive
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.success_location),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.success_file_name, saved.displayName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag(UiTags.SUCCESS_FILE_NAME),
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = onAgain,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag(UiTags.SUCCESS_AGAIN),
                    ) {
                        Text(
                            text = stringResource(R.string.success_again),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onDone,
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag(UiTags.SUCCESS_DONE),
                    ) {
                        Text(
                            text = stringResource(R.string.success_done),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}

/** Discard confirmation (F-12, T-406). Safe action **Tetap di Sini** is the dismiss target. */
@Composable
fun DiscardDialog(
    onStay: () -> Unit,
    onDiscard: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onStay,
        modifier = Modifier.testTag(UiTags.DISCARD_DIALOG),
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = stringResource(R.string.discard_title),
                modifier = Modifier.semantics { heading() },
            )
        },
        text = { Text(text = stringResource(R.string.discard_message)) },
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = onDiscard,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(UiTags.DISCARD_LEAVE),
            ) {
                Text(text = stringResource(R.string.discard_leave))
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(
                onClick = onStay,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(UiTags.DISCARD_STAY),
            ) {
                Text(text = stringResource(R.string.discard_stay))
            }
        },
    )
}
