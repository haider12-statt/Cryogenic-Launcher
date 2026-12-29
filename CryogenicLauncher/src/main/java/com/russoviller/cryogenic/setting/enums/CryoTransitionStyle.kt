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

/** Estilo da animação de entrada dos itens ao trocar de página. */
enum class CryoTransitionStyle(val textRes: Int) {
    DEFAULT(R.string.cryo_trans_default),
    FADE(R.string.cryo_trans_fade),
    SLIDE_UP(R.string.cryo_trans_slide_up),
    SLIDE_DOWN(R.string.cryo_trans_slide_down),
    SLIDE_LEFT(R.string.cryo_trans_slide_left),
    SLIDE_RIGHT(R.string.cryo_trans_slide_right),
    BOUNCE(R.string.cryo_trans_bounce),
    JELLY(R.string.cryo_trans_jelly),
    ZOOM(R.string.cryo_trans_zoom),
    FLIP(R.string.cryo_trans_flip)
}
