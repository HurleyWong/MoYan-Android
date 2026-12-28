package com.moyan.calligraphy.render

import android.app.Activity
import android.os.Build
import android.view.Display
import android.view.Surface
import android.view.Window
import kotlin.math.roundToInt

data class DisplayRefreshInfo(
    val activeHz: Float,
    val maxSupportedHz: Float,
    val widthPx: Int,
    val heightPx: Int,
    val isHighRefreshLocked: Boolean,
    val deviceModel: String = Build.MODEL ?: "Android"
)

/**
 * Hardware refresh-rate controller tuned for OPPO Pad 2 (144Hz 2800x2000 7:5 LTPO/LCD panel):
 * - Selects the highest refresh Display.Mode matching current physical resolution
 * - Configures Surface.setFrameRate(144f, FIXED_SOURCE) to prevent ColorOS 60Hz fallback
 * - Enables touch frame-rate boost on Android 15+ (API 35)
 */
object DisplayRefreshController {

    fun lockHighRefreshRate(activity: Activity): DisplayRefreshInfo {
        val window = activity.window
        val display: Display? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.display
        } else {
            @Suppress("DEPRECATION")
            activity.windowManager.defaultDisplay
        }

        if (display == null) {
            return DisplayRefreshInfo(60f, 60f, 2800, 2000, false)
        }

        val currentMode = display.mode
        val sameResModes = display.supportedModes.filter {
            it.physicalWidth == currentMode.physicalWidth &&
                it.physicalHeight == currentMode.physicalHeight
        }
        val bestMode = sameResModes.maxByOrNull { it.refreshRate } ?: currentMode

        val params = window.attributes
        params.preferredDisplayModeId = bestMode.modeId
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.preferredRefreshRate = bestMode.refreshRate
        }
        window.attributes = params

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            enableTouchBoostApi35(window)
        }

        return DisplayRefreshInfo(
            activeHz = bestMode.refreshRate,
            maxSupportedHz = bestMode.refreshRate,
            widthPx = bestMode.physicalWidth,
            heightPx = bestMode.physicalHeight,
            isHighRefreshLocked = bestMode.refreshRate >= 119f,
            deviceModel = Build.MODEL ?: "Android"
        )
    }

    private fun enableTouchBoostApi35(window: Window) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            window.setFrameRateBoostOnTouchEnabled(true)
            window.setFrameRatePowerSavingsBalanced(false)
        }
    }

    fun applySurfaceFrameRate(surface: Surface?, targetHz: Float = 144f) {
        if (surface == null || !surface.isValid) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            surface.setFrameRate(
                targetHz,
                Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                Surface.CHANGE_FRAME_RATE_ALWAYS
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            surface.setFrameRate(
                targetHz,
                Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE
            )
        }
    }

    fun formatRefreshBadge(info: DisplayRefreshInfo): String {
        return "${info.activeHz.roundToInt()}Hz · ${info.widthPx}×${info.heightPx}"
    }
}
