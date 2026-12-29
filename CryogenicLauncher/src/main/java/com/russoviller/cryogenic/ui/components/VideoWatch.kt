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

/**
 * Vigia de um vídeo de fundo. O [VideoPlayer] mostra a ele, de meio em meio segundo, quantos quadros saíram e em que ponto o vídeo
 * está; se nada anda, ele diz o que fazer, do mais leve ao mais pesado, e nunca desiste. Não depende do Android (dá para testar no PC).
 *
 * Um vídeo pode parar sem dar erro nenhum: o decodificador trava, ou a tela deixa de pegar os quadros prontos, a fila enche e ele
 * fica esperando para sempre.
 */
internal class VideoWatch(
    /** quantos players novos seguidos já não resolveram: espera mais entre um e outro */
    rebuilds: Int = 0
) {
    enum class Action {
        NONE,
        /** pede para a tela redesenhar: pega o quadro que ficou preso na fila */
        REDRAW,
        /** para e prepara de novo, do mesmo ponto: decodificador novo */
        RESTART,
        /** player novo, do começo do vídeo */
        REBUILD
    }

    private var last = 0L
    private var frames = -1L
    private var position = -1L
    /** há quanto tempo nada anda / há quanto tempo só a imagem não anda */
    private var stuck = 0L
    private var still = 0L
    /** já andou desde que este player começou (abrir o vídeo leva mais tempo que continuar) */
    var moved = false; private set
    private val opening = OPENING_MS + 4_000L * rebuilds.coerceIn(0, 10)
    private var restarted = false
    private var stillRestarts = 0

    /** Pausado de propósito, sem vídeo ou fora da tela: a contagem recomeça. */
    fun rest() { last = 0L; frames = -1L; position = -1L; stuck = 0L; still = 0L; restarted = false }

    /** [frames] = quadros que saíram do decodificador (-1 = sem imagem); [now] em ms, num relógio que só anda para a frente. */
    fun step(now: Long, frames: Long, position: Long): Action {
        //se a própria interface ficou parada, o tempo dela não conta como vídeo travado
        val passed = if (last == 0L) 0L else (now - last).coerceIn(0L, 2 * EVERY_MS)
        val first = last == 0L
        //decodificador novo conta do zero: diminuir não é andar
        val image = frames > this.frames; val time = position != this.position
        last = now; this.frames = frames; this.position = position
        if (first) return Action.NONE
        if (image) { stuck = 0L; still = 0L; moved = true; restarted = false; return Action.NONE }
        if (time) {
            //o tempo anda sem quadro novo: normal em vídeo de uma imagem só ou sem imagem, então só insiste duas vezes
            stuck = 0L; restarted = false
            if (frames < 0L) { still = 0L; return Action.NONE }
            still += passed
            if (still >= PICTURE_MS && moved && stillRestarts < 2) { still = 0L; stillRestarts++; return Action.RESTART }
            return if (still >= STILL_MS) Action.REDRAW else Action.NONE
        }
        stuck += passed
        val extra = if (moved) 0L else opening
        return when {
            stuck < STILL_MS -> Action.NONE
            stuck >= REBUILD_MS + extra -> { stuck = 0L; restarted = false; moved = false; Action.REBUILD }
            !restarted && stuck >= RESTART_MS + extra -> { restarted = true; Action.RESTART }
            else -> Action.REDRAW
        }
    }

    internal companion object {
        /** quanto tempo entre um olhar e outro */
        const val EVERY_MS = 500L
        const val STILL_MS = 900L
        const val RESTART_MS = 3_000L
        const val REBUILD_MS = 8_000L
        const val PICTURE_MS = 8_000L
        const val OPENING_MS = 4_000L

        /** Espera antes da tentativa [n] (0, 1, 2...) depois de um erro: cresce, mas nunca desiste. */
        fun retryDelay(n: Int): Long = (600L * (n + 1)).coerceAtMost(if (n < 20) 10_000L else 60_000L)
    }
}
