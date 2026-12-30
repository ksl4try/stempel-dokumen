package com.stempeldokumen.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * Launches the system photo picker (F-02). Abstracted so UI tests can inject a fake that
 * returns a controlled URI or cancels, without touching the real picker.
 */
fun interface PhotoPickerLauncher {
    fun launch()
}

/**
 * Production launcher: `PickVisualMedia` restricted to images. It needs no storage permission,
 * never requests a persistable URI grant, and returns `null` when the user cancels.
 */
@Composable
fun rememberPhotoPickerLauncher(onResult: (Uri?) -> Unit): PhotoPickerLauncher {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = onResult,
    )
    return remember(launcher) {
        PhotoPickerLauncher {
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
}
