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

package com.russoviller.cryogenic.assistant.voice

/**
 * Quando a pessoa terminou de falar. Conta do último texto novo que o reconhecimento entendeu: barulho em volta não é fala, e por isso
 * não segura o microfone aberto.
 */
internal class HearingPace {
    private var from = 0L
    private var last = 0L
    private var known = ""

    fun start(now: Long) { from = now; last = 0L; known = "" }

    /** [all] = tudo o que já foi entendido. Trocar só pontuação ou maiúscula não é palavra nova. */
    fun heard(all: String, now: Long) {
        val words = all.filter { it.isLetterOrDigit() }.lowercase()
        if (words.isEmpty() || words == known) return
        known = words; last = now
    }

    /** já entendeu alguma coisa? */
    val talked: Boolean get() = last != 0L
    /** quanto ainda falta para enviar, em ms */
    fun remaining(now: Long): Long = if (talked) (SILENCE - (now - last)).coerceIn(0L, SILENCE) else SILENCE
    /** ...e de 1 (acabou de falar) a 0 (vai enviar), para o anel do botão */
    fun left(now: Long): Float = remaining(now) / SILENCE.toFloat()
    fun finished(now: Long): Boolean = talked && remaining(now) == 0L
    /** abriu o microfone e não falou nada */
    fun nobody(now: Long): Boolean = !talked && now - from >= NOBODY

    companion object {
        /** Menos que isto corta quem para um instante para pensar; mais que isto parece que travou. */
        const val SILENCE = 2_000L
        const val NOBODY = 8_000L
    }
}
