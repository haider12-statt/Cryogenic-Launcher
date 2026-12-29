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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.ui.components.CryoNavEntry
import com.russoviller.cryogenic.ui.components.CryoSidebar
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w700dp-h430dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class SidebarPreviewRender {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun pages() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Row(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFB7E08A), Color(0xFF6F9F4A)))), horizontalArrangement = Arrangement.SpaceBetween) {
                    val icon = painterResource(R.drawable.ic_home_filled)
                    val main = listOf("Início", "Versões", "Download", "Contas", "Configs").mapIndexed { i, l -> CryoNavEntry(icon, l, i == 0) {} }
                    val more = (1..8).map { CryoNavEntry(painterResource(R.drawable.ic_extension_outlined), "Mod $it", false) {} }
                    CryoSidebar(entries = main, bottomEntries = listOf(CryoNavEntry(icon, "Página Web", false) {}), footer = "r1.8.0", moreEntries = more)
                    CryoSidebar(entries = main, bottomEntries = emptyList(), footer = "r1.8.0", moreEntries = more, onRight = true)
                }
            }
        }
        repeat(4) { rule.mainClock.advanceTimeBy(300L); rule.waitForIdle() }
        org.junit.Assert.assertEquals(2, rule.onAllNodesWithText("3", useUnmergedTree = true).fetchSemanticsNodes().size)
        save("sidebar_p1.png")
        rule.onAllNodesWithText("2", useUnmergedTree = true)[0].performClick()
        repeat(4) { rule.mainClock.advanceTimeBy(300L); rule.waitForIdle() }
        rule.onNodeWithText("Mod 1").assertExists()
        save("sidebar_p2.png")
    }

    /** a marca, os botões de verdade e a placa acesa andando de um para o outro, sobre um wallpaper claro */
    @Test
    fun newPlates() {
        var at by androidx.compose.runtime.mutableIntStateOf(0)
        val looks = listOf(listOf(0xFFB6FF4A, 0xFF9BFF2E, 0xFF7DFFC0, 0xFFF1FFE0, 0xFF10190A, 0xFF22341A), listOf(0xFF7C7AE6, 0xFFB5B3FE, 0xFFDEADFF, 0xFFE9E8FF, 0xFF050516, 0xFF12123E), listOf(0xFF4FB4FF, 0xFF9BE8FF, 0xFF8FFFE9, 0xFFE8F8FF, 0xFF06121F, 0xFF10304E))
        fun look(i: Int) { val c = looks[i].map { Color(it) }; com.russoviller.cryogenic.ui.components.CryoTheme.spec = com.russoviller.cryogenic.ui.components.CryoTheme.spec.copy(iceSoft = c[0], ice = c[1], aurora = c[2], frost = c[3], deep = c[4], navy = c[5]) }
        rule.mainClock.autoAdvance = false; look(0)
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Row(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFFFC94A), Color(0xFFF6F3EE), Color(0xFF9CCB8A), Color(0xFFFFFFFF)))), horizontalArrangement = Arrangement.SpaceBetween) {
                    @androidx.compose.runtime.Composable fun bar(right: Boolean, on: Int) {
                        val icons = listOf(R.drawable.ic_home_filled, R.drawable.ic_videogame_asset_outlined, R.drawable.ic_download_2_filled, R.drawable.ic_person_outlined, R.drawable.ic_settings_filled)
                        CryoSidebar(entries = listOf("Início", "Versões", "Download", "Contas", "Configs").mapIndexed { i, l -> CryoNavEntry(painterResource(icons[i]), l, i == on) { at = i } },
                            bottomEntries = listOf("Página Web" to R.drawable.ic_public, "Doação" to R.drawable.ic_favorite_filled, "CryoMods" to R.drawable.ic_extension_outlined).mapIndexed { i, (l, ic) -> CryoNavEntry(painterResource(ic), l, on == 5 + i) {} },
                            footer = "r2.1.0", moreEntries = (1..3).map { CryoNavEntry(painterResource(R.drawable.ic_extension_outlined), "Mod $it", false) {} }, onRight = right)
                    }
                    bar(false, at); bar(true, 2)
                }
            }
        }
        repeat(6) { rule.mainClock.advanceTimeBy(200L); rule.waitForIdle() }; save("plates_1.png")
        rule.onAllNodesWithText("Contas", useUnmergedTree = true)[0].performClick(); org.junit.Assert.assertEquals(3, at)
        rule.mainClock.advanceTimeBy(150L); rule.waitForIdle(); save("plates_2.png"); repeat(8) { rule.mainClock.advanceTimeBy(200L); rule.waitForIdle() }; save("plates_3.png")
        look(1); repeat(3) { rule.mainClock.advanceTimeBy(200L); rule.waitForIdle() }; save("plates_4.png")
        com.russoviller.cryogenic.setting.AllSettings.cryoInterface2.save(true); look(2); repeat(5) { rule.mainClock.advanceTimeBy(200L); rule.waitForIdle() }; save("plates_5.png")
        com.russoviller.cryogenic.setting.AllSettings.cryoInterface2.save(false)
    }

    private fun save(name: String) {
        System.getProperty("cryo.previewDir")?.let { File(it).apply { mkdirs() } }?.let { d ->
            val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
            File(d, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
