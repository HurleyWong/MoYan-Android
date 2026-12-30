package com.moyan.calligraphy.render

import android.content.Context
import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.os.Handler
import android.os.HandlerThread
import android.view.Choreographer
import android.view.Surface
import com.moyan.calligraphy.R
import com.moyan.calligraphy.engine.BrushFootprint
import com.moyan.calligraphy.engine.BrushMeshBuilder
import com.moyan.calligraphy.model.CalligraphyFontStyle
import com.moyan.calligraphy.model.CopybookTemplate
import com.moyan.calligraphy.model.CopybookTintMode
import com.moyan.calligraphy.model.DeskMaterial
import com.moyan.calligraphy.model.GridStyle
import com.moyan.calligraphy.model.InkColorPreset
import com.moyan.calligraphy.model.PaperFormat
import com.moyan.calligraphy.model.PaperType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.max
import kotlin.math.min

/**
 * Dedicated OpenGL ES 3.0 + EGL14 + Choreographer 144Hz renderer for Xuan paper calligraphy.
 *
 * Rendering pipeline per VSYNC frame (~6.94ms budget on OPPO Pad 2 144Hz):
 * 1. Flush queued [BrushFootprint] stamps via instanced draw into `wetInkFbo` (additive).
 * 2. Run 1 step of anisotropic Xuan fiber capillary diffusion + coffee-ring edge concentration
 *    on ping-pong `wetInkFboA <-> wetInkFboB` whenever wet ink is active.
 * 3. Transfer dried pigment fraction from `wetInkFbo` into `fixedInkFbo` (Beer-Lambert persistent).
 * 4. Composite `paperFiberTex + fixedInkFbo + wetInkFbo + grid` to the SurfaceView framebuffer.
 * 5. Overlay zero-latency uncommitted `liveStrokeRibbon` + 1-frame predicted tip directly on top.
 */
