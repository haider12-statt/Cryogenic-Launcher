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

import java.io.InputStream

/**
 * Chinês simplificado e tradicional. Por dentro tudo é simplificado: o que a pessoa escreve é convertido para entender, e o que a
 * Hyoka escreve é convertido para mostrar. As tabelas são as do OpenCC (Apache-2.0), só com o que muda de um para o outro.
 */
object ZhScript {
    /** de onde vêm as tabelas ("s2t.txt", "t2s.txt") */
    @Volatile var source: ((String) -> InputStream)? = null

    private val toSimple: Map<Char, Char> by lazy {
        val m = HashMap<Char, Char>(6000)
        rows("t2s.txt").lastOrNull()?.let { l -> for (i in 0 until l.length - 1 step 2) m[l[i]] = l[i + 1] }
        m
    }
    private val toFull: HashMap<String, String> by lazy {
        val m = HashMap<String, String>(20_000)
        for (l in rows("s2t.txt")) { val t = l.indexOf('\t'); if (t > 0) m[l.substring(0, t)] = l.substring(t + 1) }
        //o "lá dentro" depois de um nome não está no dicionário geral
        for (n in listOf("版本", "菜单", "启动器", "设置", "聊天", "游戏", "列表", "页面", "窗口", "文件夹", "存档")) m[n + "里"] = n.map { m[it.toString()] ?: it.toString() }.joinToString("") + "裡"
        m["窗口"] = "視窗"
        m
    }
    /** o maior tamanho de palavra que começa com cada letra */
    private val reach: Map<Char, Int> by lazy { val r = HashMap<Char, Int>(); for (k in toFull.keys) if (k.length > (r[k[0]] ?: 0)) r[k[0]] = k.length; r }

    private fun rows(name: String): List<String> = runCatching { source!!(name).bufferedReader(Charsets.UTF_8).useLines { s -> s.filter { it.isNotEmpty() && it[0] != '#' }.toList() } }.getOrDefault(emptyList())

    fun isHan(c: Char): Boolean = c in '\u4e00'..'\u9fff' || c in '\u3400'..'\u4dbf'
    fun has(text: String): Boolean = text.any(::isHan)

    fun simplified(text: String): String = if (!has(text)) text else buildString(text.length) { for (c in text) append(toSimple[c] ?: c) }

    /** a tela está em chinês tradicional (a sala liga) */
    @Volatile var traditionalScreen = false
    /** O texto dela do jeito que vai para a tela. */
    fun shown(text: String): String = if (traditionalScreen) traditional(text) else text

    /** A palavra mais comprida ganha: "头发" vira 頭髮 e "发现" vira 發現. */
    fun traditional(text: String): String {
        if (!has(text)) return text
        val sb = StringBuilder(text.length); var i = 0
        while (i < text.length) {
            var n = minOf(reach[text[i]] ?: 0, text.length - i); var hit: String? = null
            while (n > 0) { hit = toFull[text.substring(i, i + n)]; if (hit != null) break; n-- }
            if (hit == null) sb.append(text[i++]) else { sb.append(hit); i += n }
        }
        return sb.toString()
    }
}
