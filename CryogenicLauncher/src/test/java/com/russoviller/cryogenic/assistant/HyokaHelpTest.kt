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

import com.russoviller.cryogenic.assistant.HyokaHelp.Gpu
import com.russoviller.cryogenic.assistant.HyokaHelp.Id
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** As dúvidas que a Hyoka responde de cabeça: entender a pergunta em qualquer jeito de falar e nunca responder igual. */
class HyokaHelpTest {
    @Before fun tables() { ZhScript.source = { File("src/main/assets/companion/zh/$it").inputStream() } }
    private val poco = HyokaHelp.Phone(11.2f, 4.3f, "Adreno (TM) 825")
    private fun say(q: String, lang: Lang = Lang.PT, phone: HyokaHelp.Phone = poco, tone: Tone = Tone.PLAIN) = HyokaHelp.reply(HyokaHelp.understand(q)!!, lang, phone, tone, { "«$it»" })

    @Test fun sheUnderstandsWhatIsBeingAsked() {
        val wrong = ArrayList<String>()
        for ((want, list) in mapOf(
            "ELY.error" to listOf("minha conta ely.by não funciona", "o Ely By tá dando erro", "Hyoka não consigo entrar no ely.by", "por que meu login do elyby falha?", "my ely.by account isn't working", "ely.by login error", "Ely.by 登录出错怎么办"),
            "ELY.password" to listOf("ely.by diz que a senha tá incorreta, não entra", "ely.by says wrong password"), "ELY.code" to listOf("que código é esse que o ely.by pede?", "ely.by 验证码是什么"),
            "ELY.down" to listOf("o site do ely.by caiu?", "is the ely.by website down?"), "ELY.how" to listOf("como eu entro com conta ely.by?", "how do I login with ely.by?"),
            "WALL.wide" to listOf("como troco o plano de fundo 16:9?", "como eu mudo o fundo da tela inicial?", "how do I change the 16:9 background?", "怎么换16:9壁纸"), "WALL.tall" to listOf("como coloco um wallpaper no 9:16?", "quero mudar o plano de fundo 9 por 16", "how to change the 9:16 wallpaper"),
            "WALL.both" to listOf("como troco o fundo 16:9 e o 9:16?"), "WALL.launcher" to listOf("como coloco um vídeo de fundo no launcher?"), "WALL.all" to listOf("como troca o plano de fundo?"),
            "CONFIGS.save" to listOf("como eu salvo minhas configurações?", "how do I save my settings?", "怎么保存设置"), "CONFIGS.export" to listOf("como exportar as configurações pra outro celular?", "how do I export my settings?"), "CONFIGS.import" to listOf("como importo um arquivo .cryoconf?", "怎么导入配置"),
            "PRESETS.export" to listOf("como exportar minha predefinição?", "how to export a preset?"), "PRESETS.import" to listOf("onde eu importo predefinições?", "怎么导入预设"), "PRESETS.save" to listOf("como faço pra salvar uma predefinição?"),
            "LOGS.where" to listOf("onde ficam os logs do launcher?", "where are the launcher logs?", "启动器日志在哪里"), "LOGS.share" to listOf("como compartilho o log do launcher?", "how can I share the launcher log?"), "LOGS.crash" to listOf("o launcher fechou sozinho, onde vejo o log?"), "LOGS.clear" to listOf("como limpo os logs?"),
            "GAMELOG.share" to listOf("como eu mando o log do jogo?", "where is the minecraft log?"),
            "ARROWS.site" to listOf("como instalo setas animadas?", "como coloco setas personalizadas no mouse?", "how do I install animated cursors?", "怎么安装动态光标"), "ARROWS.zip" to listOf("tenho um zip de setas no celular, como importo?"), "ARROWS.saved" to listOf("onde ficam salvas as setas que eu baixei?"),
            "RAM.phone" to listOf("quanto de ram eu coloco?", "quanta RAM alocar num celular de 8GB?", "how much ram should I allocate?", "meu celular tem 6gb de ram, qual o ideal?", "应该分配多少内存"), "RAM.heavy" to listOf("quanto de ram pro ATM10?", "quanta ram pra modpack pesado?", "how much ram for All the Mods 11", "玩ATM10要多少内存"),
            "RAM.want" to listOf("posso colocar 6 GB de ram num celular de 8 GB?", "can I allocate 4gb of ram?"), "RAM.all" to listOf("quanto de ram pra cada tipo de celular?"),
            "RENDERER.mine" to listOf("qual o melhor renderizador pro meu celular?", "which renderer should I use?", "哪个渲染器最适合我的手机"), "RENDERER.gpu" to listOf("qual renderizador usar no Mali G57?", "best renderer for adreno 610?", "meu celular tem Mali-G68, qual renderizador é melhor?"),
            "FPS.launcher" to listOf("o launcher dá mais fps?", "por que esse launcher tem pouco fps?", "tem como otimizar o launcher?", "does the launcher give more fps?", "启动器能提高帧率吗"), "FPS.more" to listOf("como aumento o fps?", "how do I get more fps?", "怎么提高帧率"), "FPS.phones" to listOf("por que o celular do meu amigo roda com mais fps?"),
            "DISCORD.go" to listOf("me leva pro discord", "qual o discord do russoviller?", "onde falo com o suporte?", "join the discord", "有没有交流群？")
        )) for (q in list) { val a = HyokaHelp.understand(q); val got = a?.let { "${it.id}.${it.part}" }; if (got != want) wrong += "$q -> $got (era $want)" }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun otherSubjectsStayOutOfIt() {
        val wrong = listOf("oi, tudo bem?", "instala o zalith optimized pra mim", "abre o jogo", "como faço uma picareta?", "qual a melhor espada do minecraft?", "o que é o sodium?", "qual a diferença entre GL4ES e LTW?", "como eu mudo a skin?", "me conta uma piada", "você gosta de mim?",
            "como baixo mods?", "quanto de vida tem o warden?", "how do I make a nether portal?", "tell me a joke", "你好呀", "怎么驯服狼？", "obrigado!", "como mudo a resolução do jogo?", "como ativar o Discord Rich Presence?", "onde acho diamante?", "o mouse tá com sensibilidade alta", "tem quantos GB de armazenamento o jogo?")
            .mapNotNull { q -> HyokaHelp.understand(q)?.let { "$q -> ${it.id}.${it.part}" } }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test fun aShortFollowUpContinuesTheSubject() {
        val ram = HyokaHelp.understand("quanto de ram eu coloco?")!!
        assertEquals(8, HyokaHelp.understand("e de 8 GB?", ram)!!.ram); assertEquals("ATM10", HyokaHelp.understand("e pro ATM10?", ram)!!.pack); assertNull(HyokaHelp.understand("e na 26.4?", ram))
        assertEquals("import", HyokaHelp.understand("e pra importar?", HyokaHelp.understand("como exportar minha predefinição?"))!!.part)
        assertEquals("tall", HyokaHelp.understand("e o 9:16?", HyokaHelp.understand("como troco o plano de fundo 16:9?"))!!.part)
        assertEquals(Gpu.MALI, HyokaHelp.understand("e no Mali?", HyokaHelp.understand("qual o melhor renderizador pro meu celular?"))!!.gpu)
        assertNull(HyokaHelp.understand("obrigado!", ram)); assertNull(HyokaHelp.understand("me conta uma piada?", ram))
    }

    @Test fun theRamFitsThePhone() {
        fun ram(q: String, phone: HyokaHelp.Phone = poco) = say(q, phone = phone).text
        ram("quanto de ram eu coloco?").let { assertTrue(it, "12 GB" in it && "uns 4 GB" in it && ("4,3" in it || "autom" !in it)) }
        ram("quanta ram num celular de 2 GB?").let { assertTrue(it, "700 a 900 MB" in it) }
        ram("quanta ram num celular de 4 GB?").let { assertTrue(it, "1 a 1,5 GB" in it) }
        ram("quanta ram num celular de 16 GB?").let { assertTrue(it, "4 a 6 GB" in it) }
        ram("quanto de ram pro ATM10?", HyokaHelp.Phone(3.6f, 1f)).let { assertTrue(it, "ATM10" in it && "4 GB" in it && "ZALITH" in it || "leve" in it) }
        ram("quanto de ram pro ATM10?").let { assertTrue(it, "6 a 8 GB" in it) }
        ram("posso colocar 6 GB de ram num celular de 8 GB?").let { assertTrue(it, "uns 3 GB" in it) }
        for ((real, box) in listOf(1.8f to 2, 2.8f to 3, 3.6f to 4, 5.4f to 6, 7.3f to 8, 11.2f to 12, 15.1f to 16)) assertEquals(box, HyokaHelp.nominal(real))
    }

    @Test fun theRendererMatchesTheGraphicsCard() {
        assertEquals(Gpu.ADRENO, HyokaHelp.gpuOfDevice("Adreno (TM) 825")); assertEquals(Gpu.MALI, HyokaHelp.gpuOfDevice("Mali-G57 MC2")); assertEquals(Gpu.XCLIPSE, HyokaHelp.gpuOfDevice("Samsung Xclipse 940")); assertEquals(Gpu.POWERVR, HyokaHelp.gpuOfDevice("PowerVR Rogue GE8320"))
        say("qual o melhor renderizador pro meu celular?").text.let { assertTrue(it, "Adreno 825" in it && "LTW" in it) }
        say("qual renderizador usar no Mali G57?").text.let { assertTrue(it, "MobileGlues" in it && "Adreno 825" !in it) }
    }

    @Test fun theSameQuestionNeverGetsTheSameAnswerTwice() {
        for ((q, l) in listOf("minha conta ely.by não funciona" to Lang.PT, "how do I change the 16:9 background?" to Lang.EN, "启动器日志在哪里" to Lang.ZH, "o launcher dá mais fps?" to Lang.PT)) {
            val said = List(40) { say(q, l).text }
            for (i in 1 until said.size) assertFalse(said[i], said[i] == said[i - 1])
            assertTrue("$q ${said.toSet().size}", said.toSet().size >= 8)
        }
    }

    @Test fun everyLanguageHasEverythingAndNothingIsLeftOpen() {
        val all = listOf(HelpPt, HelpEn, HelpZh)
        for (h in all) { assertEquals(HelpPt.lines.keys, h.lines.keys); assertEquals(HelpPt.shares.keys, h.shares.keys); assertTrue(h.ends.keys.toString(), h.ends.keys.containsAll(HelpPt.ends.keys)) }
        for (h in all) for (t in h.lines.values.flatten() + h.ends.values.flatten()) for (m in Regex("\\{(\\w+)\\}").findAll(t)) assertTrue("$m <- $t", m.groupValues[1] in HyokaHelp.labels)
        for (l in Lang.entries) for (id in Id.entries) for (key in HelpPt.lines.keys.filter { it.startsWith("$id.") && id != Id.RAM && id != Id.RENDERER }) {
            val t = HyokaHelp.reply(HyokaHelp.Ask(id, key.substringAfter('.')), l, poco, Tone.PLAIN, { "«B»" }).text; assertFalse(t, '{' in t || '%' in t)
        }
        for (l in Lang.entries) for (part in listOf("phone", "heavy", "want", "all")) for (g in listOf(2, 3, 4, 6, 8, 12, 16, 24, null)) repeat(4) {
            val t = HyokaHelp.reply(HyokaHelp.Ask(Id.RAM, part, g, 4.5f.takeIf { part == "want" }, "ATM10".takeIf { it == "x" }), l, poco, Tone.PLAIN, { "«B»" }).text; assertFalse(t, '{' in t || '%' in t)
        }
    }

    @Test fun theLogsAndTheCommunityComeWithTheButton() {
        for (q in listOf("onde ficam os logs do launcher?", "como eu mando o log do jogo?", "me leva pro discord")) assertTrue(q, say(q).discord)
        for (q in listOf("como limpo os logs?", "quanto de ram eu coloco?", "como troca o plano de fundo?")) assertFalse(q, say(q).discord)
        for (i in 0..8) say("onde ficam os logs do launcher?").text.let { assertTrue(it, "ChatGPT" in it && "Claude" in it && "Grok" in it) }
        assertTrue(HyokaHelp.direct(HyokaHelp.understand("como limpo os logs?")!!, "como limpo os logs?"))
        assertFalse(HyokaHelp.direct(HyokaHelp.Ask(Id.RAM, "phone"), "eu tava jogando ontem com meu primo e ele falou que eu tinha que mudar a ram do jogo porque o celular dele roda melhor que o meu, o que você acha disso tudo?"))
    }

    @Test fun printSome() { if (System.getProperty("cryo.previewDir") != null) File(System.getProperty("cryo.previewDir")!!).apply { mkdirs() }.resolve("help.txt").writeText(Lang.entries.joinToString("\n\n") { l ->
        listOf("minha conta ely.by não funciona", "quanto de ram eu coloco?", "quanto de ram pro ATM10?", "posso colocar 6 GB de ram num celular de 8 GB?", "qual o melhor renderizador pro meu celular?", "o launcher dá mais fps?", "onde ficam os logs do launcher?", "como instalo setas animadas?").joinToString("\n") { say(it, l).text } }) }
}
