package com.stempeldokumen.app

import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.stempeldokumen.app.ui.StampApp
import com.stempeldokumen.app.ui.StampViewModel
import com.stempeldokumen.app.ui.rememberPhotoPickerLauncher
import com.stempeldokumen.app.ui.theme.StempelTheme

class MainActivity : ComponentActivity() {

    private val viewModel: StampViewModel by viewModels { StampViewModel.factory(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // F-09 / T-407: block screenshots and recent-apps thumbnails in release builds only.
        // Debug builds stay capturable so QA can collect screenshot evidence; debug is never shipped.
        if (!BuildConfig.DEBUG) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )

        setContent {
            StempelTheme {
                val picker = rememberPhotoPickerLauncher(onResult = viewModel::onPhotoPicked)
                StampApp(viewModel = viewModel, picker = picker)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // F-04: refresh the stamp date and re-render the preview with the newest date.
        viewModel.onResume()
    }
}
