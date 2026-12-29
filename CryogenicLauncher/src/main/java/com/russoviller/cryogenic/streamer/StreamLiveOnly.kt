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

package com.russoviller.cryogenic.streamer

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.os.SystemClock
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.russoviller.cryogenic.live.LiveClient
import com.russoviller.cryogenic.live.LiveConfigStore
import com.russoviller.cryogenic.live.LiveOrientation
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.utils.logging.Logger

/** Onde uma coisa do modo streamer aparece durante a live. */
internal enum class StreamSpot {
    NOWHERE,
    /** na tela do jogo (e na live, que grava a tela) */
    GAME,
    /** numa janela por cima dos outros apps (e na live, que grava a tela) */
    WINDOW,
    /** desenhada no vídeo, por cima da tela do celular */
    FRONT,
    /** desenhada no vídeo, atrás da tela do celular: só aparece nas faixas pretas */
    BACK
}

/**
 * Quem desenha cada overlay enquanto a live do Launcher está ligada.
 *
 * O que está na tela do celular já sai na live, porque ela grava a tela. O resto é desenhado direto no vídeo pelo serviço da live
 * (ver LiveOverlays), que continua funcionando com o jogo fechado ou em segundo plano.
 *
 * Na live em pé (9:16) tudo é desenhado no vídeo, no lugar escolhido no editor: a tela do celular ocupa só uma parte dele. As imagens
 * ficam atrás da tela: com o jogo deitado elas enfeitam as faixas de cima e de baixo, e com o celular em pé a tela cobre elas. Só os
 * links podem aparecer também para a pessoa (ver [twin]).
 */
object StreamLiveOnly {
    /** Desenhar no vídeo não funcionou neste aparelho: melhor aparecer na tela do que quem assiste não ver nada. */
    internal fun spot(image: Boolean, liveOnly: Boolean, tall: Boolean, inGame: Boolean, outside: Boolean, canFloat: Boolean, broken: Boolean): StreamSpot = when {
        !inGame && !outside -> StreamSpot.NOWHERE
        !broken && tall -> if (image) StreamSpot.BACK else StreamSpot.FRONT
        !broken && liveOnly -> StreamSpot.FRONT
        inGame -> StreamSpot.GAME
        canFloat -> StreamSpot.WINDOW
        broken -> StreamSpot.NOWHERE
        else -> StreamSpot.FRONT
    }

    /**
     * Um link "Celular e live" na live em pé: além do lugar dele no vídeo, uma cópia sem som aparece na tela da pessoa, no lugar que ele
     * tem deitado. A cópia fica numa janela que a live não grava (senão ele sairia de novo dentro do jogo); sem a permissão de aparecer
     * sobre outros apps, quem mostra é o próprio jogo.
     */
    internal fun twin(tallPhone: Boolean, tall: Boolean, inGame: Boolean, outside: Boolean, canFloat: Boolean, broken: Boolean): StreamSpot = when {
        !tallPhone || !tall || broken -> StreamSpot.NOWHERE
        canFloat && (inGame || outside) -> StreamSpot.WINDOW
        inGame -> StreamSpot.GAME
        else -> StreamSpot.NOWHERE
    }

    /** O formato que vale agora: o da live ligada ou, sem live, o que está escolhido para a próxima. */
    internal val tall: Boolean get() = if (LiveClient.active) LiveClient.tall else LiveConfigStore.config.orientation == LiveOrientation.PORTRAIT

    /** Quem está com a live em pé não vê imagens e textos no celular, só os links "Celular e live": cada formato tem a sua escolha. */
    internal fun hidden(liveOnly: Boolean, tall: Boolean): Boolean = tall || liveOnly
    internal fun hidden(link: StreamOverlay, tall: Boolean): Boolean = if (tall) !link.tallPhone else link.liveOnly

    /** O jogo mostra isto na tela agora? (processo do jogo) */
    internal fun onGameScreen(liveOnly: Boolean): Boolean = when {
        StreamFormatEditor.open -> false
        //ajustando a posição na tela: a pessoa precisa ver onde está pondo
        StreamOverlayStore.editing || StreamExtrasStore.editing != null -> true
        //sem live, o que é só para quem assiste continua fora da tela
        !LiveClient.active -> !hidden(liveOnly, tall)
        else -> spot(false, liveOnly, LiveClient.tall, inGame = true, outside = true, canFloat = true, broken = LiveClient.overlaysBroken) == StreamSpot.GAME
    }

    /** O mesmo para um link, que na live em pé também pode ir para a tela. */
    internal fun onGameScreen(link: StreamOverlay, canFloat: Boolean): Boolean = when {
        StreamFormatEditor.open -> false
        StreamOverlayStore.editing || StreamExtrasStore.editing != null -> true
        !LiveClient.active -> !hidden(link, tall)
        twin(link.tallPhone, LiveClient.tall, inGame = true, outside = true, canFloat = canFloat, broken = LiveClient.overlaysBroken) == StreamSpot.GAME -> true
        else -> onGameScreen(link.liveOnly)
    }

    /** Na live em pé quem tem o som dos links é o vídeo: na tela eles ficam mudos, para o alerta não tocar duas vezes. */
    internal val mutedOnScreen: Boolean get() = LiveClient.active && LiveClient.tall && !LiveClient.overlaysBroken
}

