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

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntOffset

/**
 * 引导内容相对锚点的方位
 */
enum class GuideSide {
    Above, Below, Start, End
}

/**
 * 引导内容相对锚点的摆放策略
 */
sealed class GuidePlacement {
    /**
     * 自动求解：不遮挡锚点、不出屏为硬约束，可行解中取最靠近锚点包围盒中心者
     */
    data object Auto : GuidePlacement()

    /**
     * 完全由对齐方式与偏移决定，不做约束检查
     */
    data class Fixed(
        val alignment: Alignment,
        val offset: IntOffset = IntOffset.Zero
    ) : GuidePlacement()
}

/**
 * 方向偏好：该方向可行时优先采用，否则回落自动求解；
 * 仅由单锚点节点的方向推荐驱动，不对外暴露
 */
internal data class PreferSide(val side: GuideSide) : GuidePlacement()
