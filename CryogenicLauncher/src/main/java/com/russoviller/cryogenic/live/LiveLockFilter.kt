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

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.Paint
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.annotation.RequiresApi
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import com.pedro.encoder.input.gl.render.filters.BaseFilterRender
import com.pedro.encoder.utils.gl.GlUtil
import com.russoviller.cryogenic.extras.CryoWallpaperLibrary
import com.russoviller.cryogenic.utils.logging.Logger
import java.io.File
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.roundToInt

/**
 * Tela bloqueada: quem assiste vê só a imagem, o GIF ou o vídeo escolhido, inteiro e sobre fundo preto. A tela do celular nunca é lida
 * aqui: enquanto a imagem abre, ou se ela não abrir, a live fica preta.
 */
internal class LiveLockFilter(private var path: String, private val sound: LiveLockSound) : BaseFilterRender() {
    private var program = -1
    private var aPosition = -1; private var aCoord = -1
    private var uFit = -1; private var uPicture = -1; private var uClip = -1; private var uClipMatrix = -1; private var uOnClip = -1
    /** [0] = a imagem ou o quadro do GIF; [1] = o vídeo */
    private val textures = IntArray(2)
    private var film: LiveSheetFilter.Sheet? = null
    /** quanto do vídeo a imagem ocupa, de lado e de altura (0 = nenhuma) */
    private var fitX = 0f; private var fitY = 0f
    private var storedW = 0; private var storedH = 0
    @Volatile private var painter: LiveLockPainter? = null
    private var over = false

    /** Troca a imagem sem mexer no vídeo: a de antes fica até a nova aparecer. */
    @Synchronized fun show(path: String) { if (path != this.path) { this.path = path; painter?.show(path) } }

    /** A tela foi aberta ou a live acabou: para de desenhar. Pode ser chamado de qualquer thread, mais de uma vez. */
    @Synchronized fun stop() { over = true; painter?.stop(); painter = null }

