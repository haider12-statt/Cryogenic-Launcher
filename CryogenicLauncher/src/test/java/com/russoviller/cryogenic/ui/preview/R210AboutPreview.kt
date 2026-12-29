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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.library.libraryData
import com.russoviller.cryogenic.ui.screens.content.settings.AboutMenu
import com.russoviller.cryogenic.ui.screens.content.settings.AboutMenuButtons
import com.russoviller.cryogenic.ui.screens.content.settings.AboutMenuPanel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Os dois botões da aba Sobre e os menus que eles abrem, em cima de um wallpaper bem claro. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w820dp-h370dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class R210AboutPreview {
    @get:Rule val rule = createComposeRule()
    private fun save(name: String) {
        val dir = System.getProperty("cryo.previewDir") ?: return
        File(dir).mkdirs(); File(dir, "about_$name.png").outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun page(content: @androidx.compose.runtime.Composable () -> Unit) = rule.setContent {
        MaterialTheme(colorScheme = darkColorScheme()) {
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF58A8F0), Color.White, Color(0xFFF6E3D2), Color.White))), contentAlignment = Alignment.Center) { content() }
        }
    }

    @Test fun buttons() {
        val opened = mutableListOf<AboutMenu>()
        page { AboutMenuButtons(Modifier.padding(16.dp)) { opened += it } }
        rule.waitForIdle(); save("botoes")
        rule.onNodeWithText("Créditos e contribuidores").performClick(); rule.onNodeWithText("Bibliotecas externas").performClick()
        assertEquals(listOf(AboutMenu.CREDITS, AboutMenu.LIBRARIES), opened)
    }
    @Test @Config(qualifiers = "pt-rBR-w400dp-h760dp-port-xhdpi") fun buttonsOnANarrowScreen() { page { AboutMenuButtons(Modifier.padding(16.dp)) {} }; rule.waitForIdle(); save("botoes_estreito") }
    @Test fun credits() { page { AboutMenuPanel(AboutMenu.CREDITS, rememberLazyListState(), {}, {}, {}) }; rule.waitForIdle(); save("creditos") }
    @Test fun libraries() {
        val read = mutableListOf<Int>(); val links = mutableListOf<String>(); var closed = 0
        page { AboutMenuPanel(AboutMenu.LIBRARIES, rememberLazyListState(), { read += it }, { links += it }, { closed++ }) }
        rule.waitForIdle(); save("bibliotecas")
        val angle = libraryData.first { it.name == "ANGLE" }
        rule.onNodeWithText(angle.license.name).performClick()
        assertEquals(listOf(angle.license.raw), read); assertEquals(0, links.size); assertEquals(0, closed)
    }
    @Test @Config(qualifiers = "pt-rBR-w400dp-h760dp-port-xhdpi") fun librariesOnANarrowScreen() { page { AboutMenuPanel(AboutMenu.LIBRARIES, rememberLazyListState(), {}, {}, {}) }; rule.waitForIdle(); save("bibliotecas_estreito") }
}
