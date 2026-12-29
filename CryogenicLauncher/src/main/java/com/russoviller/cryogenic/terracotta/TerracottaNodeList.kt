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

package com.russoviller.cryogenic.terracotta

import com.google.gson.JsonParseException
import com.russoviller.cryogenic.path.GLOBAL_CLIENT
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.utils.isChinaMainland
import com.russoviller.cryogenic.utils.logging.Logger
import com.russoviller.cryogenic.utils.network.safeBodyAsJson
import io.ktor.client.request.get
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.net.URI
import java.net.URISyntaxException
import kotlin.time.Duration.Companion.milliseconds

private const val TAG = "TerracottaNodeList"

private const val NODE_LIST_URL = "https://terracotta.glavo.site/nodes"

@Serializable
private data class TerracottaNode(
    @SerialName("url")
    val url: String? = null,
    @SerialName("region")
    val region: String? = null
) {
    fun validate() {
        requireNotNull(url, { "TerracottaNode.url cannot be null" })
        try {
            URI(url)
        } catch (e: URISyntaxException) {
            throw JsonParseException("Invalid URL: $url", e)
        }
    }
}

/** Mais que isso e é melhor seguir só com os nós que já vêm no núcleo. */
private const val NODE_LIST_TIMEOUT_MS = 6000L

@Volatile
private var nodeList: List<URI>? = null

private val fetchMutex = Mutex()

/**
 * [Reference HMCL](https://github.com/HMCL-dev/HMCL/blob/a70b8d7/HMCL/src/main/java/org/jackhuang/hmcl/terracotta/TerracottaNodeList.java)
 */
suspend fun fetchNodes(): List<URI> {
    if (AllSettings.enableTerracottaNodes.getValue()) {
        // 使用自定义的 EasyTier 服务器节点 (lidos na hora: mudar a configuração vale já na próxima sala)
        val custom = parseCustomNodes(AllSettings.terracottaNodes.getValue())
        if (custom.isNotEmpty()) return custom
        // 为空则继续使用默认的节点逻辑
    }

    nodeList?.let { return it }

    return fetchMutex.withLock {
        nodeList?.let { return it }

        val nodes = withContext(Dispatchers.IO) {
            withTimeoutOrNull(NODE_LIST_TIMEOUT_MS.milliseconds) { fetchNodesFromRemote() }
        }.orEmpty()
        //sem internet na hora: não guarda a lista vazia, a próxima sala tenta de novo
        if (nodes.isNotEmpty()) nodeList = nodes
        nodes
    }
}

/** Um ou mais nós, separados por vírgula, ponto e vírgula, espaço ou linha (igual à versão de PC, para usar os mesmos nós nos dois). */
internal fun parseCustomNodes(text: String): List<URI> =
    text.split(',', ';', ' ', '\n', '\t')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .mapNotNull { url -> runCatching { URI(url) }.getOrNull()?.takeIf { it.scheme != null && !it.rawAuthority.isNullOrEmpty() } }
        .distinct()

private suspend fun fetchNodesFromRemote(): List<URI> {
    return runCatching {
        val nodes = GLOBAL_CLIENT
            .get(NODE_LIST_URL)
            .safeBodyAsJson<List<TerracottaNode?>?>()

        if (nodes.isNullOrEmpty()) {
            Logger.info(TAG, "No available Terracotta nodes found")
            return emptyList()
        }

        val result = nodes
            .asSequence()
            .mapNotNull { node ->
                if (node == null) return@mapNotNull null
                parseNode(node)
            }
            .toList()

        result
    }.onFailure {
        if (it is CancellationException) throw it
        Logger.warning(TAG, "Failed to fetch terracotta node list", it)
    }.getOrDefault(emptyList())
}

private fun parseNode(
    node: TerracottaNode
): URI? {
    return try {
        node.validate()

        if (!shouldUseNode(node.region)) {
            return null
        }

        URI.create(node.url)

    } catch (e: Exception) {
        Logger.warning(TAG, "Invalid terracotta node: $node", e)
        null
    }
}

private fun shouldUseNode(
    region: String?
): Boolean {
    if (region.isNullOrBlank()) return true

    //仅限中国大陆地区使用
    val isMainLand = isChinaMainland()
    return isMainLand && region.equals("CN", ignoreCase = true)
}
