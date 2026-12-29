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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatLedgerTest {
    private fun me(t: String) = AiMessage(AiMessage.Role.USER, t)
    private fun her(t: String) = AiMessage(AiMessage.Role.ASSISTANT, t)

    @Test fun readsOnlyWhatIsNew() {
        val l = ChatLedger(); assertNull(l.missing("s", listOf(me("oi"))))
        l.open("s")
        val first = l.missing("s", listOf(me("oi")))!!; assertEquals("oi", l.compose(first, emptyList(), Lang.PT)); l.learned(first, emptyList(), "olá")
        val chat = listOf(me("oi"), her("olá"), me("instala"), her("instalei"), me("e agora?"))
        val next = l.missing("s", chat)!!; assertEquals(chat.drop(2), next)
        val text = l.compose(next, listOf("- Você instalou X."), Lang.PT)
        assertTrue(text.contains("Pessoa: instala")); assertTrue(text.contains("Você: instalei")); assertTrue(text.contains("Você instalou X.")); assertTrue(text.endsWith("e agora?"))
        l.learned(next, listOf("- Você instalou X."), "pronto")
        //o que já foi contado não é repetido, e o histórico pode vir cortado no começo
        val last = l.missing("s", listOf(her("pronto"), me("tá")))!!
        assertFalse(l.compose(last, listOf("- Você instalou X."), Lang.PT).contains("instalou"))
    }

    @Test fun keepsGoingAfterReopeningWithOnlyTheLastMessages() {
        val chat = (1..20).flatMap { listOf(me("p$it"), her("r$it")) }
        val l = ChatLedger(); l.open("s", chat.takeLast(8))
        assertEquals(listOf(me("nova")), l.missing("s", chat + me("nova")))
        //repetir a mesma mensagem não confunde
        val again = listOf(me("sim"), her("ok"), me("sim"), her("ok"))
        l.open("s", again); assertEquals(listOf(me("sim")), l.missing("s", again + me("sim")))
    }

    @Test fun anotherChatOrOtherInstructionsStartOver() {
        val l = ChatLedger(); l.open("s", listOf(me("oi"), her("olá")))
        assertNull(l.missing("outras", listOf(me("oi"), her("olá"), me("a"))))
        assertNull(l.missing("s", listOf(me("chat limpo"))))
        assertNull(l.missing("s", listOf(me("oi"), her("olá")) + List(9) { me("x$it") }))
    }

    @Test fun countsTokensRoundingUp() {
        //medido no LFM 2.5: as instruções em português têm 1241 letras e 427 tokens
        assertTrue(ChatLedger.tokens("a".repeat(1241)) in 427..560)
        assertTrue(ChatLedger.tokens("你好呀，最近好吗？") >= 9)
    }

    @Test fun anAnswerCutInTheMiddleEndsInTheSentenceBefore() {
        assertEquals("Oi! Tudo bem por aqui.", ChatLedger.wholeSentences("Oi! Tudo bem por aqui. E hoje eu"))
        assertEquals("Uma frase só sem fim", ChatLedger.wholeSentences("Uma frase só sem fim"))
        assertEquals("Oi! isto aqui é bem mais comprido e não acabou", ChatLedger.wholeSentences("Oi! isto aqui é bem mais comprido e não acabou"))
    }

    @Test fun historyStartsWithThePersonAndEndsWithHer() {
        val (seen, open) = ChatLedger.split(listOf(her("cena"), me("a"), her("b"), me("c"), me("d")))
        assertEquals(listOf(me("a"), her("b")), seen); assertEquals(listOf(me("c"), me("d")), open)
    }
}
