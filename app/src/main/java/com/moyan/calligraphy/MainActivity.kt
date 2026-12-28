package com.moyan.calligraphy

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.moyan.calligraphy.render.DisplayRefreshController
import com.moyan.calligraphy.ui.MoYanDeskScreen
import com.moyan.calligraphy.ui.StudioViewModel
import com.moyan.calligraphy.ui.theme.MoYanTheme

/**
 * Main entry point for 墨研 (MoYan) calligraphy studio.
 * Locks OPPO Pad 2 to its maximum 144Hz display mode and enables immersive full-screen desk mode.
 */
class MainActivity : ComponentActivity() {

    private val studioViewModel: StudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Immersive full-screen top-down calligraphy desk (edge-to-edge)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        // Lock highest available refresh mode (144Hz on OPPO Pad 2)
        val refreshInfo = DisplayRefreshController.lockHighRefreshRate(this)
        studioViewModel.updateDisplayRefreshInfo(refreshInfo)

        setContent {
            MoYanTheme {
                MoYanDeskScreen(viewModel = studioViewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val refreshInfo = DisplayRefreshController.lockHighRefreshRate(this)
        studioViewModel.updateDisplayRefreshInfo(refreshInfo)
    }
}
