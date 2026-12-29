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

import com.russoviller.cryogenic.assistant.voice.SpokenZh
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** A Hyoka em chinês: entender os pedidos (simplificado e tradicional), achar o caminho no Launcher e escrever nos dois. */
class ChineseTest {
    private val names = listOf("ZALITH OPTIMIZED 26.4", "生存整合包", "1.21.1 Forge")
    private val games = listOf(InstalledGame(names[0], "26.4", "Fabric", 900), InstalledGame(names[1], "1.21.11", "Fabric", 500), InstalledGame(names[2], "1.21.1", "Forge", 50))

    @Before fun tables() { ZhScript.source = { File("src/main/assets/companion/zh/$it").inputStream() } }

    private fun open(text: String, topic: PlayIntent.Topic? = null): String? {
        val play = PlayIntent.understand(text, topic, names) ?: return null
        val pick = PlayFinder.choose(games, play, names[0], names[2], topic?.choices.orEmpty(), emptyList(), listOf(names[0]))
        return if (pick is PlayFinder.Pick.One) pick.game.name else pick.javaClass.simpleName
    }

    @Test fun convertsBetweenScripts() {
        assertEquals("我的頭髮很長，發現了一個新版本", ZhScript.traditional("我的头发很长，发现了一个新版本"))
        assertEquals("记忆体在哪里设定", ZhScript.simplified("記憶體在哪裡設定"))
        assertEquals("Minecraft 1.21.4", ZhScript.traditional("Minecraft 1.21.4"))
    }

    @Test fun installsWhenAsked() {
        for (s in listOf("帮我安装 Zalith Optimized 26.4", "幫我安裝 Zalith Optimized 26.4", "装一下zalith 26点4")) assertEquals(s, "26.4", AssistantIntent.understand(s, null)?.version)
        assertEquals(true, AssistantIntent.understand("帮我下载最新的优化整合包", null)?.latest)
        val asked = AssistantIntent.Topic(asked = true, offer = AssistantIntent.InstallZalith("26.3", false))
        assertEquals("26.3", AssistantIntent.understand("好的", asked)?.version)
        assertNull(AssistantIntent.understand("不用了", asked))
        for (s in listOf("怎么安装Zalith Optimized？", "Zalith Optimized 是什么？", "帮我装个光影", "你好")) assertNull(s, AssistantIntent.understand(s, null))
    }

    @Test fun opensTheRightVersion() {
        assertEquals(names[0], open("打开刚才安装的版本")); assertEquals(names[0], open("启动 zalith")); assertEquals(names[1], open("開啟生存整合包")); assertEquals(names[2], open("进入1.21.1"))
        val offered = PlayIntent.Topic(offered = names[0])
        assertEquals(names[0], open("帮我打开", offered)); assertEquals(names[0], open("好的", offered.copy(asked = true)))
        assertEquals(names[1], open("第二个", PlayIntent.Topic(asked = true, choices = names, opening = true)))
        for (s in listOf("打开设置", "怎么打开游戏？", "不要打开", "今天好累", "打开灯")) assertNull(s, open(s, offered))
    }

    @Test fun knowsTheWayInTheLauncher() {
        for ((q, id) in listOf("怎么下载模组" to "mods", "記憶體在哪裡設定" to "ram", "游戏闪退了怎么办" to "gamelog", "怎么跟朋友联机" to "multiplayer", "GL4ES 和 LTW 哪个好" to "gl4es", "光影用哪个渲染器好" to "rendershader"))
            assertEquals(q, id, LauncherGuide.find(q).firstOrNull()?.id)
        assertTrue(LauncherGuide.find("今天天气真好").isEmpty())
        //todo assunto existe em chinês, e todo {botão} tem um nome de verdade
        LauncherGuide.label = { "按钮" }
        for (t in LauncherGuide.topics) assertNotNull(t.id, LauncherGuideZh.entries[t.id])
        for ((id, e) in LauncherGuideZh.entries) assertTrue(id, '{' !in LauncherGuideZh.fill(e.text, LauncherGuide.label))
        assertTrue('{' !in AssistantPersona.systemPrompt("Hyoka", Lang.ZH))
    }

    @Test fun readsVersionsAloud() {
        assertEquals("一点二十一点十一和二十六点四", SpokenZh.of("1.21.11和26.4"))
        assertEquals("我叫希优卡", ZhWords.spoken("我叫Hyoka"))
    }

    @Test fun noEnglishInTheMiddle() {
        val cases = mapOf(
            "先装一个 mod loader，比如 Fabric，然后下载 Sodium。" to "先装一个模组加载器，比如 Fabric，然后下载 Sodium。",
            "光影（Shaders）需要 Iris，FPS 会低一点哦。" to "光影需要 Iris，帧率会低一点哦。",
            "OK，亲爱的！Minecraft 1.21.11 已经装好了，let's go！" to "好的，亲爱的！我的世界 1.21.11 已经装好了，加油！",
            "Cryogenic Launcher 是最好的 launcher，Zalith Optimized 是最好的 modpack。" to "Cryogenic 启动器是最好的启动器，Zalith Optimized 是最好的整合包。",
            "把 Render Distance 调低，给游戏多一点 RAM。" to "把渲染距离调低，给游戏多一点内存。",
            "文件在 .minecraft/mods/sodium-fabric-0.6.jar 里。" to "文件在 .minecraft/mods/sodium-fabric-0.6.jar 里。",
            "试试 Complementary Shaders 和 Distant Horizons。" to "试试 Complementary Shaders 和 Distant Horizons。"
        )
        for ((raw, good) in cases) {
            assertEquals(good, ZhWords.written(raw)); assertEquals(good, ZhWords.written(good))
            //enquanto a IA escreve, o que já apareceu nunca muda
            var last = ""
            for (n in 1..raw.length) { val now = ZhWords.written(raw.take(n), open = true); if (now.isEmpty()) continue; assertTrue("$last -> $now", now.startsWith(last)); assertTrue("$now | $good", good.startsWith(now)); last = now }
        }
        //em português e em inglês nada muda
        for (s in listOf("Abre o Minecraft com os mods", "Open the settings menu, okay?")) { assertEquals(s, ZhWords.written(s)); assertEquals(s, ZhWords.spoken(s)) }
    }

    @Test fun theVoiceStaysInChinese() {
        assertEquals("你好呀，欢迎来到克莱奥杰尼克！", ZhWords.spoken("你好呀，欢迎来到 Cryogenic！"))
        assertEquals("扎利斯优化版已经装好了", ZhWords.spoken("Zalith Optimized 已经装好了"))
        assertEquals("用钠模组就好", ZhWords.spoken("用钠模组（Sodium）就好"))
        LauncherGuide.label = { "按钮" }
        val all = HyokaLines.fixed("Hyoka", Lang.ZH) + LauncherGuideZh.entries.values.map { LauncherGuideZh.fill(it.text, LauncherGuide.label) }
        //sobram só siglas que em mandarim também se dizem letra por letra
        val letters = Regex("[A-Za-z]+"); val fine = setOf("AI", "LTW", "GL", "ES", "GIF", "API", "HUD", "PVP", "G", "L", "E", "S", "ZIP", "ID", "JVM", "OpenGL", "MobileGL", "Mobile", "IP", "DH")
        val left = all.flatMap { t -> letters.findAll(SpokenZh.of(ZhWords.spoken(t))).map { it.value }.filter { it !in fine }.map { w -> "$w <- ${t.take(60)}" } }.distinct()
        assertTrue(left.joinToString("\n"), left.isEmpty())
    }
}
