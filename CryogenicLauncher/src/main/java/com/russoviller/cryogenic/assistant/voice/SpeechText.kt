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

import com.russoviller.cryogenic.assistant.ZhScript

/** Como o texto dela vira pedaços de fala: sempre frases (ou um trecho até uma vírgula), nunca uma palavra solta. */
internal object SpeechText {
    //em chinês não há espaço depois do ponto
    private val END = Regex("[.!?…][\"')]*(?=\\s)|\\n|[。！？][”」』’）]*")
    private val COMMA = Regex("[,;:](?=\\s)|[，；：]")
    private val SPLIT = Regex("(?<=[.!?…])\\s+|(?<=[。！？])(?![。！？”」』’）])")
    /** menor que isto, a frase vai junto com a próxima */
    private const val SHORT = 24
    /** ...menos a que abre a resposta ("Oi, tudo bem!"), para ela começar a falar logo */
    private const val SHORT_FIRST = 12
    /** letras que já valem um corte numa vírgula: no começo da resposta poucas (para ela falar logo), depois só se a frase for comprida */
    private val COMMA_FROM = intArrayOf(14, 40, 75)
    /** sem ponto nem vírgula até aqui, corta num espaço */
    private const val LONG = 170

    /** O tamanho da fala em letras: um caractere chinês é uma sílaba inteira, e vale por três. */
    fun weight(text: String): Int = text.length + 2 * text.count(ZhScript::isHan)

    /** quantos caracteres de [text] cabem em [max] letras */
    private fun reach(text: String, max: Int): Int { var w = 0; for ((i, c) in text.withIndex()) { w += if (ZhScript.isHan(c)) 3 else 1; if (w > max) return i }; return text.length }

    /** ...e onde uma frase comprida se divide sem vírgula nenhuma: antes da palavra que começa outra parte dela (as de cima soam melhor) */
    private val JOINT = Regex("(?i)\\s(?=(mas|porque|pois|enquanto|quando|depois|então|e|ou|para|pra|but|because|while|when|then|so|and|or)\\s)")
    private val WEAK_JOINT = Regex("(?i)\\s(?=(que|com|se|onde|até|sem|em|no|na|that|with|if|where|until|without|to|for|in|on)\\s)")
    /** com a voz lenta os pedaços são menores: letras para cortar numa vírgula, e a partir de quando vale dividir sem ela */
    private val SMALL_COMMA_FROM = intArrayOf(14, 26, 34)
    private const val SMALL = 48
    /** menor que isto não vale um pedaço */
    private const val CRUMB = 18

    /** O melhor lugar para dividir [text] sem vírgula, com pelo menos [CRUMB] letras de cada lado e até [max] no primeiro; 0 = não tem. */
    private fun joint(text: String, max: Int): Int {
        for (r in arrayOf(JOINT, WEAK_JOINT)) r.findAll(text).map { it.range.first + 1 }.lastOrNull { weight(text.substring(0, it)) in CRUMB..max && weight(text.substring(it)) >= CRUMB }?.let { return it }
        return 0
    }

    /**
     * Onde cortar o texto que a IA ainda está escrevendo: o fim de uma frase completa (no começo da resposta a primeira, que
     * fica pronta antes; depois a última que já chegou), ou uma vírgula se a frase é comprida.
     * 0 = ainda não dá. [pending] = o que ainda não foi mandado para a voz; [sent] = quantos pedaços já foram; [small] = a voz é
     * lenta, manda em pedaços menores.
     */
    fun cut(pending: String, sent: Int, small: Boolean = false): Int {
        val ends = END.findAll(pending).map { it.range.last + 1 }.filter { weight(pending.substring(0, it)) >= (if (sent == 0) SHORT_FIRST else SHORT) }
        (if (sent < 2 || small) ends.firstOrNull() else ends.lastOrNull())?.let { return it }
        //depois da vírgula tem que sobrar texto, senão o resto da frase vira uma palavra solta
        val from = (if (small) SMALL_COMMA_FROM else COMMA_FROM).let { it[sent.coerceIn(0, it.size - 1)] }
        COMMA.findAll(pending).map { it.range.last + 1 }.firstOrNull { weight(pending.substring(0, it)) >= from && weight(pending.substring(it)) > 12 }?.let { return it }
        if (weight(pending) < (if (small) SMALL else LONG)) return 0
        joint(pending, if (small) SMALL else LONG).let { if (it > 0) return it }
        if (weight(pending) < LONG) return 0
        val far = reach(pending, LONG)
        return pending.lastIndexOf(' ', far).takeIf { it > far / 3 }?.plus(1) ?: far
    }

    /** Separa um texto em pedaços de até [max] letras, juntando as frases curtinhas ([join]) com a vizinha. */
    fun pieces(text: String, max: Int, join: Boolean = true): List<String> {
        val out = ArrayList<String>()
        for (s in text.split(SPLIT)) {
            var rest = s.trim()
            while (weight(rest) > max) {
                val far = reach(rest, max)
                val at = maxOf(rest.lastIndexOf(", ", far), rest.lastIndexOf('，', far - 1), rest.lastIndexOf('；', far - 1)).takeIf { it > far / 4 }
                    ?: joint(rest, max).takeIf { it > 0 }?.minus(1) ?: rest.lastIndexOf(' ', far).takeIf { it > far / 4 } ?: (far - 1)
                out += rest.substring(0, at + 1).trim(); rest = rest.substring(at + 1).trim()
            }
            if (rest.isEmpty()) continue
            val last = out.lastOrNull()
            if (join && last != null && (weight(last) < SHORT || weight(rest) < SHORT) && weight(last) + weight(rest) < max) out[out.size - 1] = if (last.last() in "。！？，；") last + rest else "$last $rest"
            else out += rest
        }
        return out
    }

    /** Um pedaço que termina no meio da frase ganha uma vírgula: sem ela a voz fecha o tom como se a frase tivesse acabado. */
    fun open(piece: String): String = if (piece.lastOrNull()?.isLetterOrDigit() == true) (if (ZhScript.has(piece)) "$piece，" else "$piece,") else piece
}
