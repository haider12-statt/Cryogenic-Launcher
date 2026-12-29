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

package com.russoviller.cryogenic.ui.components.star

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.GLES30
import android.view.TextureView
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.game.account.Account
import com.russoviller.cryogenic.game.account.wardrobe.toArmModel
import com.russoviller.cryogenic.game.version.installed.VersionsManager
import com.russoviller.cryogenic.utils.logging.Logger
import com.russoviller.petlib.ArmModel
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile
import kotlin.math.min

/**
 * O relógio da abertura, o mesmo para o desenho, a interface e o som. Ele espera em [StarStory.OPEN] (tela já preta) até a cena
 * estar pronta, para nenhum pedaço dela se perder.
 */
internal class StarClock {
    @Volatile private var start = 0L
    @Volatile var ready = false
    /** já tem quadro dela na tela */
    @Volatile var shown = false
    /** a cena não pôde ser desenhada neste aparelho */
    @Volatile var failed = false

    fun begin(now: Long) { start = now }
    /** Chamado a cada quadro da interface: devolve o instante da cena. */
    fun tick(now: Long): Float { if (!ready && now - start > HOLD) start = now - HOLD; return at(now) }
    fun at(now: Long): Float = (now - start) / 1_000_000_000f

    private companion object { const val HOLD = (StarStory.OPEN * 1_000_000_000L).toLong() }
}

/** Junta o que a cena usa: a skin e a capa da conta, e as texturas do Minecraft instalado. Lê arquivos: fora da thread da interface. */
internal fun starInput(context: Context, account: Account?, tintA: FloatArray, tintB: FloatArray): StarInput {
    fun picture(bytes: ByteArray?): Picture? = runCatching {
        val b = BitmapFactory.decodeByteArray(bytes!!, 0, bytes.size, BitmapFactory.Options().apply { inPremultiplied = false; inScaled = false })!!
        val c = IntArray(b.width * b.height); b.getPixels(c, 0, b.width, 0, 0, b.width, b.height); Picture(b.width, b.height, c).also { b.recycle() }
    }.getOrNull()
    fun file(f: File?) = f?.takeIf { it.isFile && it.length() in 1L..4_000_000L }?.let { picture(runCatching { it.readBytes() }.getOrNull()) }

    val arm = account?.skinModelType?.toArmModel()
    val own = file(account?.getSkinFile())?.takeIf { it.width >= 64 && it.width % 64 == 0 && (it.height == it.width || it.height * 2 == it.width) }
    val skin = own ?: picture(context.assets.open(if (arm == ArmModel.Slim) "skin/alex.png" else "skin/steve.png").use { it.readBytes() })!!
    val slim = if (arm != null) arm == ArmModel.Slim else StarPlayer.isSlim(skin.colors, skin.width, skin.height)
    val cape = file(account?.getCapeFile())?.takeIf { it.width >= 64 && it.height * 2 == it.width }
    return StarInput(blockTiles(::picture), StarPlayer.skin(skin.colors, skin.width, skin.height), slim, cape, tintA, tintB)
}

/** As texturas dos blocos, lidas do próprio jogo da pessoa: primeiro a versão escolhida, depois as outras. */
private fun blockTiles(picture: (ByteArray?) -> Picture?): Array<IntArray> {
    val jars = (listOfNotNull(VersionsManager.currentVersion.value) + VersionsManager.versions.value).map { it.getClientJar() }.distinct().filter { it.isFile && it.length() > 1_000_000L }.take(12)
    for (jar in jars) runCatching {
        ZipFile(jar).use { zip ->
            if (zip.getEntry("$BLOCKS/water_still.png") == null || zip.getEntry("$BLOCKS/cherry_leaves.png") == null) return@runCatching
            return StarTiles.build { name -> zip.getEntry("$BLOCKS/$name.png")?.takeIf { it.size in 1L..2_000_000L }?.let { e -> picture(zip.getInputStream(e).use { it.readBytes() }) } }
        }
    }
    return StarTiles.build { null }
}
private const val BLOCKS = "assets/minecraft/textures/block"

/** Vai juntando o que a cena usa enquanto a pessoa ainda segura o botão, para ela começar sem espera. */
internal object StarPrelude {
    private var task: FutureTask<StarInput>? = null

    @Synchronized fun warm(make: () -> StarInput) { if (task == null) task = FutureTask(make).also { t -> Thread(t, "CryoStarPrelude").apply { priority = Thread.NORM_PRIORITY - 1; start() } } }
    @Synchronized private fun pop(): FutureTask<StarInput>? = task.also { task = null }
    /** A pessoa soltou antes da hora. */
    fun drop() { pop() }
    fun take(make: () -> StarInput): StarInput = pop()?.let { t -> runCatching { t.get(8, TimeUnit.SECONDS) }.getOrNull() } ?: make()
}

