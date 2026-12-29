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

package com.russoviller.cryogenic.game.download.assets.platform.curseforge

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.russoviller.cryogenic.path.createOkHttpClientBuilder
import com.russoviller.cryogenic.path.createRequestBuilder
import com.russoviller.cryogenic.path.curseForgeApiKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Testa a chave da API do CurseForge (GET /v1/games/432 = Minecraft). */
object CurseForgeKeyCheck {
    enum class Status { UNKNOWN, VALID, INVALID, NETWORK }

    var state by mutableStateOf(Status.UNKNOWN)
        private set

    fun reset() {
        state = Status.UNKNOWN
    }

    /** Tem chave (do usuário ou embutida no build)? Sem ela o launcher usa o espelho MCIM. */
    fun hasKey(): Boolean = curseForgeApiKey().isNotBlank()

    suspend fun test(key: String): Status = withContext(Dispatchers.IO) {
        val result = runCatching {
            val request = createRequestBuilder("$CURSEFORGE_API/games/432")
                .header("x-api-key", key.trim())
                .header("Accept", "application/json")
                .build()
            createOkHttpClientBuilder().build().newCall(request).execute().use { response ->
                when {
                    response.isSuccessful -> Status.VALID
                    response.code == 401 || response.code == 403 -> Status.INVALID
                    else -> Status.NETWORK
                }
            }
        }.getOrDefault(Status.NETWORK)
        withContext(Dispatchers.Main) { state = result }
        result
    }
}
