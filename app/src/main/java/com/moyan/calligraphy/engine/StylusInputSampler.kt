package com.moyan.calligraphy.engine

import android.view.KeyEvent
import android.view.MotionEvent
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Normalized stylus / pointer sample extracted from MotionEvent (including historical events).
 */
data class StylusSample(
    val x: Float,
    val y: Float,
    /** Normalized pressure [0..1] calibrated for 4096-level OPPO Pencil */
    val pressure: Float,
    /** Tilt angle in radians [0 = perpendicular .. PI/2 = flat] */
    val tilt: Float,
    /** Azimuth orientation in radians [-PI .. PI] */
    val orientation: Float,
    val timestampMs: Long,
    val velocityPxPerSec: Float,
    val isStylus: Boolean,
    val isPredicted: Boolean = false
)

enum class GestureAction {
    UNDO,
    REDO,
    CYCLE_BRUSH,
    TOGGLE_ERASER
}

data class ViewportDelta(
    val scaleFactor: Float,
    val panDx: Float,
    val panDy: Float,
    val focusX: Float,
    val focusY: Float
)

/**
 * Input pipeline specialized for OPPO Pad 2 (144Hz touch panel) + OPPO Pencil (4096-level
 * pressure, tilt/orientation, barrel double-tap / stylus button):
 * - Extracts full MotionEvent historical batches (`getHistorical*`)
 * - Applies calibrated 4096-level pressure S-curve & synthetic velocity/dwell fallback for finger
 * - Enforces palm rejection (tool-type arbitration + contact patch filter + stylus cooldown)
 * - Dispatches 2-finger pinch/pan, 2-finger tap Undo, 3-finger tap Redo
 * - Generates 1-frame velocity-damped predicted sample for ultra-low-latency live stroke rendering
 */
