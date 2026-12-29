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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * [rememberGuide] 的步骤收集器
 */
class GuideBuilder internal constructor() {
    internal val entries = mutableListOf<GuideEntry>()

    /**
     * 声明一个引导步骤，声明顺序即步骤顺序
     * @param showNextTip 是否显示下一步提示
     */
    fun entry(
        key: GuideKey,
        nodeClick: NodeClickMode = NodeClickMode.Intercept,
        advanceOnScrimClick: Boolean = true,
        placement: GuidePlacement = GuidePlacement.Auto,
        showNextTip: Boolean = true,
        content: @Composable (GuideScope) -> Unit
    ) {
        entries += GuideEntry(key, nodeClick, advanceOnScrimClick, placement, showNextTip, content)
    }

    /**
     * 声明一个介绍步骤
     * @param showNextTip 是否显示下一步提示
     */
    fun intro(showNextTip: Boolean = true, content: @Composable (GuideScope) -> Unit) {
        entries += GuideEntry(
            key = object : GuideKey {},
            nodeClick = NodeClickMode.Intercept,
            advanceOnScrimClick = true,
            placement = GuidePlacement.Fixed(Alignment.Center),
            showNextTip = showNextTip,
            content = content,
            isIntro = true
        )
    }
}

/**
 * 构建并记住一条引导流
 *
 * @param colors 引导层配色：遮罩、内容默认色
 * @param holeRadius 锚点未声明镂空圆角时的全局默认值
 * @param holeBorderWidth 锚点未声明镂空描边时的全局默认值，0 表示无边框
 */
@Composable
fun rememberGuide(
    colors: GuideColors = GuideDefaults.colors,
    holeRadius: Dp = GuideDefaults.holeRadius,
    holeBorderWidth: Dp = 0.dp,
    backBehavior: GuideBack = GuideBack.Block,
    builder: GuideBuilder.() -> Unit
): GuideController = remember(colors, holeRadius, holeBorderWidth, backBehavior) {
    val result = GuideBuilder().apply(builder)
    GuideController(result.entries.toList(), colors, holeRadius, holeBorderWidth, backBehavior)
}
