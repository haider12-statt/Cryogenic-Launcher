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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.game.account.wardrobe.SkinLibrary
import com.russoviller.cryogenic.game.account.wardrobe.SkinModelType
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.ui.components.CryoTheme
import com.russoviller.cryogenic.ui.screens.content.elements.WardrobeActions
import com.russoviller.cryogenic.ui.screens.content.elements.WardrobePanel
import com.russoviller.cryogenic.ui.screens.content.elements.WardrobeUi
import com.russoviller.cryogenic.ui.screens.content.elements.wardrobeGlass
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Prévia do guarda-roupa: poucas skins, muitas, apagando, conta local, tela pequena e nomes compridos. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w897dp-h414dp-land-460dpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class WardrobePreview {
    @get:Rule
    val rule = createComposeRule()
    private val app get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private val grid = LazyGridState()
    private var ui by mutableStateOf<WardrobeUi?>(null)
    private var body by mutableStateOf<Bitmap?>(null)

    @Test fun phone() = shots("celular") {
        ui = state(5); shot("5"); ui = state(23); shot("23")
        kotlinx.coroutines.runBlocking { grid.scrollToItem(12) }; shot("rolado"); kotlinx.coroutines.runBlocking { grid.scrollToItem(0) }; shot("volta")
        rule.onAllNodes(hasRole())[1].performTouchInput { click(topRight + Offset(-40f, 40f)) }; shot("apagar")
        val before = ui!!.shelf!!.entries
        rule.onNodeWithText("Apagar").performClick(); rule.mainClock.advanceTimeBy(600)
        assertEquals(before - before[1], ui!!.shelf!!.entries)
        ui = state(0); shot("vazio")
        ui = state(9).copy(defaultSelected = false, capesLoading = true, importing = true, frozen = true); shot("local")
    }

    @Test @Config(qualifiers = "ru-w640dp-h360dp-land-xhdpi") fun small() = shots("pequeno_ru") { ui = state(12); shot("12") }
    @Test @Config(qualifiers = "de-w800dp-h360dp-land-xhdpi") fun german() = shots("de") { ui = state(12); shot("12") }
    @Test @Config(qualifiers = "pt-rBR-w1280dp-h800dp-land-hdpi") fun tablet() = shots("tablet") { ui = state(30); shot("30") }

    private fun shots(name: String, block: () -> Unit) {
        val dir = System.getProperty("cryo.previewDir"); assumeTrue(dir != null)
        prefix = File(dir!!, "wardrobe_$name").path; File(dir).mkdirs()
        app.applicationInfo.nativeLibraryDir = app.filesDir.absolutePath
        PathManager.refreshPaths(app)
        System.getProperty("cryo.bootColors")?.split(',')?.map { Color(it.toLong(16)) }?.let { (i, a, d, n) -> CryoTheme.spec = CryoTheme.spec.copy(ice = i, aurora = a, deep = d, navy = n) }
        body = render()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(
                    Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF14141C), Color(0xFF1E1C2C), Color(0xFF3A1626)))),
                    contentAlignment = Alignment.Center
                ) {
                    val shown = ui ?: return@Box
                    WardrobePanel(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth(0.94f).fillMaxHeight()
                            .wardrobeGlass(RoundedCornerShape(30.dp), 30.dp, true).padding(14.dp),
                        ui = shown,
                        actions = WardrobeActions({}, {}, {}, {}, {}, {}, { e -> ui = shown.copy(shelf = shown.shelf!!.let { s -> s.copy(entries = s.entries - e) }) }, {}, {}, {}),
                        grid = grid
                    ) { m ->
                        androidx.compose.foundation.layout.BoxWithConstraints(m) {
                            //as mesmas contas do WardrobeCharacter (a TextureView não aparece no Robolectric)
                            val feet = maxHeight * 0.97f
                            val v = (feet - 46.dp).coerceAtMost(maxWidth * 1.55f) / 0.75f
                            body?.let { Image(it.asImageBitmap(), null, Modifier.align(Alignment.TopCenter).requiredSize(v).offset(y = feet - v * 0.85f + ((v - maxHeight) / 2).coerceAtLeast(0.dp))) }
                        }
                    }
                }
            }
        }
        block()
    }

    private lateinit var prefix: String
    private fun hasRole() = SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)

    private fun shot(name: String) {
        //as miniaturas são lidas fora da tela
        repeat(12) { rule.mainClock.advanceTimeBy(64L); Thread.sleep(25); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        File("${prefix}_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun state(count: Int): WardrobeUi {
        val dir = File(app.cacheDir, "wardrobe_preview").apply { mkdirs() }
        val base = android.graphics.BitmapFactory.decodeStream(app.assets.open("skin/steve.png")).copy(Bitmap.Config.ARGB_8888, true)
        val entries = (0 until count).map { i ->
            val file = File(dir, "s${i}_${if (i % 3 == 0) "slim" else "wide"}.png")
            if (!file.exists()) {
                val b = base.copy(Bitmap.Config.ARGB_8888, true)
                val m = android.graphics.ColorMatrix().apply { setRotate(i % 3, i * 47f) }
                android.graphics.Canvas(b.also { it.eraseColor(0) }).drawBitmap(base, 0f, 0f, android.graphics.Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(m) })
                file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            SkinLibrary.Entry(file, if (i % 3 == 0) SkinModelType.ALEX else SkinModelType.STEVE)
        }
        val picked = entries.getOrNull(1)?.file ?: entries.firstOrNull()?.file
        return WardrobeUi("RussinhoFofuxo", SkinLibrary.Shelf(entries, entries.firstOrNull()?.file), picked, SkinModelType.ALEX, true, false, false, false, null, true)
    }

    private fun render(): Bitmap {
        val n = Class.forName("com.russoviller.petlib.PetLibNative").declaredMethods.onEach { it.isAccessible = true }.associateBy { it.name }
        val ptr = n.getValue("nativeCreate").invoke(null, app.assets.open("skin/steve.png").use { it.readBytes() }, -1)
        n.getValue("nativeSetSuperSample").invoke(null, ptr, 1f)
        n.getValue("nativePlayAnimation").invoke(null, ptr, 0, 1f, true)
        val px = 760; val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        for (i in 1..20) n.getValue("nativeRender").invoke(null, ptr, px, px, i / 30f, 1 / 30f, b)
        val line = IntArray(px)
        for (y in 0 until px) { b.getPixels(line, 0, px, 0, y, px, 1); for (x in 0 until px) line[x] = (line[x] and 0xFF00FF00.toInt()) or ((line[x] and 0xFF) shl 16) or ((line[x] shr 16) and 0xFF); b.setPixels(line, 0, px, 0, y, px, 1) }
        return b
    }
}
