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

/** Ela responde no clima do pedido, e só fala em preguiça com quem falou primeiro. */
class ToneTest {
    private val assets = File("src/main/assets").let { if (it.isDirectory) it else File("CryogenicLauncher/src/main/assets") }
    @Before fun chinese() { ZhScript.source = { File(assets, "companion/zh/$it").inputStream() } }

    @Test fun readsTheWayOfAsking() {
        val cases = listOf(
            Tone.PLAIN to listOf("instala o Zalith Optimized pra mim na 26.4", "Aperta em Jogar", "abre a 26.3", "Hyoka, instala a versão mais nova pra mim", "26.4", "sim", "instala e já abre pra mim",
                "install Zalith Optimized for me", "press play", "帮我安装 Zalith Optimized 26.4", "打开刚才安装的版本"),
            Tone.SWEET to listOf("instala pra mim por favor", "Meu amor, abre o jogo pra mim?", "abre pra mim pfvr", "você pode instalar a 26.4 pra mim, linda?", "please open the game", "麻烦帮我安装 Zalith Optimized", "亲爱的，打开游戏"),
            Tone.ASK to listOf("você consegue instalar o Zalith Optimized?", "vc pode abrir o jogo pra mim?", "pode apertar jogar pra mim", "tem como você instalar a 26.3?", "can you install it for me?", "能不能帮我打开游戏"),
            Tone.HURRY to listOf("abre logo esse jogo", "instala rápido aí", "ABRE O JOGO PRA MIM", "hurry up and press play", "快点打开游戏"),
            Tone.PUMPED to listOf("bora jogar", "Partiu jogar a 26.4", "abre o jogo pra mim!!!", "let's go, open the game", "走起，打开游戏"),
            Tone.NEW to listOf("Eu sou novo no Launcher, consegue instalar pra mim o Zalith Optimized na 1.21.1?", "não sei instalar, me ajuda?", "nunca instalei um modpack, instala pra mim pra facilitar", "é a minha primeira vez aqui, instala o Zalith Optimized",
                "tô meio perdido, você instala pra mim?", "instala pra mim, não consigo achar", "me ajuda a abrir a 26.4", "tô cansado mas não sei instalar", "I'm new here, can you install it for me?", "I don't know how to install it, help me", "我是新手，帮我安装 Zalith Optimized", "我不会装，教教我"),
            Tone.LAZY to listOf("busca pra mim aí, tô cansando", "Tô com preguiça de procurar, instala pra mim aí", "instala aí que eu tô cansado", "não quero ficar procurando, instala pra mim", "abre aí que eu tô deitado", "tô sem paciência, abre pra mim", "instala pra mim, tô na cama",
                "I'm tired, press play for me", "can't be bothered, install it", "好累，帮我打开游戏", "我躺着呢，帮我安装",
                "instala pra mim, tô com preguiça", "não quero clicar, tô com preguiça", "Não, to com preguiça", "abre aí que eu sou preguiçoso mesmo", "press play for me, I'm so lazy", "我好懒，帮我打开游戏")
        )
        for ((tone, texts) in cases) for (t in texts) assertEquals(t, tone, Tone.of(t))
        //cansaço com educação não é preguiça
        for (t in listOf("tô cansado, instala pra mim por favor", "tô morrendo de sono meu amor, abre pra mim", "我好累，请帮我打开游戏", "tired today, please open it")) assertEquals(t, Tone.SWEET, Tone.of(t))
        for (t in listOf("我会不会用错版本？帮我打开", "这个模组包累计下载多少")) assertTrue(t, Tone.of(t) !in setOf(Tone.LAZY, Tone.NEW))
        //negou a preguiça, ou reclamou de ser chamado assim: nada de preguiça
        for (t in listOf("instala pra mim, mas não é preguiça", "não sou preguiçoso, abre o jogo", "abre o jogo sem me chamar de preguiçoso", "para de me chamar de preguiçoso e instala", "open it, I'm not lazy", "别说我懒，帮我打开游戏", "我不是懒，打开游戏"))
            assertTrue(t, Tone.of(t) != Tone.LAZY)
    }

