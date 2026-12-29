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

import android.app.Presentation
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.ColorDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.streamer.ExtraItems
import com.russoviller.cryogenic.streamer.FloatingImage
import com.russoviller.cryogenic.streamer.FloatingOverlay
import com.russoviller.cryogenic.streamer.FloatingText
import com.russoviller.cryogenic.streamer.HiddenStage
import com.russoviller.cryogenic.streamer.LiveSheet
import com.russoviller.cryogenic.streamer.OverlayItems
import com.russoviller.cryogenic.streamer.StreamExtrasStore
import com.russoviller.cryogenic.streamer.StreamLiveOnly
import com.russoviller.cryogenic.streamer.StreamOverlayStore
import com.russoviller.cryogenic.streamer.StreamSpot
import com.russoviller.cryogenic.streamer.floatingRect
import com.russoviller.cryogenic.utils.logging.Logger
import kotlin.math.roundToInt

/**
 * Os overlays do modo streamer durante a live, do lado do serviço: funcionam com o jogo aberto, em segundo plano ou fechado.
 *
 * - No vídeo: um palco escondido por cima da tela e outro atrás dela (ver [LiveSheetFilter]). O lugar de cada um vem do formato da live.
 * - Na tela do celular, fora do jogo: uma janela para cada overlay "Celular e live", por cima dos outros apps, sem receber toques.
 *
 * Tudo na thread principal.
 */
internal class LiveOverlays(private val context: Context, private val onChanged: () -> Unit) {
    private var width = 0
    private var height = 0
    var tall by mutableStateOf(false)
        private set
    private var inGame by mutableStateOf(false)
    private var inApp = false
    private var outside by mutableStateOf(true)
    private var canFloat by mutableStateOf(false)
    /** o aparelho não aceitou desenhar no vídeo */
    var broken by mutableStateOf(false)
        private set

    private var front: Stage? = null
    private var back: Stage? = null
    private val windows = FloatingOverlays(context)
    private var started = false

    /** Tem alguma coisa para somar ao vídeo? (precisa do modo GL) */
    var wantsSheet = false
        private set

    fun start(width: Int, height: Int) {
        this.width = width; this.height = height; tall = height > width; broken = false; started = true
        StreamOverlayStore.ensureLoaded(); StreamExtrasStore.ensureLoaded()
        refresh()
    }

    fun stop() {
        started = false; wantsSheet = false
        drop(front); front = null; drop(back); back = null
        windows.clear()
    }

    /** Alguém mudou os overlays (no jogo ou no launcher). [reload] = página para abrir de novo; [adjusting] = a pessoa está pondo eles no lugar. */
    fun changed(reload: Int = -1, adjusting: Boolean = false) {
        this.adjusting = adjusting
        if (!started) return
        StreamOverlayStore.refresh(); StreamExtrasStore.refresh()
        if (reload in 0 until StreamOverlayStore.COUNT) StreamOverlayStore.reloadHere(reload)
        refresh()
    }

    /** O que está na tela agora: o jogo, outra tela do app, ou outro app. */
    fun place(inGame: Boolean, inApp: Boolean) {
        if (this.inGame == inGame && this.inApp == inApp) return
        this.inGame = inGame; this.inApp = inApp
        if (!inGame) adjusting = false
        refresh()
    }
    /** com as molduras abertas no jogo, quem mostra os links na tela é ele */
    private var adjusting = false

    /** A tela girou ou mudou de tamanho. */
    fun displayChanged() { if (started) windows.update(wantedWindows(), inApp) }

    /** As folhas do vídeo (null = acabaram, ou a tela está bloqueada para quem assiste). */
    fun sheets(front: LiveSheet?, back: LiveSheet?) {
        frontSheet = front; backSheet = back
        this.front?.show(front); this.back?.show(back)
    }
    private var frontSheet: LiveSheet? = null
    private var backSheet: LiveSheet? = null

