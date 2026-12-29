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

package com.russoviller.cryogenic.ui.control.mouse

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.setting.enums.MouseControlMode

/**
 * "Mouse especial" (o SPECIAL_MOUSE do Zalith 1 / PojavLauncher): um botão do HUD que liga e desliga
 * o mouse virtual dentro do jogo.
 * - Ligado: o ponteiro aparece e o dedo arrasta o mouse (modo deslizar, como um touchpad).
 * - Desligado: o ponteiro some e o toque clica direto onde você encostar (modo clique).
 */
object SpecialMouse {
    /** Ponteiro escondido pelo botão (vale até fechar o jogo). */
    var hidden by mutableStateOf(false)
        private set

    fun toggle() {
        val showing = !hidden && AllSettings.mouseControlMode.getValue() == MouseControlMode.SLIDE
        if (showing) {
            hidden = true
            AllSettings.mouseControlMode.save(MouseControlMode.CLICK)
        } else {
            hidden = false
            AllSettings.mouseControlMode.save(MouseControlMode.SLIDE)
        }
    }
}
