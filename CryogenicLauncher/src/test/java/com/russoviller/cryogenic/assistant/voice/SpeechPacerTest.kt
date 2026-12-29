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

class SpeechPacerTest {
    private val perChar = 0.07f
    private fun sound(sec: Float): Clip = FloatArray((sec * 1000).toInt()) to 1000

    @Test fun neverALooseWord() {
        assertEquals(0, SpeechText.cut("Claro", 0))
        assertEquals(0, SpeechText.cut("Oi! Tudo", 0))
        assertEquals(0, SpeechText.cut("Claro que eu te ajudo com", 0))
        assertEquals("Claro que eu te ajudo com isso!".length, SpeechText.cut("Claro que eu te ajudo com isso! Pri", 0))
        //número de versão no meio do texto não é fim de frase
        assertEquals(0, SpeechText.cut("Você pode usar a versão 1.21", 1))
        val long = "Primeiro você abre a aba de configurações do Launcher, depois toca em Gráficos e escolhe o LTW"
        val comma = "Primeiro você abre a aba de configurações do Launcher,".length
        assertEquals(comma, SpeechText.cut(long, 0)); assertEquals(comma, SpeechText.cut(long, 1)); assertEquals(0, SpeechText.cut(long, 2))
        //a primeira vírgula já dá para ela abrir a boca
        assertEquals("Para baixar mods,".length, SpeechText.cut("Para baixar mods, você tem que ir em Download", 0))
        //várias frases de uma vez: a primeira sai sozinha (fica pronta antes), e no meio da resposta vão juntas
        val many = "Claro que sim, meu bem! Você vai em Download. Depois toca em Mods e escolhe o que quiser. E"
        assertEquals("Claro que sim, meu bem!".length, SpeechText.cut(many, 0)); assertEquals(many.length - 2, SpeechText.cut(many, 2))
        //a abertura curtinha já serve para ela começar a falar; no meio da resposta, vai junto com a próxima frase
        assertEquals("Oi, tudo bem sim!".length, SpeechText.cut("Oi, tudo bem sim! E", 0)); assertEquals(0, SpeechText.cut("Oi, tudo bem sim! E", 1))
    }

    @Test fun aSlowVoiceGetsSmallerPieces() {
        val s = "Ele consegue dar um bom desempenho enquanto ainda permite que os mods principais rodem sem problemas"
        //sem vírgula nem ponto: divide antes de "enquanto", nunca no meio de uma palavra
        assertEquals(0, SpeechText.cut(s, 2)); assertEquals("Ele consegue dar um bom desempenho ".length, SpeechText.cut(s, 2, small = true))
        val p = SpeechText.pieces(s, 64)
        assertEquals(s, p.joinToString(" ")); assertTrue(p.toString(), p.size == 2 && p[1].startsWith("enquanto") || p.all { it.length in 18..64 })
        assertEquals("Ele consegue dar um bom desempenho,", SpeechText.open(p[0])); assertEquals("Pronto!", SpeechText.open("Pronto!"))
        assertEquals("好的，", SpeechText.open("好的"))
    }

    @Test fun chineseHasNoSpacesBetweenSentences() {
        assertEquals(0, SpeechText.cut("好的", 0))
        assertEquals("好的，我来帮你打开这个版本。".length, SpeechText.cut("好的，我来帮你打开这个版本。然后", 0))
        val t = "你好！我来帮你安装 Zalith Optimized。安装好以后，你只要点开始游戏就可以了。"
        val p = SpeechText.pieces(t, 140)
        assertEquals(t, p.joinToString("")); assertTrue(p.none { SpeechText.weight(it) < 12 })
        assertTrue(SpeechText.pieces("安装".repeat(100), 140).let { l -> l.all { SpeechText.weight(it) <= 140 } && l.joinToString("").length == 200 })
    }

    @Test fun piecesKeepEveryWordAndJoinTheShortOnes() {
        val t = "Oi! Tudo bem? Eu instalei o Zalith Optimized pra você. É só apertar Jogar."
        val p = SpeechText.pieces(t, 140)
        assertEquals(t, p.joinToString(" ")); assertTrue(p.none { it.length < 12 })
        assertEquals(listOf("1!", "2!", "e 3!"), SpeechText.pieces("1! 2! e 3!", 140, join = false))
        val long = "a".repeat(60) + ", " + "b".repeat(60) + ", " + "c".repeat(60)
        assertTrue(SpeechText.pieces(long, 140).all { it.length <= 140 })
    }

    private fun wait(take: SpeechTake, now: Long, v: SynthSpeed) = SpeechPacer.wait(take, 0, now, v, 1, perChar)

    @Test fun waitsWhenTheNextPieceWouldBeLate() {
        val take = SpeechTake()
        val slow = SynthSpeed(0.2f, 1.2f); val fast = SynthSpeed(0.2f, 0.2f)
        assertEquals(null, wait(take, 0, fast))
        val a = take.add("x".repeat(30)); val b = take.add("y".repeat(60)); take.closed = true
        //nem o primeiro pedaço está pronto: diz quanto falta para ele
        assertTrue(wait(take, 0, fast)!! in 0.4f..1.2f)
        a.audio = sound(2.5f); b.since = 1_000
        assertEquals(0f, wait(take, 1_000, fast)!!, 0f)
        assertTrue(wait(take, 1_000, slow)!! > 2f)
        //quase pronta: já dá
        assertEquals(0f, wait(take, 6_000, slow)!!, 0f)
        b.audio = sound(4f)
        assertTrue(take.complete && wait(take, 6_000, slow) == 0f)
    }

    @Test fun aBreathBetweenSentencesIsFine() {
        val v = SynthSpeed(1.2f, 0f).also { s -> repeat(40) { s.learn(1f, 1.2f) } }
        fun late(end: String): Float { val t = SpeechTake(); t.add("x".repeat(20) + end).audio = sound(1f); t.add("y".repeat(20)).since = 1; t.closed = true; return wait(t, 1, v)!! }
        assertEquals(0f, late("."), 0f); assertTrue(late(",") > 0f)
    }

    @Test fun countsTheSentenceStillBeingWritten() {
        val take = SpeechTake(); take.add("x".repeat(40)).audio = sound(2.8f); take.textAt = 0
        val v = SynthSpeed(0.2f, 0.2f)
        take.textRate = 5f; assertTrue(wait(take, 0, v)!! > 1f)
        take.textRate = 200f; assertEquals(0f, wait(take, 0, v)!!, 0f)
    }

    @Test fun learnsFasterWhenThingsGetWorse() {
        val v = SynthSpeed(0f, 0.5f); val before = v.guess(4f)
        repeat(3) { v.learn(4f, 8f) }
        assertTrue(v.guess(4f) > 6.5f && before < 3f)
    }
}
