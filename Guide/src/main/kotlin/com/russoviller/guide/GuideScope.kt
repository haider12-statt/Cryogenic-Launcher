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

import androidx.compose.runtime.State
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize

/**
 * 引导内容布局时可读取的上下文
 */
class GuideScope internal constructor(
    /**
     * 当前步骤全部锚点的边界（根坐标）
     */
    val anchors: List<Rect>,

    /**
     * 引导层容器尺寸
     */
    val containerSize: IntSize,
    private val sideState: State<GuideSide?>,

    /**
     * 所属引导流控制器，可通过 [GuideController.next] 等驱动步骤
     */
    val controller: GuideController
) {
    /**
     * 全部锚点的包围盒
     */
    val bounds: Rect = anchors.boundsUnion()

    /**
     * 自动求解出的方位；[GuidePlacement.Fixed] 或屏幕居中兜底时为 null
     */
    val side: GuideSide?
        get() = sideState.value
}
