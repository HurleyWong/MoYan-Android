package com.moyan.calligraphy

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.moyan.calligraphy.render.DisplayRefreshController
import com.moyan.calligraphy.ui.DevicePostureClassifier
import com.moyan.calligraphy.ui.FoldPostureInfo
import com.moyan.calligraphy.ui.MoYanDeskScreen
import com.moyan.calligraphy.ui.StudioViewModel
import com.moyan.calligraphy.ui.theme.IsOpenDark
import com.moyan.calligraphy.ui.theme.MoYanTheme
import kotlinx.coroutines.launch

/**
 * Main entry point for 墨研 (MoYan) calligraphy studio.
 * Styled with OpenUI adaptive light/dark theme and tailored across regular phones,
 * OPPO Find N5 (folded, unfolded, tabletop & book postures), and OPPO Pad 2 (144Hz).
 */
class MainActivity : ComponentActivity() {

    private val studioViewModel: StudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        applyImmersiveSystemBars(isLightAppearance = false)
        refreshDisplayMode()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                DevicePostureClassifier.observeFoldPosture(this@MainActivity).collect { posture ->
                    studioViewModel.updateFoldPosture(posture)
                    refreshDisplayMode()
                }
            }
        }

        setContent {
            val config by studioViewModel.deskConfig.collectAsState()
            MoYanTheme(themeMode = config.themeMode) {
                val dark = IsOpenDark
                LaunchedEffect(dark) {
                    applyImmersiveSystemBars(isLightAppearance = !dark)
                }
                MoYanDeskScreen(viewModel = studioViewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshDisplayMode()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (newConfig.smallestScreenWidthDp < 540) {
            studioViewModel.updateFoldPosture(FoldPostureInfo(hasFoldingFeature = false))
        }
        refreshDisplayMode()
    }

    private fun refreshDisplayMode() {
        val refreshInfo = DisplayRefreshController.lockHighRefreshRate(this)
        studioViewModel.updateDisplayRefreshInfo(refreshInfo)
    }

    private fun applyImmersiveSystemBars(isLightAppearance: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = isLightAppearance
        controller.isAppearanceLightNavigationBars = isLightAppearance
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }
}
