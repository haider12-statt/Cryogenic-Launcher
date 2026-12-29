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

package com.russoviller.cryogenic.ui.screens.content.tasks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskWordsTest {
    @Test fun splitsTheMessage() {
        assertEquals(TaskWords("Baixando e instalando recursos", "Flashback-0.50.0-for-MC26.3.jar", "11,24 MB / 191,74 MB"),
            taskWords("Baixando e instalando recursos\nFlashback-0.50.0-for-MC26.3.jar (11,24 MB/191,74 MB)", listOf("Flashback-0.50.0-for-MC26.3.jar", "11,24 MB", "191,74 MB")))
        //o nome pode ter espaços e parênteses
        assertEquals(TaskWords("Baixando", "Meu Pacote (novo) v2.zip", "1 MB / 2 MB"), taskWords("Baixando Meu Pacote (novo) v2.zip (1 MB/2 MB)", listOf("Meu Pacote (novo) v2.zip", "1 MB", "2 MB")))
        assertEquals(TaskWords("正在安装", "sodium.jar", "3 / 9"), taskWords("正在安装：sodium.jar（3/9）", listOf("sodium.jar")))
        assertEquals(TaskWords("Fazendo login como RussoViller"), taskWords("Fazendo login como RussoViller"))
        assertEquals(TaskWords("mod.jar"), taskWords("mod.jar"))
    }

    @Test fun saysHowMuchIsLeft() {
        val m = RemainingMeter(); var t = 1_000L; m.update(t, 0f); assertNull(m.left)
        //1% por segundo: aos 20%, faltam 80 s
        for (i in 1..20) { t += 1_000; m.update(t, i / 100f); if (i < 2) assertNull(m.left) }
        assertTrue("${m.left}", m.left!! in 76_000L..84_000L); assertEquals("1 min", shortTime(80_000)); assertEquals("45 s", shortTime(44_500)); assertEquals("1 h 12 min", shortTime(72 * 60_000L))
        //sem andamento conhecido não há o que dizer, e outra etapa começa do zero
        m.update(t + 1_000, -1f); assertNull(m.left); m.update(t + 2_000, 0.5f); assertNull(m.left)
    }

    @Test fun theSpotNeverLeavesTheScreen() {
        val s = IslandSpot(0.5f, 0.5f); s.drag(100f, 100f); assertEquals(0.5f, s.x, 0f); s.room = androidx.compose.ui.unit.IntSize(400, 200)
        s.drag(100f, -50f); assertEquals(0.75f, s.x, 0.001f); assertEquals(0.25f, s.y, 0.001f); s.drag(9_000f, -9_000f); assertEquals(1f, s.x, 0f); assertEquals(0f, s.y, 0f)
    }
}
