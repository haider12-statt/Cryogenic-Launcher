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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.ui.components.XModeButton
import com.russoviller.cryogenic.ui.components.XModeMenu
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.ui.components.CoreRing
import androidx.compose.material3.Text
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w947dp-h426dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class XModePreviewRender {
    @get:Rule
    val rule = createComposeRule()

    private var editor by mutableStateOf(false)
    private var visible by mutableStateOf(false)
    private var width by mutableStateOf(947)

    @Test
    fun menu() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        app.applicationInfo.nativeLibraryDir = app.filesDir.absolutePath
        com.russoviller.cryogenic.path.PathManager.refreshPaths(app)
        com.russoviller.cryogenic.ui.components.dockFps = { if (editor) 0 else 118 }
        AllSettings.cryoInterface2.save(true)
        @Suppress("DEPRECATION") app.sendStickyBroadcast(android.content.Intent(android.content.Intent.ACTION_BATTERY_CHANGED).putExtra("level", 73).putExtra("scale", 100).putExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 384))
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFB3202A), Color(0xFF5E6B73), Color(0xFF6A1218))))) {
                    Box(Modifier.width(width.dp).fillMaxHeight()) { if (editor) Editor() else Game() }
                    Row(Modifier.align(Alignment.TopCenter).background(Color(0xFF1A1440)), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CoreRing(8, 43) { Text("120") }; CoreRing(43, 72) { Text("60") }; CoreRing(72, 96) { Text("30") }; CoreRing(100, null) { Text("--") }
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(100L); rule.waitForIdle()
        visible = true
        var t = 0L
        for (stop in listOf(200L, 420L, 900L)) {
            rule.mainClock.advanceTimeBy(stop - t); t = stop
            rule.waitForIdle()
            save("xmode_intro_$stop.png")
        }
        fun settle() { repeat(5) { rule.mainClock.advanceTimeBy(700L); rule.waitForIdle(); Thread.sleep(150) } }
        settle(); save("xmode_liquid.png")
        rule.onRoot().performTouchInput { swipe(Offset(1600f, 680f), Offset(1180f, 680f), 200) }
        settle(); save("xmode_page2.png")
        AllSettings.cryoInterface2.save(false); settle(); save("xmode_neon.png")
        AllSettings.cryoInterface2.save(true)
        width = 700; settle(); save("xmode_700.png")
        width = 947; editor = true; settle(); save("xmode_editor.png")
    }

    private fun b(i: Int, l: String, on: Boolean = false, off: Boolean = false) = XModeButton(i, l, enabled = !off, active = on, onClick = {})

    @Composable
    private fun Game() = XModeMenu(
        visible = visible, closeScreen = {}, topLabel = stringResource(R.string.cryo_xmode_force_close), onTopAction = {},
        centerButton = b(R.drawable.ic_extension_outlined, stringResource(R.string.cryo_cmods_title)),
        leftButtons = listOf(
            b(R.drawable.ic_dashboard_filled, stringResource(R.string.cryo_xmode_controls)), b(R.drawable.ic_mouse_filled, stringResource(R.string.cryo_xmode_mouse)),
            b(R.drawable.ic_touch_app_filled, stringResource(R.string.cryo_xmode_gestures)), b(R.drawable.ic_mobile_rotate_filled, stringResource(R.string.cryo_xmode_gyroscope)),
            b(R.drawable.ic_keyboard_filled, stringResource(R.string.cryo_xmode_keyboard)), b(R.drawable.ic_cryo_layers, stringResource(R.string.cryo_layers_title))
        ),
        rightButtons = listOf(
            b(R.drawable.ic_video_settings, stringResource(R.string.cryo_xmode_resolution)), b(R.drawable.ic_rocket_launch_filled, stringResource(R.string.cryo_xmode_performance)),
            b(R.drawable.ic_cryo_menu, stringResource(R.string.cryo_xmode_floating_menu), on = true), b(R.drawable.ic_terminal_outlined, stringResource(R.string.cryo_xmode_log)),
            b(R.drawable.ic_cryo_stream, stringResource(R.string.cryo_live_panel)), b(R.drawable.ic_music_note, stringResource(R.string.cryo_music_title))
        ),
        rightPageButtons = listOf(
            b(R.drawable.ic_cryo_texture, stringResource(R.string.cryo_assets_textures)), b(R.drawable.ic_cryo_shader, stringResource(R.string.cryo_assets_shaders)),
            b(R.drawable.ic_cryo_schematic, stringResource(R.string.cryo_schem_title)), b(R.drawable.ic_public, stringResource(R.string.cryo_nav_chunkbase)),
            b(R.drawable.ic_cryo_pip, stringResource(R.string.cryo_secondary_title))
        )
    )

    @Composable
    private fun Editor() = XModeMenu(
        visible = visible, closeScreen = {}, topLabel = stringResource(R.string.cryo_xmode_exit_editor), onTopAction = {}, modeLabel = "CRYO-EDITOR", allowMods = false,
        leftButtons = listOf(
            b(R.drawable.ic_add, stringResource(R.string.cryo_xmode_add_button)), b(R.drawable.ic_sports_esports_filled, stringResource(R.string.cryo_xmode_add_joystick), off = true),
            b(R.drawable.ic_settings_filled, stringResource(R.string.cryo_xmode_tools))
        ),
        rightButtons = listOf(
            b(R.drawable.ic_dashboard_outlined, stringResource(R.string.control_editor_layers_title)), b(R.drawable.ic_settings_filled, stringResource(R.string.cryo_xmode_tools))
        )
    )

    private fun save(name: String) {
        System.getProperty("cryo.previewDir")?.let { File(it).apply { mkdirs() } }?.let { d ->
            val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
            File(d, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
