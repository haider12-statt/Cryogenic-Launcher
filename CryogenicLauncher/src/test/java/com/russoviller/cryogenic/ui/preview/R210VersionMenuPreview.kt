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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.assistant.VersionMenu
import com.russoviller.cryogenic.ui.screens.content.companion.VersionMenuContent
import com.russoviller.cryogenic.ui.screens.content.companion.herScreenWidth
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** O menu das versões na sala da Hyoka: ela passando a lista, tocando na versão e no botão Instalar. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w894dp-h413dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class R210VersionMenuPreview {
    @get:Rule val rule = createComposeRule()
    private fun go(ms: Long) = repeat((ms / 16).toInt()) { rule.mainClock.advanceTimeBy(16L); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
    private fun save(name: String) {
        val dir = System.getProperty("cryo.previewDir") ?: return
        File(dir).mkdirs(); File(dir, "vmenu_$name.png").outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun room(menu: VersionMenu, sky: List<Color> = listOf(Color(0xFF101B3A), Color(0xFF35406B), Color(0xFF1A2A4C))) {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(sky)).padding(12.dp)) {
                    //a sala: a área dela à esquerda (a telinha vai da mão até a beirada) e a conversa à direita
                    BoxWithConstraints(Modifier.fillMaxWidth(0.483f).fillMaxHeight()) {
                        Box(Modifier.align(Alignment.CenterEnd).width(herScreenWidth(maxWidth)).fillMaxHeight()) { VersionMenuContent(menu) }
                    }
                }
            }
        }
        go(300)
    }
    /** a versão pedida está inteira dentro da lista */
    private fun seen(name: String) {
        assertEquals(name, 1, rule.onAllNodesWithText(name).fetchSemanticsNodes().size); assertTrue(name, rule.onNodeWithText(name).isDisplayed())
    }

    @Test fun findsAndInstalls() {
        val games = listOf("26.4", "26.4", "26.3", "26.3", "26.2", "26.1.2", "1.21.11", "1.21.10", "1.21.8", "1.21.4", "1.21.1", "1.21.1", "1.20.1", "1.20.1")
        val menu = VersionMenu(VersionMenu.Kind.PACK, games.mapIndexed { i, g -> VersionMenu.Row("$i", "Zalith Optimized $g", if (i == 11) "Fabric • v1.9 • + SHADER" else "Fabric • v${2 - i / 10}.${9 - i % 10}", null) }, 10)
        room(menu); save("0")
        for (n in menu.stops.indices) { menu.step++; go(130); if (n == 1) save("1"); go(900) }
        assertEquals(1, rule.onAllNodesWithText("Zalith Optimized 1.21.4").fetchSemanticsNodes().size); save("2")
        menu.aims++; go(420); save("3"); menu.taps++; menu.state = VersionMenu.State.PICKED; go(120); save("4"); go(530); seen("Instalar"); save("5")
        menu.aims++; go(420); save("6"); menu.taps++; menu.state = VersionMenu.State.WORKING; go(200); seen("Instalando…"); go(400); save("7")
        //o botão nasce embaixo do nome, onde o braço dela alcança
        val button = rule.onNodeWithText("Instalando…").getUnclippedBoundsInRoot(); assertTrue("$button", button.right < 380.dp && button.left in 230.dp..290.dp)
    }

    @Test fun opensOneOfAFew() {
        val menu = VersionMenu(VersionMenu.Kind.MINE, listOf("Zalith Optimized 26.4" to "26.4 • Fabric", "Survival Técnico com um nome bem comprido" to "1.21.1 • NeoForge").map { (n, d) -> VersionMenu.Row(n, n, d, null) }, 1)
        assertEquals(0, menu.stops.size); room(menu, listOf(Color(0xFFBFE6FF), Color(0xFFF7FBFF), Color(0xFFFFE3F0))); save("8"); menu.aims++; go(420); menu.taps++; menu.state = VersionMenu.State.WORKING; go(600); seen("Abrindo…"); save("9")
    }

    @Test @Config(qualifiers = "pt-rBR-w640dp-h340dp-land-xhdpi") fun fitsOnASmallPhone() {
        val menu = VersionMenu(VersionMenu.Kind.PACK, List(9) { VersionMenu.Row("$it", "Zalith Optimized 1.21.$it", "NeoForge • v1.$it", null) }, 0)
        room(menu); for (n in menu.stops.indices) { menu.step++; go(800) }; menu.aims++; go(420); menu.taps++; menu.state = VersionMenu.State.PICKED; go(700); seen("Zalith Optimized 1.21.0"); seen("Instalar"); save("10")
    }
}
