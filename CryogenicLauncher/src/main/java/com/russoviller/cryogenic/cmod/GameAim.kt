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

package com.russoviller.cryogenic.cmod

import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.setting.enums.GestureActionType
import com.russoviller.cryogenic.setting.enums.toAction

/**
 * O que está na mira do jogador, contado pelo próprio jogo (CryoBridge). É o que deixa o toque na tela funcionar como no Bedrock:
 * tocar bate no mob, coloca o bloco ou interage; segurar quebra o bloco, ou usa o que está na mão (comida, arco, escudo).
 */
object GameAim {
    enum class Target { UNKNOWN, AIR, BLOCK, HIT, USE }

    @Volatile var target = Target.UNKNOWN
        private set
    /** o item da mão é de segurar para usar */
    @Volatile var usable = false
        private set

    /** O jogo só conta a mira quando o toque no automático está ligado ao abrir. */
    fun wanted(): Boolean = AllSettings.gestureControl.getValue() &&
        (AllSettings.gestureTapMouseAction.getValue() == GestureActionType.AUTO || AllSettings.gestureLongPressMouseAction.getValue() == GestureActionType.AUTO)

    internal fun update(what: String, holds: Boolean) {
        target = when (what) { "air" -> Target.AIR; "block" -> Target.BLOCK; "hit" -> Target.HIT; "use" -> Target.USE; else -> Target.UNKNOWN }
        usable = holds
    }

    internal fun reset() { target = Target.UNKNOWN; usable = false }

    /** Botão do mouse para um toque rápido. Sem a mira, o direito: coloca e interage. */
    fun tap(action: GestureActionType): Int = when {
        action != GestureActionType.AUTO -> action
        target == Target.HIT -> GestureActionType.MOUSE_LEFT
        else -> GestureActionType.MOUSE_RIGHT
    }.toAction()

    /** Botão para segurar. Sem a mira, o esquerdo: quebra. */
    fun hold(action: GestureActionType): Int = when {
        action != GestureActionType.AUTO -> action
        target == Target.UNKNOWN -> GestureActionType.MOUSE_LEFT
        usable || target == Target.USE -> GestureActionType.MOUSE_RIGHT
        else -> GestureActionType.MOUSE_LEFT
    }.toAction()
}