    private fun spot(image: Boolean, liveOnly: Boolean) = StreamLiveOnly.spot(image, liveOnly, tall, inGame, outside, canFloat, broken)

    /** Cada overlay ligado e onde ele aparece agora. */
    private fun plan(): List<Pair<FloatingOverlays.Item, StreamSpot>> = buildList {
        StreamOverlayStore.slots.forEachIndexed { i, o ->
            if (!StreamOverlayStore.shows(o)) return@forEachIndexed
            add(FloatingOverlays.Item(FloatingOverlays.Kind.LINK, i) to spot(false, o.liveOnly))
            if (!adjusting) add(FloatingOverlays.Item(FloatingOverlays.Kind.LINK, i, twin = true) to StreamLiveOnly.twin(o.tallPhone, tall, inGame, outside, canFloat, broken))
        }
        StreamExtrasStore.images.forEachIndexed { i, o -> if (StreamExtrasStore.shows(o)) add(FloatingOverlays.Item(FloatingOverlays.Kind.IMAGE, i) to spot(true, o.liveOnly)) }
        StreamExtrasStore.texts.forEachIndexed { i, o -> if (StreamExtrasStore.shows(o)) add(FloatingOverlays.Item(FloatingOverlays.Kind.TEXT, i) to spot(false, o.liveOnly)) }
    }

    private fun wantedWindows() = plan().filter { it.second == StreamSpot.WINDOW }.map { it.first }

    private fun refresh() {
        if (!started) return
        outside = AllSettings.cryoStreamOutside.getValue()
        canFloat = LiveConfigStore.canDrawOverlays(context)
        val plan = plan()
        val needFront = plan.any { it.second == StreamSpot.FRONT }; val needBack = plan.any { it.second == StreamSpot.BACK }
        if (needFront && front == null) front = open { FrontContent() }?.also { it.show(frontSheet) }
        if (needBack && back == null) back = open { BackContent() }?.also { it.show(backSheet) }
        if (!needFront) { drop(front); front = null }
        if (!needBack) { drop(back); back = null }
        windows.update(wantedWindows(), inApp)
        val wants = !broken && (needFront || needBack)
        if (wants != wantsSheet) { wantsSheet = wants; onChanged() }
    }

    private fun drop(s: Stage?) { s?.release() }

    private fun open(content: @Composable () -> Unit): Stage? = try {
        Stage(context, width, height, stageDpi(context, width, height), content) { failed(null) }
    } catch (t: Throwable) {
        failed(t); null
    }

    private fun failed(t: Throwable?) {
        if (broken) return
        Logger.error(TAG, "This device cannot draw the overlays on the video", t ?: IllegalStateException("sheet refused"))
        broken = true
        //sai desta chamada antes de desmontar tudo
        Handler(Looper.getMainLooper()).post { refresh(); onChanged() }
    }

