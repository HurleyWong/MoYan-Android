package com.moyan.calligraphy.engine

import com.moyan.calligraphy.model.BrushType
import com.moyan.calligraphy.model.PaperType
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Single physical brush contact footprint along a stroke.
 * Passed to the GPU stamp pass to deposit wet ink & directional bristle strands into wetInkFbo,
 * and assembled into a continuous anti-aliased triangle strip for the zero-latency live layer.
 */
data class BrushFootprint(
    val x: Float,
    val y: Float,
    val radiusMajor: Float,
    val radiusMinor: Float,
    /** Contact ellipse rotation angle in radians (follows dragged tip & side-tip tilt) */
    val angleRad: Float,
    val pigmentDensity: Float,
    val wetness: Float,
    val drySplitFactor: Float,
    val inkShade: Float,
    val strandDensity: Float,
    val arcLengthPx: Float
)

/**
 * Result of advancing a stroke by one input sample:
 * - [stamps]: dense sub-stepped footprints for GPU capillary deposition
 * - [ribbonVertices]: packed 10-float vertices for triangle-strip live foreground stroke
 *   Layout per vertex (stride = 10 floats):
 *   [x, y, uAcross(-1..1), vAlong, pigment, wetness, drySplit, inkShade, strandDensity, radius]
 */
data class StrokeStepGeometry(
    val stamps: List<BrushFootprint>,
    val ribbonVertices: FloatArray
)

/**
 * Physically inspired dragged-tip calligraphy brush engine (笔根牵引笔尖):
 * - Separates stylus root position (笔根) from trailing bristle tip position (笔尖)
 * - Models 中锋 (centered tip), 侧锋 (side tip via AXIS_TILT/ORIENTATION), and 藏锋/顿笔 turn lag
 * - Generates sub-stepped footprints along Catmull-Rom splines (zero kinks at 144Hz cursive speed)
 * - Synthesizes tapered 出锋 exit tail on stroke release
 */
class BrushMeshBuilder {

    // Physical dragged-tip state
    private var tipX: Float = 0f
    private var tipY: Float = 0f
    private var lastRootX: Float = 0f
    private var lastRootY: Float = 0f
    private var smoothedRadius: Float = 4f
    private var smoothedAngle: Float = 0f
    private var totalArcLength: Float = 0f
    private var lastFootprint: BrushFootprint? = null
    private var lastVelocityX: Float = 0f
    private var lastVelocityY: Float = 0f
    private var lastPressure: Float = 0f
    private var lastTilt: Float = 0f
    private var lastOrientation: Float = 0f
    private var strokeActive: Boolean = false

    // Rolling control points for smooth spline interpolation
    private val historyX = FloatArray(4)
    private val historyY = FloatArray(4)
    private var historyCount = 0

    fun beginStroke(
        sample: StylusSample,
        brush: BrushType,
        paper: PaperType,
        inkStateMachine: InkStateMachine,
        tipScale: Float = 1.0f
    ): StrokeStepGeometry {
        val clampedScale = tipScale.coerceIn(0.55f, 1.85f)
        strokeActive = true
        totalArcLength = 0f
        lastRootX = sample.x
        lastRootY = sample.y
        lastVelocityX = 0f
        lastVelocityY = 0f
        lastPressure = sample.pressure
        lastTilt = sample.tilt
        lastOrientation = sample.orientation

        // Initial concealed entry tip offset along tilt direction (落笔藏锋)
        val (leanX, leanY) = StylusInputSampler.tiltToLeanVector(sample.tilt, sample.orientation)
        val dragScale = clampedScale.coerceIn(0.75f, 1.35f)
        val entryOffset = brush.bristleLengthPx * dragScale * (0.14f + 0.24f * sample.pressure)
        tipX = sample.x - leanX * entryOffset
        tipY = sample.y - leanY * entryOffset

        historyCount = 1
        historyX[0] = tipX
        historyY[0] = tipY

        val initRadius = computeRadius(sample.pressure, 0f, brush, clampedScale) * 0.66f
        smoothedRadius = initRadius
        smoothedAngle = sample.orientation

        val ink = inkStateMachine.onStrokeStep(
            distancePx = initRadius * 0.6f,
            strokeWidthPx = initRadius * 2f,
            pressure = sample.pressure,
            speedPxPerSec = 0f,
            paper = paper
        )
        if (!ink.canMarkPaper) {
            lastFootprint = null
            return StrokeStepGeometry(emptyList(), FloatArray(0))
        }

        val fp = buildFootprint(
            x = tipX,
            y = tipY,
            radius = initRadius,
            tilt = sample.tilt,
            orientation = sample.orientation,
            dirAngle = sample.orientation,
            ink = ink,
            brush = brush
        )
        lastFootprint = fp
        return StrokeStepGeometry(listOf(fp), buildRibbonStrip(listOf(fp)))
    }