/** Onde a abertura é desenhada: uma TextureView com a própria thread de OpenGL. */
internal class StarStage(context: Context, private val clock: StarClock, private val lite: Boolean, private val input: () -> StarInput) : TextureView(context), TextureView.SurfaceTextureListener {
    private var painter: Painter? = null

    init { isOpaque = false; surfaceTextureListener = this }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) { if (painter == null) painter = Painter(surface, width, height).also { it.start() } }
    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) { painter?.resize(width, height) }
    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean { close(); return true }

    /** Para de desenhar e espera a thread soltar a imagem: depois disso o sistema já pode apagar ela. */
    fun close() { painter?.close(); painter = null }

    private inner class Painter(private val surface: SurfaceTexture, private var width: Int, private var height: Int) : Thread("CryoStar") {
        @Volatile private var running = true
        @Volatile private var resized = false
        private val done = CountDownLatch(1)

        fun resize(w: Int, h: Int) { synchronized(this) { width = w; height = h; resized = true } }
        fun close() { running = false; runCatching { done.await(1500, TimeUnit.MILLISECONDS) } }

        override fun run() {
            var display = EGL14.EGL_NO_DISPLAY; var context = EGL14.EGL_NO_CONTEXT; var window = EGL14.EGL_NO_SURFACE; var renderer: StarRenderer? = null
            try {
                display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); val version = IntArray(2); check(display != EGL14.EGL_NO_DISPLAY && EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize" }
                val configs = arrayOfNulls<EGLConfig>(1); val count = IntArray(1)
                check(EGL14.eglChooseConfig(display, intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE), 0, configs, 0, 1, count, 0) && count[0] > 0) { "eglChooseConfig" }
                context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0); check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext" }
                window = EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0); check(window != EGL14.EGL_NO_SURFACE) { "eglCreateWindowSurface" }
                check(EGL14.eglMakeCurrent(display, window, window, context)) { "eglMakeCurrent" }
                val r = StarRenderer(StarPrelude.take(input), lite); renderer = r
                r.prepare(); if (!running) return
                //o tamanho em que ela é desenhada por dentro sai do quanto este aparelho aguenta, medido agora
                var scale = min(1f, (if (lite) 640f else 1080f) / min(width, height)); r.resize(width, height, scale)
                for (attempt in 0..2) { val ms = r.rehearse(); if (!running) return; if (ms <= GOAL || scale <= LEAST) break; scale = (scale * (GOAL / ms).coerceIn(0.35f, 0.90f).let { kotlin.math.sqrt(it) }).coerceAtLeast(LEAST); r.resize(width, height, scale) }
                Logger.info("StarStage", "Opening scene ready at ${width}x$height, scale $scale, ${GLES30.glGetString(GLES30.GL_RENDERER)}")
                clock.ready = true
                var last = 0L; var slow = 0; var frames = 0
                while (running) {
                    if (resized) synchronized(this) { resized = false; r.resize(width, height, scale) }
                    val now = System.nanoTime(); val t = clock.at(now); if (t >= StarStory.END) break
                    if (t < StarStory.OPEN) { sleep(4); continue }
                    r.draw(t.coerceAtLeast(0f)); if (!EGL14.eglSwapBuffers(display, window)) break
                    if (++frames == 2) clock.shown = true
                    //ficou pesado no caminho (celular quente, por exemplo): diminui um degrau
                    val ms = (System.nanoTime() - now) / 1_000_000f; slow = if (last != 0L && ms > 30f) slow + 1 else 0; last = now
                    if (slow >= 12 && scale > LEAST && t < StarStory.BOOM) { slow = 0; scale = (scale * 0.8f).coerceAtLeast(LEAST); r.resize(width, height, scale) }
                }
            } catch (e: Throwable) {
                Logger.warning("StarStage", "The Liquid Glass opening could not be drawn, using the wave", e); clock.failed = true
            } finally {
                runCatching { renderer?.release(true) }
                if (display != EGL14.EGL_NO_DISPLAY) runCatching {
                    EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (window != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, window); if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context); EGL14.eglReleaseThread()
                }
                done.countDown()
            }
        }
    }

    private companion object { const val GOAL = 12f; const val LEAST = 0.30f }
}

/** O som da abertura, uma faixa só, feita para esta cena. */
internal class StarSound(context: Context) {
    private val player: MediaPlayer? = runCatching {
        MediaPlayer.create(context, R.raw.cryo_star, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(), 0)
    }.getOrNull()
    private var started = false

    /** Começa junto com a cena; [t] = o instante dela, para entrar no lugar certo. */
    fun play(t: Float) { if (started) return; started = true; runCatching { val late = ((t - StarStory.OPEN) * 1000f).toInt(); if (late > 60) player?.seekTo(late); player?.start() } }
    fun release() { runCatching { player?.stop() }; runCatching { player?.release() } }
}
