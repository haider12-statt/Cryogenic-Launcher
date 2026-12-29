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

package com.russoviller.colorpicker.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect

/**
 * 绘制透明棋盘格背景。
 * @param width 宽度
 * @param height 高度
 * @param gridSize 网格大小 Px
 */
internal fun DrawScope.transparentCheckerBackground(
    width: Float,
    height: Float,
    gridSize: Float = 20f
) {
    val numCols = (width / gridSize).toInt() + 1
    val numRows = (height / gridSize).toInt() + 1

    clipRect(0f, 0f, width, height) {
        for (row in 0 until numRows) {
            for (col in 0 until numCols) {
                val isGray = (row + col) % 2 == 0
                drawRect(
                    color = if (isGray) Color(0xFFE0E0E0) else Color.White,
                    topLeft = Offset(col * gridSize, row * gridSize),
                    size = Size(gridSize, gridSize)
                )
            }
        }
    }
}