    fun appendSample(
        sample: StylusSample,
        brush: BrushType,
        paper: PaperType,
        inkStateMachine: InkStateMachine,
        tipScale: Float = 1.0f
    ): StrokeStepGeometry {
        val clampedScale = tipScale.coerceIn(0.55f, 1.85f)
        if (!strokeActive) {
            return beginStroke(sample, brush, paper, inkStateMachine, clampedScale)
        }

        val dxRoot = sample.x - lastRootX
        val dyRoot = sample.y - lastRootY
        val distRoot = hypot(dxRoot, dyRoot)
        if (distRoot < 0.35f) {
            // Stationary press deepens brush waist (顿笔按压), still deposits rich pooling ink
            val targetRadius = computeRadius(sample.pressure, 0f, brush, clampedScale)
            if (targetRadius > smoothedRadius + 0.4f) {
                smoothedRadius += (targetRadius - smoothedRadius) * 0.35f
                val ink = inkStateMachine.onStrokeStep(
                    distancePx = 1.5f,
                    strokeWidthPx = smoothedRadius * 2f,
                    pressure = sample.pressure,
                    speedPxPerSec = 0f,
                    paper = paper
                )
                if (ink.canMarkPaper) {
                    val fp = buildFootprint(
                        x = tipX,
                        y = tipY,
                        radius = smoothedRadius,
                        tilt = sample.tilt,
                        orientation = sample.orientation,
                        dirAngle = smoothedAngle,
                        ink = ink,
                        brush = brush
                    )
                    val pair = listOfNotNull(lastFootprint, fp)
                    lastFootprint = fp
                    return StrokeStepGeometry(listOf(fp), buildRibbonStrip(pair))
                }
            }
            return StrokeStepGeometry(emptyList(), FloatArray(0))
        }

        lastVelocityX = dxRoot
        lastVelocityY = dyRoot
        lastRootX = sample.x
        lastRootY = sample.y
        lastPressure = sample.pressure
        lastTilt = sample.tilt
        lastOrientation = sample.orientation

        // 1. Update virtual dragged bristle tip (笔根拖着笔尖走)
        val (leanX, leanY) = StylusInputSampler.tiltToLeanVector(sample.tilt, sample.orientation)
        val targetAnchorX = sample.x - leanX * brush.bristleLengthPx * 0.45f
        val targetAnchorY = sample.y - leanY * brush.bristleLengthPx * 0.45f

        val vecX = targetAnchorX - tipX
        val vecY = targetAnchorY - tipY
        val lagDist = hypot(vecX, vecY)

        // Effective trailing hair length grows with pressure and softens with goat hair (羊毫)
        val dragScale = clampedScale.coerceIn(0.75f, 1.35f)
        val maxTrailLen = brush.bristleLengthPx * dragScale *
            (0.18f + 0.65f * sample.pressure) *
            (1.08f - 0.52f * brush.stiffness)

        val prevTipX = tipX
        val prevTipY = tipY
        if (lagDist > maxTrailLen && lagDist > 0.001f) {
            val pull = lagDist - maxTrailLen
            tipX += (vecX / lagDist) * pull
            tipY += (vecY / lagDist) * pull
        } else {
            // Elastic spring recovery pulls tip softly toward root even on small turns
            val elasticity = 0.24f + 0.42f * brush.stiffness
            tipX += vecX * elasticity
            tipY += vecY * elasticity
        }

        pushSplinePoint(tipX, tipY)

        val tipDx = tipX - prevTipX
        val tipDy = tipY - prevTipY
        val tipDist = hypot(tipDx, tipDy)
        if (tipDist < 0.2f) return StrokeStepGeometry(emptyList(), FloatArray(0))

        val strokeDir = atan2(tipDy.toDouble(), tipDx.toDouble()).toFloat()
        val targetRadius = computeRadius(sample.pressure, sample.velocityPxPerSec, brush, clampedScale)
        val prevRadius = smoothedRadius

        // Dense sub-stepping keeps fine hairlines & fast sweeps seamlessly continuous
        val stepSpacing = max(0.85f, min(prevRadius, targetRadius) * 0.22f)
        val steps = max(1, min(56, (tipDist / stepSpacing).toInt() + 1))

        val stamps = ArrayList<BrushFootprint>(steps)
        val ribbonPoints = ArrayList<BrushFootprint>(steps + 1)
        lastFootprint?.let { ribbonPoints.add(it) }

        val stepDist = tipDist / steps
        for (i in 1..steps) {
            val t = i.toFloat() / steps.toFloat()
            val (px, py) = evalSmoothPoint(prevTipX, prevTipY, tipX, tipY, t)
            val interpRadius = prevRadius + (targetRadius - prevRadius) * t
            smoothedRadius = interpRadius
            smoothedAngle = lerpAngle(smoothedAngle, strokeDir, 0.42f)
            totalArcLength += stepDist

            val ink = inkStateMachine.onStrokeStep(
                distancePx = stepDist,
                strokeWidthPx = interpRadius * 2f,
                pressure = sample.pressure,
                speedPxPerSec = sample.velocityPxPerSec,
                paper = paper
            )
            if (!ink.canMarkPaper) break

            val fp = buildFootprint(
                x = px,
                y = py,
                radius = interpRadius,
                tilt = sample.tilt,
                orientation = sample.orientation,
                dirAngle = smoothedAngle,
                ink = ink,
                brush = brush
            )
            stamps.add(fp)
            ribbonPoints.add(fp)
            lastFootprint = fp
        }

        val ribbon = if (ribbonPoints.size >= 2) buildRibbonStrip(ribbonPoints) else FloatArray(0)
        return StrokeStepGeometry(stamps, ribbon)
    }

