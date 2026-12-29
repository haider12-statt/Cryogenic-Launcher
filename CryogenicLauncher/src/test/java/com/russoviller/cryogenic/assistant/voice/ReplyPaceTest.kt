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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyPaceTest {
    private val text = "Oi! Tudo bem por aqui, e com você? Me conta o que você quer fazer hoje no Minecraft."

    /** Anda de 40 em 40 ms a partir de [from] até a primeira letra aparecer; devolve quando foi. */
    private fun firstLetter(p: ReplyPace, from: Long, limit: Long = 7_000, voiceIn: (Long) -> Long?): Long {
        var t = from
        while (t < from + limit) { if (p.step(t, text, voiceIn(t)) > 0) return t; t += 40 }
        return -1
    }

    @Test fun theVoiceAlwaysStartsHalfASecondAfterTheText() {
        assertEquals(500L, ReplyPace.LEAD)
        for (late in listOf(0L, 300L, 900L, 2_400L, 4_500L)) {
            val p = ReplyPace(true); val ready = 10_000L + late
            val at = firstLetter(p, 10_000) { (ready - it).coerceAtLeast(0) }
            //na hora de falar o som já chegou, e o texto não esperou mais do que precisava
            assertTrue("$late: texto em $at, som em $ready", at + ReplyPace.LEAD >= ready && at - 10_000 <= (late - 200).coerceAtLeast(0) + 40)
            assertEquals(at, p.startedAt)
        }
    }

    @Test fun aSlowVoiceNeverHoldsTheTextForLong() {
        assertTrue(firstLetter(ReplyPace(true), 1_000) { 9_000 } - 1_000 in ReplyPace.HOLD..ReplyPace.HOLD + 40)
        assertTrue(firstLetter(ReplyPace(true), 1_000) { null } - 1_000 in ReplyPace.HOLD..ReplyPace.HOLD + 40)
    }

    @Test fun withoutVoiceTheTextComesAtOnce() { assertEquals(1_000L, firstLetter(ReplyPace(false), 1_000) { null }) }

    @Test fun writesLetterByLetterAndCatchesUp() {
        val p = ReplyPace(false); var t = 0L; var before = 0; var steps = 0
        assertEquals(0, p.step(1, "", 0))
        while (before < text.length && t < 5_000) { t += 40; val n = p.step(t + 1, text, 0); assertTrue(n >= before); if (n > before) steps++; before = n }
        assertEquals(text.length, before)
        assertTrue("em $t ms, $steps passos", t in 600..1_800 && steps > 12)
        //a resposta final pode ser um pouco menor do que estava na tela
        assertEquals(20, p.step(t + 41, text.take(20), 0))
    }

    @Test fun neverSplitsASymbol() {
        val s = "\uD83D\uDE00".repeat(40); val p = ReplyPace(false); var t = 1L
        repeat(60) { val n = p.step(t, s, 0); assertTrue(n % 2 == 0 || n == 0); t += 17 }
    }
}
