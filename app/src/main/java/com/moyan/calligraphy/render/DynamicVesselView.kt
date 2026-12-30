package com.moyan.calligraphy.render

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.os.Handler
import android.os.HandlerThread
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import com.moyan.calligraphy.R
import com.moyan.calligraphy.engine.InkStateMachine
import java.nio.FloatBuffer
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class VesselMode {
    INKSTONE,
    WATER_BASIN
}

/**
 * Interactive GPU fluid-simulated desk vessel (端砚 Inkstone & 青瓷清水盂 Water Basin).
 * Uses a transparent TextureView + dedicated EGL14 128x128 RGBA16F ping-pong fluid solver:
 * - INKSTONE: real-time 2D shallow-water ink ripples during 蘸墨/研墨 + gravity-driven
 *   glistening ink rivulets draining down the stone bevel rim back into the ink pool during 逼墨!
 * - WATER_BASIN: real-time semi-Lagrangian smoky ink plume dispersion, concentric water
 *   ripples, progressive turbidity clouding, and clear-water flush wave on 换清水!
 */
class DynamicVesselView(
    context: Context,
    private val mode: VesselMode,
    private val inkStateMachine: InkStateMachine
) : TextureView(context), TextureView.SurfaceTextureListener, Choreographer.FrameCallback {

    companion object {
        private const val SIM_RES = 128
    }

    private var thread: HandlerThread? = null
    private var glHandler: Handler? = null
    private var choreographer: Choreographer? = null

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var eglConfig: EGLConfig? = null
    private var windowSurface: Surface? = null

    private var viewW = 256
    private var viewH = 256
    private var progSim = 0
    private var progRender = 0
    private var fboA: GlUtils.FboTarget? = null
    private var fboB: GlUtils.FboTarget? = null
    private lateinit var quadBuf: FloatBuffer

    @Volatile private var attached = false
    @Volatile private var touchActiveMode = 0f // 0=idle, 1=grind, 2=dip/rinse, 3=wipe(逼墨)
    @Volatile private var touchUvX = 0.5f
    @Volatile private var touchUvY = 0.5f
    @Volatile private var touchVelX = 0f
    @Volatile private var touchVelY = 0f
    @Volatile private var touchPressure = 0.6f
    @Volatile private var pendingRimDeposit = 0f
    @Volatile private var pendingDabPulse = 0f
    @Volatile private var dabOriginX = 0.5f
    @Volatile private var dabOriginY = 0.5f
    @Volatile private var pendingPlumeInject = 0f
    @Volatile private var flushPulse = 0f

    // Force-grind mode lets users rub anywhere on inkstone with the inkstick, or naturally on lower 砚堂
    @Volatile var grindToolSelected: Boolean = false
    /** Live touch tracking callback for the 3D sculpted Huizhou inkstick overlay */
    var onVesselTouchChanged: ((uvX: Float, uvY: Float, active: Boolean) -> Unit)? = null
    /** Fires on tap-ink (点墨) or pool dip (蘸墨) to trigger synchronized tactile ripple animation */
    var onInkDabEvent: ((viewFracX: Float, viewFracY: Float, isPoolDip: Boolean, strength: Float) -> Unit)? = null

    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var lastTouchMs = 0L
    private var hapticAccumPx = 0f
    private var lastFrameNanos = 0L
    private var simTimeSec = 0f
    private var activeSimFrames = 120

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    /**
     * Triggers expanding clear-water rinse wave inside the water basin (换清水).
     */
    fun triggerWaterRefreshWave() {
        flushPulse = 1.0f
        activeSimFrames = 240
    }

    /**
     * Triggers a gentle meniscus ripple in the upper ink pool (墨池) when adding water (注水).
     */
    fun triggerAddWaterDropRipple() {
        touchUvX = 0.50f
        touchUvY = 0.725f
        touchPressure = 0.9f
        touchActiveMode = 2f
        activeSimFrames = 200
        postDelayed({
            if (touchActiveMode == 2f && lastTouchMs == 0L) {
                touchActiveMode = 0f
            }
        }, 120L)
    }

    /**
     * Maps Android view coordinates into the exact isotropic [0..1] vessel UV space
     * used by `inkstone_render_frag.glsl` and `basin_render_frag.glsl`.
     */
    private fun mapToIsoUv(x: Float, y: Float, w: Float, h: Float): Pair<Float, Float> {
        val rawU = (x / w).coerceIn(0f, 1f)
        val rawV = (1f - y / h).coerceIn(0f, 1f)
        val aspect = w / h
        var cx = rawU - 0.5f
        var cy = rawV - 0.5f
        if (aspect > 1f) {
            cx *= aspect
        } else {
            cy /= max(aspect, 0.01f)
        }
        return Pair((cx + 0.5f).coerceIn(0f, 1f), (cy + 0.5f).coerceIn(0f, 1f))
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val x = event.x
        val y = event.y
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()
        val (uvX, uvY) = mapToIsoUv(x, y, w, h)
        val rawPress = event.pressure.coerceIn(0.15f, 1f)
        val nowMs = event.eventTime

        when (action) {
            MotionEvent.ACTION_DOWN -> {
                requestUnbufferedDispatch(event)
                parent?.requestDisallowInterceptTouchEvent(true)
                lastTouchX = x
                lastTouchY = y
                lastTouchMs = nowMs
                hapticAccumPx = 0f
                touchUvX = uvX
                touchUvY = uvY
                touchVelX = 0f
                touchVelY = 0f
                touchPressure = rawPress
                classifyAndApplyInteraction(
                    uvX = uvX,
                    uvY = uvY,
                    viewFracX = (x / w).coerceIn(0f, 1f),
                    viewFracY = (y / h).coerceIn(0f, 1f),
                    distPx = 6f,
                    speedPx = 120f,
                    pressure = rawPress,
                    dtSec = 0.016f,
                    isInitialTap = true
                )
                onVesselTouchChanged?.invoke(uvX, uvY, touchActiveMode == 1f)
                activeSimFrames = 560
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = x - lastTouchX
                val dy = y - lastTouchY
                val distPx = hypot(dx, dy)
                val dtSec = max(0.004f, (nowMs - lastTouchMs) / 1000f)
                val speedPx = distPx / dtSec

                touchUvX = uvX
                touchUvY = uvY
                touchVelX = ((dx / w) / dtSec).coerceIn(-4f, 4f)
                touchVelY = ((-dy / h) / dtSec).coerceIn(-4f, 4f)
                touchPressure = rawPress

                classifyAndApplyInteraction(
                    uvX = uvX,
                    uvY = uvY,
                    viewFracX = (x / w).coerceIn(0f, 1f),
                    viewFracY = (y / h).coerceIn(0f, 1f),
                    distPx = distPx,
                    speedPx = speedPx,
                    pressure = rawPress,
                    dtSec = dtSec,
                    isInitialTap = false
                )
                onVesselTouchChanged?.invoke(uvX, uvY, touchActiveMode == 1f)

                // Subtle tactile feedback on OPPO Pad 2 linear motor during grinding & rim wiping
                hapticAccumPx += distPx
                if (hapticAccumPx > 68f) {
                    hapticAccumPx = 0f
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }

                lastTouchX = x
                lastTouchY = y
                lastTouchMs = nowMs
                activeSimFrames = 520
                return true
            }

            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                touchActiveMode = 0f
                touchVelX = 0f
                touchVelY = 0f
                lastTouchMs = 0L
                onVesselTouchChanged?.invoke(uvX, uvY, false)
                inkStateMachine.onInteractionEnd()
                activeSimFrames = 560
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun classifyAndApplyInteraction(
        uvX: Float,
        uvY: Float,
        viewFracX: Float,
        viewFracY: Float,
        distPx: Float,
        speedPx: Float,
        pressure: Float,
        dtSec: Float,
        isInitialTap: Boolean
    ) {
        if (mode == VesselMode.INKSTONE) {
            // Classic Rectangular Duan Inkstone (上池下堂 + 四周砚边可轻点点墨):
            // - Upper sunken 墨池 (y in 0.59..0.86, x in 0.20..0.80) -> DIPPING (蘸墨)
            // - Anywhere around the perimeter rim, bevel lip, or 砚堂 while brush holds ink ->
            //   Tap = 轻轻点墨 (glossy ink bead bloom + gentle tip shaping), Drag = 轻刮逼墨!
            // - Lower 砚堂 when brush is dry (or grindToolSelected) -> GRINDING (研墨)
            val inUpperPool = uvY in 0.59f..0.86f && uvX in 0.20f..0.80f
            val load = inkStateMachine.snapshot().currentBrushLoad
            val brushHasInk = !load.isDry

            when {
                grindToolSelected -> {
                    touchActiveMode = 1f // GRINDING (研墨)
                    inkStateMachine.onGrindInk(distPx, pressure, dtSec)
                }
                inUpperPool -> {
                    touchActiveMode = 2f // DIPPING (蘸墨)
                    inkStateMachine.onDipBrush(distPx, pressure, dtSec)
                    if (isInitialTap) {
                        onInkDabEvent?.invoke(viewFracX, viewFracY, true, 0.85f)
                    }
                }
                brushHasInk -> {
                    touchActiveMode = 3f // 端砚周边点墨 / 逼墨
                    if (isInitialTap) {
                        val dab = inkStateMachine.onDabOnRim(pressure)
                        dabOriginX = uvX
                        dabOriginY = uvY
                        pendingDabPulse = 1.0f
                        pendingRimDeposit = min(1.25f, pendingRimDeposit + dab.depositedRimInk * 1.15f)
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onInkDabEvent?.invoke(viewFracX, viewFracY, false, dab.depositedRimInk)
                    } else {
                        val wipe = inkStateMachine.onWipeOnRim(distPx, pressure, dtSec)
                        pendingRimDeposit = min(1.2f, pendingRimDeposit + wipe.depositedRimInk * 1.35f + 0.12f)
                    }
                }
                else -> {
                    touchActiveMode = 1f // Brush is dry -> rubbing inkstone grinds ink
                    inkStateMachine.onGrindInk(distPx, pressure, dtSec)
                }
            }
        } else {
            // WATER_BASIN: swirling anywhere inside celadon bowl rinses the brush
            touchActiveMode = 1f
            val rinse = inkStateMachine.onRinseBrush(distPx, speedPx, pressure, dtSec)
            pendingPlumeInject = min(1.5f, pendingPlumeInject + rinse.releasedPigment * 2.4f + 0.03f)
        }
    }

    // --- TextureView SurfaceTexture lifecycle ---

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        viewW = max(1, width)
        viewH = max(1, height)
        // Fresh HandlerThread per attach guarantees crash-free foldable fold/unfold transitions
        val freshThread = HandlerThread(
            "MoYan-${mode.name}-${System.nanoTime() and 0xFFFF}",
            android.os.Process.THREAD_PRIORITY_MORE_FAVORABLE
        ).apply { start() }
        thread = freshThread
        val handler = Handler(freshThread.looper)
        glHandler = handler
        handler.post {
            choreographer = Choreographer.getInstance()
            initEgl(surface)
            initGl()
            attached = true
            lastFrameNanos = System.nanoTime()
            activeSimFrames = 180
            // Render first frame immediately so vessels appear cleanly right after fold/unfold
            if (eglSurface != EGL14.EGL_NO_SURFACE) {
                stepSimulation(1f / 60f)
                renderVessel()
                EGL14.eglSwapBuffers(eglDisplay, eglSurface)
            }
            choreographer?.postFrameCallback(this)
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        glHandler?.post {
            viewW = max(1, width)
            viewH = max(1, height)
            activeSimFrames = max(activeSimFrames, 36)
            if (attached && eglSurface != EGL14.EGL_NO_SURFACE) {
                renderVessel()
                EGL14.eglSwapBuffers(eglDisplay, eglSurface)
            }
        }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        attached = false
        val closingThread = thread
        val closingHandler = glHandler
        thread = null
        glHandler = null
        closingHandler?.post {
            choreographer?.removeFrameCallback(this)
            destroyGl()
            destroyEgl()
            runCatching { surface.release() }
            closingThread?.quitSafely()
        } ?: runCatching { surface.release() }
        // Return false because GL thread owns releasing SurfaceTexture cleanly after destroyEgl()
        return false
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    // --- Choreographer Fluid Step + Render Loop ---

    override fun doFrame(frameTimeNanos: Long) {
        if (!attached) return
        val dtSec = if (lastFrameNanos == 0L) {
            1f / 60f
        } else {
            ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0.004f, 0.033f)
        }
        lastFrameNanos = frameTimeNanos
        simTimeSec += dtSec

        if (mode == VesselMode.INKSTONE) {
            inkStateMachine.tickStudioFluid(dtSec)
        }

        if (activeSimFrames > 0 || touchActiveMode > 0.5f || flushPulse > 0.01f) {
            stepSimulation(dtSec)
            renderVessel()
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
            if (touchActiveMode < 0.5f && activeSimFrames > 0) {
                activeSimFrames--
            }
            if (flushPulse > 0f) {
                flushPulse = max(0f, flushPulse - dtSec * 1.15f)
            }
        }

        choreographer?.postFrameCallback(this)
    }

    private fun stepSimulation(dtSec: Float) {
        val src = fboA ?: return
        val dst = fboB ?: return
        val state = inkStateMachine.snapshot()

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, dst.fboId)
        GLES30.glViewport(0, 0, SIM_RES, SIM_RES)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(progSim)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, src.texId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(progSim, "uStateTex"), 0)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(progSim, "uTexelSize"), 1f / SIM_RES, 1f / SIM_RES)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(progSim, "uDt"), dtSec)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(progSim, "uTouchPos"), touchUvX, touchUvY)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(progSim, "uTouchVel"), touchVelX, touchVelY)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(progSim, "uTouchActive"), touchActiveMode)

        if (mode == VesselMode.INKSTONE) {
            val rimDep = pendingRimDeposit
            pendingRimDeposit *= 0.42f
            if (pendingRimDeposit < 0.004f) pendingRimDeposit = 0f

            val dabP = pendingDabPulse
            pendingDabPulse *= 0.64f
            if (pendingDabPulse < 0.008f) pendingDabPulse = 0f

            GLES30.glUniform1f(GLES30.glGetUniformLocation(progSim, "uTouchPressure"), touchPressure)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(progSim, "uPoolConcentration"), state.inkstoneConcentration)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(progSim, "uRimDepositAmount"), rimDep)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(progSim, "uDabPulse"), dabP)
            GLES30.glUniform2f(GLES30.glGetUniformLocation(progSim, "uDabOrigin"), dabOriginX, dabOriginY)
        } else {
            val plume = pendingPlumeInject
            pendingPlumeInject *= 0.25f
            if (pendingPlumeInject < 0.002f) pendingPlumeInject = 0f
            GLES30.glUniform1f(GLES30.glGetUniformLocation(progSim, "uTime"), simTimeSec)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(progSim, "uInjectedPigment"), plume)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(progSim, "uFlushPulse"), flushPulse)
        }

        drawQuad()
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)

        // Ping-pong swap
        fboA = dst
        fboB = src
    }

    private fun renderVessel() {
        val stateTex = fboA ?: return
        val studio = inkStateMachine.snapshot()
        val inkAbs = studio.activeColor.absorptionRgb
        // Invert absorption roughly to derive tint preview (e.g. cinnabar glows crimson in inkstone!)
        val tintR = (1f - inkAbs[0] * 0.85f).coerceIn(0.05f, 1f)
        val tintG = (1f - inkAbs[1] * 0.85f).coerceIn(0.05f, 1f)
        val tintB = (1f - inkAbs[2] * 0.85f).coerceIn(0.05f, 1f)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, viewW, viewH)
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glDisable(GLES30.GL_BLEND)

        GLES30.glUseProgram(progRender)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, stateTex.texId)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(progRender, "uStateTex"), 0)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(progRender, "uTexelSize"), 1f / SIM_RES, 1f / SIM_RES)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(progRender, "uViewAspect"), viewW.toFloat() / max(1, viewH).toFloat())
        GLES30.glUniform3f(GLES30.glGetUniformLocation(progRender, "uInkTintRgb"), tintR, tintG, tintB)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(progRender, "uTouchPos"), touchUvX, touchUvY)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(progRender, "uTouchActive"), touchActiveMode)

        if (mode == VesselMode.INKSTONE) {
            GLES30.glUniform1f(GLES30.glGetUniformLocation(progRender, "uPoolConcentration"), studio.inkstoneConcentration)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(progRender, "uPoolVolume"), studio.inkstonePoolVolume)
        } else {
            GLES30.glUniform1f(GLES30.glGetUniformLocation(progRender, "uWaterTurbidity"), studio.waterTurbidity)
        }

        drawQuad()
    }

    private fun drawQuad() {
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, quadBuf)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun initGl() {
        quadBuf = GlUtils.fullscreenQuadBuffer()
        val vertSrc = GlUtils.loadShaderSource(context, R.raw.fullscreen_quad_vert)
        if (mode == VesselMode.INKSTONE) {
            progSim = GlUtils.buildProgram(vertSrc, GlUtils.loadShaderSource(context, R.raw.inkstone_sim_frag), "InkstoneSim")
            progRender = GlUtils.buildProgram(vertSrc, GlUtils.loadShaderSource(context, R.raw.inkstone_render_frag), "InkstoneRender")
        } else {
            progSim = GlUtils.buildProgram(vertSrc, GlUtils.loadShaderSource(context, R.raw.basin_sim_frag), "BasinSim")
            progRender = GlUtils.buildProgram(vertSrc, GlUtils.loadShaderSource(context, R.raw.basin_render_frag), "BasinRender")
        }
        fboA = GlUtils.createFbo(SIM_RES, SIM_RES, preferHalfFloat = true)
        fboB = GlUtils.createFbo(SIM_RES, SIM_RES, preferHalfFloat = true)
    }

    private fun destroyGl() {
        fboA?.destroy(); fboA = null
        fboB?.destroy(); fboB = null
        if (progSim != 0) GLES30.glDeleteProgram(progSim)
        if (progRender != 0) GLES30.glDeleteProgram(progRender)
        progSim = 0
        progRender = 0
    }

    private fun initEgl(surfaceTexture: SurfaceTexture) {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        EGL14.eglInitialize(eglDisplay, version, 0, version, 1)

        val attribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, 0x00000040,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val num = IntArray(1)
        EGL14.eglChooseConfig(eglDisplay, attribs, 0, configs, 0, 1, num, 0)
        eglConfig = configs[0]

        eglContext = EGL14.eglCreateContext(
            eglDisplay,
            eglConfig,
            EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE),
            0
        )

        windowSurface = Surface(surfaceTexture)
        eglSurface = EGL14.eglCreateWindowSurface(
            eglDisplay,
            eglConfig,
            windowSurface,
            intArrayOf(EGL14.EGL_NONE),
            0
        )
        EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
        EGL14.eglSwapInterval(eglDisplay, 1)
    }

    private fun destroyEgl() {
        if (eglSurface != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(eglDisplay, eglSurface)
            eglSurface = EGL14.EGL_NO_SURFACE
        }
        windowSurface?.release()
        windowSurface = null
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
