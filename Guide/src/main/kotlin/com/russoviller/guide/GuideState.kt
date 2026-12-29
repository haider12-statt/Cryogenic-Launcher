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

import androidx.compose.ui.geometry.Rect

/**
 * 引导流的运行状态
 */
sealed interface GuideState {
    /**
     * 未激活
     */
    data object Idle : GuideState

    /**
     * 激活中，[entry] 为当前步骤
     */
    data class Active(
        val index: Int,
        val entry: GuideEntry,

        /**
         * 当前步骤锚点边界（根坐标），由引导画布解析后回写
         */
        val anchors: List<Rect>
    ) : GuideState {
        /**
         * 当前步骤是否已可展示内容：介绍步骤即时就绪，锚点步骤待锚点解析
         */
        val isReady: Boolean
            get() = entry.isIntro || anchors.isNotEmpty()
    }

    /**
     * 已结束，可重新 [GuideController.start]
     */
    data object Finished : GuideState
}

/**
 * 引导流激活期间系统返回键的行为
 */
enum class GuideBack {
    /**
     * 拦截返回键，引导流继续
     */
    Block,

    /**
     * 拦截返回键并结束引导流
     */
    Finish
}
