package com.moyan.calligraphy

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.moyan.calligraphy.render.DisplayRefreshController
import com.moyan.calligraphy.ui.DevicePostureClassifier
import com.moyan.calligraphy.ui.MoYanDeskScreen
import com.moyan.calligraphy.ui.StudioViewModel
import com.moyan.calligraphy.ui.theme.MoYanTheme
import kotlinx.coroutines.launch

/**
 * Main entry point for 墨研 (MoYan) calligraphy studio.
 * Adapts seamlessly across regular phones, OPPO Find N5 (folded cover screen, unfolded
 * inner square display, tabletop & book FlexForm postures), and tablets (OPPO Pad 2 144Hz).
 */
class MainActivity : ComponentActivity() {

    private val studioViewModel: StudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        applyImmersiveSystemBars()
        refreshDisplayMode()

        // Observe live hardware foldable hinge/posture changes (e.g. OPPO Find N5 fold/unfold)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                DevicePostureClassifier.observeFoldPosture(this@MainActivity).collect { posture ->
                    studioViewModel.updateFoldPosture(posture)
                    refreshDisplayMode()
                }
            }
        }

        setContent {
            MoYanTheme {
                MoYanDeskScreen(viewModel = studioViewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveSystemBars()
        refreshDisplayMode()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Immediately clear stale foldable posture if device folded down to cover screen (<540dp)
        if (newConfig.smallestScreenWidthDp < 540) {
            studioViewModel.updateFoldPosture(com.moyan.calligraphy.ui.FoldPostureInfo(hasFoldingFeature = false))
        }
        // Re-lock highest refresh rate when switching screens (e.g. Find N5 outer <-> inner display)
        refreshDisplayMode()
    }

    private fun refreshDisplayMode() {
        val refreshInfo = DisplayRefreshController.lockHighRefreshRate(this)
        studioViewModel.updateDisplayRefreshInfo(refreshInfo)
    }

    private fun applyImmersiveSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}