    /**
     * Synthesizes a calligraphic pointed exit taper (提笔出锋) along residual lift momentum.
     */
    fun endStroke(
        finalSample: StylusSample,
        brush: BrushType,
        paper: PaperType,
        inkStateMachine: InkStateMachine,
        tipScale: Float = 1.0f
    ): StrokeStepGeometry {
        if (!strokeActive) return StrokeStepGeometry(emptyList(), FloatArray(0))
        strokeActive = false

        val speed = hypot(lastVelocityX, lastVelocityY)
        val dragScale = tipScale.coerceIn(0.75f, 1.35f)
        // Refined, faithful exit taper (锋芒收笔): stays tightly anchored to actual lift point
        val tailLen = min(brush.bristleLengthPx * dragScale * 0.34f, max(1.5f, speed * 0.45f))
        val dirAngle = if (speed > 0.5f) {
            atan2(lastVelocityY.toDouble(), lastVelocityX.toDouble()).toFloat()
        } else {
            smoothedAngle
        }

        val tailSteps = 5
        val stamps = ArrayList<BrushFootprint>(tailSteps)
        val ribbonPoints = ArrayList<BrushFootprint>(tailSteps + 1)
        lastFootprint?.let { ribbonPoints.add(it) }

        val startX = tipX
        val startY = tipY
        val startRadius = smoothedRadius
        val dirX = cos(dirAngle.toDouble()).toFloat()
        val dirY = sin(dirAngle.toDouble()).toFloat()

        for (i in 1..tailSteps) {
            val t = i.toFloat() / tailSteps.toFloat()
            // Cubic ease-out taper produces razor-sharp brush exit tip (锋芒收笔)
            val taper = (1f - t) * (1f - t)
            val radius = max(0.55f, startRadius * taper)
            val px = startX + dirX * tailLen * t
            val py = startY + dirY * tailLen * t
            val stepDist = tailLen / tailSteps
            totalArcLength += stepDist

            val ink = inkStateMachine.onStrokeStep(
                distancePx = stepDist,
                strokeWidthPx = radius * 2f,
                pressure = (lastPressure * taper).coerceAtLeast(0.02f),
                speedPxPerSec = max(finalSample.velocityPxPerSec, speed * 60f),
                paper = paper
            )
            if (!ink.canMarkPaper) break

            val fp = buildFootprint(
                x = px,
                y = py,
                radius = radius,
                tilt = lastTilt,
                orientation = lastOrientation,
                dirAngle = dirAngle,
                ink = ink.copy(drySplitFactor = min(1f, ink.drySplitFactor + t * 0.35f)),
                brush = brush
            )
            stamps.add(fp)
            ribbonPoints.add(fp)
            lastFootprint = fp
        }

        inkStateMachine.onInteractionEnd()
        lastFootprint = null
        historyCount = 0

        val ribbon = if (ribbonPoints.size >= 2) buildRibbonStrip(ribbonPoints) else FloatArray(0)
        return StrokeStepGeometry(stamps, ribbon)
    }

