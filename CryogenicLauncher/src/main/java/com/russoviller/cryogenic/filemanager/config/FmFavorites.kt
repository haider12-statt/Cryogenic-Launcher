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

package com.russoviller.cryogenic.filemanager.config

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tencent.mmkv.MMKV
import java.io.File

/** Pastas favoritas do gerenciador de arquivos (no máximo [MAX]). */
object FmFavorites {
    const val MAX = 5
    private const val MMKV_ID = "cryogenic_file_manager"
    private const val KEY = "favorite_dirs"

    enum class Result { ADDED, REMOVED, FULL }

    private fun mmkv(): MMKV = MMKV.mmkvWithID(MMKV_ID, MMKV.SINGLE_PROCESS_MODE)

    /** Caminhos absolutos, na ordem em que foram favoritados. */
    var paths by mutableStateOf(load())
        private set

    private fun load(): List<String> = runCatching {
        mmkv().decodeString(KEY).orEmpty().split('\n').filter { it.isNotBlank() }.distinct().take(MAX)
    }.getOrDefault(emptyList())

    private fun save(list: List<String>) {
        paths = list
        runCatching { mmkv().putString(KEY, list.joinToString("\n")) }
    }

    fun isFavorite(path: String): Boolean = path in paths

    fun toggle(path: String): Result {
        val current = paths
        return when {
            path in current -> {
                save(current - path)
                Result.REMOVED
            }
            current.size >= MAX -> Result.FULL
            else -> {
                save(current + path)
                Result.ADDED
            }
        }
    }

    fun remove(path: String) {
        if (path in paths) save(paths - path)
    }

    /** Favoritas que ainda existem. */
    fun existing(): List<File> = paths.map(::File).filter { it.isDirectory }
}
