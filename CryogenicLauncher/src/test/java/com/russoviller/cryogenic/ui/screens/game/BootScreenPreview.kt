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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.ui.components.CryoTheme
import com.russoviller.cryogenic.ui.preview.ShadowMMKV
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Desenha a tela de abertura do jogo (quadros em cryo.previewDir) e confere a leitura das etapas no log. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w927dp-h428dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class BootScreenPreview {
    @get:Rule
    val rule = createComposeRule()

    private fun times() = System.getProperty("cryo.bootTimes")?.split(',')?.map { it.toLong() } ?: listOf(300L, 900L, 1300L, 3000L)

    @Test
    fun screen() {
        var stage by mutableIntStateOf(0); var ready by mutableStateOf(false); var elapsed by mutableIntStateOf(0)
        val dir = File(System.getProperty("cryo.previewDir") ?: "/tmp").apply { mkdirs() }
        val wall = System.getProperty("cryo.wall")?.let { BitmapFactory.decodeFile(it) }?.asImageBitmap()
        rule.mainClock.autoAdvance = false
        System.getProperty("cryo.bootColors")?.split(',')?.map { Color(it.toLong(16)) }?.let { (i, a, d, n) -> CryoTheme.spec = CryoTheme.spec.copy(ice = i, aurora = a, deep = d, navy = n) }
        val (w, h) = (System.getProperty("cryo.bootSize") ?: "927x428").split('x').map { it.toInt().dp }
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.size(w, h).background(Color(0xFF27506B))) {
                    if (wall != null) Image(wall, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    CryoBootScreen(
                        name = "26.3 RUSSO SURVIVAL TÉCNICO", minecraft = "MC 26.3", loader = "Fabric 0.20.1",
                        steps = listOf(
                            BootStep("Java", R.drawable.ic_java, BootStage.JAVA), BootStep("Fabric", R.drawable.ic_setting_launcher, BootStage.LOADER),
                            BootStep("Mods", R.drawable.ic_extension_outlined, BootStage.MODS), BootStep("Vulkan", R.drawable.ic_gpu, BootStage.RENDERER),
                            BootStep("Minecraft", R.drawable.ic_sports_esports_filled, BootStage.MINECRAFT)
                        ),
                        stage = stage,
                        dials = listOf(BootDial("Memória", "5.0", "/ 11.0 GB", 0.455f, false), BootDial("RAM livre", "5.8", "GB", 0.53f, false), BootDial("Temperatura", "37", "°C", 0.63f, false)),
                        cells = listOf(
                            BootCell("API gráfica nativa", "Vulkan API 1.3.284", R.drawable.ic_gpu), BootCell("Java", "Internal-25", R.drawable.ic_java),
                            BootCell("Dispositivo", "25053PC47G · SM8735", R.drawable.ic_cryo_phone), BootCell("Android", "17 (API 37)", R.drawable.ic_setting_launcher),
                            BootCell("Resolução", "100%", R.drawable.ic_video_settings), BootCell("Mods", "39", R.drawable.ic_extension_outlined)
                        ),
                        ready = ready, elapsed = elapsed, onClose = {}
                    )
                }
            }
        }
        var now = 0L
        for (t in times()) {
            while (now < t) { rule.mainClock.advanceTimeBy(16L); now += 16L }
            stage = when { now < 1400 -> 0; now < 2400 -> 1; now < 3600 -> 2; now < 5000 -> 3; else -> 4 }; elapsed = (now / 1000).toInt(); if (now >= 7000) ready = true
            rule.waitForIdle()
            rule.onRoot().captureToImage().asAndroidBitmap().let { b -> File(dir, "boot_%05d.png".format(t)).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
    }

    @Test
    fun stagesComeFromTheLog() {
        assertEquals(BootStage.LOADER, BootLog.stageOf("[18:01:02] [main/INFO]: Loading Minecraft 26.3 with Fabric Loader 0.20.1"))
        assertEquals(BootStage.MODS, BootLog.stageOf("[main/INFO] (FabricLoader) Loading 39 mods:"))
        assertEquals(BootStage.RENDERER, BootLog.stageOf("[Render thread/INFO]: Backend library: LWJGL version 3.4.1"))
        assertEquals(BootStage.MINECRAFT, BootLog.stageOf("[Render thread/INFO]: Reloading ResourceManager: vanilla, fabric"))
        assertNull(BootLog.stageOf("Java arguments: -Xmx5120M"))
    }
}
