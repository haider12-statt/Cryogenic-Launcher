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

import androidx.compose.animation.core.Spring
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 引导库默认值
 */
object GuideDefaults {
    /**
     * 默认引导层配色
     */
    val colors = GuideColors()
    /**
     * 镂空圆角半径
     */
    val holeRadius: Dp = 8.dp
    /**
     * 镂空描边默认颜色
     */
    val holeBorder: Color = Color.White
    /**
     * 下一步提示与屏幕边缘的留白
     */
    val nextTipPadding: Dp = 24.dp
    /**
     * 下一步提示与障碍物的判定边距
     */
    val nextTipMargin: Dp = 16.dp
    /**
     * 引导内容与锚点的间距
     */
    val contentGap: Dp = 12.dp
    /**
     * 引导内容与屏幕边缘的最小留白
     */
    val screenPadding: Dp = 16.dp
    /**
     * MD3 Expressive 风格的空间弹性
     */
    val expressiveSpatial = GuideSpring(dampingRatio = 0.9f, stiffness = 380f)
    /**
     * MD3 Expressive 风格的透明度过渡
     */
    val expressiveFade = GuideSpring(dampingRatio = 1f, stiffness = Spring.StiffnessLow)
}

@Immutable
data class GuideSpring(
    /** 阻尼比 */
    val dampingRatio: Float,
    /** 刚度 */
    val stiffness: Float
)

/**
 * 引导层动画配置
 */
@Immutable
class GuideAnimations(
    /**
     * 是否启用动画
     */
    val enabled: Boolean = true,
    /**
     * 空间过渡弹性
     */
    val spatialSpring: GuideSpring = GuideDefaults.expressiveSpatial,
    /**
     * 透明度过渡弹性
     */
    val fadeSpring: GuideSpring = GuideDefaults.expressiveFade
) {
    companion object {
        val Default = GuideAnimations()
        /**
         * 关闭全部动画
         */
        val None = GuideAnimations(enabled = false)
    }
}
