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
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.game.download.assets.platform.Platform
import com.russoviller.cryogenic.game.download.assets.platform.PlatformReleaseType
import com.russoviller.cryogenic.game.download.assets.platform.PlatformSortField
import com.russoviller.cryogenic.game.download.assets.platform.PlatformVersion
import com.russoviller.cryogenic.game.download.assets.platform.modrinth.models.ModrinthModLoaderCategory
import com.russoviller.cryogenic.schematics.CryoSchematics
import com.russoviller.cryogenic.game.versioninfo.MinecraftVersion
import com.russoviller.cryogenic.game.versioninfo.models.VersionManifest
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.ui.components.CryoTheme
import com.russoviller.cryogenic.ui.screens.NestedNavKey
import com.russoviller.cryogenic.ui.screens.NormalNavKey
import com.russoviller.cryogenic.ui.screens.content.download.CryoOptimizationPacksScreen
import com.russoviller.cryogenic.ui.screens.content.download.assets.download.VersionsCapsule
import com.russoviller.cryogenic.ui.screens.content.download.assets.elements.*
import com.russoviller.cryogenic.ui.screens.content.download.assets.search.SearchIdScreen
import com.russoviller.cryogenic.ui.screens.content.download.game.*
import com.russoviller.cryogenic.ui.screens.content.download.schematics.SchematicsBrowser
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.lang.reflect.Proxy