class StylusInputSampler(
    private val pressureGamma: Float = 0.82f,
    private val palmRejectionCooldownMs: Long = 420L,
    private val palmTouchMajorThresholdDp: Float = 36f
) {
    /** Updated from DisplayMetrics.density so palm threshold & finger speed feel consistent across phones and tablets */
    var screenDensity: Float = 3f
    interface Listener {
        fun onStrokeBegin(sample: StylusSample)
        fun onStrokeSamples(samples: List<StylusSample>, predicted: StylusSample?)
        fun onStrokeEnd(finalSample: StylusSample)
        fun onViewportTransform(delta: ViewportDelta)
        fun onGestureAction(action: GestureAction)
    }

    var stylusOnlyMode: Boolean = false
    var smoothingFactor: Float = 0.28f
    var enableMotionPrediction: Boolean = true

    private var activePointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var lastStylusSeenMs: Long = 0L
    private var lastSample: StylusSample? = null
    private var prevVelocityX: Float = 0f
    private var prevVelocityY: Float = 0f
    private var syntheticDwellPressure: Float = 0.35f

    // Multi-touch gesture tracking (pinch/pan + 2-finger Undo / 3-finger Redo)
    private var multiTouchActive: Boolean = false
    private var maxFingerCountInGesture: Int = 0
    private var multiTouchDownTimeMs: Long = 0L
    private var multiTouchStartFocusX: Float = 0f
    private var multiTouchStartFocusY: Float = 0f
    private var prevFocusX: Float = 0f
    private var prevFocusY: Float = 0f
    private var prevSpan: Float = 0f

    // OPPO Pencil button / double-tap tracking
    private var lastButtonPressMs: Long = 0L

    /**
     * Call from View.onHoverEvent to refresh stylus proximity timestamp for proactive palm rejection.
     */
    fun onHoverEvent(event: MotionEvent) {
        if (event.pointerCount > 0 && isStylusTool(event.getToolType(0))) {
            lastStylusSeenMs = event.eventTime
        }
    }

    /**
     * Handles hardware stylus barrel key events (OPPO Pencil double-tap / button fallback).
     */
    fun onKeyEvent(event: KeyEvent, listener: Listener): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount > 0) return false
        return when (event.keyCode) {
            KeyEvent.KEYCODE_STYLUS_BUTTON_PRIMARY,
            KeyEvent.KEYCODE_STYLUS_BUTTON_TAIL -> {
                listener.onGestureAction(GestureAction.CYCLE_BRUSH)
                true
            }
            KeyEvent.KEYCODE_STYLUS_BUTTON_SECONDARY -> {
                listener.onGestureAction(GestureAction.TOGGLE_ERASER)
                true
            }
            else -> false
        }
    }

    /**
     * Primary entry point wired to View.onTouchEvent.
     * Note: Caller should also invoke `view.requestUnbufferedDispatch(event)` on ACTION_DOWN
     * so ColorOS delivers raw 144Hz/240Hz touch packets without frame-aligned batching delay.
     */
    fun onTouchEvent(event: MotionEvent, listener: Listener): Boolean {
        val nowMs = event.eventTime
        val action = event.actionMasked

        // 1. Handle OPPO Pencil barrel / button press (API 23+ ACTION_BUTTON_PRESS or buttonState)
        if (action == MotionEvent.ACTION_BUTTON_PRESS) {
            val btn = event.actionButton
            if (btn == MotionEvent.BUTTON_STYLUS_PRIMARY) {
                listener.onGestureAction(GestureAction.CYCLE_BRUSH)
                return true
            } else if (btn == MotionEvent.BUTTON_STYLUS_SECONDARY) {
                listener.onGestureAction(GestureAction.TOGGLE_ERASER)
                return true
            }
        }
        if ((event.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY) != 0 &&
            nowMs - lastButtonPressMs > 300L
        ) {
            lastButtonPressMs = nowMs
            listener.onGestureAction(GestureAction.CYCLE_BRUSH)
        }

        // Track stylus presence across all active pointers
        var stylusIndex = -1
        for (i in 0 until event.pointerCount) {
            if (isStylusTool(event.getToolType(i))) {
                stylusIndex = i
                lastStylusSeenMs = nowMs
                break
            }
        }

        // 2. Multi-finger viewport / undo-redo gestures (strictly non-stylus fingers)
        if (stylusIndex == -1 && event.pointerCount >= 2) {
            if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                // Cancel accidental single-finger stroke that turned into 2-finger pinch/tap
                lastSample?.let { listener.onStrokeEnd(it) }
                resetStrokeTracking()
            }
            handleMultiTouch(event, listener)
            return true
        } else if (multiTouchActive) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                finishMultiTouch(event, listener)
            }
            return true
        }

        // 3. Single-pointer calligraphy input with palm rejection
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                val idx = if (stylusIndex >= 0) stylusIndex else 0
                val toolType = event.getToolType(idx)
                val isStylus = isStylusTool(toolType)

                if (!isStylus && shouldRejectAsPalm(event, idx, nowMs)) {
                    return true
                }

                activePointerId = event.getPointerId(idx)
                syntheticDwellPressure = 0.28f
                prevVelocityX = 0f
                prevVelocityY = 0f

                val first = buildSample(
                    x = event.getX(idx),
                    y = event.getY(idx),
                    rawPressure = event.getPressure(idx),
                    rawTilt = event.getAxisValue(MotionEvent.AXIS_TILT, idx),
                    rawOrientation = event.getAxisValue(MotionEvent.AXIS_ORIENTATION, idx),
                    timeMs = nowMs,
                    isStylus = isStylus,
                    previous = null
                )
                lastSample = first
                listener.onStrokeBegin(first)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val idx = event.findPointerIndex(activePointerId)
                if (idx < 0) return false
                val isStylus = isStylusTool(event.getToolType(idx))
                if (!isStylus && shouldRejectAsPalm(event, idx, nowMs)) {
                    lastSample?.let { listener.onStrokeEnd(it) }
                    resetStrokeTracking()
                    return true
                }

                val historySize = event.historySize
                val batch = ArrayList<StylusSample>(historySize + 1)
                var prev = lastSample

                for (h in 0 until historySize) {
                    val sample = buildSample(
                        x = event.getHistoricalX(idx, h),
                        y = event.getHistoricalY(idx, h),
                        rawPressure = event.getHistoricalPressure(idx, h),
                        rawTilt = event.getHistoricalAxisValue(MotionEvent.AXIS_TILT, idx, h),
                        rawOrientation = event.getHistoricalAxisValue(MotionEvent.AXIS_ORIENTATION, idx, h),
                        timeMs = event.getHistoricalEventTime(h),
                        isStylus = isStylus,
                        previous = prev
                    )
                    batch.add(sample)
                    prev = sample
                }

                val current = buildSample(
                    x = event.getX(idx),
                    y = event.getY(idx),
                    rawPressure = event.getPressure(idx),
                    rawTilt = event.getAxisValue(MotionEvent.AXIS_TILT, idx),
                    rawOrientation = event.getAxisValue(MotionEvent.AXIS_ORIENTATION, idx),
                    timeMs = nowMs,
                    isStylus = isStylus,
                    previous = prev
                )
                batch.add(current)
                lastSample = current

                val predicted = if (enableMotionPrediction) predictNextFrame(current) else null
                listener.onStrokeSamples(batch, predicted)
                return true
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                val idx = event.findPointerIndex(activePointerId).takeIf { it >= 0 } ?: 0
                val isStylus = isStylusTool(event.getToolType(idx))
                val endSample = buildSample(
                    x = event.getX(idx),
                    y = event.getY(idx),
                    rawPressure = if (action == MotionEvent.ACTION_CANCEL) 0f else event.getPressure(idx) * 0.25f,
                    rawTilt = event.getAxisValue(MotionEvent.AXIS_TILT, idx),
                    rawOrientation = event.getAxisValue(MotionEvent.AXIS_ORIENTATION, idx),
                    timeMs = nowMs,
                    isStylus = isStylus,
                    previous = lastSample
                )
                listener.onStrokeEnd(endSample)
                resetStrokeTracking()
                return true
            }
        }
        return false
    }

    private fun shouldRejectAsPalm(event: MotionEvent, idx: Int, nowMs: Long): Boolean {
        if (stylusOnlyMode) return true
        // Reject finger contact within cooldown window after OPPO Pencil hover/touch
        if (lastStylusSeenMs > 0L && (nowMs - lastStylusSeenMs) < palmRejectionCooldownMs) {
            return true
        }
        // Reject broad resting-palm contact patches (density-normalized across phones, foldables, and tablets)
        val major = event.getTouchMajor(idx)
        val palmPx = palmTouchMajorThresholdDp * screenDensity.coerceIn(1.5f, 4.5f)
        if (major > palmPx) {
            return true
        }
        return false
    }

    private fun handleMultiTouch(event: MotionEvent, listener: Listener) {
        val count = event.pointerCount
        var sumX = 0f
        var sumY = 0f
        for (i in 0 until count) {
            sumX += event.getX(i)
            sumY += event.getY(i)
        }
        val focusX = sumX / count
        val focusY = sumY / count

        var spanSum = 0f
        for (i in 0 until count) {
            spanSum += hypot(event.getX(i) - focusX, event.getY(i) - focusY)
        }
        val span = (spanSum / count) * 2f

        if (!multiTouchActive) {
            multiTouchActive = true
            maxFingerCountInGesture = count
            multiTouchDownTimeMs = event.eventTime
            multiTouchStartFocusX = focusX
            multiTouchStartFocusY = focusY
            prevFocusX = focusX
            prevFocusY = focusY
            prevSpan = max(span, 1f)
            return
        }

        maxFingerCountInGesture = max(maxFingerCountInGesture, count)
        if (event.actionMasked == MotionEvent.ACTION_MOVE && count == 2) {
            val scaleFactor = if (prevSpan > 24f && span > 24f) {
                (span / prevSpan).coerceIn(0.85f, 1.18f)
            } else {
                1f
            }
            val panDx = focusX - prevFocusX
            val panDy = focusY - prevFocusY
            if (abs(scaleFactor - 1f) > 0.002f || hypot(panDx, panDy) > 0.8f) {
                listener.onViewportTransform(
                    ViewportDelta(
                        scaleFactor = scaleFactor,
                        panDx = panDx,
                        panDy = panDy,
                        focusX = focusX,
                        focusY = focusY
                    )
                )
            }
        }
        prevFocusX = focusX
        prevFocusY = focusY
        if (span > 1f) prevSpan = span
    }

    private fun finishMultiTouch(event: MotionEvent, listener: Listener) {
        val elapsedMs = event.eventTime - multiTouchDownTimeMs
        val driftPx = hypot(prevFocusX - multiTouchStartFocusX, prevFocusY - multiTouchStartFocusY)
        if (elapsedMs in 20L..280L && driftPx < 36f) {
            when (maxFingerCountInGesture) {
                2 -> listener.onGestureAction(GestureAction.UNDO)
                3 -> listener.onGestureAction(GestureAction.REDO)
            }
        }
        multiTouchActive = false
        maxFingerCountInGesture = 0
    }

    private fun buildSample(
        x: Float,
        y: Float,
        rawPressure: Float,
        rawTilt: Float,
        rawOrientation: Float,
        timeMs: Long,
        isStylus: Boolean,
        previous: StylusSample?
    ): StylusSample {
        // Light exponential smoothing suppresses sub-pixel sensor jitter while preserving crisp turns
        val sx: Float
        val sy: Float
        if (previous != null) {
            val alpha = (1f - smoothingFactor).coerceIn(0.25f, 1f)
            sx = previous.x + (x - previous.x) * alpha
            sy = previous.y + (y - previous.y) * alpha
        } else {
            sx = x
            sy = y
        }

        val dtSec = if (previous != null) {
            max(0.001f, (timeMs - previous.timestampMs) / 1000f)
        } else {
            0.007f
        }
        val dx = if (previous != null) sx - previous.x else 0f
        val dy = if (previous != null) sy - previous.y else 0f
        val speed = hypot(dx, dy) / dtSec

        // Update exponential velocity estimator for motion prediction
        val vx = dx / dtSec
        val vy = dy / dtSec
        prevVelocityX = prevVelocityX * 0.45f + vx * 0.55f
        prevVelocityY = prevVelocityY * 0.45f + vy * 0.55f

        val normalizedPressure = if (isStylus) {
            normalizeStylusPressure(rawPressure)
        } else {
            synthesizeFingerPressure(speed, dtSec)
        }

        val clampedTilt = if (isStylus) rawTilt.coerceIn(0f, (PI * 0.48).toFloat()) else 0.14f
        val orientation = if (isStylus) rawOrientation else 0f

        return StylusSample(
            x = sx,
            y = sy,
            pressure = normalizedPressure,
            tilt = clampedTilt,
            orientation = orientation,
            timestampMs = timeMs,
            velocityPxPerSec = speed,
            isStylus = isStylus,
            isPredicted = false
        )
    }

    /**
     * Calibrated 4096-level OPPO Pencil pressure curve:
     * removes micro-contact floor noise, boosts delicate light-stroke control (提笔),
     * and smoothly saturates on heavy press (按笔).
     */
    internal fun normalizeStylusPressure(raw: Float): Float {
        val floored = ((raw - 0.012f) / 0.988f).coerceIn(0f, 1f)
        val gammaMapped = floored.pow(pressureGamma)
        // Mild S-curve blend for natural calligraphy tactile resistance
        val smoothStep = gammaMapped * gammaMapped * (3f - 2f * gammaMapped)
        return (gammaMapped * 0.72f + smoothStep * 0.28f).coerceIn(0.03f, 1f)
    }

    /**
     * Non-stylus fallback matching hanmo.oooo.so: pausing/pressing slowly deepens pressure,
     * while rapid sweeps lift the brush for natural taper and flying-white.
     */
    private fun synthesizeFingerPressure(speedPxPerSec: Float, dtSec: Float): Float {
        val target = when {
            speedPxPerSec < 75f -> 0.72f
            speedPxPerSec < 420f -> 0.48f - (speedPxPerSec - 75f) / 1150f
            else -> (0.24f - (speedPxPerSec - 420f) / 5200f).coerceAtLeast(0.10f)
        }
        val blend = min(1f, dtSec * 12f)
        syntheticDwellPressure += (target - syntheticDwellPressure) * blend
        return syntheticDwellPressure.coerceIn(0.10f, 0.84f)
    }

    /**
     * 1-frame velocity-damped forward motion predictor for 144Hz display (~7ms lookahead).
     * Clamped strictly to avoid corner overshoot during rapid 折锋 turns.
     */
    private fun predictNextFrame(current: StylusSample): StylusSample? {
        val speed = hypot(prevVelocityX, prevVelocityY)
        if (speed < 55f) return null
        val lookaheadSec = 0.0068f // ~1 frame at 144Hz
        val predDx = (prevVelocityX * lookaheadSec).coerceIn(-12f, 12f)
        val predDy = (prevVelocityY * lookaheadSec).coerceIn(-12f, 12f)
        return current.copy(
            x = current.x + predDx,
            y = current.y + predDy,
            timestampMs = current.timestampMs + 7L,
            isPredicted = true
        )
    }

    private fun isStylusTool(toolType: Int): Boolean {
        return toolType == MotionEvent.TOOL_TYPE_STYLUS || toolType == MotionEvent.TOOL_TYPE_ERASER
    }

    private fun resetStrokeTracking() {
        activePointerId = MotionEvent.INVALID_POINTER_ID
        lastSample = null
        prevVelocityX = 0f
        prevVelocityY = 0f
    }

    companion object {
        fun tiltToLeanVector(tilt: Float, orientation: Float): Pair<Float, Float> {
            val leanMag = sin(tilt.toDouble()).toFloat().coerceIn(0f, 1f)
            return Pair(
                cos(orientation.toDouble()).toFloat() * leanMag,
                sin(orientation.toDouble()).toFloat() * leanMag
            )
        }
    }
}
