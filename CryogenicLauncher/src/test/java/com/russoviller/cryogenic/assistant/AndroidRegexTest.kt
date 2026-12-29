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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** O motor de regex do Android recusa coisas que o Java do PC aceita: aqui passa no teste e no celular a IA responde só com um erro. */
class AndroidRegexTest {
    @Before fun tables() { ZhScript.source = { File("src/main/assets/companion/zh/$it").inputStream() } }

    /** uma chave de fechar solta (sem barra, fora de {2,3}, \p{L}, \x{41} e de [ ]) */
    private fun looseBrace(p: String): Boolean {
        var i = 0; var set = 0
        while (i < p.length) {
            when {
                p.startsWith("\\Q", i) -> { i = p.indexOf("\\E", i).let { if (it < 0) p.length else it + 2 }; continue }
                p[i] == '\\' -> { i = if (i + 2 < p.length && p[i + 1] in "pPxN" && p[i + 2] == '{') p.indexOf('}', i) + 1 else i + 2; continue }
                p[i] == '[' -> set++
                p[i] == ']' && set > 0 -> set--
                set == 0 && p[i] == '{' -> { val m = Regex("""\{\d+(,\d*)?\}""").matchAt(p, i) ?: return true; i = m.range.last + 1; continue }
                set == 0 && p[i] == '}' -> return true
            }
            i++
        }
        return false
    }

    @Test fun everyPatternInTheAppWorksOnAndroid() {
        assertTrue(looseBrace("""\{(\w+)}""") && !looseBrace("""\{(\w+)\}[^{}]{2,}\p{L}a{3}"""))
        val plain = Regex("""(?:\bRegex\(\s*|Pattern\.compile\(\s*)"((?:[^"\\\n]|\\.)*)"(?!")|"((?:[^"\\\n]|\\.)*)"\.to(?:Regex|Pattern)\(""")
        val raw = Regex("""(?:\bRegex\(\s*|Pattern\.compile\(\s*)${"\"\"\""}(.*?)${"\"\"\""}|${"\"\"\""}([^"]*)${"\"\"\""}\.to(?:Regex|Pattern)\(""", RegexOption.DOT_MATCHES_ALL)
        var seen = 0; val bad = ArrayList<String>()
        File("src/main/java").walk().filter { it.extension == "kt" || it.extension == "java" }.forEach { f ->
            val s = f.readText()
            val found = plain.findAll(s).map { m -> m.groupValues.drop(1).first { it.isNotEmpty() || m.groupValues[2].isEmpty() }.replace("\\\\", "\\").replace("\\\"", "\"") } +
                raw.findAll(s).map { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }
            //"${x}" é do Kotlin, não da expressão
            for (p in found.map { Regex("""\$\{[^}]*\}""").replace(it, "x") }) { seen++; if (looseBrace(p)) bad += "${f.name}: $p" }
        }
        assertTrue("só achou $seen", seen > 200)
        assertEquals(emptyList<String>(), bad)
    }

    @Test fun questionsReachTheModelInEveryLanguage() {
        LauncherGuide.label = { "Botão" }
        for (l in Lang.entries) {
            assertTrue(AssistantKnowledge.launcherGuide(l).length > 500)
            for (q in listOf("Qual o melhor modpack de Otimização?", "What is the best optimization modpack?", "哪个优化整合包最好？")) for (brief in listOf(true, false)) {
                val c = LauncherGuide.context(q, l, brief)
                if (c != null) assertTrue("$l: $c", "{" !in c)
            }
        }
        assertTrue("ZALITH OPTIMIZED" in LauncherGuide.context("Qual o melhor modpack de Otimização?", Lang.PT, brief = true).orEmpty().uppercase())
    }
}
