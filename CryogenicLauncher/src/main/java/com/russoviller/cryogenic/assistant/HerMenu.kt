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

package com.russoviller.cryogenic.assistant

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Um menu que a Hyoka abre do lado dela na sala e mexe com o próprio dedo: [size] linhas, e ela procura a [target]. Com mais de [VISIBLE],
 * ela arrasta a lista até achar. Quem manda é a mão dela (ver [MenuHand]); o menu acompanha.
 */
abstract class HerMenu(val size: Int, val target: Int) {
    /** é o dedo dela que empurra a lista (false = ela não está em cena: a lista anda sozinha, com uma luz no lugar do dedo) */
    var led by mutableStateOf(false)
    /** quantas passadas e quantas vezes ela já foi tocar, e quantas o dedo já encostou */
    var step by mutableIntStateOf(0)
    var aims by mutableIntStateOf(0)
    var taps by mutableIntStateOf(0)
    /** o primeiro cartão à vista depois de cada passada */
    val stops: IntArray = route(size, target)
    /** para que lado vai cada passada: 1 = desce a lista, -1 = volta */
    val ways: IntArray = IntArray(stops.size) { if (stops[it] >= (if (it == 0) 0 else stops[it - 1])) 1 else -1 }

    companion object {
        /** quantas cabem sem rolar */
        const val VISIBLE = 3
        /** uma passada: o dedo chega ([GRAB]), arrasta a lista ([DRAG]), solta com embalo e volta; e quanto ela leva mirando até encostar */
        const val SWIPE = 1.05f
        const val GRAB = 0.24f
        const val DRAG = 0.32f
        const val REACH = 0.42f

        /**
         * O caminho até a linha pedida, que para no meio do menu, na altura do ombro dela (a última também: embaixo dela sobra um espaço).
         * Se ela está logo no começo, a mão passa um pouco dela, percebe e volta.
         */
        internal fun route(size: Int, target: Int): IntArray {
            val last = size - VISIBLE + 1; val end = (target - 1).coerceIn(0, last.coerceAtLeast(0))
            if (size <= VISIBLE) return if (size == VISIBLE && end > 0) intArrayOf(end) else IntArray(0)
            if (end >= 2) { val n = (1 + (end + 1) / 3).coerceIn(2, 4); return IntArray(n) { Math.round(end * (it + 1f) / n) } }
            val far = minOf(last, end + if (size > 8) 6 else 3)
            return if (far == end) intArrayOf(end) else if (far > 3) intArrayOf((far + 1) / 2, far, end) else intArrayOf(far, end)
        }
    }
}

/**
 * A mão dela no menu. Com ela em cena, o menu aparece, anda e é tocado nos avisos do 3D; sem ela (ou se ela não puder se mexer agora), ele
 * faz a mesma coisa sozinho, no mesmo ritmo.
 */
internal class MenuHand<M : HerMenu>(private val stage: StageActor?, private val menu: M, private val show: (M) -> Unit) {
    private val found = CompletableDeferred<Unit>()
    private val shown = CompletableDeferred<Unit>()
    private var touched = CompletableDeferred<Unit>()
    private val waving = CompletableDeferred<Unit>()
    private var acting = false

    fun cue(name: String) {
        when (name) {
            "menu" -> { show(menu); shown.complete(Unit) }
            "swipe" -> if (menu.step < menu.stops.size) menu.step++
            "found" -> found.complete(Unit)
            "aim" -> menu.aims++
            "pick" -> { menu.taps++; touched.complete(Unit) }
            "bye" -> waving.complete(Unit)
        }
    }

    /** Abre o menu e volta quando ele já está na tela; [begin] põe ela em cena (false = ela não pode agora). */
    suspend fun open(begin: (StageActor) -> Boolean) {
        acting = stage != null && begin(stage); menu.led = acting
        if (acting) withTimeoutOrNull(4_000) { shown.await() }
        if (!shown.isCompleted) { if (!acting) delay(250); cue("menu") }
    }

    /** Passa a lista até achar. */
    suspend fun search() {
        if (acting) withTimeoutOrNull(3_500 + menu.stops.size * 1_350L) { found.await() }
        else { delay(900); while (menu.step < menu.stops.size) { cue("swipe"); delay((HerMenu.SWIPE * 1000).toLong()) } }
        //uma passada que se perdeu não pode deixar a versão errada na frente do dedo
        menu.step = menu.stops.size
    }

    /** Toca (na versão achada ou no botão Instalar); [bye] = já emenda na despedida. Volta quando o dedo encosta. */
    suspend fun touch(bye: Boolean = false, kiss: Boolean = false) {
        touched = CompletableDeferred()
        val here = touched
        if (acting) { stage!!.pick(bye, kiss); withTimeoutOrNull(3_000) { here.await() } }
        if (!here.isCompleted) { if (!acting) { cue("aim"); delay((HerMenu.REACH * 1000).toLong()) }; cue("pick") }
    }

    /** Espera ela começar o tchauzinho; false = ela não está em cena. */
    suspend fun waving(): Boolean { if (acting) withTimeoutOrNull(3_000) { waving.await() }; return acting }
}
