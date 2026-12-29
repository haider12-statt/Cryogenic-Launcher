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

package com.russoviller.cryogenic.ui.screens.game.elements

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.game.version.export.data.FileSelectionData
import com.russoviller.cryogenic.game.version.export.data.Selected
import com.russoviller.cryogenic.game.version.export.data.getSelectedFiles
import com.russoviller.cryogenic.ui.components.CryoTheme
import com.russoviller.cryogenic.ui.preview.ShadowMMKV
import com.russoviller.cryogenic.ui.screens.content.tasks.TaskStage
import com.russoviller.cryogenic.ui.screens.content.versions.export.ExportFilesPanel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** A tela de forçar o fechamento e a de escolher o que vai no modpack, sobre um wallpaper claro. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w907dp-h419dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class R210ForceCloseExport {
    @get:Rule val rule = createComposeRule()
    private fun settle(ms: Long) = repeat((ms / 32).toInt()) { rule.mainClock.advanceTimeBy(32L); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
    private fun save(name: String) {
        val dir = System.getProperty("cryo.previewDir") ?: return
        File(dir).mkdirs(); File(dir, name).outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun show(content: @Composable () -> Unit) {
        val wall = File("/tmp/wall_claro.jpg").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap()
        CryoTheme.spec = CryoTheme.spec.copy(iceSoft = Color(0xFFB6FF4A), ice = Color(0xFF9BFF2E), aurora = Color(0xFF7DFFC0), frost = Color(0xFFF1FFE0), deep = Color(0xFF10190A), navy = Color(0xFF22341A))
        rule.mainClock.autoAdvance = false
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { Box(Modifier.fillMaxSize().background(Color(0xFFE9DCC8))) { if (wall != null) Image(wall, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop); content() } } }
    }

    @Test fun forceClose() {
        var closed = 0; var cancelled = 0
        show { TaskStage { ForceCloseScreen("Tem certeza de que deseja fechar de maneira forçada e voltar para a tela principal?", "Forçar o fechamento do jogo em execução pode corromper os dados salvos ou impedir que as configurações sejam salvas. Evite esta ação, a menos que seja necessário.", { cancelled++ }) { closed++ } } }
        settle(900); save("force_1.png")
        rule.onNodeWithText("Cancelar").performClick(); settle(64); assertEquals(1, cancelled)
        rule.onAllNodesWithText("Fechar forçadamente")[1].performClick(); settle(230); save("force_2.png"); assertEquals(0, closed); settle(600); assertEquals(1, closed)
    }

    @Test fun exportFiles() {
        fun file(n: String, alias: Int? = null, child: List<FileSelectionData>? = null) = FileSelectionData(File("/v/$n"), alias, child)
        val mods = file("mods", R.string.versions_export_alias_mods, listOf("sodium-fabric-0.8.2+mc26.4.jar", "iris-fabric-1.11.0+mc26.4.jar", "distant-horizons-3.1.1-b-26.4-fabric-neoforge-with-a-very-long-name-that-never-ends-at-all.jar").map { file("mods/$it") })
        val all = listOf(file(".cache", child = listOf(file(".cache/a.bin"))), file(".fabric", child = listOf(file(".fabric/r.jar"))), file("CryogenicLauncher", R.string.versions_export_alias_launcher, listOf(file("CryogenicLauncher/v.json"))), mods, file("screenshots", child = emptyList()), file("options.txt", R.string.versions_export_alias_options), file("icon.png"))
        all.forEach { it.updateSelectState(if (it.file.name in listOf(".fabric", "CryogenicLauncher", "options.txt")) Selected.Unselected else Selected.Selected) }
        var count by mutableIntStateOf(0); fun refresh() { count = runBlocking { FileSelectionData.refreshTreeSelect(all) } }; refresh()
        assertEquals(5, count); assertEquals(5, all.getSelectedFiles().size)
        show { ExportFilesPanel(all, count, false, count > 0, { items, s -> items.forEach { it.updateSelectState(s) }; refresh() }, {}) }
        settle(300); save("export_1.png")
        rule.onNodeWithText("mods").performClick(); settle(500); rule.onNodeWithContentDescription("iris-fabric-1.11.0+mc26.4.jar").performClick(); settle(300)
        assertEquals(4, count); assertEquals(Selected.Indeterminate, mods.selected.value); save("export_2.png")
        rule.onNodeWithText("Selecionar tudo", ignoreCase = true).performClick(); settle(200); assertEquals(8, count)
    }

    /** as três telas de exportar e a barra lateral com o Liquid Glass ligado, sobre o wallpaper claro (desfocado, como ele aparece atrás do vidro) */
    private fun liquid(name: String, content: @Composable () -> Unit) {
        com.russoviller.cryogenic.setting.AllSettings.cryoInterface2.save(true)
        try {
            show { androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
                com.russoviller.cryogenic.ui.components.CryoSidebar(
                    entries = listOf("Início" to R.drawable.ic_home_filled, "Versões" to R.drawable.ic_videogame_asset_outlined, "Download" to R.drawable.ic_download_2_filled, "Contas" to R.drawable.ic_person_outlined, "Configs" to R.drawable.ic_settings_filled).mapIndexed { i, (l, ic) -> com.russoviller.cryogenic.ui.components.CryoNavEntry(androidx.compose.ui.res.painterResource(ic), l, i == 1) {} },
                    bottomEntries = listOf("Página Web" to R.drawable.ic_public, "Doação" to R.drawable.ic_favorite_filled).map { (l, ic) -> com.russoviller.cryogenic.ui.components.CryoNavEntry(androidx.compose.ui.res.painterResource(ic), l, false) {} },
                    footer = "r2.1.0", moreEntries = (1..3).map { com.russoviller.cryogenic.ui.components.CryoNavEntry(androidx.compose.ui.res.painterResource(R.drawable.ic_extension_outlined), "Mod $it", false) {} })
                Box(Modifier.weight(1f)) { androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) { content() } }
            } }
            settle(1200); save(name)
        } finally { com.russoviller.cryogenic.setting.AllSettings.cryoInterface2.save(false) }
    }

    @Test fun liquidFiles() {
        val all = listOf(".cache", ".fabric", ".mixin.out", ".replay_cache", "CryogenicLauncher", "mods").map { FileSelectionData(File("/v/$it"), if (it == "CryogenicLauncher") R.string.versions_export_alias_launcher else null, listOf(FileSelectionData(File("/v/$it/a.jar")))).apply { updateSelectState(if (it.endsWith("cache")) Selected.Selected else Selected.Unselected) } }
        liquid("liq_files.png") { ExportFilesPanel(all, 4295, false, true, { _, _ -> }, {}) }
    }

    @Test fun liquidInfo() = liquid("liq_info.png") {
        com.russoviller.cryogenic.ui.screens.content.versions.export.ExportInfoPreviewHost(com.russoviller.cryogenic.game.version.export.ExportInfo(gamePath = File("/x"), name = "26.3 RUSSO SURVIVAL TÉCNICO", version = "1.0", packType = com.russoviller.cryogenic.game.version.export.PackType.Modrinth, packModrinth = true))
    }

    @Test fun liquidFormat() {
        var picked: Any? = null
        liquid("liq_format.png") { com.russoviller.cryogenic.ui.screens.content.versions.export.ExportTypeContent({ picked = it }) }
        rule.onNodeWithText(".mrpack").performClick(); assertEquals(com.russoviller.cryogenic.game.version.export.PackType.Modrinth, picked)
    }

    @Test fun plainFormat() { show { com.russoviller.cryogenic.ui.screens.content.versions.export.ExportTypeContent({}) }; settle(400); save("plain_format.png") }
}
