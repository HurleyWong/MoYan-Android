package com.moyan.calligraphy.render

import kotlin.math.max

/**
 * Pure aspect-ratio preserving viewport math shared between GLSL display shaders
 * and [PaperSurfaceView] touch coordinate mapping. Guarantees zero stretching across
 * narrow phones (20.7:9), unfolded foldables (Find N5 ~1:1), and tablets (OPPO Pad 2 7:5).
 */
object PaperViewportMath {

    /**
     * Returns `(scaleX, scaleY)` passed as `uAspectFitScale` so that the paper fits
     * cleanly inside any SurfaceView with optional subtle desk padding margin.
     */
    fun computeAspectFitScale(
        surfaceWidth: Int,
        surfaceHeight: Int,
        canvasWidth: Int,
        canvasHeight: Int,
        marginFactor: Float = 1.03f
    ): Pair<Float, Float> {
        val sw = max(1, surfaceWidth).toFloat()
        val sh = max(1, surfaceHeight).toFloat()
        val cw = max(1, canvasWidth).toFloat()
        val ch = max(1, canvasHeight).toFloat()

        val surfaceAspect = sw / sh
        val canvasAspect = cw / ch

        return if (surfaceAspect >= canvasAspect) {
            Pair((surfaceAspect / canvasAspect) * marginFactor, marginFactor)
        } else {
            Pair(marginFactor, (canvasAspect / surfaceAspect) * marginFactor)
        }
    }

    /**
     * Maps view pixel `(viewX, viewY)` into canvas pixel `(canvasX, canvasY)` using
     * the exact same projection as `paper_composite_frag.glsl`.
     */
    fun viewToCanvas(
        viewX: Float,
        viewY: Float,
        viewWidth: Int,
        viewHeight: Int,
        canvasWidth: Int,
        canvasHeight: Int,
        zoom: Float,
        panX: Float,
        panY: Float
    ): Pair<Float, Float> {
        val vw = max(1, viewWidth).toFloat()
        val vh = max(1, viewHeight).toFloat()
        val (sx, sy) = computeAspectFitScale(viewWidth, viewHeight, canvasWidth, canvasHeight)

        val screenUvX = viewX / vw
        val screenUvY = 1f - (viewY / vh) // GL bottom-up UV

        val paperUvX = (screenUvX - 0.5f) * sx / zoom + 0.5f - panX
        val paperUvY = (screenUvY - 0.5f) * sy / zoom + 0.5f - panY

        val canvasX = paperUvX * canvasWidth
        val canvasY = (1f - paperUvY) * canvasHeight
        return Pair(canvasX, canvasY)
    }
}