    @Composable
    private fun FrontContent() {
        val area: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize()) {
                OverlayItems(Modifier.fillMaxSize(), tall = tall) { spot(false, it.liveOnly) == StreamSpot.FRONT }
                ExtraItems(Modifier.fillMaxSize(), tall = tall, withTexts = false) { spot(true, it) == StreamSpot.FRONT }
                ExtraItems(Modifier.fillMaxSize(), tall = tall, withImages = false) { spot(false, it) == StreamSpot.FRONT }
            }
        }
        if (tall) area() else {
            //deitada: as posições são as da tela do celular deitado, que o Android encaixa no meio do vídeo
            val screen = screenSize(context); val ratio = maxOf(screen.x, screen.y).toFloat() / minOf(screen.x, screen.y).coerceAtLeast(1)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(if (ratio >= width.toFloat() / height) Modifier.fillMaxWidth().aspectRatio(ratio) else Modifier.fillMaxHeight().aspectRatio(ratio, matchHeightConstraintsFirst = true)) { area() }
            }
        }
    }

    @Composable
    private fun BackContent() = ExtraItems(Modifier.fillMaxSize(), tall = true, withTexts = false) { spot(true, it) == StreamSpot.BACK }

    /**
     * Um palco escondido do tamanho do vídeo. Ele mora numa tela virtual só do Launcher (assim o que está nele fica montado e vivo,
     * com GIFs e páginas andando, sem aparecer em lugar nenhum) e se desenha na folha da live.
     */
    private class Stage(context: Context, width: Int, height: Int, dpi: Int, content: @Composable () -> Unit, broken: () -> Unit) {
        private val owner = ViewOwner()
        //a tela virtual precisa de alguém recebendo a imagem dela; o palco não desenha nada nela
        private val sink: ImageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        private var display: VirtualDisplay? = null
        private var window: Presentation? = null
        private val stage: HiddenStage

        init {
            try {
                sink.setOnImageAvailableListener({ r -> runCatching { r.acquireLatestImage()?.close() } }, Handler(Looper.getMainLooper()))
                val dm = context.getSystemService(DisplayManager::class.java)
                val vd = dm.createVirtualDisplay("CryoLiveOverlays", width, height, dpi, sink.surface, DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY)
                    ?: throw IllegalStateException("No virtual display")
                display = vd
                val p = Presentation(context, vd.display, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen)
                window = p
                stage = HiddenStage(p.context).apply { onBroken = broken }
                stage.addView(ComposeView(p.context).apply { setContent { content() } }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                p.setContentView(stage, android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT))
                p.window?.apply {
                    setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                    setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                    addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
                    owner.attach(decorView)
                }
                p.show()
            } catch (t: Throwable) {
                release(); throw t
            }
        }

        fun show(sheet: LiveSheet?) = stage.show(sheet, onAir = sheet != null)

        fun release() {
            runCatching { stage.show(null, onAir = false) }
            runCatching { window?.dismiss() }
            owner.destroy()
            runCatching { display?.release() }
            runCatching { sink.close() }
            window = null; display = null
        }
    }

    companion object {
        private const val TAG = "LiveOverlays"

        internal fun screenSize(context: Context): Point {
            val p = Point()
            @Suppress("DEPRECATION")
            runCatching { context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(p) }
            return p
        }

        /** Densidade do palco: um texto ou uma margem ocupa no vídeo a mesma parte que ocuparia na tela do celular. */
        internal fun stageDpi(context: Context, width: Int, height: Int): Int {
            val s = screenSize(context); val long = maxOf(s.x, s.y); val short = minOf(s.x, s.y); val dpi = context.resources.displayMetrics.densityDpi
            if (short <= 0) return dpi
            val k = if (height > width) width / short.toFloat() else minOf(width / long.toFloat(), height / short.toFloat())
            return (dpi * k).roundToInt().coerceAtLeast(72)
        }
    }
}

/** Dono das telas que vivem no serviço: sem Activity, o Compose precisa que alguém diga que elas estão vivas. */
internal class ViewOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val life = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = life
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    init { saved.performAttach(); saved.performRestore(null); life.currentState = Lifecycle.State.RESUMED }

    fun attach(view: View) { view.setViewTreeLifecycleOwner(this); view.setViewTreeSavedStateRegistryOwner(this); view.setViewTreeViewModelStoreOwner(this) }
    fun destroy() { if (life.currentState != Lifecycle.State.DESTROYED) { life.currentState = Lifecycle.State.DESTROYED; viewModelStore.clear() } }
}

/**
 * Os overlays "Celular e live" por cima dos outros apps: uma janela para cada um, e os toques passam direto por elas. Na live em pé o
 * link já está no vídeo, então a janela dele é uma cópia ([Item.twin]) sem som e fora da gravação.
 */