/** As telas de download no Liquid Glass 2.0 (e na interface padrão), sobre um wallpaper claro. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w900dp-h420dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class R211DownloadGlass {
    @get:Rule val rule = createComposeRule()

    @After fun reset() { AllSettings.cryoInterface2.save(false); AllSettings.launcherBackgroundOpacity.save(80) }

    private fun settle(ms: Long = 900L) = repeat((ms / 60).toInt()) { rule.mainClock.advanceTimeBy(60L); org.robolectric.shadows.ShadowLooper.idleMainLooper() }

    private fun shot(name: String, dialog: Boolean = false): Bitmap {
        val b = if (!dialog) rule.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap() else {
            val view = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(android.graphics.Canvas(it)) }
        }
        System.getProperty("cryo.previewDir")?.let { d -> File(d).mkdirs(); File(d, "dl_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return b
    }

    private fun page(liquid: Boolean = true, white: Boolean = false, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit) {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        app.applicationInfo.nativeLibraryDir = app.filesDir.absolutePath
        com.russoviller.cryogenic.path.PathManager.refreshPaths(app)
        val wall = File("/tmp/wall_claro.jpg").takeIf { it.exists() && !white }?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap()
        CryoTheme.spec = CryoTheme.spec.copy(iceSoft = Color(0xFFB6FF4A), ice = Color(0xFF9BFF2E), aurora = Color(0xFF7DFFC0), frost = Color(0xFFF1FFE0), deep = Color(0xFF10190A), navy = Color(0xFF22341A))
        AllSettings.cryoInterface2.save(liquid); AllSettings.launcherBackgroundOpacity.save(20)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    if (wall != null) Image(wall, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    content()
                }
            }
        }
        settle()
    }

    @Composable
    private fun Discover() = Row(Modifier.fillMaxSize().padding(start = 12.dp, top = 10.dp, end = 12.dp)) {
        Column(Modifier.weight(1f)) {
            DiscoverCommandBar(Modifier.fillMaxWidth(), searchName = "", onSearchNameChange = {}, onSearch = {}, activeFilters = 2, filtersOpen = true, onToggleFilters = {})
            DiscoverActiveFilters(Modifier.fillMaxWidth().padding(top = 8.dp), "1.21.1", {}, emptyList(), {}, ModrinthModLoaderCategory.FABRIC, {})
            Box(Modifier.fillMaxWidth().weight(1f).padding(top = 10.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DiscoverRowCard(Modifier, Platform.MODRINTH, "Fabric API", "Lightweight and modular API providing common hooks and intercompatibility measures utilized by mods.", null, "modmuss50", 198_000_000, listOf(ModrinthModLoaderCategory.FABRIC), null, false, true, {}, {})
                    DiscoverRowCard(Modifier, Platform.MODRINTH, "FerriteCore", "Memory usage optimizations", null, "malte0811", 178_000_000, listOf(ModrinthModLoaderCategory.FABRIC), null, true, false, {}, {})
                }
                PageController(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), AssetsPage(pageNumber = 1, pageIndex = 0, totalPage = 4077, isLastPage = false, data = emptyList()), {}, {}, {})
            }
        }
        Column(Modifier.padding(start = 12.dp, bottom = 12.dp).width(290.dp).fillMaxHeight().discoverGlass(26.dp, strong = true)) {
            SearchFilter(
                modifier = Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(12.dp), enablePlatform = false, searchPlatform = Platform.MODRINTH, searchName = "", onSearch = {},
                searchedMcMods = emptyList(), searchedVersions = emptyList(), gameVersion = "", sortField = PlatformSortField.entries.first(), allCategories = emptyList(), categories = emptyList(),
                enableModLoader = true, modloaders = ModrinthModLoaderCategory.entries, modloader = ModrinthModLoaderCategory.FABRIC, showName = false, showSort = false,
                header = {
                    item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { DiscoverSectionTitle("Plataforma"); DiscoverPlatformSwitch(Modifier.fillMaxWidth(), Platform.MODRINTH) {} } }
                    item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { DiscoverSectionTitle("Ordenar por"); DiscoverSortSelector(Modifier.fillMaxWidth(), PlatformSortField.entries.first()) {} } }
                }
            )
        }
    }

    private fun contrast(b: Bitmap, x: Float, y: Float): Float = 1.05f / (Color(b.getPixel((x * 2).toInt(), (y * 2).toInt())).luminance() + 0.05f)

    @Test fun discover() { page { Discover() }; shot("discover") }
    @Test fun discoverPlain() { page(liquid = false) { Discover() }; shot("discover_plain") }

    /** Texto branco sobre as peças continua legível com o pior fundo: branco puro. */
    @Test fun readableOnWhite() {
        page(white = true) { Discover() }; val b = shot("discover_white")
        //barra de busca, cartão, painel de filtros
        for ((x, y) in listOf(200f to 38f, 380f to 190f, 380f to 215f, 760f to 25f, 760f to 395f)) assertTrue("$x,$y: ${contrast(b, x, y)}", contrast(b, x, y) > 4f)
    }

    @Test fun sortMenu() {
        page {
            Discover()
            Box(Modifier.align(Alignment.TopEnd).padding(top = 150.dp, end = 24.dp)) {
                com.russoviller.cryogenic.ui.components.CryoMenuPanel { listOf("Relevância", "Downloads", "Atualizado").forEach { n -> com.russoviller.cryogenic.ui.components.CryoDropdownMenuItem({ Text(n) }, {}) } }
            }
        }
        shot("menu")
    }

    @Test fun filterOpen() { page { Discover() }; rule.onNodeWithText("CARREGADOR", substring = true, ignoreCase = true).performClick(); settle(1500); shot("filter_open") }

    private fun file(name: String, type: PlatformReleaseType): PlatformVersion = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(PlatformVersion::class.java)) { p, m, _ ->
        when (m.name) {
            "platformDisplayName" -> name
            "platformReleaseType" -> type
            "platformDownloadCount" -> 1_250_000L
            "hashCode" -> System.identityHashCode(p); "equals" -> false; "toString" -> name
            else -> if (m.returnType.name.endsWith("Instant")) m.returnType.getMethod("parse", CharSequence::class.java).invoke(null, "2026-12-01T10:00:00Z") else null
        }
    } as PlatformVersion

    @Test fun project() {
        page {
            Column(Modifier.fillMaxSize()) {
                VersionsCapsule(12, "", {}, true, {})
                Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val files = listOf(file("Sodium 0.8.2 for Fabric", PlatformReleaseType.RELEASE), file("Sodium 0.8.1 beta", PlatformReleaseType.BETA))
                    AssetsVersionItemLayout(Modifier.fillMaxWidth(), VersionInfoMap("1.21.1", ModrinthModLoaderCategory.FABRIC, files, true))
                    AssetsVersionItemLayout(Modifier.fillMaxWidth(), VersionInfoMap("1.20.1", ModrinthModLoaderCategory.FABRIC, files, false))
                }
            }
        }
        shot("project")
    }

    private fun mc(id: String, day: Int) = MinecraftVersion(VersionManifest.Version(id = id, type = "release", url = "", time = "", releaseTime = "2026-0${day}-10T10:00:00+00:00"), MinecraftVersion.Type.Release, null)
    private val versions = listOf(mc("26.4", 9), mc("26.3", 8), mc("1.21.11", 7), mc("1.21.1", 6), mc("1.20.1", 5), mc("1.19.4", 4))

    @Test fun versions() {
        page {
            Column(Modifier.fillMaxSize()) {
                VersionHeader(Modifier.fillMaxWidth().padding(horizontal = 12.dp), VersionFilter(), {}, Color.Black, Color.White)
                VersionCategoryGrid(Modifier.weight(1f), versions, {}, {})
            }
        }
        shot("versions"); rule.onNodeWithText("26").performClick(); settle(); shot("versions_dialog", dialog = true)
    }

    @Test fun install() {
        page {
            LoadoutFrame(Modifier.fillMaxSize().padding(12.dp), side = { LoadoutKicker("LOADOUT // INSTALAR"); LoadoutTitle("1.21.1"); LoadoutArt("1.21.1", Modifier.fillMaxWidth().weight(1f).heightIn(min = 36.dp)) }, footer = { LoadoutPrimaryButton("Instalar", R.drawable.ic_check, Modifier.fillMaxWidth()) {} }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AddonListLayout(Modifier.fillMaxWidth(), AddonState.None, listOf("0.19.5", "0.19.4"), "0.19.5", emptySet(), iconPainter = painterResource(R.drawable.img_loader_fabric), title = "Fabric", getItemText = { it }, onValueChange = {})
                    AddonListLayout(Modifier.fillMaxWidth(), AddonState.None, listOf("0.29.1"), null, emptySet(), iconPainter = painterResource(R.drawable.img_loader_quilt), title = "Quilt", getItemText = { it }, onValueChange = {})
                    AddonListLayout(Modifier.fillMaxWidth(), AddonState.None, listOf("52.0"), null, emptySet(), error = "Incompatível com Fabric", iconPainter = painterResource(R.drawable.img_anvil), title = "Forge", getItemText = { it }, onValueChange = {})
                    AddonListItem(Modifier.fillMaxWidth(), 0, true, "0.19.5"); AddonListItem(Modifier.fillMaxWidth(), 1, false, "0.19.4")
                }
            }
        }
        shot("install")
    }

    @Test fun packs() { page { CryoOptimizationPacksScreen({ _, _ -> }, {}) }; shot("packs") }

    @Test fun byId() {
        page { SearchIdScreen(NestedNavKey.Download(), NormalNavKey.SearchId, {}) { _, _, _, _ -> } }; settle(1500); shot("by_id")
    }

    @Test fun schematics() {
        CryoSchematics.previewSet(List(8) { i -> com.russoviller.cryogenic.schematics.SchematicIndexSource.parse(org.json.JSONObject("""{"id":"p$i","title":"Japanese Temple $i","poster":"Fudgedy","category":"mega_builds","size":{"x":40,"y":20,"z":30},"blockCount":12000,"downloads":300,"likes":80,"views":2000,"fileUrl":"https://schematicindex.com/files/$i.litematic","starAvg":4.5,"starCount":8}"""), "schematicindex")!! })
        page { SchematicsBrowser(version = null, compact = false) }; settle(1500); shot("schematics")
    }
}