    override fun initGlFilter(context: Context) {
        program = GlUtil.createProgram(VERTEX, FRAGMENT)
        aPosition = GLES20.glGetAttribLocation(program, "aPosition"); aCoord = GLES20.glGetAttribLocation(program, "aCoord")
        uFit = GLES20.glGetUniformLocation(program, "uFit"); uPicture = GLES20.glGetUniformLocation(program, "uPicture")
        uClip = GLES20.glGetUniformLocation(program, "uClip"); uClipMatrix = GLES20.glGetUniformLocation(program, "uClipMatrix"); uOnClip = GLES20.glGetUniformLocation(program, "uOnClip")
        GlUtil.createExternalTextures(1, textures, 1)
        GLES20.glGenTextures(1, textures, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        val w = getWidth(); val h = getHeight()
        val sheet = LiveSheetFilter.Sheet(textures[1])
        synchronized(this) {
            if (over) sheet.close() else {
                film = sheet
                painter = LiveLockPainter(context.applicationContext, w, h, sheet, sound).also { it.show(path) }
            }
        }
    }

    override fun drawFilter() {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textures[0])
        val p = painter
        p?.take(::store)
        val f = film
        if (p?.opening == false) f?.update()
        val clip = p?.clip
        val onClip = clip != null && f?.used == true
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textures[1])
        GLES20.glUseProgram(program)
        GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, LiveSheetFilter.POSITION); GLES20.glEnableVertexAttribArray(aPosition)
        GLES20.glVertexAttribPointer(aCoord, 2, GLES20.GL_FLOAT, false, 0, LiveSheetFilter.COORD); GLES20.glEnableVertexAttribArray(aCoord)
        if (onClip) fit(clip!!.width, clip.height) { x, y -> GLES20.glUniform2f(uFit, x, y) } else GLES20.glUniform2f(uFit, fitX, fitY)
        GLES20.glUniform1f(uOnClip, if (onClip) 1f else 0f)
        if (f != null) GLES20.glUniformMatrix4fv(uClipMatrix, 1, false, f.matrix, 0)
        GLES20.glUniform1i(uPicture, 0); GLES20.glUniform1i(uClip, 1)
    }

    /** Quanto da live uma imagem deste tamanho ocupa, inteira. */
    private inline fun fit(w: Int, h: Int, use: (Float, Float) -> Unit) {
        val k = minOf(getWidth() / w.toFloat(), getHeight() / h.toFloat())
        use(w * k / getWidth(), h * k / getHeight())
    }

    /** O desenho novo vai para a placa de vídeo. */
    private fun store(picture: Bitmap?) {
        if (picture == null) { fitX = 0f; fitY = 0f; return }
        if (picture.width == storedW && picture.height == storedH) GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, picture)
        else GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, picture, 0)
        storedW = picture.width; storedH = picture.height
        fit(storedW, storedH) { x, y -> fitX = x; fitY = y }
    }

    override fun disableResources() {
        GlUtil.disableResources(aPosition, aCoord)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
    }

    override fun release() {
        stop()
        GLES20.glDeleteProgram(program)
        GLES20.glDeleteTextures(2, textures, 0)
    }

    private companion object {
        const val VERTEX = """
attribute vec4 aPosition;
attribute vec4 aCoord;
uniform vec2 uFit;
uniform mat4 uClipMatrix;
varying vec2 vPicture;
varying vec2 vClip;
void main() {
  gl_Position = vec4(aPosition.xy * uFit, 0.0, 1.0);
  vPicture = vec2(aCoord.x, 1.0 - aCoord.y);
  vClip = (uClipMatrix * vec4(aCoord.xy, 0.0, 1.0)).xy;
}
"""
        const val FRAGMENT = """#extension GL_OES_EGL_image_external : require
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D uPicture;
uniform samplerExternalOES uClip;
uniform float uOnClip;
varying vec2 vPicture;
varying vec2 vClip;
void main() {
  gl_FragColor = vec4(mix(texture2D(uPicture, vPicture).rgb, texture2D(uClip, vClip).rgb, uOnClip), 1.0);
}
"""
    }
}

/**
 * Abre a tela bloqueada numa thread só dela, e a live pega cada desenho com [take]. Imagem parada: um desenho e pronto, sem nada guardado
 * na memória depois. GIF: um desenho a cada quadro dele, só com o quadro da vez na memória. Vídeo: o decodificador do celular desenha
 * direto em [film], e o som vai do player para a live sem tocar no celular (ver [LiveLockSound]).
 */
@OptIn(UnstableApi::class)
internal class LiveLockPainter(private val context: Context, private val width: Int, private val height: Int, private val film: LiveSheetFilter.Sheet, private val sound: LiveLockSound) {
    /** O vídeo que está aparecendo, no tamanho em que ele deve ser visto. */
    class Clip(val width: Int, val height: Int)

    private class Picture(
        val w: Int, val h: Int, val moving: Boolean, val draw: (Canvas) -> Unit,
        val play: () -> Unit = {}, val close: () -> Unit = {},
        /** o Android guarda quem ouve o GIF só de longe: sem isto ele é jogado fora e o GIF para */
        @Suppress("unused") val keep: Any? = null
    )

    private val thread = HandlerThread("CryoLiveLock").apply { start() }
    private val handler = Handler(thread.looper)
    private var picture: Picture? = null
    private var player: ExoPlayer? = null
    /** outro vídeo está abrindo: o último quadro do anterior fica parado, para o novo não sair esticado no tamanho dele */
    @Volatile var opening = false
        private set
    /** `null` = o que vale é o desenho de [take] */
    @Volatile var clip: Clip? = null
        private set

    private val lock = ReentrantLock()
    /** o desenho da vez e se o vídeo já o pegou */
    private var sheet: Bitmap? = null
    private var once = false
    @Volatile private var fresh = false
    private val again = Runnable { paint() }