internal class FloatingOverlays(private val context: Context) {
    enum class Kind { LINK, IMAGE, TEXT }
    data class Item(val kind: Kind, val index: Int, val twin: Boolean = false)
    private class Open(val view: View, val owner: ViewOwner, val params: WindowManager.LayoutParams)

    private val wm = context.getSystemService(WindowManager::class.java)
    private val open = LinkedHashMap<Item, Open>()

    fun update(wanted: List<Item>, inApp: Boolean) {
        (open.keys.toList() - wanted.toSet()).forEach(::close)
        val screen = LiveOverlays.screenSize(context)
        if (screen.x <= 0 || screen.y <= 0) return
        for (item in wanted) {
            val at = spotOf(item, screen) ?: continue
            val old = open[item]
            if (old == null) { show(item, at, inApp); continue }
            val p = old.params; val see = seeThrough(inApp)
            if (p.x == at[0] && p.y == at[1] && p.width == at[2] && p.height == at[3] && p.alpha == see) continue
            p.x = at[0]; p.y = at[1]; p.width = at[2]; p.height = at[3]; p.alpha = see
            runCatching { wm.updateViewLayout(old.view, p) }
        }
    }

    fun clear() = open.keys.toList().forEach(::close)

    private fun close(item: Item) {
        val o = open.remove(item) ?: return
        runCatching { wm.removeViewImmediate(o.view) }
        o.owner.destroy()
    }

    private fun spotOf(item: Item, screen: Point): IntArray? {
        val long = maxOf(screen.x, screen.y); val short = minOf(screen.x, screen.y); val lf = long.toFloat(); val sf = short.toFloat()
        return when (item.kind) {
            Kind.LINK -> StreamOverlayStore.slots.getOrNull(item.index)?.let { StreamOverlayStore.fitToScreen(it, lf, sf) }?.let { floatingRect(it.x, it.y, it.w, it.cropWidth / it.cropHeight, long, short, screen.x, screen.y) }
            Kind.IMAGE -> StreamExtrasStore.images.getOrNull(item.index)?.let { StreamExtrasStore.fitToScreen(it, lf, sf) }?.let { floatingRect(it.x, it.y, it.w, it.cropWidth / it.cropHeight, long, short, screen.x, screen.y) }
            Kind.TEXT -> StreamExtrasStore.texts.getOrNull(item.index)?.let { intArrayOf((it.x * screen.x).roundToInt(), (it.y * screen.y).roundToInt(), WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT) }
        }
    }

    /**
     * Do Android 12 em diante, uma janela que deixa o toque passar para outro app não pode ser totalmente opaca (o sistema bloqueia o
     * toque embaixo dela). Nas telas do próprio Launcher isso não vale.
     */
    private fun seeThrough(inApp: Boolean): Float {
        if (inApp || Build.VERSION.SDK_INT < 31) return 1f
        val most = runCatching { context.getSystemService(android.hardware.input.InputManager::class.java).maximumObscuringOpacityForTouch }.getOrDefault(0.8f)
        return minOf(1f, most)
    }

    private fun show(item: Item, at: IntArray, inApp: Boolean) {
        val owner = ViewOwner()
        val content = ComposeView(context).apply {
            setContent {
                when (item.kind) { Kind.LINK -> FloatingOverlay(item.index, mute = item.twin); Kind.IMAGE -> FloatingImage(item.index); Kind.TEXT -> FloatingText(item.index) }
            }
        }
        val view: View = if (item.twin) UnrecordedFrame(context).apply { addView(content) } else content
        owner.attach(view)
        @Suppress("DEPRECATION")
        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(
            at[2], at[3], type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = at[0]; y = at[1]; alpha = seeThrough(inApp); title = "CryoOverlay"
            if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        try {
            wm.addView(view, params)
            open[item] = Open(view, owner, params)
        } catch (t: Throwable) {
            owner.destroy()
            Logger.warning("LiveOverlays", "Could not float an overlay: ${t.message}")
        }
    }
}
