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

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.russoviller.cryogenic.bridge.CursorShape
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.ui.control.mouse.arrowPointerFile
import com.russoviller.cryogenic.ui.control.mouse.linkPointerFile
import com.russoviller.cryogenic.ui.preview.ShadowMMKV
import com.russoviller.cryogenic.ui.screens.content.settings.CursorPacks
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration

/** As cenas da Hyoka v1.5 sem a tela: responder de cabeça sem nenhuma IA, o botão do Discord na mão dela e os packs de setas. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class HyokaScenesTest {
    private class Hands : StageActor {
        val done = ArrayList<String>(); override var standing = true
        private fun later(vararg cues: Pair<String, Int>) { for ((n, ms) in cues) android.os.Handler(Looper.getMainLooper()).postDelayed({ onCue?.invoke(n) }, ms.toLong()) }
        private fun menu(ways: IntArray) { later("menu" to 300); for (i in ways.indices) later("swipe" to 500 + 300 * i); later("found" to 600 + 300 * ways.size) }
        override fun begin(tone: Tone): Boolean { done += "begin $tone"; standing = false; later("away" to 300); return true }
        override fun comeBack(withButton: Boolean) { later("ready" to 300) }
        override fun press() { later("tap" to 200) }
        override fun turnMenu(ways: IntArray): Boolean { done += "turn ${ways.toList()}"; menu(ways); return true }
        override fun openMenu(ways: IntArray): Boolean { done += "open ${ways.toList()}"; standing = false; menu(ways); return true }
        override fun pick(bye: Boolean, kiss: Boolean) { done += if (bye) "pick bye" else "pick"; onCue?.invoke("aim"); later("pick" to 400); if (bye) later("bye" to 560) }
        override fun settle() { done += "settle" }
        override fun finish() { done += "finish"; standing = true }
        override fun celebrate() {}
        override fun label(text: String) { done += "label $text" }
        override fun offer(): Boolean { done += "offer"; standing = false; later("offer" to 300); return true }
        override fun discordLabel() { done += "discord" }
        override var onCue: ((String) -> Unit)? = null
    }

    @Before fun start() {
        ZhScript.source = { File("src/main/assets/companion/zh/$it").inputStream() }
        val app = ApplicationProvider.getApplicationContext<Context>()
        app.applicationInfo.nativeLibraryDir = app.filesDir.absolutePath; PathManager.refreshPaths(app)
        app.getSharedPreferences("cryo_assistant", Context.MODE_PRIVATE).edit().clear().putBoolean("voice", false).commit()
        AssistantBrain.init(app); AssistantBrain.changeVoice(false); AssistantBrain.clearChat(); AssistantBrain.actor = null
        val dir = File(app.filesDir, "packs_${System.nanoTime()}").apply { mkdirs() }; CursorPacks.root = { dir }
        runBlocking { CursorPacks.load(null) }
    }
    @After fun close() { AssistantBrain.onReaction = null; AssistantBrain.actor = null; AssistantBrain.stop() }

    private fun wait(limit: Long = 25_000, done: () -> Boolean) {
        val end = System.nanoTime() + limit * 1_000_000
        while (!done() && System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)); Thread.sleep(4) }
        assertTrue("não terminou", done())
    }
    private fun replies() = AssistantBrain.messages.filter { it.role == AiMessage.Role.ASSISTANT }.map { it.text }
    private fun ask(q: String) { AssistantBrain.send(q); wait { !AssistantBrain.busy } }

    @Test fun answersWithoutAnyAi() {
        ask("quanto de ram eu coloco num celular de 8 GB?"); assertTrue(replies().last(), "uns 3 GB" in replies().last())
        ask("e de 4 GB?"); assertTrue(replies().last(), "1 a 1,5 GB" in replies().last())
        ask("minha conta ely.by não funciona"); assertTrue(replies().last(), "Ely.by" in replies().last())
        ask("como exportar minha predefinição?"); assertTrue(replies().last(), "Predefinições" in replies().last() && "{" !in replies().last())
        assertEquals(4, replies().size); assertNull(AssistantBrain.lastError)
    }

    @Test fun theDiscordButtonWaitsForThePerson() {
        val hands = Hands(); AssistantBrain.actor = hands
        ask("me leva pro discord")
        assertEquals(listOf("discord", "offer"), hands.done); assertFalse(AssistantBrain.discordAsk); assertEquals(1, replies().size)
        hands.onCue!!("touch"); wait { AssistantBrain.discordAsk }
        AssistantBrain.discordAnswer(false); wait { !AssistantBrain.busy && "finish" in hands.done }
        assertFalse(AssistantBrain.discordAsk); assertEquals(2, replies().size)
        //os logs terminam com o botão; perguntou outra coisa: ela guarda ele
        hands.done.clear(); ask("onde ficam os logs do launcher?"); assertEquals(listOf("discord", "offer"), hands.done); assertEquals(4, replies().size)
        ask("como limpo os logs?"); assertEquals("finish", hands.done.last()); assertFalse(AssistantBrain.discordAsk)
        //ninguém tocou: depois de um tempo ela fecha a mão sozinha
        hands.done.clear(); ask("me leva pro discord"); wait(60_000) { "finish" in hands.done }; assertFalse(AssistantBrain.discordAsk)
    }

    @Test fun withoutThe3dTheQuestionComesStraightAway() { ask("me leva pro discord"); assertTrue(AssistantBrain.discordAsk); AssistantBrain.discordAnswer(true); assertFalse(AssistantBrain.discordAsk || AssistantBrain.busy) }

    @Test fun sheAppliesThePackByItsName() {
        ask("aplica as setas da Miku"); assertTrue(replies().last(), "pack" in replies().last()); assertNull(AssistantBrain.packMenu)
        runBlocking {
            CursorPacks.save("Setas_Hatsune_Miku.zip", mapOf(CursorShape.Arrow to byteArrayOf(1), CursorShape.Hand to byteArrayOf(2)))
            CursorPacks.save("Frieren.zip", mapOf(CursorShape.Arrow to byteArrayOf(5)))
        }
        val hands = Hands(); AssistantBrain.actor = hands
        AssistantBrain.send("aplica as setas da Miku"); wait { AssistantBrain.packMenu != null }
        assertEquals("Hatsune Miku", AssistantBrain.packMenu!!.wanted!!.name); assertTrue(AssistantBrain.packMenu!!.led)
        wait { !AssistantBrain.busy }
        assertEquals(listOf("open []", "pick", "finish"), hands.done); assertNull(AssistantBrain.packMenu); assertTrue(replies().last(), "Hatsune Miku" in replies().last())
        assertEquals(listOf<Byte>(1), arrowPointerFile.readBytes().toList()); assertEquals(listOf<Byte>(2), linkPointerFile.readBytes().toList())
        assertEquals("Hatsune Miku", CursorPacks.packs.first { it.id == CursorPacks.inUse }.name)
        //o outro tema só tem a seta normal: a mãozinha volta a ser a do Launcher
        ask("agora coloca o pack da Frieren"); assertEquals(listOf<Byte>(5), arrowPointerFile.readBytes().toList()); assertFalse(linkPointerFile.exists())
        ask("aplica as setas do Sasuke"); assertTrue(replies().last(), "Sasuke" in replies().last())
        ask("volta a seta normal"); assertFalse(arrowPointerFile.exists()); assertNull(CursorPacks.inUse); assertEquals(2, CursorPacks.packs.size)
    }

    @Test fun thePersonPicksFromTheMenu() {
        runBlocking { CursorPacks.save("Miku azul.zip", mapOf(CursorShape.Arrow to byteArrayOf(1))); CursorPacks.save("Miku rosa.zip", mapOf(CursorShape.Arrow to byteArrayOf(2))) }
        ask("aplica as setas da miku"); assertEquals(2, AssistantBrain.packMenu!!.packs.size); assertNull(AssistantBrain.packMenu!!.wanted)
        AssistantBrain.packPicked(AssistantBrain.packMenu!!.packs.first { it.name == "Miku Rosa" }); wait { AssistantBrain.packMenu == null && !AssistantBrain.busy }
        assertEquals(listOf<Byte>(2), arrowPointerFile.readBytes().toList())
        //ou responde escrevendo
        ask("mostra meus packs de setas"); ask("a azul"); assertEquals(listOf<Byte>(1), arrowPointerFile.readBytes().toList())
    }
}
