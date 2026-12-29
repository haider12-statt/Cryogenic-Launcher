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
import com.russoviller.cryogenic.assistant.ZhScript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** Toda fala fixa dela tem o áudio gravado no app: sem ele a animação esperaria a voz ser gerada no aparelho. */
class RecordedLinesTest {
    private val assets = File("src/main/assets").let { if (it.isDirectory) it else File("CryogenicLauncher/src/main/assets") }

    @Before fun chinese() { ZhScript.source = { File(assets, "companion/zh/$it").inputStream() } }

    @Test fun everyFixedLineIsRecorded() {
        val folder = File(assets, HyokaVoice.LINES_DIR)
        val wanted = Lang.entries.flatMap { l -> HyokaVoice.recordings("Hyoka", l).map { it.file to "$l: ${it.text}" } }.toMap()
        val missing = wanted.filterKeys { !File(folder, it).isFile || File(folder, it).length() < 1_000 }
        assertTrue("sem áudio: ${missing.values}", missing.isEmpty())
        //nem sobra áudio de fala que não existe mais
        assertEquals(emptySet<String>(), folder.list().orEmpty().toSet() - wanted.keys)
    }

    @Test fun theStartleIsARealWord() {
        for (l in Lang.entries) for (word in HyokaLines.startled(l).map { it.lowercase() })
            assertTrue(word, word.length >= 3 && Regex("^(h+[uoaã]*m+|h[aã]+|u+h*|[嗯唔啊])").find(word) == null)
        //a fala de cada visita é guardada pela posição: as três línguas têm a mesma quantidade, com as mesmas animações
        assertEquals(1, Lang.entries.map { l -> HyokaLines.startles(l).map { it.scene } }.distinct().size)
        assertEquals(1, Lang.entries.map { l -> HyokaLines.greetings("Hyoka", l).map { it.scene } }.distinct().size)
        //e toda apresentação com animação própria marca a palavra de cada gesto dela
        for (l in Lang.entries) for (g in HyokaLines.greetings("Hyoka", l)) if (g.scene != null) assertTrue(g.text, g.marks.isNotEmpty() && g.marks[0] == 0 && '¦' !in g.text)
    }
}
