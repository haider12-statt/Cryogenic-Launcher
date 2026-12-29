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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.google.gson.reflect.TypeToken
import com.russoviller.cryogenic.terracotta.TerracottaState
import com.russoviller.cryogenic.ui.screens.game.multiplayer.MultiplayerDialog
import com.russoviller.cryogenic.ui.screens.game.multiplayer.TerracottaLogOperation
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** O menu da sala com gente no PC e no celular. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-w860dp-h400dp-land-xxhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class R210CrossPlayPreview {
    @get:Rule
    val rule = createComposeRule()

    private fun show(json: String, name: String) {
        val state = TerracottaState.TerracottaStateGson
            .fromJson<TerracottaState.Ready>(json, object : TypeToken<TerracottaState.Ready>() {}.type)
        val profiles = (state as? TerracottaState.HostOK)?.profiles ?: (state as TerracottaState.GuestOK).profiles
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color(0xFF223344)))
                MultiplayerDialog(
                    onClose = {}, dialogState = state, logOperation = TerracottaLogOperation.None, onShowLog = {}, onHideLog = {},
                    isWaitingInteractive = true, terracottaVer = "a57f15f", easyTierVer = "v2.5.0-terracotta.2", profiles = profiles!!,
                    onHostRoleClick = {}, onHostCopyCode = {}, onGuestPositive = {}, onGuestCopyUrl = {}, onBack = {}
                )
            }
        }
        rule.mainClock.advanceTimeBy(600L)
        rule.waitForIdle()
        val dir = System.getProperty("cryo.previewDir") ?: return
        File(dir).mkdirs()
        val bmp = rule.onNode(isDialog()).captureToImage().asAndroidBitmap()
        File(dir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun player(kind: String, id: String, name: String, core: String) =
        """{"kind":"$kind","machine_id":"${id.padEnd(32, '0')}","name":"$name","vendor":"Terracotta $core, EasyTier v2.5.0-terracotta.2"}"""

    @Test
    fun crossPlayRoom() {
        show(
            """{"index":4,"state":"host-ok","room":"U/XZYU-SMBJ-GJKL-WQW5","profile_index":1,"profiles":[""" + listOf(
                player("HOST", "4352594d01", "RussoViller", "a57f15f"),
                player("GUEST", "02", "AmigoDoPC", "0.4.2"),
                player("GUEST", "03", "UmNomeMuitoCompridoMesmo", "050b551"),
                player("GUEST", "04", "Antigo", "0.4.1")
            ).joinToString(",") + "]}", "crossplay_host.png"
        )
        rule.onNodeWithText("CrossPlay").assertIsDisplayed()
        rule.onNodeWithText("Celular: 2").assertIsDisplayed()
        rule.onNodeWithText("PC: 1").assertIsDisplayed()
        rule.onAllNodesWithText("PC").assertCountEquals(1)
    }

    @Test
    fun onlyMobile() {
        show(
            """{"index":4,"state":"guest-ok","url":"127.0.0.1:25599","profile_index":1,"profiles":[""" + listOf(
                player("LOCAL", "4352594d01", "RussoViller", "a57f15f"),
                player("HOST", "05", "AmigoDoZalith", "050b551")
            ).joinToString(",") + "]}", "crossplay_guest.png"
        )
        rule.onAllNodesWithText("CrossPlay").assertCountEquals(0)
        rule.onNodeWithText("Celular: 2").assertIsDisplayed()
    }
}
