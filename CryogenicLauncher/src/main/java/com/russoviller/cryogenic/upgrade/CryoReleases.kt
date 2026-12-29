/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.russoviller.cryogenic.upgrade

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Resultado da última procura por atualização, mostrado no cartão de atualização das configurações. */
sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    /** já é a mais recente; [github] é a versão marcada como Latest no GitHub */
    data class Latest(val github: String) : UpdateStatus
    data class Found(val version: String) : UpdateStatus
    data object Failed : UpdateStatus

    companion object {
        var current by mutableStateOf<UpdateStatus>(Idle)
    }
}

/** Uma release do GitHub, venha ela da API ou da página. */
data class ReleaseInfo(
    val tag: String,
    val title: String,
    val body: String,
    val publishedAt: String,
    val page: String,
    val assets: List<Asset>
) {
    data class Asset(val name: String, val url: String, val size: Long)
}

private const val GITHUB = "https://github.com"

fun parseReleaseApi(text: String, fallbackPage: String): ReleaseInfo {
    val root = com.google.gson.JsonParser.parseString(text).asJsonObject
    fun text(key: String) = root.get(key)?.takeIf { !it.isJsonNull }?.asString.orEmpty()
    return ReleaseInfo(
        tag = root.get("tag_name").asString,
        title = text("name"),
        body = text("body"),
        publishedAt = text("published_at"),
        page = text("html_url").ifEmpty { fallbackPage },
        assets = root.getAsJsonArray("assets")?.mapNotNull { element ->
            val asset = element.asJsonObject
            val name = asset.get("name")?.asString ?: return@mapNotNull null
            ReleaseInfo.Asset(name, asset.get("browser_download_url").asString, asset.get("size")?.asLong ?: 0L)
        }.orEmpty()
    )
}

private val pageTagRegex = Regex("property=\"og:url\" content=\"[^\"]*/releases/tag/([^\"]+)\"")
private val pageTitleRegex = Regex("<h1[^>]*>([^<]+)</h1>")
private val pageDateRegex = Regex("<relative-time[^>]*datetime=\"([^\"]+)\"")
private val pageBodyRegex = Regex("data-test-selector=\"body-content\"[^>]*>(.*?)</div>", RegexOption.DOT_MATCHES_ALL)
private val assetRegex = Regex("href=\"([^\"]*/releases/download/[^\"]+/([^\"/]+))\"")
private val assetSizeRegex = Regex(">\\s*([\\d.,]+)\\s*(Bytes|KB|MB|GB)\\s*<")

/**
 * A mesma release lida da página do GitHub. A API só aceita 60 pedidos por hora de cada endereço de internet,
 * e na internet do celular muita gente divide o mesmo endereço; a página não tem esse limite.
 */
fun parseReleasePage(html: String, assetsHtml: String, repo: String): ReleaseInfo? {
    val tag = unescapeHtml(pageTagRegex.find(html)?.groupValues?.get(1) ?: return null)
    val assets = assetsHtml.split("<li").mapNotNull { row ->
        val (href, name) = assetRegex.find(row)?.destructured ?: return@mapNotNull null
        val size = assetSizeRegex.find(row)?.destructured?.let { (value, unit) ->
            val scale = when (unit) { "GB" -> 1L shl 30; "MB" -> 1L shl 20; "KB" -> 1L shl 10; else -> 1L }
            ((value.replace(",", "").toDoubleOrNull() ?: 0.0) * scale).toLong()
        } ?: 0L
        val path = unescapeHtml(href)
        ReleaseInfo.Asset(java.net.URLDecoder.decode(unescapeHtml(name).replace("+", "%2B"), "UTF-8"), if (path.startsWith("/")) GITHUB + path else path, size)
    }
    return ReleaseInfo(
        tag = tag,
        title = unescapeHtml(pageTitleRegex.find(html)?.groupValues?.get(1).orEmpty()).trim(),
        body = releaseHtmlToMarkdown(pageBodyRegex.find(html)?.groupValues?.get(1).orEmpty()),
        publishedAt = pageDateRegex.find(html)?.groupValues?.get(1).orEmpty(),
        page = "$GITHUB/$repo/releases/tag/$tag",
        assets = assets
    )
}

private fun unescapeHtml(text: String): String =
    Regex("&(#x?[0-9a-fA-F]+|[a-z]+);").replace(text) { m ->
        when (val e = m.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            "nbsp" -> " "
            else -> {
                val code = when {
                    e.startsWith("#x") -> e.drop(2).toIntOrNull(16)
                    e.startsWith("#") -> e.drop(1).toIntOrNull()
                    else -> null
                }
                if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else m.value
            }
        }
    }

private val tagRegex = Regex("<(/?)([a-zA-Z][a-zA-Z0-9]*)([^>]*)>")
private val hrefRegex = Regex("href=\"([^\"]*)\"")

/** Changelog em HTML (página) de volta para Markdown, o formato que a janela de atualização mostra. */
fun releaseHtmlToMarkdown(html: String): String {
    val out = StringBuilder()
    val links = ArrayDeque<String>()
    var depth = 0
    var at = 0
    for (m in tagRegex.findAll(html)) {
        out.append(unescapeHtml(html.substring(at, m.range.first).replace(Regex("\\s+"), " ")))
        at = m.range.last + 1
        val close = m.groupValues[1].isNotEmpty()
        when (val name = m.groupValues[2].lowercase()) {
            "h1", "h2", "h3", "h4", "h5", "h6" -> if (close) out.append("\n\n") else out.append("\n\n").append("#".repeat(name[1].digitToInt())).append(' ')
            "p" -> if (depth == 0) out.append("\n\n")
            "ul", "ol" -> { depth = (depth + if (close) -1 else 1).coerceAtLeast(0); if (depth == 0) out.append("\n\n") }
            "li" -> if (!close) out.append('\n').append("  ".repeat((depth - 1).coerceAtLeast(0))).append("- ")
            "br" -> out.append("  \n")
            "hr" -> out.append("\n\n---\n\n")
            "strong", "b" -> out.append("**")
            "em", "i" -> out.append('*')
            "code" -> out.append('`')
            "a" -> if (!close) {
                links.addLast(unescapeHtml(hrefRegex.find(m.groupValues[3])?.groupValues?.get(1).orEmpty()).let { if (it.startsWith("/")) GITHUB + it else it })
                out.append('[')
            } else links.removeLastOrNull()?.let { out.append("](").append(it).append(')') }
        }
    }
    out.append(unescapeHtml(html.substring(at)))
    return out.lines().joinToString("\n") { line -> if (line.isBlank()) "" else if (line.trimStart().startsWith("- ")) line.trimEnd() else line.trimStart() }
        .replace(Regex("\n{3,}"), "\n\n").trim()
}
