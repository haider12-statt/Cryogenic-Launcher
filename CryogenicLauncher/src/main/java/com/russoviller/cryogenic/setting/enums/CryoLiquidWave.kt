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

package com.russoviller.cryogenic.setting.enums

import com.russoviller.cryogenic.R

/** Forma da onda que troca a interface ao ligar (sem cutscene) ou desligar o Liquid Glass. */
enum class CryoLiquidWave(val textRes: Int) {
    /** Onda orgânica que sai de onde foi ativado (botão ou toque). */
    RANDOM(R.string.cryo_wave_random),
    TOP_DOWN(R.string.cryo_wave_top_down),
    BOTTOM_UP(R.string.cryo_wave_bottom_up),
    LEFT_RIGHT(R.string.cryo_wave_left_right),
    /** Três ondas nascem em pontos diferentes e se juntam. */
    THREE_POINTS(R.string.cryo_wave_three_points)
}
