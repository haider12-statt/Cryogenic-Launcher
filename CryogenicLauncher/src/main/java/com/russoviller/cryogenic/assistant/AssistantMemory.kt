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

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * A memória da conversa de agora. Fica numa pasta só dela, dentro dos dados do Launcher: as mensagens vão para um arquivo e o
 * que importa lembrar (o que ela instalou e abriu, o que a pessoa contou de si) para outro. Antes de responder ela consulta a
 * pasta. Limpou o chat ou saiu da sala, a pasta inteira é apagada; se o app foi fechado no meio, ela some na próxima abertura.
 *
 * Todas as chamadas vêm de uma única fila de segundo plano (ver AssistantBrain), então os arquivos nunca se misturam.
 */
class AssistantMemory(private val dir: File) {
    private val chat get() = File(dir, "conversa.jsonl")
    private val facts get() = File(dir, "lembrancas.json")

    class Line(val mine: Boolean, val text: String)

    /** Guarda uma mensagem; [mine] = foi ela quem falou. */
    fun add(mine: Boolean, text: String) {
        dir.mkdirs()
        chat.appendText(JSONObject().put("quem", if (mine) "hyoka" else "pessoa").put("texto", text).put("hora", System.currentTimeMillis()).toString() + "\n")
        if (!mine) notes(text).forEach { remember("pessoa", it) }
    }

    /** Lembra de um acontecimento ("instalou", "abriu", "pessoa"...). O mais novo fica no fim; repetido sobe. */
    fun remember(kind: String, what: String) {
        dir.mkdirs()
        val all = read(); val list = all.optJSONArray(kind) ?: JSONArray()
        val kept = (0 until list.length()).map { list.getString(it) }.filter { it != what } + what
        all.put(kind, JSONArray(kept.takeLast(12)))
        facts.writeText(all.toString())
    }

    /** Guarda a lista inteira na ordem dada, com as repetições (os pedidos de abrir o jogo: a ordem deles importa). */
    fun set(kind: String, list: List<String>) {
        dir.mkdirs()
        facts.writeText(read().put(kind, JSONArray(list.takeLast(12))).toString())
    }

    fun recall(kind: String): List<String> = read().optJSONArray(kind)?.let { l -> (0 until l.length()).map { l.getString(it) } }.orEmpty()

    fun lines(): List<Line> = if (!chat.isFile) emptyList() else chat.readLines().mapNotNull { l ->
        runCatching { JSONObject(l).let { Line(it.getString("quem") == "hyoka", it.getString("texto")) } }.getOrNull()
    }

    private fun read(): JSONObject = runCatching { if (facts.isFile) JSONObject(facts.readText()) else JSONObject() }.getOrDefault(JSONObject())

    /** Apaga a pasta inteira. */
    fun wipe() { dir.deleteRecursively() }

    /**
     * O que ela deve lembrar para responder [question]: os acontecimentos, o que a pessoa contou e os trechos antigos da conversa
     * que têm a ver com a pergunta ([recent] = quantas das últimas mensagens já vão inteiras para a IA). "" = nada a lembrar.
     */
    fun notesFor(question: String, recent: Int, limit: Int, lang: Lang): String {
        val out = ArrayList<String>()
        recall("instalou").takeIf { it.isNotEmpty() }?.let { out += lang.of("- Você instalou nesta conversa: ${it.joinToString("; ")}. A última foi ${it.last()}.", "- You installed in this chat: ${it.joinToString("; ")}. The last one was ${it.last()}.", "- 你在这次聊天里安装了：${it.joinToString("；")}。最后一个是 ${it.last()}。") }
        recall("pediu").takeIf { it.isNotEmpty() }?.let { l -> out += lang.of("- Versões do jogo que a pessoa pediu para você abrir, na ordem: ", "- Game versions the person asked you to open, in order: ", "- 对方让你打开过的游戏版本，按顺序：") + l.withIndex().joinToString("; ") { (i, v) -> "${i + 1}) $v" } + "." }
        recall("pessoa").takeLast(8).forEach { out += lang.of("- A pessoa disse: \"$it\"", "- The person said: \"$it\"", "- 对方说过：\"$it\"") }
        val said = recall("pessoa").toSet()
        val old = lines().dropLast(recent); val keys = keys(question)
        if (old.isNotEmpty() && keys.isNotEmpty()) {
            old.withIndex().map { (i, l) -> Triple(i, l, keys(l.text).count { k -> keys.any { it == k || (it.length > 4 && k.length > 4 && it.take(5) == k.take(5)) } }) }
                .filter { it.third > 0 && it.second.text !in said }.sortedWith(compareByDescending<Triple<Int, Line, Int>> { it.third }.thenByDescending { it.first }).take(4)
                //a resposta dela vem junto da pergunta
                .flatMap { (i, l, _) -> listOfNotNull(i to l, old.getOrNull(i + 1)?.takeIf { !l.mine && it.mine }?.let { i + 1 to it }) }.distinctBy { it.first }.sortedBy { it.first }
                .forEach { (_, l) -> val who = if (l.mine) lang.of("Você respondeu", "You answered", "你回答过") else lang.of("A pessoa disse", "The person said", "对方说过"); out += "- $who: \"${l.text.replace('\n', ' ').take(180)}\"" }
        }
        if (out.isEmpty()) return ""
        val head = lang.of("SUA MEMÓRIA DESTA CONVERSA (já aconteceu; use quando tiver a ver, sem repetir à toa):", "YOUR MEMORY OF THIS CHAT (it already happened; use it when relevant, don't repeat it for nothing):", "你对这次聊天的记忆（已经发生过；相关的时候再用，不要无缘无故重复）：")
        val sb = StringBuilder(head)
        for (l in out.distinct()) { if (sb.length + l.length + 1 > limit) break; sb.append('\n').append(l) }
        return sb.toString()
    }

    private companion object {
        val aboutMe = Regex("\\b(meu nome|me chamo|me chama de|eu sou|sou o|sou a|meu celular|meu aparelho|meu telefone|minha versao|meu launcher|eu (gosto|adoro|amo|odeio|prefiro|uso|jogo|tenho|to usando|estou usando)|nao gosto|my name|call me|i am|i m|my phone|my device|i (like|love|hate|prefer|use|play|have))\\b")
        val dull = setOf("para", "pra", "com", "que", "voce", "uma", "por", "mas", "isso", "esse", "essa", "como", "qual", "quais", "onde", "tem", "ter", "ser", "foi", "sao", "esta", "muito", "mais", "sim", "nao", "aqui", "agora", "entao", "meu", "minha", "seu", "sua", "the", "and", "you", "that", "this", "what", "which", "how", "for", "are", "was", "with", "bem", "amor", "hyoka", "quero", "pode", "fala", "falou", "disse", "lembra")
        /** O que a pessoa contou de si, na frase dela. */
        fun notes(text: String): List<String> = text.split('\n', '!', '?', ';', '。', '！', '？', '；').map { it.trim() }.filter { if (ZhIntent.isZh(it)) it.length in 3..80 && ZhIntent.aboutMe.containsMatchIn(ZhIntent.plain(it)) else it.length in 6..160 && aboutMe.containsMatchIn(LauncherGuide.plain(it)) }.take(2)
        fun keys(text: String): Set<String> = if (ZhIntent.isZh(text)) ZhIntent.keys(text) else LauncherGuide.plain(text).split(' ').map { it.trim('.') }.filter { it.length > 2 && it !in dull }.toSet()
    }
}
