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

import com.russoviller.cryogenic.assistant.CursorIntent.Order
import com.russoviller.cryogenic.bridge.CursorShape
import com.russoviller.cryogenic.ui.screens.content.settings.CursorPacks
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** "Aplica as setas da Miku": entender o pedido, achar o pack pelo nome e guardar cada pack baixado. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CursorIntentTest {
    @get:Rule val tmp = TemporaryFolder()
    @Before fun tables() { ZhScript.source = { File("src/main/assets/companion/zh/$it").inputStream() } }
    private fun pack(name: String) = CursorPacks.Pack(name, name, 0, emptyMap())
    private val packs = listOf("Hatsune Miku", "Frieren", "Gojo Satoru", "Goku", "Zero Two", "Naruto", "Naruto Shippuden", "Arlecchino").map(::pack)
    private fun order(q: String, choosing: Boolean = false) = CursorIntent.understand(q, choosing) { CursorPacks.find(it, packs, 0.75).isNotEmpty() }
    private fun found(q: String) = (order(q) as? Order.Apply)?.name?.let { CursorPacks.find(it, packs).map { p -> p.name } }

    @Test fun sheFindsThePackByTheName() {
        for ((q, want) in listOf("aplica as setas da Miku" to "Hatsune Miku", "Hyoka, coloca o pack da Frieren pra mim por favor" to "Frieren", "bota o tema do Goku nas setas" to "Goku", "troca minha seta pra Gojo" to "Gojo Satoru", "usa a zero two" to "Zero Two", "aplica a miku" to "Hatsune Miku",
            "você pode colocar as setinhas da Hatsune Miku?" to "Hatsune Miku", "procura o pack de setas da friren" to "Frieren", "quero o cursor do arlequino" to "Arlecchino", "apply the Miku cursors" to "Hatsune Miku", "can you put on the Frieren pack?" to "Frieren", "change my cursor to Gojo" to "Gojo Satoru",
            "帮我换成 Miku 的光标" to "Hatsune Miku", "应用Frieren主题包" to "Frieren", "muda o mouse pro tema da Miku" to "Hatsune Miku")) assertEquals("$q ${order(q)}", listOf(want), found(q))
        assertEquals(listOf("Naruto"), found("aplica as setas do Naruto"))
        assertEquals(emptyList<String>(), found("aplica as setas do Sasuke"))
        assertEquals("sasuke", (order("aplica as setas do Sasuke") as Order.Apply).name)
        assertEquals("Hatsune Miku", (order("a da miku", choosing = true) as Order.Apply).name.let { CursorPacks.find(it!!, packs).single().name })
    }

    @Test fun theMenuAndTheWayBack() {
        for (q in listOf("mostra meus packs de setas", "quais setas eu tenho?", "abre o menu dos packs", "show my cursor packs", "我有哪些光标主题包")) assertEquals(q, Order.Menu, order(q))
        for (q in listOf("troca a seta", "quero trocar as setas", "change my cursor")) assertEquals(q, Order.Apply(null), order(q))
        for (q in listOf("volta a seta normal", "tira essas setas", "coloca a seta original do launcher", "remove o cursor da miku", "reset my cursor", "back to the normal cursor", "恢复默认光标", "volta o mouse normal")) assertEquals(q, Order.Reset, order(q))
    }

    @Test fun questionsAndOtherSubjectsAreNotOrders() {
        for (q in listOf("como instalo setas animadas?", "como coloco setas personalizadas?", "baixa um pack de texturas", "aplica o tema escuro", "aplica a shader da Complementary", "coloca mais ram", "quero jogar", "abre o jogo", "instala o zalith optimized", "coloca a miku de fundo", "aumenta o tamanho do mouse", "quero um tema novo", "oi hyoka",
            "how do I install animated cursors?", "put on some music", "onde ficam os packs salvos das setas?", "怎么安装光标", "打开游戏", "换成深色主题", "miku", "eu uso o miku no minecraft", "quero falar com você", "usa o ltw", "apaga o pack da miku")) assertNull("$q ${order(q)}", order(q))
    }

    @Test fun theNameComesFromTheFile() {
        for ((file, name) in listOf("Setas_Hatsune-Miku.zip" to "Hatsune Miku", "frieren (2).zip" to "Frieren", "pack-setas-do-goku.zip" to "Goku", "ZeroTwo_v1.2.zip" to "Zero Two", "setas.zip" to "Setas", "https://x/y/Cursor%20Gojo.zip" to "Gojo")) assertEquals(name, CursorPacks.tidy(file))
    }

    @Test fun everyPackStaysSavedOnce() = runBlocking {
        CursorPacks.root = { File(tmp.root, "packs").apply { mkdirs() } }
        val a = CursorPacks.save("Setas_Miku.zip", mapOf(CursorShape.Arrow to byteArrayOf(1, 2), CursorShape.Hand to byteArrayOf(3)))!!
        val b = CursorPacks.save("miku.zip", mapOf(CursorShape.Arrow to byteArrayOf(9)))!!
        assertEquals("Miku", a.name); assertEquals("Miku 2", b.name)
        CursorPacks.save("Setas_Miku (1).zip", mapOf(CursorShape.Hand to byteArrayOf(3), CursorShape.Arrow to byteArrayOf(1, 2)))
        assertEquals(2, CursorPacks.packs.size)
        //corrigiu as setas de um pack: ele muda, não vira outro
        val fixed = CursorPacks.save("miku.zip", mapOf(CursorShape.Arrow to byteArrayOf(9), CursorShape.Hand to byteArrayOf(7)), again = b.id)!!
        assertEquals(2, CursorPacks.packs.size); assertEquals(2, fixed.images.size)
        CursorPacks.rename(a, "Miku azul"); assertTrue(CursorPacks.packs.any { it.name == "Miku azul" && it.images.size == 2 })
        CursorPacks.delete(fixed); assertEquals(listOf("Miku azul"), CursorPacks.packs.map { it.name })
    }

    @Test fun sheLooksForThePackInTheList() {
        val many = List(20) { pack("P$it") }
        for (k in listOf(0, 3, 9, 19)) PackMenu(many, many[k]).let { m -> assertEquals(k, m.target); assertEquals(20, m.size); assertTrue(k in m.stops.last()..m.stops.last() + 1) }
        PackMenu(many.take(2), many[1]).let { assertEquals(0, it.stops.size); assertEquals(1, it.target) }
        //quem escolhe é a pessoa: ela não mexe
        PackMenu(many).let { assertEquals(0, it.stops.size); assertEquals(null, it.wanted) }
    }
}
