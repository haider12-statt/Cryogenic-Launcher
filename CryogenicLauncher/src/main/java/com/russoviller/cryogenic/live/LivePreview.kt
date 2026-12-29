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

package com.russoviller.cryogenic.live

import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.view.Surface
import android.view.TextureView

/**
 * Prévia da transmissão: a tela (TextureView) entrega a sua superfície e o [LiveService] desenha
 * nela o mesmo quadro enviado para a live, com a tela bloqueada/PNG incluída. No launcher (mesmo
 * processo do serviço) direto; no jogo, a superfície vai ao serviço pelo [LiveClient]. Thread principal.
 */
internal object LivePreview {
    private class Target(val surface: Surface, var width: Int, var height: Int)

    /** Superfícies abertas; a de cima (a última, ex.: tela cheia) é a que recebe a prévia. */
    private val targets = ArrayList<Target>()

    /**
     * Este processo é o do [LiveService] (launcher)? No jogo (outro processo) a superfície é mandada
     * ao serviço por [LiveClient.sendPreview].
     */
    private val serviceProcess: Boolean by lazy {
        val name = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 28) android.app.Application.getProcessName()
            else java.io.File("/proc/self/cmdline").readText().trimEnd('\u0000')
        }.getOrNull().orEmpty()
        !name.contains(':')
    }

    /** Manda a prévia de cima ao serviço (só fora do processo do serviço). */
    private fun pushRemote() {
        if (serviceProcess) return
        val top = targets.lastOrNull()
        LiveClient.sendPreview(top?.surface, top?.width ?: 0, top?.height ?: 0)
    }

    /** Ligou (de novo) ao serviço: reenvia a prévia aberta. */
    fun resendRemote() {
        if (!serviceProcess && targets.isNotEmpty()) pushRemote()
    }

    /** Definido pelo serviço enquanto a live roda: (superfície ou null, largura, altura). */
    var listener: ((Surface?, Int, Int) -> Unit)? = null
        set(value) {
            field = value
            targets.lastOrNull()?.let { value?.invoke(it.surface, it.width, it.height) }
        }

    fun attach(s: Surface, w: Int, h: Int) {
        targets.removeAll { it.surface === s }
        targets.add(Target(s, w, h))
        listener?.invoke(s, w, h)
        pushRemote()
    }

    /** Mudou de tamanho: só reaplica se for a que está recebendo a prévia. */
    fun resize(s: Surface, w: Int, h: Int) {
        val t = targets.firstOrNull { it.surface === s } ?: return
        t.width = w
        t.height = h
        if (targets.lastOrNull() === t) {
            listener?.invoke(s, w, h)
            pushRemote()
        }
    }

    fun detach(s: Surface) {
        val wasTop = targets.lastOrNull()?.surface === s
        targets.removeAll { it.surface === s }
        if (!wasTop) return
        // a tela cheia fechou: a prévia volta para a telinha
        val top = targets.lastOrNull()
        listener?.invoke(top?.surface, top?.width ?: 0, top?.height ?: 0)
        pushRemote()
    }

    /** TextureView que se liga sozinha à prévia. */
    fun createView(context: android.content.Context): TextureView = TextureView(context).apply {
        isOpaque = false
        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            private var current: Surface? = null

            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                val s = Surface(st)
                current = s
                attach(s, w, h)
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                current?.let { resize(it, w, h) }
            }

            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                val s = current
                current = null
                s?.let { detach(it) }
                // solta depois: a thread de vídeo pode estar terminando um quadro nesta superfície
                Handler(Looper.getMainLooper()).postDelayed({
                    runCatching { s?.release() }
                    runCatching { st.release() }
                }, 500L)
                return false
            }

            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
    }
}
