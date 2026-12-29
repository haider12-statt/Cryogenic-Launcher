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

import kotlin.math.max

/**
 * O texto e a voz de uma resposta andando juntos: ela começa a ler sempre [LEAD] depois da primeira letra. Para isso é o texto que espera a
 * voz: enquanto o som do começo não está quase na mão, a resposta ainda não aparece (ela fica "pensando"). Se a voz demorar mesmo
 * ([HOLD]), o texto não fica preso por causa dela.
 */
internal class ReplyPace(private val voiced: Boolean) {
    companion object {
        /** quanto depois do texto começar ela começa a ler, em ms */
        const val LEAD = 500L
        /** quanto no máximo o texto espera pela voz, contado da primeira letra que a IA mandou */
        const val HOLD = 5_000L
        /** o som tem que chegar com esta folga antes da hora de falar */
        private const val SPARE = 250L
        /** letras por segundo de quem escreve rápido; se a IA está mais na frente, ele alcança em uns [CATCH_UP] segundos */
        private const val SPEED = 60f
        private const val CATCH_UP = 0.45f
    }

    /** quando a primeira letra apareceu (0 = ainda não) */
    var startedAt = 0L; private set
    private var firstAt = 0L
    private var last = 0L
    private var shown = 0f

    /**
     * Quantos caracteres de [text] (o que a IA já escreveu) ficam na tela agora. [voiceIn] = em quantos ms a voz fica pronta para
     * começar (null = ainda não se sabe).
     */
    fun step(now: Long, text: String, voiceIn: Long?): Int {
        if (text.isEmpty()) return 0
        if (firstAt == 0L) firstAt = now
        if (startedAt == 0L) {
            if (voiced && now - firstAt < HOLD && (voiceIn == null || voiceIn > LEAD - SPARE)) return 0
            startedAt = now; last = now
            //a primeira letra já aparece
            shown = 1f
        }
        val dt = (now - last).coerceIn(0L, 200L) / 1000f; last = now
        val behind = text.length - shown
        //um caractere chinês é uma sílaba inteira: escreve menos por segundo
        val speed = SPEED * text.length / SpeechText.weight(text).coerceAtLeast(1)
        if (behind > 0f) shown = (shown + max(speed, behind / CATCH_UP) * dt).coerceAtMost(text.length.toFloat())
        else shown = text.length.toFloat()
        val n = shown.toInt().coerceIn(0, text.length)
        //nunca corta um símbolo de dois caracteres no meio
        return if (n in 1 until text.length && Character.isHighSurrogate(text[n - 1])) n - 1 else n
    }
}
