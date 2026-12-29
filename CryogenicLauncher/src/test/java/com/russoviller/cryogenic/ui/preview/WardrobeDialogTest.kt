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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.game.account.Account
import com.russoviller.cryogenic.game.account.AccountType
import com.russoviller.cryogenic.game.account.wardrobe.SkinLibrary
import com.russoviller.cryogenic.game.account.wardrobe.SkinModelType
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.ui.components.CryoGradientTicker
import com.russoviller.cryogenic.ui.components.CryoNeonTicker
import com.russoviller.cryogenic.ui.screens.content.elements.ChangeCape
import com.russoviller.cryogenic.ui.screens.content.elements.ChangeSkin
import com.russoviller.cryogenic.ui.screens.content.elements.ChangeSkinDialog
import com.russoviller.cryogenic.ui.screens.content.elements.CryoPassPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** O guarda-roupa de verdade: apagar a skin em uso e a escolhida, trocar o braço e aplicar. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w897dp-h414dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class WardrobeDialogTest {
    @get:Rule
    val rule = createComposeRule()
    private val app get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private var state by mutableStateOf<ChangeSkin>(ChangeSkin.None)
    private var opened by mutableStateOf(0)
    private var applied: Pair<File, SkinModelType>? = null

    private fun png(target: File, color: Int) = target.apply {
        parentFile?.mkdirs()
        val b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun settle() = repeat(25) { rule.mainClock.advanceTimeBy(64L); Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
    private fun card() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))
    private fun trash(i: Int) = card()[i].performTouchInput { click(topRight + Offset(-30f, 30f)) }
    private fun cards() = card().fetchSemanticsNodes().size
    private fun inUse() = rule.onAllNodesWithContentDescription("Em uso").fetchSemanticsNodes().size

    @Test
    fun deleteAndApply() {
        app.applicationInfo.nativeLibraryDir = app.filesDir.absolutePath
        PathManager.refreshPaths(app)
        File(PathManager.DIR_FILES_PRIVATE, "skin_library").deleteRecursively()
        val account = Account(username = "RussinhoFofuxo", accountType = AccountType.LOCAL.tag).apply { skinModelType = SkinModelType.ALEX }
        png(account.getSkinFile(), 0xFFAA5500.toInt())
        val temp = File(app.cacheDir, "in")
        listOf(0xFF3355AA, 0xFF22CC66).forEachIndexed { i, c -> SkinLibrary.save(png(File(temp, "$i.png"), c.toInt()), SkinModelType.STEVE); Thread.sleep(20) }

        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme {
                key(opened) {
                    ChangeSkinDialog(
                        account = account, skinState = state, onSkinStateChange = { state = it }, capeState = ChangeCape.None, onCapeStateChange = {},
                        isImportingSkin = false, onSkinPicked = {}, onDismissRequest = {}, onResetSkin = {}, onApplySkin = { f, m -> applied = f to m }, onApplyCape = {}, onFetchCapes = {}
                    )
                }
            }
        }
        settle()
        assertEquals(3, cards()); assertEquals(1, inUse())

        //a skin em uso acabou de entrar na lista: é a primeira. Cancelar não apaga; apagar tira, e reabrir não traz de volta
        trash(0); settle()
        rule.onAllNodesWithText("Cancelar")[0].performClick(); settle()
        assertEquals(3, cards())
        trash(0); settle(); rule.onNodeWithText("Apagar").performClick(); settle()
        assertEquals(2, cards()); assertEquals(0, inUse())
        repeat(2) { opened++; settle(); assertEquals(2, cards()); assertEquals(0, inUse()) }

        //escolher uma e apagar a escolhida: o personagem volta para a skin da conta
        rule.onAllNodesWithContentDescription("WIDE")[0].performTouchInput { click() }; settle()
        assertTrue(state is ChangeSkin.ChangeSkinData)
        trash(0); settle(); rule.onNodeWithText("Apagar").performClick(); settle()
        assertEquals(ChangeSkin.None, state); assertEquals(1, cards())

        //escolher a que sobrou, trocar o braço e aplicar
        rule.onAllNodesWithContentDescription("WIDE")[0].performTouchInput { click() }; settle()
        rule.onNodeWithText("Braços Feminino").performClick(); settle()
        rule.onNodeWithText("Aplicar").performClick(); settle()
        assertEquals(SkinModelType.ALEX, applied!!.second)
        assertEquals(1, SkinLibrary.list().size)

        //trocar só o braço da skin que a conta já usa
        state = ChangeSkin.None; opened++; settle()
        rule.onNodeWithText("Braços Masculino").performClick(); settle()
        assertEquals(SkinModelType.STEVE, (state as ChangeSkin.ChangeSkinData).data.getModelType())
        assertEquals(1, cards())

        //uma skin nova (importada) entra na lista sozinha
        state = ChangeSkin.ChangeSkinData(png(File(temp, "novo.png"), 0xFF8822CC.toInt()), ChangeSkin.SkinModel.Model(SkinModelType.STEVE)); settle()
        assertEquals(2, cards())
    }

    private fun composeViews(): List<android.view.View> {
        val g = Class.forName("android.view.WindowManagerGlobal"); val i = g.getMethod("getInstance").invoke(null)
        val roots = (g.getMethod("getViewRootNames").invoke(i) as Array<*>).map { g.getMethod("getRootView", String::class.java).invoke(i, it) as android.view.View }
        fun find(v: android.view.View): android.view.View? = if (v.javaClass.simpleName == "AndroidComposeView") v else (v as? android.view.ViewGroup)?.let { p -> (0 until p.childCount).firstNotNullOfOrNull { find(p.getChildAt(it)) } }
        return roots.mapNotNull { find(it) }
    }

    /** Quantos de 90 quadros cada janela pediu para ser redesenhada, sem ninguém tocar em nada. */
    private fun redraws(): List<Int> {
        val views = composeViews(); val count = IntArray(views.size); val node = android.graphics.RenderNode("t")
        repeat(100) { n ->
            rule.mainClock.advanceTimeByFrame(); Thread.sleep(2); org.robolectric.shadows.ShadowLooper.idleMainLooper()
            views.forEachIndexed { k, v ->
                if (n >= 10 && v.isDirty) count[k]++
                node.setPosition(0, 0, v.rootView.width, v.rootView.height); v.rootView.draw(node.beginRecording(v.rootView.width, v.rootView.height)); node.endRecording()
            }
        }
        return count.toList()
    }

    /** Com neon, brilho e degradê animado ligados, a tela de contas se mexe; com o guarda-roupa aberto nada é redesenhado à toa. */
    @Test
    fun nothingRedrawsWhileTheWardrobeIsStill() {
        app.applicationInfo.nativeLibraryDir = app.filesDir.absolutePath
        PathManager.refreshPaths(app)
        AllSettings.cryoInterface2.save(true); AllSettings.cryoGlowEnabled.save(true); AllSettings.cryoNeonEnabled.save(true); AllSettings.cryoGradientAnimated.save(true)
        val account = Account(username = "RussinhoFofuxo", accountType = AccountType.LOCAL.tag).apply { skinModelType = SkinModelType.ALEX }
        png(account.getSkinFile(), 0xFFAA5500.toInt())
        var open by mutableStateOf(false)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme {
                CryoGradientTicker(); CryoNeonTicker()
                CryoPassPanel(modifier = Modifier.width(230.dp).fillMaxHeight(), account = account, skin = null, cape = null, arm = null, dragging = false, wardrobeAllowed = true, paused = open, onAddAccount = {}, onWardrobe = {})
                if (open) ChangeSkinDialog(
                    account = account, skinState = state, onSkinStateChange = { state = it }, capeState = ChangeCape.None, onCapeStateChange = {},
                    isImportingSkin = false, onSkinPicked = {}, onDismissRequest = {}, onResetSkin = {}, onApplySkin = { _, _ -> }, onApplyCape = {}, onFetchCapes = {}
                )
            }
        }
        settle()
        val before = redraws(); println("REDESENHOS antes $before")
        assertTrue("$before", before.single() > 20)
        open = true; settle()
        val during = redraws(); println("REDESENHOS com o guarda-roupa $during")
        assertEquals(listOf(0, 0), during)
        open = false; settle()
        val after = redraws(); println("REDESENHOS depois $after")
        assertTrue("$after", after.single() > 20)
    }
}
