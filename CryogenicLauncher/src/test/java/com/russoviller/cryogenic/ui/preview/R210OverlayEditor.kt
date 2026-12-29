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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.live.LiveClient
import com.russoviller.cryogenic.live.LiveStatus
import com.russoviller.cryogenic.live.TikTokLiveLauncherContent
import com.russoviller.cryogenic.streamer.StreamExtrasStore
import com.russoviller.cryogenic.streamer.StreamFormatEditor
import com.russoviller.cryogenic.streamer.StreamFormatEditorHost
import com.russoviller.cryogenic.streamer.StreamOverlayStore
import com.russoviller.cryogenic.streamer.StreamerPanel
import com.russoviller.cryogenic.ui.components.XModeButton
import com.russoviller.cryogenic.ui.components.XModePanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** O editor de Overlay nos dois formatos da live. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w900dp-h400dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class R210OverlayEditor {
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

    private fun picture(name: String, w: Int, h: Int, a: Long, b: Long): String {
        val f = File(RuntimeEnvironment.getApplication().filesDir, name)
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            android.graphics.Canvas(this).apply {
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                p.shader = android.graphics.LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), a.toInt(), b.toInt(), android.graphics.Shader.TileMode.CLAMP); drawPaint(p); p.shader = null
                p.color = 0x55FFFFFF; for (i in 0..12) drawCircle(w * (i % 5) / 4f, h * (i % 3) / 2f, h / 9f, p)
            }
            f.outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return f.absolutePath
    }

    @Test
    fun editor() {
        assumeTrue(System.getProperty("cryo.previewDir") != null)
        StreamOverlayStore.ensureLoaded(); StreamExtrasStore.ensureLoaded(); StreamFormatEditor.close()
        LiveClient.applyTestState(LiveStatus.IDLE, 0L, false, true, emptyList())
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color(0xFF22384A)), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(room.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        when (scene) {
                            0 -> XModePanel(XModeButton(R.drawable.ic_cryo_stream, "Modo streamer", onClick = {}, panel = { StreamerPanel(Modifier.fillMaxSize(), {}, {}, Color.Black, Color.White) }), false) {}
                            1 -> StreamFormatEditorHost(Modifier.fillMaxSize())
                            else -> TikTokLiveLauncherContent(Modifier.fillMaxSize(), Color.Black, Color.White)
                        }
                    }
                }
            }
        }
        val a = picture("a.png", 900, 620, 0xFF7A3FF2, 0xFFFF5CA8); val b = picture("b.png", 1200, 500, 0xFF0B6E8F, 0xFF7FE7FF); val bg = picture("c.png", 800, 1400, 0xFF14062B, 0xFF44105E)
        StreamExtrasStore.updateImage(0) { it.copy(file = a, imgW = 900, imgH = 620, enabled = true) }
        StreamExtrasStore.updateImage(1) { it.copy(file = b, imgW = 1200, imgH = 500, enabled = true, x = 0.6f) }
        StreamExtrasStore.updateText(0) { it.copy(text = "Deixa o like!", enabled = true, glow = 60) }
        settle(); save("oe_studio.png")
        rule.onNodeWithText("Abrir editor de Overlay").performClick(); scene = 1; settle(); save("oe_choose.png")
        assertTrue(StreamFormatEditor.choosing)
        rule.onNodeWithText("Em pé").performClick(); settle(); save("oe_tall_links.png")
        assertEquals(true, StreamFormatEditor.tall)
        com.russoviller.cryogenic.streamer.Studio.tab = 1; com.russoviller.cryogenic.streamer.Studio.image = 0; settle(6); save("oe_tall.png")
        //encher uma faixa e o fundo
        rule.onNodeWithText("Em cima").performClick(); settle(); assertEquals(0f, StreamExtrasStore.images[0].ty, 0f)
        StreamExtrasStore.updateImage(2) { it.copy(file = bg, imgW = 800, imgH = 1400, enabled = true) }
        com.russoviller.cryogenic.streamer.Studio.image = 2; settle(); rule.onNodeWithText("Fundo todo").performClick(); settle(6); save("oe_tall_bg.png")
        rule.onNodeWithText("Celular em pé").performClick(); settle(); save("oe_tall_upright.png"); rule.onNodeWithText("Celular em pé").performClick()
        //arrastar a imagem escolhida: só a posição do formato em pé muda
        com.russoviller.cryogenic.streamer.Studio.image = 1; settle()
        val before = StreamExtrasStore.images[1]; val mid = Offset(rule.onRoot().fetchSemanticsNode().size.width * 0.43f, rule.onRoot().fetchSemanticsNode().size.height * 0.87f)
        rule.onRoot().performTouchInput { down(mid); repeat(6) { moveBy(Offset(0f, -8f)) }; up() }; settle()
        save("oe_tall_dragged.png")
        val after = StreamExtrasStore.images[1]
        assertEquals(before.y, after.y, 0f); assertTrue("moved: ${after.ty}", after.tw > 0f && after.ty < 0.75f)
        rule.onNodeWithText("16:9").performClick(); settle(6); save("oe_wide.png")
        com.russoviller.cryogenic.streamer.Studio.tab = 2; settle(); save("oe_wide_text.png")
        rule.onNodeWithText("9:16").performClick(); settle(); save("oe_tall_text.png")
        room = 640; settle(); save("oe_640.png"); room = 900
        rule.onNodeWithText("Concluir").performClick(); settle(); assertEquals(false, StreamFormatEditor.open)
        scene = 2; settle(); save("oe_launcher.png")
    }
}
