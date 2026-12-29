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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.game.account.Account
import com.russoviller.cryogenic.game.account.AccountType
import com.russoviller.cryogenic.ui.components.CryoNavEntry
import com.russoviller.cryogenic.ui.components.CryoSidebar
import com.russoviller.cryogenic.ui.screens.content.elements.AccountDeck
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w860dp-h400dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class AccountDeckPreviewRender {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun deck() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        app.applicationInfo.nativeLibraryDir = app.filesDir.absolutePath
        com.russoviller.cryogenic.path.PathManager.refreshPaths(app)
        val ms = Account(username = "RussoViller", accountType = AccountType.MICROSOFT.tag)
        val off = Account(username = "Paolabaak", accountType = AccountType.LOCAL.tag)
        val off2 = Account(username = "Builder_02", accountType = AccountType.LOCAL.tag)
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Row(
                    Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFB7E08A), Color(0xFF3F6F5A), Color(0xFFE6C9A8)))),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val icon = painterResource(R.drawable.ic_home_filled)
                    val main = listOf("Início", "Versões", "Download", "Contas", "Configs").mapIndexed { i, l -> CryoNavEntry(icon, l, i == 3) {} }
                    val more = (1..33).map { CryoNavEntry(painterResource(R.drawable.ic_extension_outlined), "Mod $it", false) {} }
                    CryoSidebar(entries = main, bottomEntries = emptyList(), footer = "r1.8.0", moreEntries = more)
                    Box(Modifier.padding(12.dp)) {
                        AccountDeck(
                            modifier = Modifier.fillMaxSize(),
                            accounts = listOf(ms, off, off2),
                            currentAccount = ms,
                            onAddAccount = {}, onSelect = {}, onWardrobe = {}, wardrobeAllowed = { true },
                            onRefresh = {}, onCopyUUID = {}, onDelete = {}
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        save("account_deck.png")
    }

    private fun save(name: String) {
        System.getProperty("cryo.previewDir")?.let { File(it).apply { mkdirs() } }?.let { d ->
            val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
            File(d, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
