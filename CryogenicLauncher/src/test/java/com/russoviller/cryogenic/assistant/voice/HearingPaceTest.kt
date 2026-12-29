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

import com.russoviller.cryogenic.assistant.HyokaLines
import com.russoviller.cryogenic.assistant.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** O microfone do chat: fecha e envia 2 segundos depois da última palavra, nunca no meio de uma pausa curta. */
class HearingPaceTest {
    @Test fun sendsTwoSecondsAfterTheLastWord() {
        val p = HearingPace(); p.start(1_000L)
        p.heard("abre", 2_000L); p.heard("abre a 26.4", 2_600L)
        assertFalse(p.finished(4_599L)); assertTrue(p.finished(4_600L))
        assertEquals(1f, p.left(2_600L), 0f); assertEquals(0.5f, p.left(3_600L), 0.001f); assertEquals(0f, p.left(9_000L), 0f)
    }

    @Test fun aPauseToThinkDoesNotCutThePerson() {
        val p = HearingPace(); p.start(0L)
        p.heard("qual shader", 1_000L); assertFalse(p.finished(2_800L)); p.heard("qual shader roda bem", 2_800L); assertFalse(p.finished(4_700L)); assertTrue(p.finished(4_800L))
    }

    /** o serviço volta depois e põe vírgula e maiúscula: isso não é a pessoa falando */
    @Test fun punctuationIsNotSpeech() {
        val p = HearingPace(); p.start(0L)
        p.heard("oi hyoka tudo bem", 1_000L); p.heard("Oi, Hyoka! Tudo bem?", 2_500L); assertTrue(p.finished(3_000L))
        p.start(5_000L); p.heard("  ", 5_100L); assertFalse(p.talked)
    }

    @Test fun silenceFromTheStartGivesUp() {
        val p = HearingPace(); p.start(100L)
        assertFalse(p.finished(7_000L)); assertFalse(p.nobody(8_000L)); assertTrue(p.nobody(8_100L))
        p.heard("oi", 8_200L); assertFalse(p.nobody(20_000L))
    }

    /** "tem uns Launchers aí...": 1 em cada 27 falas soltas, sem repetir a de antes */
    @Test fun theSecretIsOneInTwentySeven() {
        for (l in Lang.entries) {
            val lines = HyokaLines.remarks(l); val rnd = Random(7); var last: String? = null; val n = 400_000; val count = HashMap<String?, Int>()
            repeat(n) { val pool = lines.filter { it.text != last }; var r = rnd.nextInt(pool.sumOf { it.weight }); val pick = pool.first { r -= it.weight; r < 0 }; last = pick.text; count.merge(pick.anim, 1, Int::plus) }
            assertEquals(27.0, n.toDouble() / count.getValue("secret"), 1.0); assertEquals(11.0, n.toDouble() / count.getValue("angry"), 0.4)
        }
    }
}
