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

package com.russoviller.cryogenic.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.ColorSpace
import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.Shader
import android.hardware.HardwareBuffer
import android.media.Image
import android.media.ImageReader
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.time.Duration

/**
 * O fundo que se mexe (vídeo, GIF) numa imagem só: os vidros leem dela como leem a do fundo parado. Sem ela, cada vidro refazia o pedaço
 * dele em duas camadas próprias a cada quadro do vídeo, e uma tela tem uns vinte vidros.
 *
 * Quem desenha a imagem é a thread de desenho do Android, sem a tela esperar por ela: os vidros usam a mais nova que já terminou, um ou
 * dois quadros atrás do vídeo.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class BackdropMirror(val width: Int, val height: Int) {
    private val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, IMAGES, HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT)
    private val sheet = Sheet()
    private val renderer = HardwareRenderer().apply {
        isOpaque = false
        sheet.fill(this)
        setSurface(reader.surface)
        start()
    }

    /** as que os vidros ainda podem estar lendo */
    private val held = ArrayDeque<Image>()
    /** chegou, mas a GPU ainda não terminou de desenhar nela */
    private var coming: Image? = null
    /** quando a que ainda não chegou foi pedida (0 = nenhuma) */
    private var askedAt = 0L
    private var shader: BitmapShader? = null

    /** Pede a imagem de como o fundo está agora. Uma de cada vez: a fila cheia faria a thread de desenho parar. */
    fun ask(density: Density, direction: LayoutDirection, backdrop: GraphicsLayer) {
        val now = SystemClock.uptimeMillis()
        if (coming != null || (askedAt != 0L && now - askedAt < LOST_MS)) return
        sheet.record(density, direction, width, height) { drawLayer(backdrop) }
        val result = renderer.createRenderRequest().setWaitForPresent(false).syncAndDraw()
        check(result and (HardwareRenderer.SYNC_LOST_SURFACE_REWARD_IF_FOUND or HardwareRenderer.SYNC_CONTEXT_IS_STOPPED) == 0) { "The surface was lost ($result)" }
        if (result and HardwareRenderer.SYNC_FRAME_DROPPED == 0) askedAt = now
    }

    /** A mais nova que já está pronta; null = nenhuma ainda. */
    fun latest(): BitmapShader? {
        val image = coming ?: reader.acquireLatestImage()?.also { coming = it; askedAt = 0L } ?: return shader
        if (!image.fence.use { !it.isValid || it.await(Duration.ZERO) }) return shader
        coming = null
        val bitmap = image.hardwareBuffer?.use { Bitmap.wrapHardwareBuffer(it, ColorSpace.get(ColorSpace.Named.SRGB)) }
        held.addLast(image)
        while (held.size > KEEP) held.removeFirst().close()
        if (bitmap != null) shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR }
        return shader
    }

    fun close() {
        renderer.stop()
        renderer.destroy()
        coming?.close()
        coming = null
        while (held.isNotEmpty()) held.removeFirst().close()
        reader.close()
        shader = null
    }

    private companion object {
        /** a que os vidros leem e a de antes dela, que um quadro ainda na fila pode estar lendo */
        const val KEEP = 2
        /** essas, a que está chegando e a que o Android troca por uma mais nova */
        const val IMAGES = KEEP + 2
        /** uma imagem que não chegou nesse tempo não vem mais */
        const val LOST_MS = 500L
    }
}
