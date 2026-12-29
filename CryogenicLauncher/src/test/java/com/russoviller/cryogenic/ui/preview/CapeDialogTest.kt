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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import com.russoviller.cryogenic.game.account.Account
import com.russoviller.cryogenic.game.account.AccountType
import com.russoviller.cryogenic.game.account.wardrobe.OfficialCape
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.ui.screens.content.elements.OfflineCapeDialog
import com.russoviller.cryogenic.ui.screens.content.elements.capeFrontOf
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/** A galeria de capas monta as fileiras aos poucos: todas têm que aparecer, a escolha vale e reabrir volta para o mesmo ponto. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w897dp-h414dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class CapeDialogTest {
    @get:Rule
    val rule = createComposeRule()
    private val app get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private var opened by mutableStateOf(0)
    private fun settle(n: Int = 40) = repeat(n) { rule.mainClock.advanceTimeBy(48L); Thread.sleep(8); org.robolectric.shadows.ShadowLooper.idleMainLooper() }

    private fun cape(color: Int): ByteArray = ByteArrayOutputStream().also { out ->
        Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(Bitmap.CompressFormat.PNG, 100, out)
    }.toByteArray()

    @Suppress("UNCHECKED_CAST")
    private fun fill(count: Int) {
        val c = Class.forName("com.russoviller.cryogenic.ui.screens.content.elements.CapeGalleryCache")
        val cache = c.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
        fun <T> field(name: String) = c.getDeclaredField(name).apply { isAccessible = true }.get(cache) as T
        c.getDeclaredField("capes").apply { isAccessible = true }.set(cache, (0 until count).map { OfficialCape(name = "Capa $it", alias = "Capa $it", texture = "https://x.invalid/$it") })
        repeat(count) { val b = cape(0xFF000000.toInt() or (it * 4 shl 16) or 0x60A0); field<MutableMap<String, ByteArray>>("bytes")["https://x.invalid/$it"] = b; if (it % 2 == 0) field<MutableMap<String, ImageBitmap>>("previews")["https://x.invalid/$it"] = capeFrontOf(b)!! }
    }

    @Test
    fun everyCapeShowsAndCanBePicked() {
        app.applicationInfo.nativeLibraryDir = app.filesDir.absolutePath
        PathManager.refreshPaths(app)
        fill(61)
        val account = Account(username = "RussinhoFofuxo", accountType = AccountType.LOCAL.tag)
        account.getCapeFile().delete()
        rule.mainClock.autoAdvance = false
        rule.setContent { MaterialTheme { key(opened) { OfflineCapeDialog(account = account, onDismiss = {}, onChanged = {}) } } }
        rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeByFrame()
        val first = rule.onAllNodesWithContentDescription("Capa", substring = true).fetchSemanticsNodes().size
        settle()
        for (i in 0 until 61) assertEquals("Capa $i", 1, rule.onAllNodesWithContentDescription("Capa $i").fetchSemanticsNodes().size)
        println("CAPAS no primeiro quadro: $first de 61")
        assertTrue("$first", first < 61)

        //só o dedo rola esta lista (ela desfaz as rolagens que não vieram dele)
        val list = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        fun at() = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        fun drag(by: Float) {
            list.performTouchInput { down(center) }
            repeat(10) { list.performTouchInput { moveBy(Offset(0f, by / 10f)) }; rule.mainClock.advanceTimeByFrame() }
            rule.mainClock.advanceTimeBy(300L); list.performTouchInput { up() }; settle(12)
        }
        repeat(12) { drag(-300f) }
        System.getProperty("cryo.previewDir")?.let { d -> File(d).mkdirs(); File(d, "capas.png").outputStream().use { rule.onNode(isDialog()).captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) } }
        rule.onNodeWithContentDescription("Capa 60").performTouchInput { click() }; settle()
        assertTrue(account.getCapeFile().isFile)
        assertArrayEquals(cape(0xFF000000.toInt() or (240 shl 16) or 0x60A0), account.getCapeFile().readBytes())

        //rola com o dedo, fecha e abre: continua no mesmo ponto
        drag(200f)
        val place = at(); assertTrue("$place", place > 100f)
        opened++; settle()
        assertEquals(place, at(), 2f)
    }
}
