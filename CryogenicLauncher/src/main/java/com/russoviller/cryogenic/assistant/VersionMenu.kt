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

/** O menu das versões: as do modpack, para instalar, ou as da pessoa, para abrir. */
class VersionMenu(val kind: Kind, val rows: List<Row>, target: Int) : HerMenu(rows.size, target) {
    enum class Kind { PACK, MINE }
    /** [icon] = o endereço do ícone do modpack ou a versão instalada; [note] = o que vai embaixo do nome (loader, versão do modpack) */
    class Row(val id: String, val name: String, val note: String, val icon: Any?)
    /** [PICKED] = tocou nela (instalando, é quando o botão Instalar aparece); [WORKING] = já está instalando ou abrindo */
    enum class State { LOOKING, PICKED, WORKING }

    var state by mutableStateOf(State.LOOKING)
    /** o ícone do modpack, quando ele chega depois do menu */
    var icon by mutableStateOf<String?>(null)
}