    /**
     * Generates transient predicted preview vertices (never committed to FBO) for 144Hz zero-lag.
     */
    fun buildPredictedTail(
        predicted: StylusSample,
        brush: BrushType,
        tipScale: Float = 1.0f
    ): FloatArray {
        val prev = lastFootprint ?: return FloatArray(0)
        val dx = predicted.x - tipX
        val dy = predicted.y - tipY
        val dist = hypot(dx, dy)
        if (dist < 1f) return FloatArray(0)
        val clampedDist = min(dist, 12f)
        val scale = clampedDist / dist
        val angle = atan2(dy.toDouble(), dx.toDouble()).toFloat()
        val r = computeRadius(predicted.pressure, predicted.velocityPxPerSec, brush, tipScale) * 0.85f
        val next = prev.copy(
            x = tipX + dx * scale,
            y = tipY + dy * scale,
            radiusMajor = r,
            radiusMinor = r * 0.78f,
            angleRad = angle,
            arcLengthPx = totalArcLength + clampedDist
        )
        return buildRibbonStrip(listOf(prev, next))
    }

    internal fun computeRadius(
        pressure: Float,
        speedPxPerSec: Float,
        brush: BrushType,
        tipScale: Float = 1.0f
    ): Float {
        // Balanced calligraphic response (p^0.92) scaled cleanly by user-selected tipScale [0.55..1.85]:
        // light lift stays fine & crisp while medium/heavy press delivers rich substantial strokes.
        val clampedScale = tipScale.coerceIn(0.55f, 1.85f)
        val speedSlim = 1f - (speedPxPerSec / 3500f).coerceIn(0f, 0.33f)
        val pressCurve = pressure.coerceIn(0.02f, 1f).pow(0.92f)
        val scaledMin = brush.minRadiusPx * (0.65f + 0.35f * clampedScale)
        val scaledMax = brush.maxRadiusPx * clampedScale
        val raw = scaledMin + (scaledMax - scaledMin) * pressCurve
        return (raw * speedSlim).coerceIn(scaledMin, scaledMax * 1.08f)
    }

    private fun buildFootprint(
        x: Float,
        y: Float,
        radius: Float,
        tilt: Float,
        orientation: Float,
        dirAngle: Float,
        ink: StrokeInkOutput,
        brush: BrushType
    ): BrushFootprint {
        // Side-tip (侧锋): tilting the stylus elongates the contact ellipse along shaft orientation
        val tiltFactor = sin(tilt.toDouble()).toFloat().coerceIn(0f, 0.92f)
        val major = radius * (1f + tiltFactor * 0.62f)
        val minor = radius * (0.86f - tiltFactor * 0.24f).coerceAtLeast(0.35f)
        val blendedAngle = lerpAngle(dirAngle, orientation, tiltFactor * 0.68f)

        return BrushFootprint(
            x = x,
            y = y,
            radiusMajor = major,
            radiusMinor = minor,
            angleRad = blendedAngle,
            pigmentDensity = ink.pigmentDensity,
            wetness = ink.wetness,
            drySplitFactor = ink.drySplitFactor,
            inkShade = ink.inkShade,
            strandDensity = brush.strandDensity,
            arcLengthPx = totalArcLength
        )
    }

