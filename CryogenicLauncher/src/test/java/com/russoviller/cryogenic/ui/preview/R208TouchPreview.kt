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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.cmod.GameAim
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.setting.enums.GestureActionType
import com.russoviller.cryogenic.ui.components.CryoNote
import com.russoviller.cryogenic.ui.components.CryoTheme
import com.russoviller.cryogenic.ui.screens.content.settings.TouchSettings
import com.russoviller.cryogenic.viewmodel.EventViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Aba "Toque na tela": a página, cada menu, o aviso e o que o toque faz conforme a mira. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w720dp-h330dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class R208TouchPreview {
    @get:Rule
    val rule = createComposeRule()

    private fun settle() = repeat(14) { rule.mainClock.advanceTimeBy(64L); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
    private fun save(name: String, dialog: Boolean) {
        val dir = System.getProperty("cryo.previewDir") ?: return
        val b = (if (dialog) rule.onNode(isDialog()) else rule.onRoot()).captureToImage().asAndroidBitmap()
        File(dir).mkdirs(); File(dir, "touch_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun open(note: Boolean = false) {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        app.applicationInfo.nativeLibraryDir = app.filesDir.absolutePath; PathManager.refreshPaths(app)
        System.getProperty("cryo.bootColors")?.split(',')?.map { Color(it.toLong(16)) }?.let { (i, a, d, n) -> CryoTheme.spec = CryoTheme.spec.copy(ice = i, aurora = a, deep = d, navy = n) }
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF3E6E2A), Color(0xFF6B4A6E), Color(0xFFB0553A)))).padding(12.dp), contentAlignment = if (note) Alignment.Center else Alignment.TopStart) {
                    if (note) CryoNote(stringResource(R.string.generic_warning), stringResource(R.string.settings_control_mouse_physical_mouse_warning), Modifier.widthIn(max = 360.dp))
                    else TouchSettings(eventViewModel = EventViewModel(), submitError = {})
                }
            }
        }
        settle()
    }

    @Test fun warning() { open(note = true); save("aviso", false) }

    @Test
    fun pageAndMenus() {
        assertFalse(AllSettings.physicalMouseMode.getValue()); AllSettings.gestureControl.save(false)
        open(); save("pagina", false)
        for ((title, name) in listOf("Jogar tocando na tela" to "jogar", "Controle do mouse virtual" to "mouse", "Sensibilidade" to "sensibilidade", "Mouse e teclado físicos" to "fisicos")) {
            rule.onNodeWithText(title).performClick(); settle(); save(name, true)
            rule.onNode(isDialog()).assertExists(); rule.onNodeWithContentDescription("Fechar").performClick(); settle(); rule.onNode(isDialog()).assertDoesNotExist()
        }
    }

    @Test
    fun touchFollowsTheAim() {
        val auto = GestureActionType.AUTO; val left = 0; val right = 1
        AllSettings.gestureControl.save(false); assertFalse(GameAim.wanted()); AllSettings.gestureControl.save(true); assertTrue(GameAim.wanted())
        //sem a mira (jogo antigo): como sempre foi
        GameAim.update("unknown", false); assertEquals(right, GameAim.tap(auto)); assertEquals(left, GameAim.hold(auto))
        GameAim.update("block", false); assertEquals(right, GameAim.tap(auto)); assertEquals(left, GameAim.hold(auto))
        GameAim.update("block", true); assertEquals(right, GameAim.hold(auto))
        GameAim.update("hit", false); assertEquals(left, GameAim.tap(auto)); assertEquals(left, GameAim.hold(auto))
        GameAim.update("use", false); assertEquals(right, GameAim.tap(auto)); assertEquals(right, GameAim.hold(auto))
        GameAim.update("air", true); assertEquals(right, GameAim.hold(auto)); GameAim.update("air", false); assertEquals(left, GameAim.hold(auto))
        //escolha manual não olha a mira
        GameAim.update("hit", false); assertEquals(right, GameAim.tap(GestureActionType.MOUSE_RIGHT)); assertEquals(left, GameAim.hold(GestureActionType.MOUSE_LEFT))
        AllSettings.gestureTapMouseAction.save(GestureActionType.MOUSE_RIGHT); AllSettings.gestureLongPressMouseAction.save(GestureActionType.MOUSE_LEFT); assertFalse(GameAim.wanted())
    }
}