    init { film.open(width, height, handler) }

    fun show(path: String) {
        handler.post {
            picture?.close?.invoke()
            picture = null
            handler.removeCallbacks(again)
            endFilm()
            //um desenho que a live ainda não pegou não pode entrar por cima do que vem agora
            lock.withLock { fresh = false }
            if (LiveConfig.isVideo(path)) {
                runCatching { openFilm(path) }.onFailure { Logger.warning(TAG, "Could not open the lock screen video: ${it.message}"); endFilm(); paint(now = true) }
                return@post
            }
            picture = if (path.isEmpty()) null else runCatching { open(path) }
                .onFailure { Logger.warning(TAG, "Could not open the lock screen picture: ${it.message}") }.getOrNull()
            paint(now = true)
            picture?.play?.invoke()
        }
    }

    /** Entrega o desenho, se houver um novo (`null` = tela preta). Nunca faz o vídeo esperar. */
    fun take(use: (Bitmap?) -> Unit) {
        if (!fresh || !lock.tryLock()) return
        try {
            fresh = false
            use(sheet)
            clip = null
            if (once) { sheet?.recycle(); sheet = null }
        } finally {
            lock.unlock()
        }
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        handler.post {
            picture?.close?.invoke(); picture = null
            endFilm()
            film.close()
            lock.withLock { fresh = false; sheet?.recycle(); sheet = null }
        }
        thread.quitSafely()
    }

    private fun paint(now: Boolean = false) {
        handler.removeCallbacks(again)
        //o vídeo ainda não pegou o de antes: não adianta desenhar outro
        if (fresh && !now) { handler.postDelayed(again, WAIT_MS); return }
        lock.withLock {
            val p = picture
            val drawn = p != null && runCatching {
                val k = minOf(width / p.w.toFloat(), height / p.h.toFloat(), 1f)
                val w = (p.w * k).roundToInt().coerceAtLeast(1); val h = (p.h * k).roundToInt().coerceAtLeast(1)
                val b = sheet?.takeIf { it.width == w && it.height == h } ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { sheet?.recycle(); sheet = it }
                b.eraseColor(Color.BLACK)
                Canvas(b).apply { scale(w / p.w.toFloat(), h / p.h.toFloat()); clipRect(0, 0, p.w, p.h) }.let(p.draw)
            }.onFailure { Logger.warning(TAG, "Could not draw the lock screen picture: ${it.message}") }.isSuccess
            if (!drawn) { sheet?.recycle(); sheet = null }
            once = p?.moving != true
            fresh = true
        }
    }

    private fun endFilm() { val p = player ?: return; player = null; sound.close(); runCatching { p.release() } }