/**
 * O jogo saiu da tela com a live ligada? Quem mostra os overlays aí é o serviço da live, então as páginas do jogo são desmontadas:
 * se as duas ficassem abertas, o som de cada alerta sairia dobrado.
 */
@Composable
internal fun rememberGameInFront(): Boolean {
    val owner = LocalLifecycleOwner.current
    var front by remember(owner) { mutableStateOf(true) }
    DisposableEffect(owner) {
        val watch = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) front = false else if (e == Lifecycle.Event.ON_START) front = true }
        owner.lifecycle.addObserver(watch)
        onDispose { owner.lifecycle.removeObserver(watch) }
    }
    return front || !LiveClient.active || !AllSettings.cryoStreamOutside.state
}

/** Uma folha transparente por cima (ou por trás) da tela no vídeo da live. */
internal class LiveSheet(val surface: android.view.Surface, val width: Int, val height: Int)

/**
 * Um palco que não desenha na tela. O que está dentro dele continua montado, medido e vivo (as páginas rodam, os GIFs andam), mas o
 * desenho vai para a folha da live.
 */
@SuppressLint("ViewConstructor")
internal class HiddenStage(context: Context) : FrameLayout(context), Choreographer.FrameCallback {
    private var sheet: LiveSheet? = null
    private var onAir = false
    private var ticking = false
    private var painting = false
    private var dirty = true
    private var painted = false
    private var last = 0L
    private var cost = 0L
    private var errors = 0
    private val at = IntArray(2)

    /** Desenhar na folha falhou muitas vezes seguidas: este aparelho não aceita. */
    var onBroken: () -> Unit = {}

    fun show(to: LiveSheet?, onAir: Boolean) {
        if (sheet !== to) { sheet = to; painted = false; errors = 0 }
        this.onAir = onAir; dirty = true
        tick()
    }

    private fun tick() {
        if (ticking || !isAttachedToWindow || sheet == null) return
        ticking = true
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); tick() }
    override fun onDetachedFromWindow() { ticking = false; Choreographer.getInstance().removeFrameCallback(this); wipe(); super.onDetachedFromWindow() }

    //na janela dele não sai nada
    override fun dispatchDraw(canvas: Canvas) { if (painting) super.dispatchDraw(canvas) }

    override fun onDescendantInvalidated(child: View, target: View) { super.onDescendantInvalidated(child, target); dirty = true }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean = false

    override fun doFrame(frameTimeNanos: Long) {
        ticking = false
        if (sheet == null) return
        if (!onAir) { wipe(); return }
        val now = SystemClock.uptimeMillis()
        //30 por segundo já é o vídeo; parado, desenha de vez em quando só para não perder nada. Num aparelho fraco, em que cada desenho
        //demora, espera mais entre um e outro: isto nunca passa de um quinto do tempo da thread principal
        val since = now - last
        if (since >= maxOf(FRAME_MS, cost * 4) && (dirty || since >= QUIET_MS)) { last = now; dirty = false; paint(true); cost = SystemClock.uptimeMillis() - now; last += cost }
        tick()
    }

    /** Limpa a folha: nada fica preso na live. */
    private fun wipe() { if (painted) paint(false) }

    private fun paint(content: Boolean) {
        val s = sheet ?: return
        if (width <= 0 || height <= 0) return
        try {
            if (!s.surface.isValid) { sheet = null; return }
            val c = s.surface.lockHardwareCanvas()
            try {
                @Suppress("DEPRECATION") val screen = android.graphics.Point().also { display?.getRealSize(it) }
                getLocationOnScreen(at)
                drawInto(c, content, screen.x, screen.y, at[0], at[1])
            } finally { s.surface.unlockCanvasAndPost(c) }
            painted = content; errors = 0
        } catch (t: Throwable) {
            Logger.warning(TAG, "Could not draw on the live sheet (${++errors})", t)
            //a folha foi trocada ou a live acabou: a próxima chega sozinha. Se insiste em falhar, desiste dela
            if (errors >= 5 && sheet === s) { sheet = null; onBroken() }
        }
    }

    /** Desenha o palco em [c], que é do tamanho do vídeo; sem [content] só limpa. */
    internal fun drawInto(c: Canvas, content: Boolean, screenW: Int, screenH: Int, x: Int, y: Int) {
        c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        if (!content) return
        val save = c.save()
        place(c, screenW, screenH, x, y)
        painting = true
        try { super.dispatchDraw(c) } finally { painting = false; c.restoreToCount(save) }
    }

    companion object {
        private const val TAG = "StreamLiveOnly"
        private const val FRAME_MS = 30L
        private const val QUIET_MS = 500L

        /**
         * Põe o desenho no mesmo lugar do vídeo em que ele estaria se estivesse na tela. O Android encaixa a tela inteira no meio do
         * vídeo, com faixas pretas quando o formato é outro. [x], [y] = onde o palco começa na tela.
         */
        internal fun place(c: Canvas, screenW: Int, screenH: Int, x: Int, y: Int) {
            if (screenW <= 0 || screenH <= 0) return
            val k = minOf(c.width / screenW.toFloat(), c.height / screenH.toFloat())
            val left = (c.width - screenW * k) / 2f; val top = (c.height - screenH * k) / 2f
            c.clipRect(left, top, left + screenW * k, top + screenH * k)
            c.translate(left, top); c.scale(k, k); c.translate(x.toFloat(), y.toFloat())
        }
    }
}