class PaperGLRenderer(
    private val context: Context,
    initialWidth: Int = DEFAULT_CANVAS_WIDTH,
    initialHeight: Int = DEFAULT_CANVAS_HEIGHT
) : Choreographer.FrameCallback {

    @Volatile var canvasWidth: Int = initialWidth
        private set
    @Volatile var canvasHeight: Int = initialHeight
        private set

    companion object {
        // Exact 7:5 aspect ratio matching OPPO Pad 2 landscape workspace
        const val DEFAULT_CANVAS_WIDTH = 1960
        const val DEFAULT_CANVAS_HEIGHT = 1400
        private const val FLOATS_PER_STAMP_INSTANCE = 12
        private const val MAX_STAMPS_PER_BATCH = 512
        private const val MAX_LIVE_RIBBON_FLOATS = 32_768
    }

    private sealed class Command {
        data class EnqueueStamps(val stamps: List<BrushFootprint>) : Command()
        data class AppendLiveRibbon(val vertices: FloatArray) : Command()
        data class UpdatePredictedTail(val vertices: FloatArray) : Command()
        data object CommitLiveStroke : Command()
        data object ClearPaper : Command()
        data class UpdatePaper(val paper: PaperType) : Command()
        data class UpdatePaperFormat(val format: PaperFormat) : Command()
        data class UpdateDeskMaterial(val material: DeskMaterial) : Command()
        data class UpdateDeskBgColor(val r: Float, val g: Float, val b: Float) : Command()
        data class UpdateGrid(val style: GridStyle, val cols: Int, val rows: Int, val visible: Boolean) : Command()
        data class UpdateInkColor(val color: InkColorPreset) : Command()
        data class UpdateViewport(val zoom: Float, val panX: Float, val panY: Float) : Command()
        data class UpdateCopybook(
            val template: CopybookTemplate?,
            val fontStyle: CalligraphyFontStyle,
            val opacity: Float,
            val tintMode: CopybookTintMode
        ) : Command()
        data class ExportPng(
            val transparentInkOnly: Boolean,
            val includeGrid: Boolean,
            val includeCopybook: Boolean,
            val onComplete: (Bitmap) -> Unit
        ) : Command()
        data class FastBakeWetToFixed(val iterations: Int) : Command()
    }

    private val renderThread = HandlerThread("MoYan-PaperGL", android.os.Process.THREAD_PRIORITY_DISPLAY)
    private lateinit var glHandler: Handler
    private var choreographer: Choreographer? = null

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var eglConfig: EGLConfig? = null
    private var attachedSurface: Surface? = null

    private var surfaceWidth = canvasWidth
    private var surfaceHeight = canvasHeight
    @Volatile private var running = false
    @Volatile private var surfaceReady = false
    @Volatile private var lastMeasuredFps: Float = 0f

    private val commands = ConcurrentLinkedQueue<Command>()

    // Shader programs
    private var progPaperGen = 0
    private var progBrushStamp = 0
    private var progCapillarySim = 0
    private var progFixation = 0
    private var progComposite = 0
    private var progLiveRibbon = 0

    // GPU Framebuffers & Copybook texture
    private var paperFiberFbo: GlUtils.FboTarget? = null
    private var fixedInkFbo: GlUtils.FboTarget? = null
    private var wetFboA: GlUtils.FboTarget? = null
    private var wetFboB: GlUtils.FboTarget? = null
    private var copybookTexId: Int = 0
    private var activeCopybook: CopybookTemplate? = null
    private var activeCopybookFont: CalligraphyFontStyle = CalligraphyFontStyle.MA_SHAN_ZHENG_KAI
    private var copybookOpacity: Float = 0.28f
    private var copybookTint: CopybookTintMode = CopybookTintMode.FAINT_INK

    // Geometry buffers
    private lateinit var quadBuffer: FloatBuffer
    private lateinit var stampQuadBuffer: FloatBuffer
    private lateinit var stampInstanceBuffer: FloatBuffer
    private var stampInstanceVbo = 0
    private var liveRibbonVbo = 0
    private var predictedVbo = 0

    // Live stroke foreground staging
    private val liveRibbonArray = FloatArray(MAX_LIVE_RIBBON_FLOATS)
    private var liveRibbonFloatCount = 0
    private var predictedTailArray = FloatArray(0)

    // Current paper / render parameters
    private var paperType: PaperType = PaperType.RAW_XUAN
    private var deskMaterial: DeskMaterial = DeskMaterial.OPENUI_STUDIO
    private var customDeskBgRgb: FloatArray = floatArrayOf(0.96f, 0.96f, 0.96f)
    private var useCustomDeskBg: Boolean = true
    private var inkColor: InkColorPreset = InkColorPreset.OIL_SOOT
    private var gridStyle: GridStyle = GridStyle.MI_ZI
    private var gridCols: Int = 6
    private var gridRows: Int = 4
    private var showGrid: Boolean = true
    private var zoom: Float = 1f
    private var panX: Float = 0f
    private var panY: Float = 0f

    // Capillary activity counter (allows idle sleep after ink finishes drying)
    private var wetActiveFrames: Int = 0
    private var needsComposite: Boolean = true
    private var lastFrameNanos: Long = 0L
    private var fpsFrameCount: Int = 0
    private var fpsWindowStartNanos: Long = 0L
    private var paperSeed: Float = 1.37f

    var onFpsUpdate: ((Float) -> Unit)? = null

    fun start() {
        if (running) return
        running = true
        renderThread.start()
        glHandler = Handler(renderThread.looper)
        glHandler.post {
            choreographer = Choreographer.getInstance()
            initEglDisplay()
        }
    }

    fun attachSurface(surface: Surface, width: Int, height: Int, targetHz: Float = 144f) {
        DisplayRefreshController.applySurfaceFrameRate(surface, targetHz)
        glHandler.post {
            if (!surface.isValid) return@post
            surfaceWidth = max(1, width)
            surfaceHeight = max(1, height)
            destroyWindowSurface()
            attachedSurface = surface
            createWindowSurface(surface)
            if (eglSurface == EGL14.EGL_NO_SURFACE) {
                attachedSurface = null
                surfaceReady = false
                return@post
            }
            if (progPaperGen == 0) {
                initGlResources()
            }
            surfaceReady = true
            needsComposite = true
            lastFrameNanos = System.nanoTime()
            // Immediate first-frame render eliminates black flash during foldable fold/unfold switches
            drainCommands()
            renderCompositeToScreen()
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
            needsComposite = false
            choreographer?.removeFrameCallback(this)
            choreographer?.postFrameCallback(this)
        }
    }

    fun resizeSurface(surface: Surface, width: Int, height: Int) {
        glHandler.post {
            if (attachedSurface != surface || !surfaceReady || eglSurface == EGL14.EGL_NO_SURFACE) return@post
            surfaceWidth = max(1, width)
            surfaceHeight = max(1, height)
            needsComposite = true
            renderCompositeToScreen()
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
            needsComposite = false
        }
    }

    /**
     * Ownership-guarded detach: ignores stale SurfaceView#1 destruction if a newer SurfaceView#2
     * has already attached during foldable fold/unfold layout transitions!
     */
    fun detachSurface(surface: Surface) {
        glHandler.post {
            if (attachedSurface != null && attachedSurface != surface) {
                return@post
            }
            attachedSurface = null
            surfaceReady = false
            choreographer?.removeFrameCallback(this)
            destroyWindowSurface()
        }
    }

    fun release() {
        if (!running) return
        running = false
        glHandler.post {
            choreographer?.removeFrameCallback(this)
            destroyGlResources()
            destroyWindowSurface()
            destroyEglDisplay()
            renderThread.quitSafely()
        }
    }

    // --- Thread-safe public API ---

    fun enqueueStamps(stamps: List<BrushFootprint>) {
        if (stamps.isEmpty()) return
        commands.add(Command.EnqueueStamps(stamps))
    }

    fun appendLiveRibbon(vertices: FloatArray) {
        if (vertices.isEmpty()) return
        commands.add(Command.AppendLiveRibbon(vertices))
    }

    fun updatePredictedTail(vertices: FloatArray) {
        commands.add(Command.UpdatePredictedTail(vertices))
    }

    fun commitLiveStroke() {
        commands.add(Command.CommitLiveStroke)
    }

    fun clearPaper() {
        commands.add(Command.ClearPaper)
    }

    fun setPaperType(paper: PaperType) {
        commands.add(Command.UpdatePaper(paper))
    }

    fun setPaperFormat(format: PaperFormat) {
        commands.add(Command.UpdatePaperFormat(format))
    }

    fun setDeskMaterial(material: DeskMaterial) {
        commands.add(Command.UpdateDeskMaterial(material))
    }

    fun setDeskBackgroundRgb(r: Float, g: Float, b: Float) {
        commands.add(Command.UpdateDeskBgColor(r, g, b))
    }

    fun setGrid(style: GridStyle, cols: Int, rows: Int, visible: Boolean) {
        commands.add(Command.UpdateGrid(style, cols, rows, visible))
    }

    fun setInkColor(color: InkColorPreset) {
        commands.add(Command.UpdateInkColor(color))
    }

    fun setViewport(zoom: Float, panX: Float, panY: Float) {
        commands.add(Command.UpdateViewport(zoom, panX, panY))
    }

    fun fastBakeWetInk(iterations: Int = 24) {
        commands.add(Command.FastBakeWetToFixed(iterations))
    }

    fun setCopybook(
        template: CopybookTemplate?,
        fontStyle: CalligraphyFontStyle,
        opacity: Float,
        tintMode: CopybookTintMode
    ) {
        commands.add(Command.UpdateCopybook(template, fontStyle, opacity, tintMode))
    }

    fun exportBitmap(
        transparentInkOnly: Boolean,
        includeGrid: Boolean,
        includeCopybook: Boolean = false,
        onComplete: (Bitmap) -> Unit
    ) {
        commands.add(Command.ExportPng(transparentInkOnly, includeGrid, includeCopybook, onComplete))
    }

    fun getMeasuredFps(): Float = lastMeasuredFps

    // --- Choreographer 144Hz Frame Loop ---

    override fun doFrame(frameTimeNanos: Long) {
        if (!running || !surfaceReady) return

        val dtSec = if (lastFrameNanos == 0L) {
            1f / 144f
        } else {
            ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0.002f, 0.033f)
        }
        lastFrameNanos = frameTimeNanos

        // FPS telemetry
        if (fpsWindowStartNanos == 0L) fpsWindowStartNanos = frameTimeNanos
        fpsFrameCount++
        val elapsedNs = frameTimeNanos - fpsWindowStartNanos
        if (elapsedNs >= 500_000_000L) {
            lastMeasuredFps = (fpsFrameCount * 1_000_000_000.0 / elapsedNs).toFloat()
            onFpsUpdate?.invoke(lastMeasuredFps)
            fpsFrameCount = 0
            fpsWindowStartNanos = frameTimeNanos
        }

        val hadCommands = drainCommands()
        val simulating = wetActiveFrames > 0

        if (simulating) {
            runCapillarySimulationStep(dtSec)
            wetActiveFrames--
            needsComposite = true
        }

        if (hadCommands || needsComposite || liveRibbonFloatCount > 0) {
            renderCompositeToScreen()
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
            needsComposite = false
        }

        choreographer?.postFrameCallback(this)
    }

    private fun drainCommands(): Boolean {
        var processedAny = false
        val stampBatch = ArrayList<BrushFootprint>(64)

        while (true) {
            val cmd = commands.poll() ?: break
            processedAny = true
            when (cmd) {
                is Command.EnqueueStamps -> {
                    stampBatch.addAll(cmd.stamps)
                    if (stampBatch.size >= MAX_STAMPS_PER_BATCH) {
                        flushStampsToWetFbo(stampBatch)
                        stampBatch.clear()
                    }
                }
                is Command.AppendLiveRibbon -> {
                    val copyLen = min(cmd.vertices.size, MAX_LIVE_RIBBON_FLOATS - liveRibbonFloatCount)
                    if (copyLen > 0) {
                        System.arraycopy(cmd.vertices, 0, liveRibbonArray, liveRibbonFloatCount, copyLen)
                        liveRibbonFloatCount += copyLen
                    }
                    needsComposite = true
                }
                is Command.UpdatePredictedTail -> {
                    predictedTailArray = cmd.vertices
                    needsComposite = true
                }
                Command.CommitLiveStroke -> {
                    liveRibbonFloatCount = 0
                    predictedTailArray = FloatArray(0)
                    needsComposite = true
                }
                Command.ClearPaper -> {
                    stampBatch.clear()
                    liveRibbonFloatCount = 0
                    predictedTailArray = FloatArray(0)
                    clearInkFbos()
                    wetActiveFrames = 0
                    needsComposite = true
                }
                is Command.UpdatePaper -> {
                    paperType = cmd.paper
                    paperSeed += 3.17f
                    regeneratePaperFiberTexture()
                    needsComposite = true
                }
                is Command.UpdatePaperFormat -> {
                    if (canvasWidth != cmd.format.widthPx || canvasHeight != cmd.format.heightPx) {
                        canvasWidth = cmd.format.widthPx
                        canvasHeight = cmd.format.heightPx
                        liveRibbonFloatCount = 0
                        predictedTailArray = FloatArray(0)
                        wetActiveFrames = 0
                        recreateCanvasFbos()
                        activeCopybook?.let { uploadCopybookTexture(it, activeCopybookFont) }
                        needsComposite = true
                    }
                }
                is Command.UpdateCopybook -> {
                    val needsReupload = activeCopybook?.id != cmd.template?.id ||
                        activeCopybookFont != cmd.fontStyle
                    activeCopybook = cmd.template
                    activeCopybookFont = cmd.fontStyle
                    copybookOpacity = cmd.opacity.coerceIn(0.05f, 0.85f)
                    copybookTint = cmd.tintMode
                    if (needsReupload) {
                        if (cmd.template != null) {
                            uploadCopybookTexture(cmd.template, cmd.fontStyle)
                        } else {
                            clearCopybookTexture()
                        }
                    }
                    needsComposite = true
                }
                is Command.UpdateDeskMaterial -> {
                    deskMaterial = cmd.material
                    useCustomDeskBg = cmd.material.followsTheme
                    needsComposite = true
                }
                is Command.UpdateDeskBgColor -> {
                    customDeskBgRgb = floatArrayOf(cmd.r, cmd.g, cmd.b)
                    needsComposite = true
                }
                is Command.UpdateGrid -> {
                    gridStyle = cmd.style
                    gridCols = cmd.cols
                    gridRows = cmd.rows
                    showGrid = cmd.visible
                    needsComposite = true
                }
                is Command.UpdateInkColor -> {
                    inkColor = cmd.color
                    needsComposite = true
                }
                is Command.UpdateViewport -> {
                    zoom = cmd.zoom
                    panX = cmd.panX
                    panY = cmd.panY
                    needsComposite = true
                }
                is Command.FastBakeWetToFixed -> {
                    if (stampBatch.isNotEmpty()) {
                        flushStampsToWetFbo(stampBatch)
                        stampBatch.clear()
                    }
                    repeat(cmd.iterations) {
                        runCapillarySimulationStep(1f / 60f)
                    }
                    wetActiveFrames = 0
                    needsComposite = true
                }
                is Command.ExportPng -> {
                    if (stampBatch.isNotEmpty()) {
                        flushStampsToWetFbo(stampBatch)
                        stampBatch.clear()
                    }
                    val bmp = renderExportBitmap(cmd.transparentInkOnly, cmd.includeGrid, cmd.includeCopybook)
                    cmd.onComplete(bmp)
                }
            }
        }

        if (stampBatch.isNotEmpty()) {
            flushStampsToWetFbo(stampBatch)
        }
        return processedAny
    }

    private fun flushStampsToWetFbo(stamps: List<BrushFootprint>) {
        val fixed = fixedInkFbo ?: return
        val wet = wetFboA ?: return
        val paperTex = paperFiberFbo ?: return

        GLES30.glUseProgram(progBrushStamp)
        GLES30.glUniform2f(
            GLES30.glGetUniformLocation(progBrushStamp, "uCanvasSize"),
            canvasWidth.toFloat(),
            canvasHeight.toFloat()
        )
        GLES30.glUniform1f(
            GLES30.glGetUniformLocation(progBrushStamp, "uBleedStrength"),
            paperType.bleedStrength
        )
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, paperTex.texId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(progBrushStamp, "uPaperFiberTex"), 0)

        // Pack stamp instance data once, shared by both fixed-core and wet-halo instanced passes
        stampInstanceBuffer.clear()
        val count = min(stamps.size, MAX_STAMPS_PER_BATCH)
        for (i in 0 until count) {
            val s = stamps[i]
            stampInstanceBuffer.put(s.x)
            stampInstanceBuffer.put(s.y)
            stampInstanceBuffer.put(s.radiusMajor)
            stampInstanceBuffer.put(s.radiusMinor)
            stampInstanceBuffer.put(s.angleRad)
            stampInstanceBuffer.put(s.pigmentDensity)
            stampInstanceBuffer.put(s.wetness)
            stampInstanceBuffer.put(s.drySplitFactor)
            stampInstanceBuffer.put(s.inkShade)
            stampInstanceBuffer.put(s.strandDensity)
            stampInstanceBuffer.put(s.arcLengthPx)
            stampInstanceBuffer.put(0f)
        }
        stampInstanceBuffer.flip()

        // Bind corner quad attribute (location 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, stampQuadBuffer)
        GLES30.glVertexAttribDivisor(0, 0)

        // Upload & bind per-instance attributes (locations 1, 2, 3)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, stampInstanceVbo)
        GLES30.glBufferData(
            GLES30.GL_ARRAY_BUFFER,
            count * FLOATS_PER_STAMP_INSTANCE * 4,
            stampInstanceBuffer,
            GLES30.GL_STREAM_DRAW
        )
        val strideBytes = FLOATS_PER_STAMP_INSTANCE * 4
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, strideBytes, 0)
        GLES30.glVertexAttribDivisor(1, 1)

        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, strideBytes, 16)
        GLES30.glVertexAttribDivisor(2, 1)

        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, strideBytes, 32)
        GLES30.glVertexAttribDivisor(3, 1)

        val locTarget = GLES30.glGetUniformLocation(progBrushStamp, "uDepositTarget")
        GLES30.glEnable(GLES30.GL_BLEND)

        // Pass A: Direct crisp core fixation into fixedInkFbo (additive) — 100% WYSIWYG locked stroke!
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fixed.fboId)
        GLES30.glViewport(0, 0, fixed.width, fixed.height)
        GLES30.glBlendEquation(GLES30.GL_FUNC_ADD)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
        GLES30.glUniform1i(locTarget, 0)
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, count)

        // Pass B: Bounded delicate wet capillary halo into wetFboA (GL_MAX prevents post-lift bloat!)
        if (paperType.bleedStrength > 0.05f) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, wet.fboId)
            GLES30.glViewport(0, 0, wet.width, wet.height)
            GLES30.glBlendEquation(GLES30.GL_MAX)
            GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
            GLES30.glUniform1i(locTarget, 1)
            GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, count)
            GLES30.glBlendEquation(GLES30.GL_FUNC_ADD)
        }

        GLES30.glVertexAttribDivisor(1, 0)
        GLES30.glVertexAttribDivisor(2, 0)
        GLES30.glVertexAttribDivisor(3, 0)
        GLES30.glDisableVertexAttribArray(1)
        GLES30.glDisableVertexAttribArray(2)
        GLES30.glDisableVertexAttribArray(3)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)

        // Compact capillary settle window (~0.35s) gives delicate organic fiber feathering without post-lift mutation
        if (paperType.bleedStrength > 0.05f) {
            wetActiveFrames = max(wetActiveFrames, (48 * (1.15f - paperType.evaporationRate * 0.45f)).toInt())
        }
        needsComposite = true
    }

    private fun runCapillarySimulationStep(dtSec: Float) {
        val wetSrc = wetFboA ?: return
        val wetDst = wetFboB ?: return
        val fixed = fixedInkFbo ?: return
        val paper = paperFiberFbo ?: return

        // Pass 1: Fix dried pigment fraction from wetSrc -> fixedInkFbo (additive)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fixed.fboId)
        GLES30.glViewport(0, 0, fixed.width, fixed.height)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)

        GLES30.glUseProgram(progFixation)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, wetSrc.texId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(progFixation, "uWetTex"), 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(progFixation, "uEvaporationRate"), paperType.evaporationRate)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(progFixation, "uDt"), dtSec)
        drawFullscreenQuad()
        GLES30.glDisable(GLES30.GL_BLEND)

        // Pass 2: Capillary fiber diffusion + 涨墨 edge darkening + evaporation (wetSrc -> wetDst)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, wetDst.fboId)
        GLES30.glViewport(0, 0, wetDst.width, wetDst.height)
        GLES30.glUseProgram(progCapillarySim)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, wetSrc.texId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(progCapillarySim, "uWetTex"), 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, paper.texId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(progCapillarySim, "uPaperFiberTex"), 1)

        GLES30.glUniform2f(
            GLES30.glGetUniformLocation(progCapillarySim, "uTexelSize"),
            1f / wetSrc.width.toFloat(),
            1f / wetSrc.height.toFloat()
        )
        GLES30.glUniform1f(GLES30.glGetUniformLocation(progCapillarySim, "uBleedStrength"), paperType.bleedStrength)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(progCapillarySim, "uEvaporationRate"), paperType.evaporationRate)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(progCapillarySim, "uDt"), dtSec)
        drawFullscreenQuad()

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)

        // Ping-pong swap
        wetFboA = wetDst
        wetFboB = wetSrc
    }

    private fun renderCompositeToScreen() {
        val paper = paperFiberFbo ?: return
        val fixed = fixedInkFbo ?: return
        val wet = wetFboA ?: return

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, surfaceWidth, surfaceHeight)
        GLES30.glDisable(GLES30.GL_BLEND)

        renderCompositePass(
            paper = paper,
            fixed = fixed,
            wet = wet,
            transparentExport = false,
            gridVisible = showGrid,
            copybookVisible = activeCopybook != null,
            useViewportTransform = true
        )

        // Foreground low-latency live stroke ribbon + 1-frame predicted tip
        if (liveRibbonFloatCount >= BrushMeshBuilder.FLOATS_PER_VERTEX * 2 || predictedTailArray.isNotEmpty()) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glUseProgram(progLiveRibbon)
            GLES30.glUniform2f(
                GLES30.glGetUniformLocation(progLiveRibbon, "uCanvasSize"),
                canvasWidth.toFloat(),
                canvasHeight.toFloat()
            )
            val (fitX, fitY) = PaperViewportMath.computeAspectFitScale(
                surfaceWidth, surfaceHeight, canvasWidth, canvasHeight
            )
            GLES30.glUniform2f(GLES30.glGetUniformLocation(progLiveRibbon, "uPanOffset"), panX, panY)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(progLiveRibbon, "uZoom"), zoom)
            GLES30.glUniform2f(GLES30.glGetUniformLocation(progLiveRibbon, "uAspectFitScale"), fitX, fitY)
            GLES30.glUniform3fv(GLES30.glGetUniformLocation(progLiveRibbon, "uInkAbsorptionRgb"), 1, inkColor.absorptionRgb, 0)
            GLES30.glUniform3fv(GLES30.glGetUniformLocation(progLiveRibbon, "uPaperBaseRgb"), 1, paperType.baseColorRgb, 0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, paper.texId)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(progLiveRibbon, "uPaperFiberTex"), 0)

            if (liveRibbonFloatCount >= BrushMeshBuilder.FLOATS_PER_VERTEX * 2) {
                drawRibbonVertices(liveRibbonVbo, liveRibbonArray, liveRibbonFloatCount)
            }
            if (predictedTailArray.size >= BrushMeshBuilder.FLOATS_PER_VERTEX * 2) {
                drawRibbonVertices(predictedVbo, predictedTailArray, predictedTailArray.size)
            }
            GLES30.glDisable(GLES30.GL_BLEND)
        }
    }

    private fun drawRibbonVertices(vboId: Int, data: FloatArray, floatCount: Int) {
        val vertexCount = floatCount / BrushMeshBuilder.FLOATS_PER_VERTEX
        if (vertexCount < 2) return
        val buf = ByteBuffer.allocateDirect(floatCount * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data, 0, floatCount)
                position(0)
            }
        val stride = BrushMeshBuilder.FLOATS_PER_VERTEX * 4
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboId)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, floatCount * 4, buf, GLES30.GL_STREAM_DRAW)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, stride, 8)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_FLOAT, false, stride, 16)
        GLES30.glEnableVertexAttribArray(3)
        GLES30.glVertexAttribPointer(3, 2, GLES30.GL_FLOAT, false, stride, 32)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, vertexCount)

        GLES30.glDisableVertexAttribArray(1)
        GLES30.glDisableVertexAttribArray(2)
        GLES30.glDisableVertexAttribArray(3)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    private fun renderCompositePass(
        paper: GlUtils.FboTarget,
        fixed: GlUtils.FboTarget,
        wet: GlUtils.FboTarget,
        transparentExport: Boolean,
        gridVisible: Boolean,
        copybookVisible: Boolean,
        useViewportTransform: Boolean
    ) {
        GLES30.glUseProgram(progComposite)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, paper.texId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(progComposite, "uPaperFiberTex"), 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, fixed.texId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(progComposite, "uFixedInkTex"), 1)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, wet.texId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(progComposite, "uWetInkTex"), 2)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, copybookTexId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(progComposite, "uCopybookTex"), 3)

        val showCopy = copybookVisible && activeCopybook != null && copybookTexId != 0 && !transparentExport
        GLES30.glUniform1i(GLES30.glGetUniformLocation(progComposite, "uShowCopybook"), if (showCopy) 1 else 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(progComposite, "uCopybookOpacity"), copybookOpacity)
        val tintRgb = if (paperType.hasGoldFlecks && copybookTint == CopybookTintMode.VERMILION_TRACE) {
            // Gold tracing tint on red Xuan paper so tracing stays clearly legible!
            floatArrayOf(0.95f, 0.80f, 0.36f)
        } else {
            copybookTint.tintRgb
        }
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(progComposite, "uCopybookColorRgb"), 1, tintRgb, 0)

        GLES30.glUniform3fv(GLES30.glGetUniformLocation(progComposite, "uPaperBaseRgb"), 1, paperType.baseColorRgb, 0)
        GLES30.glUniform3fv(GLES30.glGetUniformLocation(progComposite, "uInkAbsorptionRgb"), 1, inkColor.absorptionRgb, 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(progComposite, "uHasGoldFlecks"), if (paperType.hasGoldFlecks) 1f else 0f)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(progComposite, "uGridStyle"), gridStyle.shaderCode)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(progComposite, "uGridCount"), gridCols.toFloat(), gridRows.toFloat())
        GLES30.glUniform2f(GLES30.glGetUniformLocation(progComposite, "uCanvasSize"), canvasWidth.toFloat(), canvasHeight.toFloat())
        GLES30.glUniform1i(GLES30.glGetUniformLocation(progComposite, "uShowGrid"), if (gridVisible) 1 else 0)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(progComposite, "uTransparentExport"), if (transparentExport) 1 else 0)

        if (useViewportTransform) {
            val (fitX, fitY) = PaperViewportMath.computeAspectFitScale(
                surfaceWidth, surfaceHeight, canvasWidth, canvasHeight
            )
            val dr: Float
            val dg: Float
            val db: Float
            if (useCustomDeskBg || deskMaterial.followsTheme) {
                dr = customDeskBgRgb[0]
                dg = customDeskBgRgb[1]
                db = customDeskBgRgb[2]
            } else {
                val deskHex = deskMaterial.secondaryHex
                dr = ((deskHex shr 16) and 0xFF) / 255f
                dg = ((deskHex shr 8) and 0xFF) / 255f
                db = (deskHex and 0xFF) / 255f
            }
            GLES30.glUniform2f(GLES30.glGetUniformLocation(progComposite, "uPanOffset"), panX, panY)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(progComposite, "uZoom"), zoom)
            GLES30.glUniform2f(GLES30.glGetUniformLocation(progComposite, "uAspectFitScale"), fitX, fitY)
            GLES30.glUniform3f(GLES30.glGetUniformLocation(progComposite, "uDeskBgRgb"), dr, dg, db)
        } else {
            GLES30.glUniform2f(GLES30.glGetUniformLocation(progComposite, "uPanOffset"), 0f, 0f)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(progComposite, "uZoom"), 1f)
            GLES30.glUniform2f(GLES30.glGetUniformLocation(progComposite, "uAspectFitScale"), 1f, 1f)
            GLES30.glUniform3f(GLES30.glGetUniformLocation(progComposite, "uDeskBgRgb"), 0f, 0f, 0f)
        }

        drawFullscreenQuad()
    }

    private fun renderExportBitmap(
        transparentInkOnly: Boolean,
        includeGrid: Boolean,
        includeCopybook: Boolean
    ): Bitmap {
        val paper = paperFiberFbo ?: return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val fixed = fixedInkFbo ?: return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val wet = wetFboA ?: return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)

        val exportFbo = GlUtils.createFbo(canvasWidth, canvasHeight, preferHalfFloat = false)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, exportFbo.fboId)
        GLES30.glViewport(0, 0, canvasWidth, canvasHeight)
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glDisable(GLES30.GL_BLEND)

        renderCompositePass(
            paper = paper,
            fixed = fixed,
            wet = wet,
            transparentExport = transparentInkOnly,
            gridVisible = includeGrid && !transparentInkOnly,
            copybookVisible = includeCopybook && !transparentInkOnly,
            useViewportTransform = false
        )

        val pixelBuf = ByteBuffer.allocateDirect(canvasWidth * canvasHeight * 4)
            .order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(
            0, 0, canvasWidth, canvasHeight,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixelBuf
        )
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        exportFbo.destroy()

        // Flip GL bottom-up pixels vertically into Android top-down ARGB_8888 Bitmap
        val rowStride = canvasWidth * 4
        val flipped = ByteArray(canvasWidth * canvasHeight * 4)
        val raw = ByteArray(canvasWidth * canvasHeight * 4)
        pixelBuf.rewind()
        pixelBuf.get(raw)
        for (y in 0 until canvasHeight) {
            val srcRow = (canvasHeight - 1 - y) * rowStride
            val dstRow = y * rowStride
            System.arraycopy(raw, srcRow, flipped, dstRow, rowStride)
        }

        val bitmap = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
        bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(flipped))
        return bitmap
    }

    private fun regeneratePaperFiberTexture() {
        val fbo = paperFiberFbo ?: return
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo.fboId)
        GLES30.glViewport(0, 0, fbo.width, fbo.height)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(progPaperGen)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(progPaperGen, "uResolution"), fbo.width.toFloat(), fbo.height.toFloat())
        GLES30.glUniform1f(GLES30.glGetUniformLocation(progPaperGen, "uFiberRoughness"), paperType.fiberRoughness)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(progPaperGen, "uHasGoldFlecks"), if (paperType.hasGoldFlecks) 1f else 0f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(progPaperGen, "uSeed"), paperSeed)
        drawFullscreenQuad()
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun clearInkFbos() {
        listOfNotNull(fixedInkFbo, wetFboA, wetFboB).forEach { target ->
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target.fboId)
            GLES30.glViewport(0, 0, target.width, target.height)
            GLES30.glClearColor(0f, 0f, 0f, 0f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun drawFullscreenQuad() {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, quadBuffer)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun initGlResources() {
        quadBuffer = GlUtils.fullscreenQuadBuffer()
        stampQuadBuffer = GlUtils.fullscreenQuadBuffer()
        stampInstanceBuffer = ByteBuffer.allocateDirect(MAX_STAMPS_PER_BATCH * FLOATS_PER_STAMP_INSTANCE * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

        val vbos = IntArray(3)
        GLES30.glGenBuffers(3, vbos, 0)
        stampInstanceVbo = vbos[0]
        liveRibbonVbo = vbos[1]
        predictedVbo = vbos[2]

        val quadVert = GlUtils.loadShaderSource(context, R.raw.fullscreen_quad_vert)
        progPaperGen = GlUtils.buildProgram(quadVert, GlUtils.loadShaderSource(context, R.raw.paper_fiber_gen_frag), "PaperGen")
        progBrushStamp = GlUtils.buildProgram(
            GlUtils.loadShaderSource(context, R.raw.brush_stamp_vert),
            GlUtils.loadShaderSource(context, R.raw.brush_stamp_frag),
            "BrushStamp"
        )
        progCapillarySim = GlUtils.buildProgram(quadVert, GlUtils.loadShaderSource(context, R.raw.capillary_sim_frag), "CapillarySim")
        progFixation = GlUtils.buildProgram(quadVert, GlUtils.loadShaderSource(context, R.raw.fixation_pass_frag), "Fixation")
        progComposite = GlUtils.buildProgram(quadVert, GlUtils.loadShaderSource(context, R.raw.paper_composite_frag), "Composite")
        progLiveRibbon = GlUtils.buildProgram(
            GlUtils.loadShaderSource(context, R.raw.live_ribbon_vert),
            GlUtils.loadShaderSource(context, R.raw.live_ribbon_frag),
            "LiveRibbon"
        )

        recreateCanvasFbos()
        initCopybookTexture()
    }

    private fun initCopybookTexture() {
        val arr = IntArray(1)
        GLES30.glGenTextures(1, arr, 0)
        copybookTexId = arr[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, copybookTexId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        clearCopybookTexture()
    }

    private fun clearCopybookTexture() {
        if (copybookTexId == 0) return
        val empty = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, copybookTexId)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, empty, 0)
        empty.recycle()
    }

    private fun uploadCopybookTexture(template: CopybookTemplate, fontStyle: CalligraphyFontStyle) {
        if (copybookTexId == 0) initCopybookTexture()
        val bmp = CopybookRasterizer.renderTemplateMask(context, template, fontStyle, canvasWidth, canvasHeight)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, copybookTexId)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
    }

    private fun recreateCanvasFbos() {
        paperFiberFbo?.destroy()
        fixedInkFbo?.destroy()
        wetFboA?.destroy()
        wetFboB?.destroy()

        paperFiberFbo = GlUtils.createFbo(canvasWidth, canvasHeight, preferHalfFloat = false)
        fixedInkFbo = GlUtils.createFbo(canvasWidth, canvasHeight, preferHalfFloat = true)
        wetFboA = GlUtils.createFbo(canvasWidth, canvasHeight, preferHalfFloat = true)
        wetFboB = GlUtils.createFbo(canvasWidth, canvasHeight, preferHalfFloat = true)

        regeneratePaperFiberTexture()
    }

    private fun destroyGlResources() {
        paperFiberFbo?.destroy(); paperFiberFbo = null
        fixedInkFbo?.destroy(); fixedInkFbo = null
        wetFboA?.destroy(); wetFboA = null
        wetFboB?.destroy(); wetFboB = null
        if (copybookTexId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(copybookTexId), 0)
            copybookTexId = 0
        }
        intArrayOf(progPaperGen, progBrushStamp, progCapillarySim, progFixation, progComposite, progLiveRibbon)
            .filter { it != 0 }
            .forEach { GLES30.glDeleteProgram(it) }
        progPaperGen = 0
        val vbos = intArrayOf(stampInstanceVbo, liveRibbonVbo, predictedVbo).filter { it != 0 }.toIntArray()
        if (vbos.isNotEmpty()) GLES30.glDeleteBuffers(vbos.size, vbos, 0)
    }

    private fun initEglDisplay() {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        EGL14.eglInitialize(eglDisplay, version, 0, version, 1)

        val attribList = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, 0x00000040, // EGL_OPENGL_ES3_BIT_KHR
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0)
        eglConfig = configs[0]

        val ctxAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 3,
            EGL14.EGL_NONE
        )
        eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
    }

    private fun createWindowSurface(surface: Surface) {
        val cfg = eglConfig ?: return
        val surfAttribs = intArrayOf(EGL14.EGL_NONE)
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, cfg, surface, surfAttribs, 0)
        EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
        EGL14.eglSwapInterval(eglDisplay, 1)
    }

    private fun destroyWindowSurface() {
        if (eglSurface != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(eglDisplay, eglSurface)
            eglSurface = EGL14.EGL_NO_SURFACE
        }
    }

    private fun destroyEglDisplay() {
        if (eglContext != EGL14.EGL_NO_CONTEXT) {
            EGL14.eglDestroyContext(eglDisplay, eglContext)
            eglContext = EGL14.EGL_NO_CONTEXT
        }
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglTerminate(eglDisplay)
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }
    }
}
