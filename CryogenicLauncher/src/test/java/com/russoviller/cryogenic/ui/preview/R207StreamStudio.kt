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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.live.LiveClient
import com.russoviller.cryogenic.live.LivePanel
import com.russoviller.cryogenic.live.LiveStatus
import com.russoviller.cryogenic.streamer.StreamEdit
import com.russoviller.cryogenic.streamer.StreamEditMode
import com.russoviller.cryogenic.streamer.StreamExtrasEditor
import com.russoviller.cryogenic.streamer.StreamExtrasLayer
import com.russoviller.cryogenic.streamer.StreamExtrasStore
import com.russoviller.cryogenic.streamer.StreamOverlayStore
import com.russoviller.cryogenic.ui.components.XModeButton
import com.russoviller.cryogenic.ui.components.XModePanel
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** O modo streamer novo dentro do menu do jogo, e a barra do ajuste de posição. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w900dp-h400dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class R207StreamStudio {
    @get:Rule
    val rule = createComposeRule()
    private var room by mutableStateOf(900)
    private var scene by mutableStateOf(0)

    private fun save(name: String) {
        System.getProperty("cryo.previewDir")?.let { File(it).apply { mkdirs() } }?.let { d ->
            val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
            File(d, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    private fun settle(n: Int = 3) { repeat(n) { rule.mainClock.advanceTimeBy(400L); rule.waitForIdle(); Thread.sleep(60) } }

    @Test
    fun studio() {
        assumeTrue(System.getProperty("cryo.previewDir") != null)
        val ctx = RuntimeEnvironment.getApplication()
        val png = File(ctx.filesDir, "a.png")
        Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply {
            android.graphics.Canvas(this).apply {
                drawColor(0xFF7A3FF2.toInt()); drawCircle(200f, 150f, 90f, android.graphics.Paint().apply { color = 0xFFFFD24D.toInt() })
            }
            png.outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        StreamOverlayStore.ensureLoaded(); StreamExtrasStore.ensureLoaded()
        LiveClient.applyTestState(LiveStatus.IDLE, 0L, false, true, emptyList())
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF6EA8D8), Color(0xFF3F7A3A), Color(0xFF8B6A3F)))), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(room.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        if (scene == 0) XModePanel(XModeButton(R.drawable.ic_cryo_stream, "Live TikTok", onClick = {}, panel = { LivePanel(Modifier.fillMaxSize(), {}, {}, Color.Black, Color.White) }), false) {}
                        else { StreamExtrasLayer(Modifier.fillMaxSize()); StreamExtrasEditor(Modifier.fillMaxSize()) }
                    }
                }
            }
        }
        settle(); save("st_live.png")
        rule.onNodeWithText("Modo streamer", substring = true).performClick(); settle(); save("st_links_empty.png")
        StreamOverlayStore.update(0) { it.copy(url = "https://widget.exemplo.com/embed/abc?token=1234567890", enabled = true) }
        StreamOverlayStore.update(1) { it.copy(url = "https://livepix.gg/widget/alert/xyz", enabled = true, liveOnly = true) }
        StreamOverlayStore.update(2) { it.copy(url = "https://streamlabs.com/x", enabled = false) }
        settle(); save("st_links.png")
        StreamExtrasStore.updateImage(0) { it.copy(file = png.absolutePath, imgW = 400, imgH = 300, liveOnly = true, x = 0.1f, y = 0.35f) }
        StreamExtrasStore.updateImage(1) { it.copy(file = png.absolutePath, imgW = 400, imgH = 300, x = 0.6f, y = 0.3f) }
        rule.onNodeWithText("Imagens").performClick(); settle(); save("st_images.png")
        StreamExtrasStore.updateText(0) { it.copy(text = "Deixa o like!", enabled = true, glow = 60) }
        StreamExtrasStore.updateText(1) { it.copy(text = "PIX na bio", enabled = true, liveOnly = true, color = 0xFFFFD24D.toInt()) }
        rule.onNodeWithText("Textos").performClick(); settle(); save("st_texts.png")
        room = 640; settle(); save("st_640.png")
        room = 440; settle(); save("st_440.png")
        room = 900
        StreamExtrasStore.editing = StreamEditMode.IMAGES; scene = 1; settle(); save("st_edit.png")
        StreamEdit.moving = true; settle(); save("st_edit_moving.png")
        StreamEdit.moving = false; StreamEdit.moveBar(androidx.compose.ui.geometry.Offset(1f, 1f)); settle(); save("st_edit_bar_moved.png")
        rule.onNodeWithContentDescription("Esconder a barra").performClick(); settle(); save("st_edit_hidden.png")
    }

    /** Tudo o que cada aba tem, sem rolar. */
    @Test
    @Config(qualifiers = "pt-rBR-w900dp-h1100dp-land-xhdpi")
    fun everything() {
        assumeTrue(System.getProperty("cryo.previewDir") != null)
        StreamOverlayStore.ensureLoaded(); StreamExtrasStore.ensureLoaded()
        val png = File(RuntimeEnvironment.getApplication().filesDir, "a.png")
        Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF7A3FF2.toInt()); png.outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) } }
        StreamOverlayStore.update(0) { it.copy(url = "https://widget.exemplo.com/embed/abc?token=1234567890", enabled = true) }
        StreamExtrasStore.updateImage(0) { it.copy(file = png.absolutePath, imgW = 400, imgH = 300) }
        StreamExtrasStore.updateText(0) { it.copy(text = "Deixa o like!", enabled = true, glow = 60) }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color(0xFF0A1A2E))) {
                    com.russoviller.cryogenic.streamer.StreamerPanel(Modifier.fillMaxSize(), {}, {}, Color.Black, Color.White)
                }
            }
        }
        for ((i, tab) in listOf("Links", "Imagens", "Textos").withIndex()) { rule.onNodeWithText(tab).performClick(); settle(); save("st_all_$i.png") }
    }

    /** O que é só da live tem que cair no mesmo ponto do vídeo em que estaria se estivesse na tela. */
    @Test
    fun sameSpotOnTheLive() {
        val ctx = RuntimeEnvironment.getApplication()
        val stage = com.russoviller.cryogenic.streamer.HiddenStage(ctx)
        val red = android.view.View(ctx).apply { setBackgroundColor(0xFFFF0000.toInt()) }
        //um quadrado de 100 no canto do palco, que começa 40 px para a direita na tela de 2712 x 1220
        stage.addView(red, android.widget.FrameLayout.LayoutParams(100, 100).apply { leftMargin = 1000; topMargin = 500 })
        fun lay(w: Int, h: Int) { stage.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY)); stage.layout(0, 0, w, h) }
        lay(2672, 1220)
        val out = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888); val c = android.graphics.Canvas(out)
        fun box(): IntArray { var l = 9999; var t = 9999; var r = -1; var b = -1
            for (y in 0 until 720) for (x in 0 until 1280) if (out.getPixel(x, y) ushr 24 > 128) { l = minOf(l, x); t = minOf(t, y); r = maxOf(r, x); b = maxOf(b, y) }
            return intArrayOf(l, t, r + 1, b + 1) }
        stage.drawInto(c, true, 2712, 1220, 40, 0)
        //k = 1280/2712 = 0,472; faixas de (720 - 575,8)/2 = 72,1
        val got = box(); val want = doubleArrayOf(1040 * 0.47198, 72.09 + 500 * 0.47198, 1140 * 0.47198, 72.09 + 600 * 0.47198)
        for (i in 0..3) org.junit.Assert.assertEquals("side $i of ${got.toList()}", want[i], got[i].toDouble(), 1.0)
        //e na tela do celular ele não desenha nada
        out.eraseColor(0); stage.draw(c)
        org.junit.Assert.assertEquals(-1, box()[2] - 1)
        //limpar deixa a folha vazia
        stage.drawInto(c, true, 2712, 1220, 40, 0); stage.drawInto(c, false, 2712, 1220, 40, 0)
        org.junit.Assert.assertEquals(-1, box()[2] - 1)
    }
}
