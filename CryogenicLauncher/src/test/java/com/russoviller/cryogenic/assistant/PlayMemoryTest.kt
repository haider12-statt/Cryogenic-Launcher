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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.File

/** "Instala pra mim" e depois "abre pra mim": ela tem que saber que é a que acabou de instalar, sem perguntar. */
class PlayMemoryTest {
    private val assets = File("src/main/assets").let { if (it.isDirectory) it else File("CryogenicLauncher/src/main/assets") }
    @Before fun chinese() { ZhScript.source = { File(assets, "companion/zh/$it").inputStream() } }

    private val new = "ZALITH OPTIMIZED 26.4"
    private val games = listOf(
        InstalledGame("ZALITH OPTIMIZED 26.3", "26.3", "Fabric", 10), InstalledGame(new, "26.4", "Fabric", 900),
        InstalledGame("Survival Tecnico", "1.21.11", "Fabric", 500), InstalledGame("1.21.1 Fabric", "1.21.1", "Fabric", 50)
    )
    private val near = PlayIntent.Topic(offered = new)
    private val quiet = PlayIntent.Topic(offered = new, quiet = true)

    private fun open(text: String, topic: PlayIntent.Topic?, asked: List<Asked> = emptyList(), fresh: String? = new): String? {
        val play = PlayIntent.understand(text, topic, games.map { it.name }, asked) ?: return null
        val pick = PlayFinder.choose(games, play, new, "1.21.1 Fabric", topic?.choices.orEmpty(), asked, listOf(new), fresh)
        return if (pick is PlayFinder.Pick.One) pick.game.name else pick.javaClass.simpleName
    }

    @Test fun opensWhatSheJustInstalled() {
        val said = listOf("abre pra mim", "agora abre", "pode abrir pra mim?", "abre agr pra mim", "abre o jogo pra mim", "abre a versão pra mim", "abre a versão nova",
            "abre a última versão", "abre a versão mais recente", "abre a que eu pedi", "abre a que eu pedi pra instalar", "agora abre a versão que eu mandei você instalar",
            "abre o zalith optimized pra mim", "abre o zalith", "abre o modpack pra mim", "abre a versão que você instalou", "entra nela", "bota pra rodar", "quero jogar",
            "mano abre a versão aí", "já pode abrir", "open it for me", "launch the new version")
        for (topic in listOf(near, quiet)) for (s in said) assertEquals("$s (${if (topic.quiet) "depois de um tempo" else "logo depois"})", new, open(s, topic))
    }

    @Test fun anotherVersionStillWins() {
        for (topic in listOf(near, quiet)) {
            assertEquals("Survival Tecnico", open("abre o survival tecnico", topic))
            assertEquals("ZALITH OPTIMIZED 26.3", open("abre a 26.3", topic))
            assertEquals("1.21.1 Fabric", open("abre a 1.21.1 pra mim", topic))
        }
    }

    @Test fun otherThingsAreNotTheGame() {
        for (topic in listOf(near, quiet)) for (s in listOf("abre a porta", "abre as configurações", "abre o discord", "como eu abro o jogo?", "não abre não", "abre a boca",
            "instala a 26.3 pra mim", "abre o link", "valeu", "sim", "roda um comando", "toca uma música", "abre uma exceção")) assertNull(s, open(s, topic))
    }

    @Test fun afterOpeningAnotherSheStopsAssuming() {
        val asked = listOf(Asked("ZALITH OPTIMIZED 26.3"))
        assertEquals("ZALITH OPTIMIZED 26.3", open("abre o zalith", null, asked, null))
        assertEquals("ZALITH OPTIMIZED 26.3", open("abre a última", null, asked, null))
        assertEquals(new, open("abre a versão que você instalou", null, asked, null))
        assertEquals("Ask", open("abre a versão pra mim", null, asked, null))
    }

    @Test fun opensWhatSheJustInstalledInChinese() {
        for (topic in listOf(near, quiet)) for (s in listOf("帮我打开", "打开游戏", "打开刚才安装的版本", "打開剛才安裝的版本", "启动吧")) assertEquals(s, new, open(s, topic))
        for (topic in listOf(near, quiet)) for (s in listOf("打开设置", "怎么打开游戏？", "不要打开", "你好")) assertNull(s, open(s, topic))
    }
}
