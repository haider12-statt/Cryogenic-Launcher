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

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.russoviller.cryogenic.ui.screens.content.settings.CursorPacks

/** O menu dos packs de setas que ela abre na sala. Com [wanted], é ela quem procura e toca; sem ele, quem escolhe é a pessoa. */
class PackMenu(val packs: List<CursorPacks.Pack>, val wanted: CursorPacks.Pack? = null) : HerMenu(if (wanted == null) 0 else packs.size, packs.indexOfFirst { it.id == wanted?.id }.coerceAtLeast(0)) {
    /** o pack que acabou de ser tocado */
    var picked by mutableStateOf<String?>(null)
}