    private val lazyWord = Regex("(?i)pregui|folgado|dedo cansado|lazy|lazi|sloth|懒")

    @Test fun neverCallsAnyoneLazyFirst() {
        for (l in Lang.entries) {
            val sets = listOf(l.of(ZalithErrand.leavePt, ZalithErrand.leaveEn, ZalithErrand.leaveZh), l.of(ZalithErrand.backPt, ZalithErrand.backEn, ZalithErrand.backZh),
                l.of(ZalithErrand.donePt, ZalithErrand.doneEn, ZalithErrand.doneZh), l.of(PlayErrand.lookPt, PlayErrand.lookEn, PlayErrand.lookZh))
            for (s in sets) {
                assertEquals(s.all.size, s.all.distinct().size)
                for (tone in Tone.entries) assertTrue("$l $tone", s.by[tone].orEmpty().isNotEmpty() || tone == Tone.PLAIN || (s === sets[2] && tone == Tone.ASK))
                for (tone in Tone.entries - Tone.LAZY) {
                    val used = ArrayDeque<String>(); val said = HashSet<String>(); var last = ""
                    repeat(400) {
                        val line = s.pick(tone, used); used += line; while (used.size > 24) used.removeFirst()
                        assertTrue(line, !lazyWord.containsMatchIn(line) && line in s.all); assertTrue(line, line != last); last = line; said += line
                    }
                    //todas as gerais e todas as daquele jeito aparecem
                    assertEquals("$l $tone", (s.any + s.by[tone].orEmpty()).toSet(), said)
                }
            }
            //e desistir também não é preguiça
            val lazy = sets.flatMap { it.by[Tone.LAZY].orEmpty() }.toSet()
            for (line in PlayErrand.lines(l) + ZalithErrand.lines(l)) if (lazyWord.containsMatchIn(line)) assertTrue(line, line in lazy)
        }
    }

    /** quem está começando pede e ela entende o pedido inteiro, com a versão certa */
    @Test fun aNewPersonIsUnderstood() {
        val order = AssistantIntent.understand("Eu sou novo no Launcher, consegue instalar pra mim o Zalith Optimized na 1.21.1?", null)!!
        assertEquals("1.21.1", order.version); assertTrue(!order.latest && order.loader == null)
        for (t in listOf("busca o Zalith Optimized pra mim aí, tô cansando", "Tô com preguiça de procurar, instala o Zalith Optimized 26.4 pra mim aí", "não sei instalar o Zalith Optimized, instala pra mim?")) assertTrue(t, AssistantIntent.understand(t, null) != null)
        val cute = Regex("(?i)anjinho|meu bem|docinho|amorzinho|amor|angel|sweetie|honey|love|小天使|亲爱的|小甜心")
        for (l in Lang.entries) for (s in listOf(l.of(ZalithErrand.leavePt, ZalithErrand.leaveEn, ZalithErrand.leaveZh), l.of(PlayErrand.lookPt, PlayErrand.lookEn, PlayErrand.lookZh))) for (line in s.by.getValue(Tone.NEW)) assertTrue(line, cute.containsMatchIn(line))
    }

    @Test fun theFirstAnswerFollowsTheMood() {
        repeat(50) {
            assertTrue(ZalithErrand.leavePt.pick(Tone.SWEET, emptyList()) in ZalithErrand.leavePt.by.getValue(Tone.SWEET))
            assertTrue(PlayErrand.lookPt.pick(Tone.HURRY, emptyList()) in PlayErrand.lookPt.by.getValue(Tone.HURRY))
            assertTrue(PlayErrand.lookPt.pick(Tone.LAZY, PlayErrand.lookPt.by.getValue(Tone.LAZY)) in PlayErrand.lookPt.by.getValue(Tone.LAZY))
        }
    }
}
