/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * Modified by RussoViller for Cryogenic Launcher (unofficial modified version), 2026.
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

package com.russoviller.cryogenic.game.version.mod.update

import com.russoviller.cryogenic.game.download.assets.platform.PlatformVersion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 更新模组需用到的清单
 * @param new 获取到的新模组版本信息
 */
data class ModManifest(
    val data: ModData,
    val new: PlatformVersion,
)

/**
 * 获取清单中全部的模组新版本信息
 */
fun List<ModManifest>.allNews() = map { it.new }

fun List<ModManifest>.toSelectableList() = map { manifest ->
    SelectableModManifest(
        data = manifest.data,
        new = manifest.new,
    )
}

/**
 * 可记录选择状态的更新模组清单
 * @see ModManifest
 * @property selected 是否选中该清单
 */
class SelectableModManifest(
    val data: ModData,
    val new: PlatformVersion,
) {
    private val _selected = MutableStateFlow(true)
    val selected = _selected.asStateFlow()

    fun updateSelected(value: Boolean) {
        _selected.update { value }
    }

    fun selected() = _selected.value
}

fun List<SelectableModManifest>.toFinalList() = mapNotNull { manifest ->
    if (manifest.selected()) {
        ModManifest(
            data = manifest.data,
            new = manifest.new,
        )
    } else null
}

/**
 * Mod que ficou sem atualização na verificação, mostrado na lista de confirmação.
 * @property reason motivo (sem versão para esta versão do Minecraft, já atualizado, não encontrado...)
 */
class SkippedMod(
    val name: String,
    val iconUrl: String?,
    val currentVersion: String?,
    val reason: Reason
) {
    enum class Reason { UP_TO_DATE, NO_COMPATIBLE, NOT_FOUND, FAILED }
}
