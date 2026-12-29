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

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize

/**
 * 进度条手势统一处理
 * @param onChangeFinished 当改变完成时
 */
internal fun Modifier.progressBar(
    widthPx: Float,
    heightPx: Float,
    onOffsetChanged: (Offset) -> Unit,
    onSizeChanged: (IntSize) -> Unit,
    onChangeFinished: () -> Unit
): Modifier = this
    .pointerInput(widthPx, heightPx) {
        detectDragGestures(
            onDragStart = { offset ->
                onOffsetChanged(Offset(offset.x.coerceIn(0f, widthPx), heightPx / 2f))
            },
            onDrag = { change, _ ->
                val x = change.position.x.coerceIn(0f, widthPx)
                onOffsetChanged(Offset(x, heightPx / 2f))
                change.consume()
            },
            onDragEnd = onChangeFinished
        )
    }
    .pointerInput(Unit) {
        detectTapGestures(
            onTap = { offset ->
                val x = offset.x.coerceIn(0f, widthPx)
                onOffsetChanged(Offset(x, heightPx / 2f))
                onChangeFinished()
            }
        )
    }
    .onSizeChanged { size ->
        onSizeChanged(size)
    }


/**
 * 方形拾色器手势统一处理
 * @param onChangeFinished 当改变完成时
 */
internal fun Modifier.squarePicker(
    widthPx: Float,
    heightPx: Float,
    onOffsetChanged: (Offset) -> Unit,
    onSizeChanged: (IntSize) -> Unit,
    onChangeFinished: () -> Unit
): Modifier = this
    .pointerInput(Unit) {
        detectDragGestures(
            onDragStart = { offset ->
                val x = offset.x.coerceIn(0f, widthPx)
                val y = offset.y.coerceIn(0f, heightPx)
                onOffsetChanged(Offset(x, y))
            },
            onDrag = { change, _ ->
                val x = change.position.x.coerceIn(0f, widthPx)
                val y = change.position.y.coerceIn(0f, heightPx)
                onOffsetChanged(Offset(x, y))
                change.consume()
            },
            onDragEnd = onChangeFinished
        )
    }
    .pointerInput(Unit) {
        detectTapGestures(
            onTap = { offset ->
                val x = offset.x.coerceIn(0f, widthPx)
                val y = offset.y.coerceIn(0f, heightPx)
                onOffsetChanged(Offset(x, y))
                onChangeFinished()
            }
        )
    }
    .onSizeChanged { size ->
        onSizeChanged(size)
    }