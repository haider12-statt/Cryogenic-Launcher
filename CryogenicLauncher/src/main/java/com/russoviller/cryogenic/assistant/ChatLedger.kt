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

/**
 * O que a conversa aberta no modelo do aparelho já sabe. Com isso ela lê só a mensagem nova: antes lia de novo as instruções e o
 * histórico inteiro a cada resposta, e era essa leitura que fazia a pessoa esperar.
 */
internal class ChatLedger {
    private var system: String? = null
    private val known = ArrayList<AiMessage>()
    private val told = HashSet<String>()

    val isOpen: Boolean get() = system != null

    /** Abriu uma conversa com estas instruções e estas mensagens. */
    fun open(system: String, seen: List<AiMessage> = emptyList()) { reset(); this.system = system; known += seen }
    fun reset() { system = null; known.clear(); told.clear() }

    /**
     * As mensagens de [turns] (a última é a da pessoa) que a conversa aberta ainda não viu; null = não dá para continuar dela
     * (outras instruções, chat limpo ou coisa demais no meio) e o jeito é abrir outra.
     */
    fun missing(system: String, turns: List<AiMessage>): List<AiMessage>? {
        if (this.system != system || turns.isEmpty()) return null
        val left = if (known.isEmpty()) turns else {
            //um dos dois pode estar cortado no começo: procura onde termina o que ela sabe, conferindo de trás para a frente
            val end = (turns.size - 1 downTo 1).firstOrNull { e -> (1..minOf(e, known.size)).all { same(turns[e - it], known[known.size - it]) } } ?: return null
            turns.drop(end)
        }
        return left.takeIf { it.size <= MAX_CATCH_UP }
    }

    /** O texto que vai para o modelo: o que se passou desde a última resposta, o que ela precisa saber e a pergunta. */
    fun compose(missing: List<AiMessage>, facts: List<String>, lang: Lang): String {
        val asked = missing.last().text
        val before = missing.dropLast(1)
        val news = facts.map { it.trim() }.filter { it.isNotEmpty() && it !in told }
        //modelo pequeno mistura inglês no chinês: o lembrete vai junto de cada pergunta
        val ask = if (lang == Lang.ZH) "$asked\n（请全部用中文回答，不要夹杂英文单词。）" else asked
        if (before.isEmpty() && news.isEmpty()) return ask
        val sb = StringBuilder()
        if (before.isNotEmpty()) {
            sb.append(lang.of("A CONVERSA CONTINUOU ASSIM (já aconteceu, não precisa responder):\n", "THE CHAT WENT ON LIKE THIS (it already happened, no need to answer it):\n", "对话后来是这样的（已经发生过，不用回答）：\n"))
            for (m in before) sb.append(if (m.role == AiMessage.Role.USER) lang.of("Pessoa: ", "Person: ", "对方：") else lang.of("Você: ", "You: ", "你：")).append(m.text.replace('\n', ' ').take(400)).append('\n')
            sb.append('\n')
        }
        if (news.isNotEmpty()) {
            sb.append(lang.of("INFORMAÇÃO DO SISTEMA (a pessoa não vê):\n", "SYSTEM INFORMATION (the person can't see it):\n", "系统信息（对方看不到）：\n"))
            news.forEach { sb.append(it).append('\n') }
            sb.append('\n')
        }
        return sb.append(lang.of("PERGUNTA DA PESSOA:\n", "THE PERSON'S QUESTION:\n", "对方的问题：\n")).append(ask).toString()
    }

    /** A resposta terminou: a conversa aberta passa a saber de tudo isto. */
    fun learned(missing: List<AiMessage>, facts: List<String>, answer: String) {
        known += missing; known += AiMessage(AiMessage.Role.ASSISTANT, answer)
        facts.mapTo(told) { it.trim() }
        while (known.size > 60) known.removeAt(0)
    }

    private fun same(a: AiMessage, b: AiMessage) = a.role == b.role && a.text == b.text

    companion object {
        /** mais mensagens do que isto no meio: vale mais a pena abrir outra conversa com o histórico no lugar certo */
        private const val MAX_CATCH_UP = 7

        /** Mais ou menos quantos tokens [text] ocupa (para cima): 1 a cada 2,6 letras, e cada ideograma conta como um. */
        fun tokens(text: String): Int { val han = text.count { it.code >= 0x2E80 }; return han + ((text.length - han) / 2.6f).toInt() + 1 }

        /** [text] sem a frase que ficou pela metade no fim (se sobrar pouco sem ela, fica como está). */
        fun wholeSentences(text: String): String {
            val end = text.trimEnd().indexOfLast { it in ".!?…。！？" }
            return if (end < text.length / 2) text else text.substring(0, end + 1)
        }

        /** Separa [turns] no que entra como histórico (começa pela pessoa e termina na Hyoka) e no que ainda está sem resposta. */
        fun split(turns: List<AiMessage>): Pair<List<AiMessage>, List<AiMessage>> {
            val open = turns.takeLastWhile { it.role == AiMessage.Role.USER }
            return turns.dropLast(open.size).dropWhile { it.role != AiMessage.Role.USER } to open
        }

        /** Mensagens seguidas da mesma pessoa viram uma só (os modelos esperam uma de cada vez). */
        fun merged(list: List<AiMessage>): List<AiMessage> {
            val out = ArrayList<AiMessage>()
            for (m in list) {
                if (m.text.isBlank()) continue
                val last = out.lastOrNull()
                if (last != null && last.role == m.role) out[out.size - 1] = last.copy(text = last.text + "\n" + m.text) else out += AiMessage(m.role, m.text)
            }
            return out
        }
    }
}
