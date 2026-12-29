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

package com.russoviller.guide

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * 引导层配色
 */
@Immutable
data class GuideColors(
    /**
     * 遮罩颜色
     */
    val scrim: Color = Color.Black.copy(alpha = 0.5f),

    /**
     * 引导内容的默认颜色
     * @see LocalContentColor
     */
    val content: Color = Color.White
)