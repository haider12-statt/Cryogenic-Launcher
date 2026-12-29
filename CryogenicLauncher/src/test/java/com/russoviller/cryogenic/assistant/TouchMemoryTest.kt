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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Cada toque nela tem a reação dele, e nunca a mesma duas vezes seguidas no mesmo lugar. */
class TouchMemoryTest {
    @Test fun neverTheSameTwice() {
        for (l in Lang.entries) for (spot in HyokaLines.Spot.entries) {
            val m = TouchMemory(Random(7)); val seen = HashSet<String>(); var last = ""; var now = 1_000L
            repeat(60) {
                now += if (it % 9 == 8) 60_000 else 6_000
                val ready = m.upcoming(l); val t = m.next(spot, l, now)
                assertNotEquals(last, t.text); assertTrue("${t.text} sem voz pronta", t.text in ready)
                last = t.text; seen += t.text
            }
            assertEquals(HyokaLines.touches(spot, l).map { it.text }.toSet(), seen)
        }
    }

    @Test fun whoTouchedMyHeadOnlyWhenSheDoesNotKnow() {
        val m = TouchMemory(Random(1)); val head = HyokaLines.Spot.HEAD
        assertEquals("Oii? Quem tocou na minha cabeça?", m.next(head, Lang.PT, 0L).text)
        //cutucando sem parar: só as bravinhas
        for (i in 1..8) assertNotEquals("head_who", m.next(head, Lang.PT, i * 5_000L).scene)
        assertEquals("head_who", m.next(head, Lang.PT, 200_000L).scene)
    }

    @Test fun theFirstTimeInTheHairIsAlwaysTheSame() {
        for (l in Lang.entries) for (seed in 1..6) {
            val m = TouchMemory(Random(seed)); val hair = HyokaLines.Spot.HAIR; val first = m.next(hair, l, 0L)
            assertEquals("hair_look", first.scene); assertNotEquals("hair_look", m.next(hair, l, 90_000L).scene)
            //as costas e os pés por trás têm as falas deles, e nunca a mesma duas vezes seguidas
            for ((spot, open) in listOf(HyokaLines.Spot.BACK to "back_who", HyokaLines.Spot.HEEL to "heel_step")) {
                var last = m.next(spot, l, 0L).scene; assertEquals(open, last); val seen = hashSetOf(last)
                for (i in 1..40) { val now = m.next(spot, l, i * 9_000L).scene; assertNotEquals(last, now); last = now; seen += now }
                assertEquals(4, seen.size)
            }
        }
    }

    @Test fun everyLanguageHasTheSameScenes() {
        for (spot in HyokaLines.Spot.entries) assertEquals(1, Lang.entries.map { l -> HyokaLines.touches(spot, l).map { it.scene } }.distinct().size)
    }
}
