package com.moyan.calligraphy.render

import android.content.Context
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.moyan.calligraphy.engine.GestureAction
import com.moyan.calligraphy.engine.StylusInputSampler
import com.moyan.calligraphy.engine.StylusSample
import com.moyan.calligraphy.engine.ViewportDelta

/**
 * Low-latency 144Hz SurfaceView hosting the Xuan Paper OpenGL ES 3.0 renderer.
 * Calls `requestUnbufferedDispatch(event)` for raw stylus packet delivery on OPPO Pad 2,
 * maps view pixels through zoom/pan into normalized paper coordinates, and supports
 * hover proximity palm rejection + OPPO Pencil barrel key/button events.
 */
class PaperSurfaceView(
    context: Context,
    private val renderer: PaperGLRenderer,
    private val sampler: StylusInputSampler
) : SurfaceView(context), SurfaceHolder.Callback {

    interface StrokeCallback {
        fun onCanvasStrokeBegin(sample: StylusSample)
        fun onCanvasStrokeSamples(samples: List<StylusSample>, predicted: StylusSample?)
        fun onCanvasStrokeEnd(sample: StylusSample)
        fun onCanvasViewportChange(zoom: Float, panX: Float, panY: Float)
        fun onCanvasGestureAction(action: GestureAction)
    }

    var strokeCallback: StrokeCallback? = null
    var targetRefreshHz: Float = 144f

    private var currentZoom: Float = 1f
    private var currentPanX: Float = 0f
    private var currentPanY: Float = 0f

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        holder.addCallback(this)
    }

    fun resetViewport() {
        currentZoom = 1f
        currentPanX = 0f
        currentPanY = 0f
        renderer.setViewport(1f, 0f, 0f)
        strokeCallback?.onCanvasViewportChange(1f, 0f, 0f)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        renderer.attachSurface(holder.surface, width.coerceAtLeast(1), height.coerceAtLeast(1), targetRefreshHz)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        DisplayRefreshController.applySurfaceFrameRate(holder.surface, targetRefreshHz)
        renderer.resizeSurface(holder.surface, width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        renderer.detachSurface(holder.surface)
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        sampler.onHoverEvent(event)
        return super.onHoverEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (sampler.onKeyEvent(event, internalListener)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            // Critical on OPPO Pad 2 / ColorOS: bypass Android input frame-batching
            requestUnbufferedDispatch(event)
            parent?.requestDisallowInterceptTouchEvent(true)
        }
        return sampler.onTouchEvent(event, internalListener) || super.onTouchEvent(event)
    }

    private val internalListener = object : StylusInputSampler.Listener {
        override fun onStrokeBegin(sample: StylusSample) {
            strokeCallback?.onCanvasStrokeBegin(mapViewToCanvas(sample))
        }

        override fun onStrokeSamples(samples: List<StylusSample>, predicted: StylusSample?) {
            val mapped = samples.map { mapViewToCanvas(it) }
            val mappedPred = predicted?.let { mapViewToCanvas(it) }
            strokeCallback?.onCanvasStrokeSamples(mapped, mappedPred)
        }

        override fun onStrokeEnd(finalSample: StylusSample) {
            strokeCallback?.onCanvasStrokeEnd(mapViewToCanvas(finalSample))
        }

        override fun onViewportTransform(delta: ViewportDelta) {
            val viewW = width.coerceAtLeast(1)
            val viewH = height.coerceAtLeast(1)
            val (fitX, fitY) = PaperViewportMath.computeAspectFitScale(
                viewW, viewH, renderer.canvasWidth, renderer.canvasHeight
            )
            val nextZoom = (currentZoom * delta.scaleFactor).coerceIn(0.85f, 4.0f)
            // Convert view-space pan delta into aspect-consistent paper-UV offset
            val dxUv = ((delta.panDx / viewW.toFloat()) * fitX) / nextZoom
            val dyUv = ((-delta.panDy / viewH.toFloat()) * fitY) / nextZoom
            currentZoom = nextZoom
            currentPanX = (currentPanX + dxUv).coerceIn(-0.65f, 0.65f)
            currentPanY = (currentPanY + dyUv).coerceIn(-0.65f, 0.65f)
            renderer.setViewport(currentZoom, currentPanX, currentPanY)
            strokeCallback?.onCanvasViewportChange(currentZoom, currentPanX, currentPanY)
        }

        override fun onGestureAction(action: GestureAction) {
            strokeCallback?.onCanvasGestureAction(action)
        }
    }

    private fun mapViewToCanvas(sample: StylusSample): StylusSample {
        val viewW = width.coerceAtLeast(1)
        val viewH = height.coerceAtLeast(1)
        val (fitX, _) = PaperViewportMath.computeAspectFitScale(
            viewW, viewH, renderer.canvasWidth, renderer.canvasHeight
        )
        val (canvasX, canvasY) = PaperViewportMath.viewToCanvas(
            viewX = sample.x,
            viewY = sample.y,
            viewWidth = viewW,
            viewHeight = viewH,
            canvasWidth = renderer.canvasWidth,
            canvasHeight = renderer.canvasHeight,
            zoom = currentZoom,
            panX = currentPanX,
            panY = currentPanY
        )
        val speedScaled = sample.velocityPxPerSec * (renderer.canvasWidth.toFloat() * fitX / viewW.toFloat()) / currentZoom

        return sample.copy(
            x = canvasX,
            y = canvasY,
            velocityPxPerSec = speedScaled
        )
    }
}
