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

package com.russoviller.colorpicker

import androidx.compose.ui.graphics.Color

/**
 * 在颜色渐变中，根据当前X坐标获取对应的颜色
 */
internal fun List<Color>.getGradientColorAtPosition(x: Float, widthPx: Float): Color {
    if (this.isEmpty()) return Color.Black
    if (x <= 0f) return this.first()
    if (x >= widthPx) return this.last()

    val fraction = x / widthPx
    val totalSegments = this.size - 1
    val segmentFraction = fraction * totalSegments
    val segmentIndex = segmentFraction.toInt()
    val t = segmentFraction - segmentIndex

    val startColor = this[segmentIndex]
    val endColor = this[segmentIndex + 1]

    return Color(
        red = startColor.red + (endColor.red - startColor.red) * t,
        green = startColor.green + (endColor.green - startColor.green) * t,
        blue = startColor.blue + (endColor.blue - startColor.blue) * t,
        alpha = startColor.alpha + (endColor.alpha - startColor.alpha) * t
    )
}
