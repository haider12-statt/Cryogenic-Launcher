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

package com.russoviller.cryogenic.ui.screens.game

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.russoviller.cryogenic.ui.preview.ShadowMMKV
import com.russoviller.cryogenic.ui.screens.game.elements.CryoHud
import com.russoviller.cryogenic.ui.screens.game.elements.HudCell
import com.russoviller.cryogenic.ui.screens.game.elements.HudMetrics
import com.russoviller.cryogenic.ui.screens.game.elements.hudSample
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** O menu flutuante do jogo: desenha os jeitos dele (cryo.previewDir) e confere que ele anda pegando em qualquer parte. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w927dp-h428dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class CryoHudPreview {
    @get:Rule
    val rule = createComposeRule()

    @After
    fun clean() { hudSample = null }

    private val full = listOf(HudCell("CPU", "24%"), HudCell("GPU", "61%"), HudCell("RAM", "57%"), HudCell("TEMP", "38°"))
    private val hot = listOf(HudCell("CPU", "93%", 0.4f), HudCell("GPU", "100%", 0.95f), HudCell("TEMP", "45°", 1f))

    @Test
    fun looks() {
        val dir = File(System.getProperty("cryo.previewDir") ?: "/tmp").apply { mkdirs() }
        val wall = System.getProperty("cryo.wall")?.let { BitmapFactory.decodeFile(it) }?.asImageBitmap()
        class Look(val name: String, val at: Offset, val cells: List<HudCell>, val fps: Int?, val chart: Boolean = false, val opened: Boolean = false)
        val looks = listOf(
            Look("so_fps", Offset(900f, 4f), emptyList(), 60), Look("tudo", Offset(300f, 4f), full, 118), Look("grafico", Offset(1500f, 4f), full.take(2), 58, true),
            Look("lateral", Offset(0f, 300f), full, 60), Look("direita", Offset(5000f, 420f), hot, 23, true), Look("aberto", Offset(300f, 700f), full.takeLast(1), null, opened = true)
        )
        var look by mutableStateOf(looks[0])
        System.getProperty("cryo.bootColors")?.split(',')?.map { Color(it.toLong(16)) }?.let { (i, a, d, n) -> com.russoviller.cryogenic.ui.components.CryoTheme.spec = com.russoviller.cryogenic.ui.components.CryoTheme.spec.copy(ice = i, aurora = a, deep = d, navy = n) }
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color(0xFF6F8FC9))) {
                    if (wall != null) Image(wall, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    val now = look
                    CryoHud(now.at, {}, now.opened, metrics = HudMetrics(), fps = { now.fps }, chart = now.chart, history = { listOf(60, 58, 59, 44, 51, 60, 60, 57, 38, 49, 58) })
                }
            }
        }
        for (l in looks) {
            hudSample = l.cells; look = l
            rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle()
            rule.onRoot().captureToImage().asAndroidBitmap().let { b -> File(dir, "hud_${l.name}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
    }

    @Test
    fun movesFromAnywhere() {
        hudSample = full
        var clicks = 0; var game = 0; var at by mutableStateOf(Offset(400f, 100f)); var saved = 0
        rule.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize().testTag("tela")) {
                    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { game++ } })
                    CryoHud(at, { at = it }, false, onSavePos = { saved++ }, onClick = { clicks++ }, fps = { 60 })
                }
            }
        }
        rule.waitForIdle()
        fun touch(x: Float, y: Float) { rule.onNodeWithTag("tela").performTouchInput { click(Offset(x, y)) }; rule.mainClock.advanceTimeBy(500); rule.waitForIdle() }
        //o menu abre pelo botão e pelos números; fora da cápsula, o toque é do jogo
        touch(560f, 132f); assertEquals(1, clicks)
        touch(432f, 132f); assertEquals(2, clicks)
        touch(560f, 400f); assertEquals(2, clicks); assertEquals(1, game)
        //arrastando pelo botão e pelos números: muda de lugar, salva e não conta como toque
        rule.onNodeWithTag("tela").performTouchInput { down(Offset(432f, 132f)); repeat(20) { moveBy(Offset(5f, 5f)) }; up() }; rule.waitForIdle()
        assertEquals(1, saved); assertEquals(Offset(500f, 200f).x, at.x, 3f); assertEquals(200f, at.y, 3f)
        rule.onNodeWithTag("tela").performTouchInput { down(Offset(700f, 232f)); repeat(20) { moveBy(Offset(-10f, 10f)) }; up() }; rule.waitForIdle()
        assertEquals(2, saved); assertEquals(300f, at.x, 3f); assertEquals(400f, at.y, 3f)
        //atravessando o meio da tela a cápsula passa pro outro lado do botão sem soltar o dedo
        rule.onNodeWithTag("tela").performTouchInput { down(Offset(500f, 432f)); repeat(40) { moveBy(Offset(30f, 0f)) }; up() }; rule.waitForIdle()
        assertEquals(3, saved); assertEquals(1500f, at.x, 3f); assertEquals(2, clicks)
    }
}
