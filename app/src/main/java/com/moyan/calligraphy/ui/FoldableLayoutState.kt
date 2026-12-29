package com.moyan.calligraphy.ui

import android.app.Activity
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import com.moyan.calligraphy.model.PaperFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class DeskFormFactor(val label: String) {
    PHONE_PORTRAIT("手机竖屏 / 折叠外屏"),
    PHONE_LANDSCAPE("手机横屏"),
    FOLDABLE_UNFOLDED("折叠屏展开态"),
    FOLDABLE_TABLETOP("折叠悬停态"),
    FOLDABLE_BOOK("折叠书本态"),
    TABLET_WIDE("平板横屏")
}

data class FoldPostureInfo(
    val hasFoldingFeature: Boolean = false,
    val isHalfOpened: Boolean = false,
    val isSeparating: Boolean = false,
    val isHorizontalHinge: Boolean = false,
    val hingeThicknessPx: Int = 0,
    /** Normalized split fraction [0.3..0.7] along primary axis when half-opened */
    val hingeCenterFraction: Float = 0.5f
)

data class AdaptiveDeskLayout(
    val formFactor: DeskFormFactor,
    val widthDp: Int,
    val heightDp: Int,
    val posture: FoldPostureInfo = FoldPostureInfo()
) {
    val isCompactPhone: Boolean
        get() = formFactor == DeskFormFactor.PHONE_PORTRAIT || formFactor == DeskFormFactor.PHONE_LANDSCAPE

    val usesBottomDock: Boolean
        get() = formFactor == DeskFormFactor.PHONE_PORTRAIT || formFactor == DeskFormFactor.FOLDABLE_TABLETOP

    val recommendedPaperFormat: PaperFormat
        get() = when (formFactor) {
            DeskFormFactor.PHONE_PORTRAIT -> PaperFormat.PORTRAIT_5_7
            DeskFormFactor.FOLDABLE_UNFOLDED,
            DeskFormFactor.FOLDABLE_TABLETOP,
            DeskFormFactor.FOLDABLE_BOOK -> PaperFormat.SQUARE_DOUFANG
            DeskFormFactor.PHONE_LANDSCAPE,
            DeskFormFactor.TABLET_WIDE -> PaperFormat.LANDSCAPE_7_5
        }
}

/**
 * Pure, unit-testable adaptive layout classifier supporting:
 * - Standard Android phones (portrait & landscape)
 * - OPPO Find N5 folded cover screen (~20.7:9 portrait/landscape)
 * - OPPO Find N5 unfolded inner display (~8.12" near-square flat, tabletop, and book postures)
 * - OPPO Pad 2 (7:5 wide landscape tablet)
 */
object DevicePostureClassifier {

    fun classify(
        widthDp: Int,
        heightDp: Int,
        posture: FoldPostureInfo = FoldPostureInfo()
    ): AdaptiveDeskLayout {
        val safeW = widthDp.coerceAtLeast(1)
        val safeH = heightDp.coerceAtLeast(1)
        val minDim = minOf(safeW, safeH)
        val aspect = safeW.toFloat() / safeH.toFloat()

        // Guard against stale FoldingFeature frames emitted briefly when folding down to cover screen!
        val isPhysicallyUnfolded = posture.hasFoldingFeature && minDim >= 540

        val formFactor = when {
            // 1. Hardware half-opened foldable postures (OPPO Find N5 FlexForm / Tabletop / Book)
            isPhysicallyUnfolded && posture.isHalfOpened && posture.isHorizontalHinge -> {
                DeskFormFactor.FOLDABLE_TABLETOP
            }
            isPhysicallyUnfolded && posture.isHalfOpened && !posture.isHorizontalHinge -> {
                DeskFormFactor.FOLDABLE_BOOK
            }
            // 2. Hardware flat unfolded foldable (OPPO Find N5 inner screen FLAT)
            isPhysicallyUnfolded -> {
                DeskFormFactor.FOLDABLE_UNFOLDED
            }
            // 3. Regular phone portrait or Find N5 folded cover screen portrait
            safeW < 600 && safeH >= safeW -> {
                DeskFormFactor.PHONE_PORTRAIT
            }
            // 4. Regular phone landscape or Find N5 cover screen rotated sideways
            safeH < 500 && safeW > safeH -> {
                DeskFormFactor.PHONE_LANDSCAPE
            }
            // 5. Fallback unfolded near-square foldable detection (Find N5 / Z Fold ~600..880dp square)
            safeW in 600..880 && safeH >= 580 && aspect in 0.72f..1.32f -> {
                DeskFormFactor.FOLDABLE_UNFOLDED
            }
            // 6. Wide tablets (OPPO Pad 2 7:5 landscape, etc.)
            else -> {
                DeskFormFactor.TABLET_WIDE
            }
        }

        return AdaptiveDeskLayout(
            formFactor = formFactor,
            widthDp = safeW,
            heightDp = safeH,
            posture = if (isPhysicallyUnfolded) posture else FoldPostureInfo(hasFoldingFeature = false)
        )
    }

    /**
     * Observes real-time Jetpack WindowManager [FoldingFeature] changes on foldable devices
     * (such as OPPO Find N5 folding/unfolding or entering FlexForm tabletop posture).
     */
    fun observeFoldPosture(activity: Activity): Flow<FoldPostureInfo> {
        return WindowInfoTracker.getOrCreate(activity)
            .windowLayoutInfo(activity)
            .map { layoutInfo ->
                val fold = layoutInfo.displayFeatures
                    .filterIsInstance<FoldingFeature>()
                    .firstOrNull()

                if (fold == null) {
                    FoldPostureInfo(hasFoldingFeature = false)
                } else {
                    val metrics = activity.resources.displayMetrics
                    val isHorizontal = fold.orientation == FoldingFeature.Orientation.HORIZONTAL
                    val bounds = fold.bounds
                    val centerFrac = if (isHorizontal) {
                        ((bounds.top + bounds.bottom) * 0.5f / metrics.heightPixels.coerceAtLeast(1))
                            .coerceIn(0.32f, 0.68f)
                    } else {
                        ((bounds.left + bounds.right) * 0.5f / metrics.widthPixels.coerceAtLeast(1))
                            .coerceIn(0.32f, 0.68f)
                    }
                    val thickness = if (isHorizontal) bounds.height() else bounds.width()
                    FoldPostureInfo(
                        hasFoldingFeature = true,
                        isHalfOpened = fold.state == FoldingFeature.State.HALF_OPENED,
                        isSeparating = fold.isSeparating,
                        isHorizontalHinge = isHorizontal,
                        hingeThicknessPx = thickness,
                        hingeCenterFraction = centerFrac
                    )
                }
            }
    }
}
