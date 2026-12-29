/*
 * Cryogenic Launcher
 * Copyright (C) 2026 RussoViller
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 *
 * Additional terms under Section 7 of the License: see RVCLapk1.2.md, Section 3.
 */

package com.russoviller.petlib

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.util.Log
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val TAG = "PetGl"

internal const val VERTEX_SHADER = """
attribute vec3 aPos; attribute vec2 aUv; attribute float aLight;
varying vec2 vUv; varying float vLight;
void main() { gl_Position = vec4(aPos, 1.0); vUv = aUv; vLight = aLight; }
"""

/** A conta da luz é a mesma do desenho feito pelo processador (sRGB), só que resolvida em uma linha. */
internal const val FRAGMENT_SHADER = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D uSkin;
varying vec2 vUv; varying float vLight;
void main() {
    vec4 c = texture2D(uSkin, vUv);
    if (c.a < 0.0625) discard;
    vec3 lit = clamp((c.rgb + 0.055) * vLight - 0.055, 0.0, 1.0);
    gl_FragColor = vec4(lit * c.a, c.a);
}
"""

/**
 * Desenha o personagem com a placa de vídeo.
 *
 * Antes cada ponto da imagem era calculado pelo processador, copiado para um bitmap e copiado de novo para a tela: caro a ponto de a
 * prévia ficar presa em 20 ou 30 quadros por segundo e ainda disputar os núcleos com o resto da interface. São uns 400 triângulos:
 * para a placa de vídeo não é nada. Tudo aqui roda na thread de desenho do [PetController].
 */
internal class PetGl {
    enum class Result { DRAWN, SURFACE_LOST, UNAVAILABLE }

    private var display: EGLDisplay? = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext? = EGL14.EGL_NO_CONTEXT
    private var config: EGLConfig? = null
    private var window: EGLSurface? = EGL14.EGL_NO_SURFACE
    private var owner: Surface? = null
    private var program = 0
    private var aPos = 0; private var aUv = 0; private var aLight = 0
    private val textures = IntArray(2)
    private var capeReady = false
    private val vertices: ByteBuffer = ByteBuffer.allocateDirect(MAX_VERTICES * STRIDE).order(ByteOrder.nativeOrder())
    private val floats = vertices.asFloatBuffer()

    /** a pele ou a capa mudou: manda de novo para a placa de vídeo no próximo quadro */
    var skinChanged = true
    var capeChanged = true

    /** [area] = onde fica o quadrado do modelo dentro da superfície (esquerda, topo, lado); o que passar da borda é cortado de graça */
    fun draw(surface: Surface, width: Int, height: Int, area: IntArray?, ptr: Long, dt: Float): Result {
        if (!open()) return Result.UNAVAILABLE
        if (owner !== surface && !attach(surface)) return if (failedSurfaces >= 3) Result.UNAVAILABLE else Result.SURFACE_LOST
        val left = area?.get(0) ?: 0; val top = area?.get(1) ?: 0; val w = area?.get(2) ?: width; val h = area?.get(2) ?: height
        val counts = PetLibNative.nativeMesh(ptr, w, h, dt, vertices)
        if (counts < 0) return Result.UNAVAILABLE
        upload(ptr)
        GLES20.glViewport(0, 0, width, height)
        GLES20.glDisable(GLES20.GL_SCISSOR_TEST); GLES20.glDepthMask(true)
        GLES20.glClearColor(0f, 0f, 0f, 0f); GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        GLES20.glViewport(left, height - top - h, w, h)
        GLES20.glUseProgram(program)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST); GLES20.glDepthFunc(GLES20.GL_LESS)
        GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        point(aPos, 3, 0); point(aUv, 2, 3); point(aLight, 1, 5)
        val skin = counts and 1023; val cape = (counts shr 10) and 1023; val outer = (counts shr 20) and 1023
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        part(textures[0], 0, skin)
        if (capeReady) part(textures[1], skin, cape)
        part(textures[0], skin + cape, outer)
        if (!EGL14.eglSwapBuffers(display, window)) {
            Log.w(TAG, "Swap failed: 0x${Integer.toHexString(EGL14.eglGetError())}")
            detach()
            return Result.SURFACE_LOST
        }
        failedSurfaces = 0
        return Result.DRAWN
    }

    private fun part(texture: Int, first: Int, count: Int) {
        if (count == 0) return
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, first, count)
    }

    private fun point(attribute: Int, size: Int, offset: Int) {
        floats.position(offset)
        GLES20.glEnableVertexAttribArray(attribute)
        GLES20.glVertexAttribPointer(attribute, size, GLES20.GL_FLOAT, false, STRIDE, floats)
    }

    private fun upload(ptr: Long) {
        for (cape in booleanArrayOf(false, true)) {
            if (if (cape) !capeChanged else !skinChanged) continue
            if (cape) capeChanged = false else skinChanged = false
            val size = PetLibNative.nativeTextureSize(ptr, cape); val w = size ushr 16; val h = size and 0xFFFF
            if (cape) capeReady = size != 0
            if (size == 0) continue
            val pixels = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
            if (!PetLibNative.nativeTexture(ptr, cape, pixels)) continue
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[if (cape) 1 else 0])
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
        }
    }

    private var broken = false
    private var failedSurfaces = 0

    private fun open(): Boolean {
        if (broken) return false
        if (config != null && context != null && context != EGL14.EGL_NO_CONTEXT) return true
        return runCatching {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val version = IntArray(2)
            check(display != null && display != EGL14.EGL_NO_DISPLAY && EGL14.eglInitialize(display, version, 0, version, 1)) { "no display" }
            //com suavização das bordas; sem ela em aparelho que não oferece
            config = checkNotNull(choose(4) ?: choose(0)) { "no config" }
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            check(context != null && context != EGL14.EGL_NO_CONTEXT) { "no context" }
            true
        }.getOrElse { fail(it); false }
    }

    private fun choose(samples: Int): EGLConfig? {
        val wanted = intArrayOf(
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0, EGL14.EGL_SAMPLES, samples, EGL14.EGL_NONE
        )
        val found = arrayOfNulls<EGLConfig>(1); val count = IntArray(1)
        return if (EGL14.eglChooseConfig(display, wanted, 0, found, 0, 1, count, 0) && count[0] > 0) found[0] else null
    }

    private fun attach(surface: Surface): Boolean {
        detach()
        val made = runCatching { EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0) }.getOrNull()
        if (made == null || made == EGL14.EGL_NO_SURFACE || !EGL14.eglMakeCurrent(display, made, made, context)) {
            Log.w(TAG, "Surface refused: 0x${Integer.toHexString(EGL14.eglGetError())}")
            if (made != null && made != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, made)
            failedSurfaces++
            return false
        }
        window = made; owner = surface
        if (program == 0 && !build()) return false
        return true
    }

    private fun build(): Boolean = runCatching {
        fun shader(type: Int, source: String): Int {
            val id = GLES20.glCreateShader(type); GLES20.glShaderSource(id, source); GLES20.glCompileShader(id)
            val ok = IntArray(1); GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "shader: ${GLES20.glGetShaderInfoLog(id)}" }
            return id
        }
        val v = shader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER); val f = shader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        val p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, v); GLES20.glAttachShader(p, f); GLES20.glLinkProgram(p)
        val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "program: ${GLES20.glGetProgramInfoLog(p)}" }
        GLES20.glDeleteShader(v); GLES20.glDeleteShader(f)
        aPos = GLES20.glGetAttribLocation(p, "aPos"); aUv = GLES20.glGetAttribLocation(p, "aUv"); aLight = GLES20.glGetAttribLocation(p, "aLight")
        GLES20.glGenTextures(2, textures, 0)
        for (t in textures) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t)
            for (k in intArrayOf(GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k, GLES20.GL_NEAREST)
            for (k in intArrayOf(GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T)) GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, k, GLES20.GL_CLAMP_TO_EDGE)
        }
        skinChanged = true; capeChanged = true
        program = p
        true
    }.getOrElse { fail(it); false }

    private fun fail(why: Throwable) { Log.w(TAG, "GPU preview unavailable, drawing with the CPU", why); broken = true; failedSurfaces = 3; close() }

    /** Solta a superfície (a tela saiu); o resto continua pronto para a próxima. */
    fun detach() {
        if (window != null && window != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, window)
        }
        window = EGL14.EGL_NO_SURFACE; owner = null
    }

    fun close() {
        runCatching {
            detach()
            //o display é do processo inteiro (a Hyoka e o jogo também usam): não se encerra aqui
            if (context != null && context != EGL14.EGL_NO_CONTEXT) { EGL14.eglDestroyContext(display, context); EGL14.eglReleaseThread() }
        }
        context = EGL14.EGL_NO_CONTEXT; config = null; program = 0
    }

    private companion object {
        /** 13 caixas de 6 faces, 2 triângulos por face; 6 números por vértice */
        const val MAX_VERTICES = 13 * 36
        const val STRIDE = 6 * 4
    }
}