    private fun openFilm(path: String) {
        //arquivo local que se repete: poucos segundos guardados bastam
        val buffers = DefaultLoadControl.Builder().setBufferDurationsMs(1_500, 4_000, 500, 1_000).setTargetBufferBytes(6 * 1024 * 1024).setPrioritizeTimeOverSizeThresholds(true).build()
        opening = true
        sound.open()
        val p = ExoPlayer.Builder(context, LiveLockSound.Renderers(context, sound).setEnableDecoderFallback(true)).setLoadControl(buffers).setLooper(thread.looper).build()
        player = p
        p.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), false)
        p.repeatMode = Player.REPEAT_MODE_ONE
        p.addListener(object : Player.Listener {
            private var errors = 0
            private var shown = false
            override fun onIsPlayingChanged(isPlaying: Boolean) { if (p === player) sound.play(isPlaying) }
            override fun onVideoSizeChanged(videoSize: VideoSize) { if (shown) publish() }
            override fun onRenderedFirstFrame() { shown = true; errors = 0; publish() }
            private fun publish() {
                val size = p.videoSize
                if (p !== player || size.width <= 0 || size.height <= 0) return
                clip = Clip((size.width * size.pixelWidthHeightRatio).roundToInt().coerceAtLeast(1), size.height)
                opening = false
            }
            override fun onPlayerError(error: PlaybackException) {
                if (p !== player) return
                Logger.warning(TAG, "Lock screen video failed: ${error.errorCodeName}")
                if (++errors <= 2) { sound.open(); p.prepare(); return }
                //o celular não conseguiu tocar: fica um quadro parado dele
                endFilm()
                picture = runCatching { CryoWallpaperLibrary.decodeThumb(File(path), video = true, maxSide = maxOf(width, height)) }.getOrNull()?.let(::still)
                paint(now = true)
            }
        })
        p.setVideoSurface(film.surface)
        p.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
        p.playWhenReady = true
        p.prepare()
    }

    private fun open(path: String): Picture? {
        if (path.endsWith(".gif", ignoreCase = true)) (if (Build.VERSION.SDK_INT >= 28) openGif(path) else openOldGif(path))?.let { return it }
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, size)
        val options = BitmapFactory.Options().apply { inSampleSize = sample(size.outWidth, size.outHeight) }
        return BitmapFactory.decodeFile(path, options)?.let(::still)
    }

    private fun still(bitmap: Bitmap): Picture {
        val smooth = Paint(Paint.FILTER_BITMAP_FLAG)
        return Picture(bitmap.width, bitmap.height, moving = false, draw = { it.drawBitmap(bitmap, 0f, 0f, smooth) })
    }

    /** Quantas vezes menor a imagem pode ser aberta sem faltar detalhe no tamanho do vídeo. */
    private fun sample(w: Int, h: Int): Int {
        if (w <= 0 || h <= 0) return 1
        val fit = minOf(width / w.toFloat(), height / h.toFloat())
        var by = 1
        while (1f / (by * 2) >= fit) by *= 2
        return by
    }

    /** O próprio Android conta o tempo de cada quadro do GIF e pede o desenho seguinte. */
    @RequiresApi(28)
    private fun openGif(path: String): Picture? {
        val gif = ImageDecoder.decodeDrawable(ImageDecoder.createSource(File(path))) { decoder, info, _ ->
            sample(info.size.width, info.size.height).let { if (it > 1) decoder.setTargetSampleSize(it) }
        } as? AnimatedImageDrawable ?: return null
        val w = gif.intrinsicWidth.coerceAtLeast(1); val h = gif.intrinsicHeight.coerceAtLeast(1)
        gif.setBounds(0, 0, w, h)
        gif.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
        val host = object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) = paint()
            override fun scheduleDrawable(who: Drawable, what: Runnable, at: Long) { handler.postAtTime(what, at) }
            override fun unscheduleDrawable(who: Drawable, what: Runnable) = handler.removeCallbacks(what)
        }
        gif.callback = host
        return Picture(w, h, moving = true, draw = gif::draw, play = gif::start, close = { gif.callback = null; gif.stop() }, keep = host)
    }

    /** Android 8, que ainda não tem o de cima. */
    @Suppress("DEPRECATION")
    private fun openOldGif(path: String): Picture? {
        val gif = Movie.decodeFile(path)?.takeIf { it.duration() > 0 && it.width() > 0 && it.height() > 0 } ?: return null
        val began = SystemClock.uptimeMillis()
        val tick = object : Runnable { override fun run() { paint(); handler.postDelayed(this, 40L) } }
        return Picture(
            gif.width(), gif.height(), moving = true,
            draw = { gif.setTime(((SystemClock.uptimeMillis() - began) % gif.duration()).toInt()); gif.draw(it, 0f, 0f) },
            play = { handler.postDelayed(tick, 40L) }, close = { handler.removeCallbacks(tick) }
        )
    }

    private companion object {
        const val TAG = "LiveLock"
        const val WAIT_MS = 15L
    }
}