    /**
     * Packs footprints into a continuous triangle-strip float array (10 floats/vertex).
     */
    private fun buildRibbonStrip(points: List<BrushFootprint>): FloatArray {
        if (points.size < 2) return FloatArray(0)
        val out = FloatArray(points.size * 2 * FLOATS_PER_VERTEX)
        var cursor = 0

        for (i in points.indices) {
            val cur = points[i]
            val prev = points[max(0, i - 1)]
            val next = points[min(points.lastIndex, i + 1)]

            var tx = next.x - prev.x
            var ty = next.y - prev.y
            val len = hypot(tx, ty)
            if (len > 0.001f) {
                tx /= len
                ty /= len
            } else {
                tx = cos(cur.angleRad.toDouble()).toFloat()
                ty = sin(cur.angleRad.toDouble()).toFloat()
            }

            // Perpendicular ribbon normal
            val nx = -ty
            val ny = tx
            val halfWidth = max(cur.radiusMajor, cur.radiusMinor)

            // Left edge vertex (uAcross = -1)
            cursor = writeVertex(
                out, cursor,
                cur.x + nx * halfWidth,
                cur.y + ny * halfWidth,
                -1f,
                cur.arcLengthPx,
                cur
            )
            // Right edge vertex (uAcross = +1)
            cursor = writeVertex(
                out, cursor,
                cur.x - nx * halfWidth,
                cur.y - ny * halfWidth,
                1f,
                cur.arcLengthPx,
                cur
            )
        }
        return out
    }

    private fun writeVertex(
        out: FloatArray,
        offset: Int,
        x: Float,
        y: Float,
        uAcross: Float,
        vAlong: Float,
        fp: BrushFootprint
    ): Int {
        var o = offset
        out[o++] = x
        out[o++] = y
        out[o++] = uAcross
        out[o++] = vAlong
        out[o++] = fp.pigmentDensity
        out[o++] = fp.wetness
        out[o++] = fp.drySplitFactor
        out[o++] = fp.inkShade
        out[o++] = fp.strandDensity
        out[o++] = fp.radiusMajor
        return o
    }

    private fun pushSplinePoint(x: Float, y: Float) {
        if (historyCount < 4) {
            historyX[historyCount] = x
            historyY[historyCount] = y
            historyCount++
        } else {
            for (i in 0..2) {
                historyX[i] = historyX[i + 1]
                historyY[i] = historyY[i + 1]
            }
            historyX[3] = x
            historyY[3] = y
        }
    }

    private fun evalSmoothPoint(
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        t: Float
    ): Pair<Float, Float> {
        if (historyCount < 4) {
            return Pair(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t)
        }
        // Catmull-Rom blend between history[2] (x0,y0) and history[3] (x1,y1)
        val p0x = historyX[1]; val p0y = historyY[1]
        val p1x = historyX[2]; val p1y = historyY[2]
        val p2x = historyX[3]; val p2y = historyY[3]
        // Extrapolate p3 softly for real-time zero-lag spline
        val p3x = p2x + (p2x - p1x) * 0.5f
        val p3y = p2y + (p2y - p1y) * 0.5f

        val t2 = t * t
        val t3 = t2 * t
        val x = 0.5f * (
            (2f * p1x) +
                (-p0x + p2x) * t +
                (2f * p0x - 5f * p1x + 4f * p2x - p3x) * t2 +
                (-p0x + 3f * p1x - 3f * p2x + p3x) * t3
            )
        val y = 0.5f * (
            (2f * p1y) +
                (-p0y + p2y) * t +
                (2f * p0y - 5f * p1y + 4f * p2y - p3y) * t2 +
                (-p0y + 3f * p1y - 3f * p2y + p3y) * t3
            )
        return Pair(x, y)
    }

    private fun lerpAngle(a: Float, b: Float, t: Float): Float {
        var diff = ((b - a + PI.toFloat()) % (2f * PI.toFloat())) - PI.toFloat()
        if (diff < -PI.toFloat()) diff += 2f * PI.toFloat()
        return a + diff * t
    }

    companion object {
        const val FLOATS_PER_VERTEX = 10
    }
}
