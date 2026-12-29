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

import androidx.compose.runtime.Composable

/**
 * 点击引导锚点（镂空区域）时的处理方式
 */
enum class NodeClickMode {
    /**
     * 事件由引导层消费，仅推进步骤，锚点组件本身不响应
     */
    Intercept,
    /**
     * 事件放行，锚点组件照常响应，点击结束后推进步骤
     */
    PassThrough
}

/**
 * 下一步提示的状态
 */
enum class NextTip {
    /**
     * 点击空白区域进入下一步
     */
    TapBlank,
    /**
     * 点击空白区域完成整条引导
     */
    Finish
}

/**
 * 一个引导步骤：锚点 [key]、推进配置与内容布局
 * @param isIntro 介绍步骤
 */
class GuideEntry internal constructor(
    val key: GuideKey,
    val nodeClick: NodeClickMode,
    val advanceOnScrimClick: Boolean,
    val placement: GuidePlacement,
    val showNextTip: Boolean,
    val content: @Composable (GuideScope) -> Unit,
    internal val isIntro: Boolean = false
)
