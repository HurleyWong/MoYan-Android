package com.moyan.calligraphy.engine

import com.moyan.calligraphy.model.BrushType
import com.moyan.calligraphy.model.InkColorPreset
import com.moyan.calligraphy.model.PaperType
import com.moyan.calligraphy.model.RecordedSample
import com.moyan.calligraphy.model.StrokeRecord
import com.moyan.calligraphy.render.PaperGLRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

data class ReplayUiState(
    val isReplaying: Boolean = false,
    val isPaused: Boolean = false,
    val isDemoMode: Boolean = false,
    val demoFinishedOnCanvas: Boolean = false,
    val speedMultiplier: Float = 2f,
    val progress: Float = 0f,
    val currentStrokeIndex: Int = 0,
    val totalStrokes: Int = 0
)

/**
 * Plays back serialized [StrokeRecord] lists with authentic original rhythm and live
 * GPU capillary bleeding on [PaperGLRenderer], plus rapid off-screen rasterization for Undo/Redo.
 */
class StrokeReplayController(
    private val renderer: PaperGLRenderer,
    private val scope: CoroutineScope
) {
    private val _replayState = MutableStateFlow(ReplayUiState())
    val replayState: StateFlow<ReplayUiState> = _replayState.asStateFlow()

    private var replayJob: Job? = null
    @Volatile private var paused = false
    @Volatile private var speed = 2f

    fun startReplay(
        strokes: List<StrokeRecord>,
        paper: PaperType,
        isDemoMode: Boolean = false
    ) {
        if (strokes.isEmpty()) return
        stopReplay()
        paused = false
        _replayState.value = ReplayUiState(
            isReplaying = true,
            isPaused = false,
            isDemoMode = isDemoMode,
            demoFinishedOnCanvas = false,
            speedMultiplier = speed,
            progress = 0f,
            currentStrokeIndex = 0,
            totalStrokes = strokes.size
        )

        replayJob = scope.launch {
            renderer.clearPaper()
            val replayMachine = InkStateMachine()
            val meshBuilder = BrushMeshBuilder()
            val totalSamples = strokes.sumOf { it.samples.size }.coerceAtLeast(1)
            var playedSamples = 0

            for ((strokeIdx, stroke) in strokes.withIndex()) {
                if (!isActive) break
                renderer.setInkColor(stroke.inkColor)
                replayMachine.setBrushLoadForReplay(
                    brush = stroke.brushType,
                    load = BrushInkLoad(
                        tipInk = stroke.initialTipInk,
                        bellyInk = stroke.initialBellyInk,
                        excessInk = stroke.initialExcessInk,
                        waterLoad = stroke.initialWaterLoad,
                        inkShade = stroke.initialInkShade
                    ),
                    color = stroke.inkColor
                )

                var prevSample: StylusSample? = null
                var accumTimeMs = 0L

                for ((sampleIdx, rec) in stroke.samples.withIndex()) {
                    while (paused && isActive) {
                        delay(30L)
                    }
                    if (!isActive) break

                    if (sampleIdx > 0 && rec.dtMs > 0) {
                        val waitMs = max(1L, (rec.dtMs / speed).toLong()).coerceAtMost(80L)
                        delay(waitMs)
                    }
                    accumTimeMs += rec.dtMs
                    val velocity = prevSample?.let { p ->
                        val dt = max(0.004f, rec.dtMs / 1000f)
                        hypot(rec.x - p.x, rec.y - p.y) / dt
                    } ?: 0f

                    val sample = StylusSample(
                        x = rec.x,
                        y = rec.y,
                        pressure = rec.pressure,
                        tilt = rec.tilt,
                        orientation = rec.orientation,
                        timestampMs = accumTimeMs,
                        velocityPxPerSec = velocity,
                        isStylus = true
                    )

                    val step = if (sampleIdx == 0) {
                        meshBuilder.beginStroke(sample, stroke.brushType, paper, replayMachine, stroke.tipScale)
                    } else {
                        meshBuilder.appendSample(sample, stroke.brushType, paper, replayMachine, stroke.tipScale)
                    }
                    renderer.enqueueStamps(step.stamps)
                    prevSample = sample
                    playedSamples++
                    _replayState.value = _replayState.value.copy(
                        currentStrokeIndex = strokeIdx + 1,
                        progress = playedSamples.toFloat() / totalSamples.toFloat()
                    )
                }

                prevSample?.let { last ->
                    val tail = meshBuilder.endStroke(last, stroke.brushType, paper, replayMachine, stroke.tipScale)
                    renderer.enqueueStamps(tail.stamps)
                }
                renderer.commitLiveStroke()
                delay(max(40L, (220f / speed).toLong()))
            }

            if (isActive) {
                _replayState.value = _replayState.value.copy(
                    isReplaying = false,
                    isPaused = false,
                    isDemoMode = isDemoMode,
                    demoFinishedOnCanvas = isDemoMode,
                    progress = 1f
                )
            }
        }
    }

    fun togglePause() {
        paused = !paused
        _replayState.value = _replayState.value.copy(isPaused = paused)
    }

    fun setSpeed(multiplier: Float) {
        speed = multiplier.coerceIn(1f, 8f)
        _replayState.value = _replayState.value.copy(speedMultiplier = speed)
    }

    fun stopReplay() {
        replayJob?.cancel()
        replayJob = null
        paused = false
        _replayState.value = ReplayUiState(speedMultiplier = speed)
    }

    /**
     * Rapidly re-rasterizes a list of committed strokes onto the GPU FBOs (used for Undo/Redo
     * and loading saved `.moyan.json` artworks).
     */
    fun rasterizeImmediately(strokes: List<StrokeRecord>, paper: PaperType) {
        renderer.clearPaper()
        if (strokes.isEmpty()) return

        val tempMachine = InkStateMachine()
        val meshBuilder = BrushMeshBuilder()

        for (stroke in strokes) {
            renderer.setInkColor(stroke.inkColor)
            tempMachine.setBrushLoadForReplay(
                brush = stroke.brushType,
                load = BrushInkLoad(
                    tipInk = stroke.initialTipInk,
                    bellyInk = stroke.initialBellyInk,
                    excessInk = stroke.initialExcessInk,
                    waterLoad = stroke.initialWaterLoad,
                    inkShade = stroke.initialInkShade
                ),
                color = stroke.inkColor
            )
            var prev: StylusSample? = null
            var tMs = 0L
            for ((idx, rec) in stroke.samples.withIndex()) {
                tMs += rec.dtMs
                val vel = prev?.let { p ->
                    hypot(rec.x - p.x, rec.y - p.y) / max(0.004f, rec.dtMs / 1000f)
                } ?: 0f
                val sample = StylusSample(
                    x = rec.x,
                    y = rec.y,
                    pressure = rec.pressure,
                    tilt = rec.tilt,
                    orientation = rec.orientation,
                    timestampMs = tMs,
                    velocityPxPerSec = vel,
                    isStylus = true
                )
                val step = if (idx == 0) {
                    meshBuilder.beginStroke(sample, stroke.brushType, paper, tempMachine, stroke.tipScale)
                } else {
                    meshBuilder.appendSample(sample, stroke.brushType, paper, tempMachine, stroke.tipScale)
                }
                renderer.enqueueStamps(step.stamps)
                prev = sample
            }
            prev?.let { last ->
                renderer.enqueueStamps(
                    meshBuilder.endStroke(last, stroke.brushType, paper, tempMachine, stroke.tipScale).stamps
                )
            }
            renderer.commitLiveStroke()
        }
        renderer.fastBakeWetInk(iterations = 28)
    }

    companion object {
        /**
         * Procedural calligraphic sample artwork: classic "永" (Eight Principles of Yong)
         * centered on the 1960x1400 7:5 Xuan sheet for instant demo replay & testing.
         */
        fun buildDemoYongStrokes(canvasW: Int, canvasH: Int): List<StrokeRecord> {
            val cx = canvasW * 0.50f
            val cy = canvasH * 0.50f
            val s = minOf(canvasW, canvasH) * 0.34f

            fun curveStroke(
                id: Long,
                pts: List<Triple<Float, Float, Float>>,
                tipInk: Float = 0.92f,
                excess: Float = 0.16f
            ): StrokeRecord {
                val samples = ArrayList<RecordedSample>()
                for (i in 0 until pts.lastIndex) {
                    val (x0, y0, p0) = pts[i]
                    val (x1, y1, p1) = pts[i + 1]
                    val sub = 14
                    for (k in 0 until sub) {
                        val t = k.toFloat() / sub
                        val x = cx + (x0 + (x1 - x0) * t) * s
                        val y = cy + (y0 + (y1 - y0) * t) * s
                        val p = p0 + (p1 - p0) * t
                        samples.add(
                            RecordedSample(
                                x = x,
                                y = y,
                                pressure = p,
                                tilt = 0.28f + 0.14f * sin(t * PI.toFloat()),
                                orientation = 0.65f,
                                dtMs = if (i == 0 && k == 0) 0 else 12
                            )
                        )
                    }
                }
                val last = pts.last()
                samples.add(RecordedSample(cx + last.first * s, cy + last.second * s, last.third, 0.22f, 0.65f, 14))
                return StrokeRecord(
                    id = id,
                    brushType = BrushType.YANG_HAO,
                    inkColor = InkColorPreset.OIL_SOOT,
                    initialTipInk = tipInk,
                    initialBellyInk = 0.88f,
                    initialExcessInk = excess,
                    initialWaterLoad = 0.82f,
                    initialInkShade = 0.95f,
                    samples = samples
                )
            }

            return listOf(
                // 1. 侧 (Top dot)
                curveStroke(
                    1L,
                    listOf(
                        Triple(-0.10f, -0.88f, 0.35f),
                        Triple(0.02f, -0.78f, 0.78f),
                        Triple(0.08f, -0.68f, 0.52f)
                    ),
                    tipInk = 0.96f,
                    excess = 0.22f
                ),
                // 2. 勒 + 努 + 趯 (Horizontal top bar -> central vertical shaft -> left hook)
                curveStroke(
                    2L,
                    listOf(
                        Triple(-0.34f, -0.44f, 0.48f),
                        Triple(-0.08f, -0.49f, 0.62f),
                        Triple(0.08f, -0.52f, 0.84f),
                        Triple(0.04f, -0.10f, 0.76f),
                        Triple(0.02f, 0.42f, 0.74f),
                        Triple(0.00f, 0.82f, 0.86f),
                        Triple(-0.22f, 0.66f, 0.22f)
                    ),
                    tipInk = 0.92f,
                    excess = 0.14f
                ),
                // 3. 策 + 掠 (Left rising horizontal -> sweeping left downward throw)
                curveStroke(
                    3L,
                    listOf(
                        Triple(-0.62f, -0.10f, 0.45f),
                        Triple(-0.36f, -0.16f, 0.70f),
                        Triple(-0.22f, -0.19f, 0.78f),
                        Triple(-0.42f, 0.22f, 0.58f),
                        Triple(-0.74f, 0.62f, 0.16f)
                    ),
                    tipInk = 0.80f,
                    excess = 0.08f
                ),
                // 4. 啄 (Short upper-right inward flick)
                curveStroke(
                    4L,
                    listOf(
                        Triple(0.56f, -0.32f, 0.72f),
                        Triple(0.34f, -0.14f, 0.44f),
                        Triple(0.14f, 0.00f, 0.18f)
                    ),
                    tipInk = 0.74f,
                    excess = 0.05f
                ),
                // 5. 磔 (Right sweeping press-down stroke with rich ending)
                curveStroke(
                    5L,
                    listOf(
                        Triple(0.12f, -0.02f, 0.36f),
                        Triple(0.34f, 0.26f, 0.66f),
                        Triple(0.58f, 0.56f, 0.92f),
                        Triple(0.84f, 0.66f, 0.20f)
                    ),
                    tipInk = 0.88f,
                    excess = 0.16f
                )
            )
        }
    }
}
