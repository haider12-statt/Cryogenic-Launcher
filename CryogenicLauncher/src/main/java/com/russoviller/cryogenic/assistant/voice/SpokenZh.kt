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

import com.russoviller.cryogenic.assistant.ZhWords

/**
 * Como a voz do aparelho deve ler, em mandarim, as siglas e as versões (os nomes em inglês são do [ZhWords]): "1.21.11" vira "一点二十一点十一", do jeito que se
 * fala. Só vale para a voz do aparelho: as vozes da nuvem recebem o texto original.
 */
internal object SpokenZh {
    private val names = listOf(
        //junto, a voz engole o "亲" ("qí nài de"); a vírgula aqui não vira pausa, só separa as duas sílabas
        "亲爱的" to "亲，爱的",
        "gl4es" to "G L 四 E S", "mobile ?gl" to "Mobile G L"
    ).map { (from, to) -> Regex("(?i)(?<![a-z\\d])$from(?![a-z\\d])") to to }

    private val version = Regex("(?<![\\d.])\\d{1,3}(?:\\.\\d{1,3})+(?![\\d])")
    private const val DIGITS = "零一二三四五六七八九"

    private fun number(n: Int): String = when {
        n < 10 -> DIGITS[n].toString()
        n < 20 -> "十" + if (n % 10 == 0) "" else DIGITS[n % 10]
        n < 100 -> DIGITS[n / 10] + "十" + if (n % 10 == 0) "" else DIGITS[n % 10]
        else -> n.toString().map { DIGITS[it - '0'] }.joinToString("")
    }

    fun of(text: String): String {
        //"！？" juntos ela leria em voz alta ("exclamation")
        var s = version.replace(text.replace(Regex("[！!]+[？?]+|[？?]+[！!]+"), "？")) { m -> m.value.split('.').joinToString("点") { number(it.toInt()) } }
        for ((from, to) in names) s = from.replace(s, to)
        return s
    }
}
