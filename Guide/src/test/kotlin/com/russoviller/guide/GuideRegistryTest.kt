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

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideRegistryTest {
    private object K1 : GuideKey

    @Test
    fun `节点镂空样式更新随版本递增，值未变时不递增`() {
        val registry = GuideRegistry()
        val node = GuideNode(K1)
        registry.attach(node)
        val before = registry.version

        registry.updateStyle(node, 12.dp, 2.dp, Color.Red)
        assertEquals(12.dp, node.holeRadius)
        assertEquals(2.dp, node.holeBorderWidth)
        assertEquals(Color.Red, node.holeBorderColor)
        assertTrue(registry.version > before)

        val stable = registry.version
        registry.updateStyle(node, 12.dp, 2.dp, Color.Red)
        assertEquals(stable, registry.version)
    }

    @Test
    fun `锚点节点随挂载与卸载增删`() {
        val registry = GuideRegistry()
        val node = GuideNode(K1)
        registry.attach(node)
        assertEquals(listOf(node), registry.nodesFor(K1))
        assertEquals(listOf(node.bounds), registry.rectsFor(K1))

        registry.detach(node)
        assertTrue(registry.nodesFor(K1).isEmpty())
        assertTrue(registry.rectsFor(K1).isEmpty())
    }
}
