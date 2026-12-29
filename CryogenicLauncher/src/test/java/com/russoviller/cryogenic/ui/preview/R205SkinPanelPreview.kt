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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.game.account.Account
import com.russoviller.cryogenic.game.account.AccountType
import com.russoviller.cryogenic.ui.screens.content.elements.CryoPassPanel
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.asImageBitmap
import com.russoviller.cryogenic.ui.screens.content.elements.OperatorPedestal
import com.russoviller.cryogenic.ui.screens.content.elements.OperatorPedestalFront
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Prévia do cartão da skin (tela de contas): nome curto, nome longo, sem guarda-roupa e tela mais alta. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w1180dp-h400dp-land-xxhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class R205SkinPanelPreview {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun panel() {
        val dir = System.getProperty("cryo.previewDir"); assumeTrue(dir != null)
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        app.applicationInfo.nativeLibraryDir = app.filesDir.absolutePath
        com.russoviller.cryogenic.path.PathManager.refreshPaths(app)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Row(
                    Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF6FA8D8), Color(0xFF3A5FA8), Color(0xFFB79BD0)))).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    model?.let { m -> listOf(230 to 0.02f, 230 to 0.30f, 230 to 0.62f, 340 to 0.85f).forEach { (w, t) -> Pedestal(w, t, m) } } ?: listOf(Triple("RussoViller", 230, true), Triple("NomeBemComprido_16", 230, true), Triple("Paolabaak", 230, false), Triple("RussoViller", 340, true)).forEach { (n, w, ward) ->
                        CryoPassPanel(
                            modifier = Modifier.width(w.dp).fillMaxHeight(),
                            account = Account(username = n, accountType = AccountType.MICROSOFT.tag),
                            skin = app.assets.open("skin/steve.png").use { it.readBytes() }, cape = null, arm = null, dragging = false, wardrobeAllowed = ward, onAddAccount = {}, onWardrobe = {}
                        )
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(1200L)
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        File(dir!!).mkdirs()
        File(dir, "skin_panel.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        //o personagem vai para uma TextureView, que o Robolectric não mostra: sai à parte, do tamanho em que aparece no cartão
        val n = Class.forName("com.russoviller.petlib.PetLibNative").declaredMethods.onEach { it.isAccessible = true }.associateBy { it.name }
        val ptr = n.getValue("nativeCreate").invoke(null, app.assets.open("skin/steve.png").use { it.readBytes() }, -1)
        n.getValue("nativeSetYaw").invoke(null, ptr, Math.toRadians(35.0).toFloat())
        n.getValue("nativeSetSuperSample").invoke(null, ptr, 1f)
        n.getValue("nativePlayAnimation").invoke(null, ptr, 0, 1f, true)
        val px = 896; val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        for (i in 1..40) n.getValue("nativeRender").invoke(null, ptr, px, px, i / 30f, 1 / 30f, b)
        //no PC os canais de cor saem trocados
        val line = IntArray(px)
        for (y in 0 until px) { b.getPixels(line, 0, px, 0, y, px, 1); for (x in 0 until px) line[x] = (line[x] and 0xFF00FF00.toInt()) or ((line[x] and 0xFF) shl 16) or ((line[x] shr 16) and 0xFF); b.setPixels(line, 0, px, 0, y, px, 1) }
        model = b
        rule.mainClock.advanceTimeBy(64L)
        val full = rule.onRoot().captureToImage().asAndroidBitmap()
        File(dir, "skin_pedestal.png").outputStream().use { full.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private var model by mutableStateOf<Bitmap?>(null)

    /** o pedestal com o personagem no meio, em quatro momentos da animação */
    @Composable
    private fun Pedestal(w: Int, t: Float, img: Bitmap) {
        Box(Modifier.width(w.dp).fillMaxHeight().background(Color(0xB00C1A3C), RoundedCornerShape(26.dp))) {
            OperatorPedestal(102.dp) { t }
            val v = (376 - 102 - 50) / 0.75f
            Image(img.asImageBitmap(), null, Modifier.align(Alignment.TopCenter).requiredSize(v.dp).offset(y = (376 - 102 - v * 0.85f).dp))
            OperatorPedestalFront(102.dp) { t }
        }
    }
}
