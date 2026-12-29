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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertEquals
import com.russoviller.cryogenic.assistant.PackMenu
import com.russoviller.cryogenic.bridge.CursorShape
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.ui.screens.content.companion.PackMenuContent
import com.russoviller.cryogenic.ui.screens.content.settings.CursorPacks
import com.russoviller.cryogenic.ui.screens.content.settings.SavedPacksPanel
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/** O menu dos packs de setas na sala da Hyoka (ela procurando, tocando) e a janela dos packs salvos. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w820dp-h370dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class R210PacksPreview {
    @get:Rule val rule = createComposeRule()
    private fun settle(ms: Long) = repeat((ms / 32).toInt()) { rule.mainClock.advanceTimeBy(32L); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
    private fun save(name: String) {
        val dir = System.getProperty("cryo.previewDir") ?: return
        File(dir).mkdirs(); File(dir, "packs_$name.png").outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun stock(names: List<String>) {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        app.applicationInfo.nativeLibraryDir = app.filesDir.absolutePath; PathManager.refreshPaths(app)
        val dir = File(app.filesDir, "packs").apply { mkdirs() }; CursorPacks.root = { dir }
        runBlocking { names.forEachIndexed { k, n -> CursorPacks.save("$n.zip", (0..k % 7).associate { CursorShape.entries[it] to image(k * 40f % 360f) }) } }
    }
    /** (com o Java puro: desenhar com o Android antes da tela existir derruba o Robolectric) */
    private fun image(hue: Float): ByteArray {
        val b = java.awt.image.BufferedImage(32, 32, java.awt.image.BufferedImage.TYPE_INT_ARGB); val g = b.createGraphics(); g.color = java.awt.Color.getHSBColor(hue / 360f, 0.5f, 1f)
        g.fillPolygon(intArrayOf(3, 28, 16, 10), intArrayOf(2, 18, 19, 30), 4); g.dispose()
        return ByteArrayOutputStream().also { javax.imageio.ImageIO.write(b, "png", it) }.toByteArray()
    }
    private fun room(content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF101B3A), Color(0xFF35406B), Color(0xFF1A2A4C)))).padding(12.dp), contentAlignment = Alignment.CenterEnd) { content() } } }
    }

    /** a área dela, à esquerda da conversa: a telinha vai da mão até a beirada */
    @androidx.compose.runtime.Composable private fun side(content: @androidx.compose.runtime.Composable () -> Unit) = Box(Modifier.fillMaxSize()) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(0.483f).fillMaxHeight()) {
            Box(Modifier.align(Alignment.CenterEnd).width(com.russoviller.cryogenic.ui.screens.content.companion.herScreenWidth(maxWidth)).fillMaxHeight()) { content() }
        }
    }

    @Test fun sheLooksForItAmongMany() {
        stock(listOf("Hatsune Miku", "Frieren", "Gojo Satoru", "Goku", "Zero Two", "Naruto", "Arlecchino", "Rem", "Tanjiro Kamado", "Nezuko", "Raiden Shogun", "Um nome de pack bem comprido mesmo", "Luffy", "Zoro"))
        val packs = CursorPacks.packs; val menu = PackMenu(packs, packs[9])
        room { side { PackMenuContent(menu) } }; settle(400); save("many_0")
        for (n in menu.stops.indices) { menu.step++; settle(140); if (n == 0) save("many_1"); settle(900) }; save("many_2")
        assertEquals(1, rule.onAllNodesWithText(packs[9].name).fetchSemanticsNodes().size)
        menu.aims++; settle(420); save("many_3"); menu.taps++; menu.picked = packs[9].id; settle(200); save("many_4")
    }
    @Test fun aFewPacksToChooseFrom() {
        stock(listOf("Hatsune Miku", "Frieren", "Gojo Satoru", "Goku")); room { side { PackMenuContent(PackMenu(CursorPacks.packs)) } }; settle(600); save("few")
    }
    @Test fun savedPacks() {
        stock(listOf("Hatsune Miku", "Frieren", "Gojo Satoru", "Goku", "Zero Two")); room { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { SavedPacksPanel({}, {}) } }; settle(600); save("dialog")
    }
}
