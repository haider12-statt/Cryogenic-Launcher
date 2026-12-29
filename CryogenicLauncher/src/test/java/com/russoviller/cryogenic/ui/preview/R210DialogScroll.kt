/*
 * Cryogenic Launcher
 * Copyright (C) 2026 RussoViller
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 *
 * Additional terms under Section 7 of the License: see RVCLapk1.2.md, Section 3.
 */

package com.russoviller.cryogenic.ui.preview

import android.app.Application
import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTouchInput
import com.russoviller.cryogenic.ui.screens.content.settings.AboutMenu
import com.russoviller.cryogenic.ui.screens.content.settings.AboutMenuDialog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Os menus da aba Sobre na janela de verdade do Android, que mede o menu mais de uma vez: a lista não pode voltar sozinha. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w894dp-h413dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class R210DialogScroll {
    @get:Rule val rule = createComposeRule()
    private val window get() = rule.onAllNodes(isRoot())[1]
    private fun frame() { rule.mainClock.advanceTimeByFrame(); shadowOf(Looper.getMainLooper()).idle() }

    @Test fun theListFollowsTheFingerBothWays() {
        val list = LazyListState(); rule.mainClock.autoAdvance = false
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { Box(Modifier.fillMaxSize().background(Color.White)) { AboutMenuDialog(AboutMenu.LIBRARIES, list, {}, {}, {}) } } }
        repeat(20) { frame() }
        val view = (window.fetchSemanticsNode().root as ViewRootForTest).view
        assertEquals("o menu ocupa os 94% pedidos, não 94% de 94%", 413 * 2 * 0.94f, view.height.toFloat(), 3f)
        fun place(): Pair<Int, Int> = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
        fun drag(dy: Float, steps: Int) {
            window.performTouchInput { down(Offset(700f, 420f)) }
            var before = place()
            repeat(steps) { n ->
                window.performTouchInput { moveBy(Offset(0f, dy)) }; frame()
                //a janela é medida de novo a qualquer momento (um cartão novo entrou, um texto mudou)
                if (n % 3 == 0) { view.requestLayout(); shadowOf(Looper.getMainLooper()).idle(); frame() }
                val now = place(); val back = compareValuesBy(now, before, { it.first }, { it.second })
                assertTrue("dedo ${if (dy < 0) "subindo" else "descendo"}: a lista foi de $before para $now", if (dy < 0) back >= 0 else back <= 0); before = now
            }
            window.performTouchInput { up() }; repeat(90) { frame() }
        }
        repeat(6) { drag(-14f, 24) }
        val end = place(); assertTrue("chegou mais embaixo: $end", end.first >= 4)
        repeat(12) { drag(12f, 24) }
        assertEquals("voltou até o começo", 0 to 0, place())
        System.getProperty("cryo.previewDir")?.let { d -> File(d, "sobre_bibliotecas.png").outputStream().use { window.captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
}
