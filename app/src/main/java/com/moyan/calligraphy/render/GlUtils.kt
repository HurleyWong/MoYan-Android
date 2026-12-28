package com.moyan.calligraphy.render

import android.content.Context
import android.opengl.GLES30
import android.util.Log
import androidx.annotation.RawRes
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * OpenGL ES 3.0 helper utilities with Mali-G710 (OPPO Pad 2) float-FBO detection
 * and safe RGBA8 fallback for emulators.
 */
object GlUtils {
    private const val TAG = "MoYanGL"

    fun loadShaderSource(context: Context, @RawRes rawResId: Int): String {
        return context.resources.openRawResource(rawResId).bufferedReader().use { it.readText() }
    }

    fun buildProgram(vertexSrc: String, fragmentSrc: String, debugName: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc, "$debugName.vert")
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc, "$debugName.frag")
        val program = GLES30.glCreateProgram()
        GLES30.glAttachShader(program, vs)
        GLES30.glAttachShader(program, fs)
        GLES30.glLinkProgram(program)

        val status = IntArray(1)
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(program)
            GLES30.glDeleteProgram(program)
            throw IllegalStateException("GL program link failed ($debugName): $log")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return program
    }

    private fun compileShader(type: Int, src: String, label: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            throw IllegalStateException("GL shader compile failed ($label): $log")
        }
        return shader
    }

    fun createFloatBuffer(data: FloatArray): FloatBuffer {
        return ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(data)
                position(0)
            }
    }

    fun supportsHalfFloatRenderTarget(): Boolean {
        val exts = GLES30.glGetString(GLES30.GL_EXTENSIONS) ?: ""
        return exts.contains("EXT_color_buffer_float") ||
            exts.contains("EXT_color_buffer_half_float")
    }

    data class FboTarget(
        val fboId: Int,
        val texId: Int,
        val width: Int,
        val height: Int,
        val isHalfFloat: Boolean
    ) {
        fun destroy() {
            GLES30.glDeleteFramebuffers(1, intArrayOf(fboId), 0)
            GLES30.glDeleteTextures(1, intArrayOf(texId), 0)
        }
    }

    fun createFbo(width: Int, height: Int, preferHalfFloat: Boolean): FboTarget {
        val useFloat = preferHalfFloat && supportsHalfFloatRenderTarget()
        val fboArr = IntArray(1)
        val texArr = IntArray(1)
        GLES30.glGenFramebuffers(1, fboArr, 0)
        GLES30.glGenTextures(1, texArr, 0)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texArr[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        val internalFormat = if (useFloat) GLES30.GL_RGBA16F else GLES30.GL_RGBA8
        val dataType = if (useFloat) GLES30.GL_HALF_FLOAT else GLES30.GL_UNSIGNED_BYTE
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D,
            0,
            internalFormat,
            width,
            height,
            0,
            GLES30.GL_RGBA,
            dataType,
            null
        )

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fboArr[0])
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER,
            GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,
            texArr[0],
            0
        )

        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        if (status != GLES30.GL_FRAMEBUFFER_COMPLETE && useFloat) {
            Log.w(TAG, "RGBA16F FBO incomplete ($status), falling back to RGBA8")
            GLES30.glTexImage2D(
                GLES30.GL_TEXTURE_2D,
                0,
                GLES30.GL_RGBA8,
                width,
                height,
                0,
                GLES30.GL_RGBA,
                GLES30.GL_UNSIGNED_BYTE,
                null
            )
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            return FboTarget(fboArr[0], texArr[0], width, height, false)
        }

        // Clear newly created FBO to zero
        GLES30.glViewport(0, 0, width, height)
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)

        return FboTarget(fboArr[0], texArr[0], width, height, useFloat)
    }

    fun fullscreenQuadBuffer(): FloatBuffer = createFloatBuffer(
        floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f
        )
    )
}
