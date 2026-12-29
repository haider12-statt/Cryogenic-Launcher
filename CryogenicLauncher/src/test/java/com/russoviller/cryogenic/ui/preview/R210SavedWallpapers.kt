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
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Looper
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.extras.SavedWallpapers
import com.russoviller.cryogenic.extras.WallpaperSlot
import com.russoviller.cryogenic.filemanager.ui.components.HeroWallpaperStore
import com.russoviller.cryogenic.filemanager.ui.components.PortraitWallpaperStore
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.ui.components.CryoIdleMode
import com.russoviller.cryogenic.ui.components.cryoGlass
import com.russoviller.cryogenic.ui.screens.content.home.CryoHome
import com.russoviller.cryogenic.ui.screens.content.home.CryoHomeActions
import com.russoviller.cryogenic.ui.screens.content.home.HOLD_WALLPAPER_MS
import com.russoviller.cryogenic.ui.screens.content.home.SavedWallpapersMenu
import com.russoviller.cryogenic.ui.screens.content.home.SavedWallpapersOverlay
import com.russoviller.cryogenic.ui.screens.content.settings.MainWallpaperCard
import com.russoviller.cryogenic.ui.screens.content.settings.SavedMainWallpapersPanel
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** A tela inicial de verdade com os dois cartões novos, e os menus de wallpapers salvos abertos segurando o 16:9 e o 9:16. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w894dp-h413dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class R210SavedWallpapers {
    @get:Rule val rule = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()
    private val out = System.getProperty("cryo.previewDir")
    private fun save(name: String) {
        val dir = out ?: return
        File(dir).mkdirs(); File(dir, "salvos_$name.png").outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Before fun start() {
        PathManager.DIR_FILES_PRIVATE = tmp.newFolder("files"); PathManager.DIR_CACHE = tmp.newFolder("cache")
        PathManager.DIR_BACKGROUND = File(PathManager.DIR_FILES_PRIVATE, "background").apply { mkdirs() }
        PathManager.FILE_LAUNCHER_BACKGROUND = File(PathManager.DIR_BACKGROUND, "background01.file")
        SavedWallpapers.forget(); SavedWallpapersMenu.close()
        listOf(AllSettings.cryoHomeHeroRight, AllSettings.cryoHomePortraitLeft, AllSettings.cryoHeroInfoHidden).forEach { it.save(false) }
    }

    /** arte da prévia, se existir na pasta dela; senão um degradê */
    private fun art(name: String, tall: Boolean, n: Int): Bitmap {
        out?.let { File(it, "arte/$name$n.png") }?.takeIf { it.isFile }?.let { return BitmapFactory.decodeFile(it.path) }
        val w = if (tall) 360 else 640; val h = if (tall) 640 else 360; val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = { d: Float -> AColor.HSVToColor(floatArrayOf((n * 67f + d) % 360f, 0.6f, 0.95f)) }
        Canvas(b).drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), c(0f), c(80f), Shader.TileMode.CLAMP) }); return b
    }
    private fun Job.finish() { val end = System.currentTimeMillis() + 20_000; while (!isCompleted && System.currentTimeMillis() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(2) }; assertTrue(isCompleted); shadowOf(Looper.getMainLooper()).idle() }
    private fun fill(slot: WallpaperSlot, file: File, count: Int) = repeat(count) { i ->
        art(if (slot == WallpaperSlot.PORTRAIT) "p" else "w", slot == WallpaperSlot.PORTRAIT, count - 1 - i).let { b -> file.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) } }
        file.setLastModified(1_700_000_000_000L + i * 1000); SavedWallpapers.keep(slot).finish(); Thread.sleep(3)
    }
    private val none: () -> Unit = {}
    private fun actions() = CryoHomeActions({}, none, none, {}, none, none, none, none, none, none, none, none, none, none, none, none, none, none, none, none)

    /** barra lateral e barra de cima de mentira, nas medidas do celular; a página é a de verdade */
    @Composable private fun Launcher() = MaterialTheme(colorScheme = darkColorScheme()) {
        Box(Modifier.fillMaxSize().background(Color.White)) {
            Image(art("w", false, 1).asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.width(174.dp).fillMaxHeight().padding(start = 8.dp, top = 6.dp, bottom = 10.dp)) {
                    Box(Modifier.fillMaxWidth().height(50.dp).cryoGlass(shape = RoundedCornerShape(25.dp), cornerRadius = 25.dp))
                    Box(Modifier.padding(top = 8.dp).fillMaxSize().cryoGlass(shape = RoundedCornerShape(22.dp), cornerRadius = 22.dp))
                }
                Column(Modifier.weight(1f)) {
                    Box(Modifier.fillMaxWidth().height(50.dp))
                    CryoHome(isVisible = true, actions = actions(), modifier = Modifier.fillMaxWidth().weight(1f))
                }
            }
            SavedWallpapersOverlay()
        }
    }
    private fun settle(ms: Long = 900) { repeat(6) { rule.mainClock.advanceTimeBy(ms / 6); shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(40) }; rule.waitForIdle() }

    private fun frames(n: Int) = repeat(n) { rule.mainClock.advanceTimeByFrame(); shadowOf(Looper.getMainLooper()).idle() }

    @Test fun homeCards() {
        rule.mainClock.autoAdvance = false; fill(WallpaperSlot.HERO, HeroWallpaperStore.file, 1); fill(WallpaperSlot.PORTRAIT, PortraitWallpaperStore.file, 1)
        rule.setContent { Launcher() }; settle(1500); save("inicio")
        rule.onRoot().performTouchInput { down(Offset(width * 0.45f, height * 0.9f)); repeat(12) { moveBy(Offset(0f, -45f)); advanceEventTime(16) }; up() }
        settle(1500); save("cartoes")
    }

    /** o 16:9 aparece com as cores dele, do lado esquerdo também, com e sem as informações por cima */
    @Test fun nothingDarkensTheLandscapeWallpaper() {
        rule.mainClock.autoAdvance = false
        Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).run { eraseColor(android.graphics.Color.rgb(244, 238, 214)); HeroWallpaperStore.file.parentFile?.mkdirs(); HeroWallpaperStore.file.outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val hidden = com.russoviller.cryogenic.setting.AllSettings.cryoHeroInfoHidden
        try {
            hidden.save(true); rule.setContent { Launcher() }; settle(1500)
            val card = SavedWallpapersMenu.place(WallpaperSlot.HERO); val shot = rule.onRoot().captureToImage().asAndroidBitmap()
            for (x in listOf(0.03f, 0.25f, 0.5f, 0.9f)) { val c = shot.getPixel((card.left + card.width * x).toInt(), (card.top + card.height * 0.5f).toInt()); assertTrue("em $x: ${Integer.toHexString(c)}", kotlin.math.abs(android.graphics.Color.red(c) - 244) < 6 && kotlin.math.abs(android.graphics.Color.blue(c) - 214) < 6) }
        } finally { hidden.save(false) }
        settle(900); save("sem_sombra")
    }

    @Test fun holdingTheLandscapeCard() {
        rule.mainClock.autoAdvance = false; fill(WallpaperSlot.HERO, HeroWallpaperStore.file, 5); fill(WallpaperSlot.PORTRAIT, PortraitWallpaperStore.file, 1)
        rule.setContent { Launcher() }; settle(1500)
        val at = SavedWallpapersMenu.place(WallpaperSlot.HERO).center
        //um toque normal não abre
        rule.onRoot().performTouchInput { down(at); advanceEventTime(120); up() }; settle(400); assertEquals(null, SavedWallpapersMenu.open)
        //2 toques continuam escondendo e mostrando as informações do cartão
        val hidden = AllSettings.cryoHeroInfoHidden.state
        repeat(2) { n -> rule.onRoot().performTouchInput { down(at); advanceEventTime(40); up(); advanceEventTime(90); down(at); advanceEventTime(40); up() }; settle(500); assertEquals(if (n == 0) !hidden else hidden, AllSettings.cryoHeroInfoHidden.state) }
        rule.onRoot().performTouchInput { down(at) }; rule.mainClock.advanceTimeBy(HOLD_WALLPAPER_MS - 100); shadowOf(Looper.getMainLooper()).idle(); save("16x9_segurando"); assertEquals(null, SavedWallpapersMenu.open)
        rule.mainClock.advanceTimeBy(150); shadowOf(Looper.getMainLooper()).idle(); assertEquals("0,6 segundo basta", WallpaperSlot.HERO, SavedWallpapersMenu.open)
        rule.onRoot().performTouchInput { up() }; settle(1200); save("16x9"); assertEquals(WallpaperSlot.HERO, SavedWallpapersMenu.open)
        //segurar um wallpaper: lixeira no canto dele; tocar nela apaga só do menu
        val second = Offset(at.x * 1.75f, SavedWallpapersMenu.place(WallpaperSlot.HERO).bottom + 130f)
        rule.onRoot().performTouchInput { down(second) }; rule.mainClock.advanceTimeBy(700); rule.onRoot().performTouchInput { up() }; settle(600); save("16x9_lixeira")
        val screen = HeroWallpaperStore.file.readBytes()
        rule.onAllNodesWithContentDescription("Apagar")[0].performClick(); settle(900); assertEquals(4, SavedWallpapers.lists[WallpaperSlot.HERO]!!.size); assertTrue(screen.contentEquals(HeroWallpaperStore.file.readBytes()))
        //tocar em outro: usa e fecha
        val was = SavedWallpapers.shown[WallpaperSlot.HERO]; rule.onRoot().performTouchInput { down(second); advanceEventTime(60); up() }; settle(900)
        assertEquals(null, SavedWallpapersMenu.open); assertTrue(SavedWallpapers.shown[WallpaperSlot.HERO] != was); settle(900); save("16x9_trocado")
    }

    @Test fun holdingThePortraitCardAlignsThePage() {
        rule.mainClock.autoAdvance = false; fill(WallpaperSlot.HERO, HeroWallpaperStore.file, 1); fill(WallpaperSlot.PORTRAIT, PortraitWallpaperStore.file, 5)
        rule.setContent { Launcher() }; settle(1500)
        //a página está no começo: o cartão 9:16 aparece só pela metade
        val card = SavedWallpapersMenu.place(WallpaperSlot.PORTRAIT); val at = Offset(card.center.x, card.top + 120f)
        rule.onRoot().performTouchInput { down(at) }; rule.mainClock.advanceTimeBy(1200); shadowOf(Looper.getMainLooper()).idle(); rule.onRoot().performTouchInput { up() }; settle(1800); save("9x16")
        assertEquals(WallpaperSlot.PORTRAIT, SavedWallpapersMenu.open)
        val now = SavedWallpapersMenu.place(WallpaperSlot.PORTRAIT); assertEquals("alinhado com o topo da página", 56f * 2, now.top, 2f)
        //puxar para a direita mostra os outros
        rule.onRoot().performTouchInput { down(Offset(400f, 400f)); repeat(20) { moveBy(Offset(35f, 0f)); advanceEventTime(16) }; up() }; settle(900); save("9x16_puxado"); assertEquals(WallpaperSlot.PORTRAIT, SavedWallpapersMenu.open)
        //tocar fora fecha sem trocar
        val was = SavedWallpapers.shown[WallpaperSlot.PORTRAIT]; rule.onRoot().performTouchInput { down(Offset(600f, 20f)); advanceEventTime(60); up() }; settle(900)
        assertEquals(null, SavedWallpapersMenu.open); assertEquals(was, SavedWallpapers.shown[WallpaperSlot.PORTRAIT])
    }

    /** Arrasta a página, solta, e segura no cartão com ela ainda deslizando. */
    private fun fling(dy: Float) { rule.onRoot().performTouchInput { down(Offset(width * 0.45f, height * 0.62f)); repeat(5) { moveBy(Offset(0f, dy)); advanceEventTime(16) }; up() }; rule.mainClock.advanceTimeBy(96); shadowOf(Looper.getMainLooper()).idle() }

    @Test fun holdingRightAfterDraggingThePage() {
        rule.mainClock.autoAdvance = false; fill(WallpaperSlot.HERO, HeroWallpaperStore.file, 2); fill(WallpaperSlot.PORTRAIT, PortraitWallpaperStore.file, 2)
        rule.setContent { Launcher() }; settle(1500)
        fling(-60f)
        val sliding = SavedWallpapersMenu.place(WallpaperSlot.PORTRAIT).top; rule.mainClock.advanceTimeBy(32); shadowOf(Looper.getMainLooper()).idle()
        val card = SavedWallpapersMenu.place(WallpaperSlot.PORTRAIT); assertTrue("a página ainda desliza", card.top < sliding - 1f)
        //o dedo treme um pouco, como num celular de verdade, e continua na tela quando o menu abre
        rule.onRoot().performTouchInput { down(Offset(card.center.x, 330f)) }
        repeat(38) { n -> rule.onRoot().performTouchInput { moveBy(Offset(0f, if (n % 2 == 0) 3f else -3f)) }; rule.mainClock.advanceTimeByFrame(); shadowOf(Looper.getMainLooper()).idle() }
        assertEquals("abre mesmo com a página acabando de parar", WallpaperSlot.PORTRAIT, SavedWallpapersMenu.open)
        repeat(30) { rule.onRoot().performTouchInput { moveBy(Offset(0f, 0.5f)) }; rule.mainClock.advanceTimeByFrame(); shadowOf(Looper.getMainLooper()).idle() }
        assertEquals("a página se alinha com o dedo ainda na tela", 56f * 2, SavedWallpapersMenu.place(WallpaperSlot.PORTRAIT).top, 2f)
        rule.onRoot().performTouchInput { up() }; settle(900); save("9x16_depois_de_arrastar"); assertEquals(WallpaperSlot.PORTRAIT, SavedWallpapersMenu.open)
        SavedWallpapersMenu.close(); settle(900)
        //parar a página e seguir arrastando não é segurar: o cartão anda junto com o dedo
        fling(-60f)
        rule.onRoot().performTouchInput { down(Offset(SavedWallpapersMenu.place(WallpaperSlot.PORTRAIT).center.x, 330f)) }
        repeat(60) { rule.onRoot().performTouchInput { moveBy(Offset(0f, 3f)) }; rule.mainClock.advanceTimeByFrame(); shadowOf(Looper.getMainLooper()).idle(); assertEquals(null, SavedWallpapersMenu.open) }
        rule.onRoot().performTouchInput { up() }; settle(600); assertEquals(null, SavedWallpapersMenu.holding)
    }

    @Test fun holdingAButtonOfTheCardIsStillTheButton() {
        rule.mainClock.autoAdvance = false; fill(WallpaperSlot.HERO, HeroWallpaperStore.file, 1); rule.setContent { Launcher() }; settle(1500)
        val card = SavedWallpapersMenu.place(WallpaperSlot.HERO)
        //a galeria no canto de cima à esquerda, o olho no de cima à direita e as setinhas embaixo
        listOf(Offset(card.left + 56f, card.top + 56f), Offset(card.right - 56f, card.top + 56f), rule.onAllNodesWithContentDescription("Trocar de lado")[0].fetchSemanticsNode().boundsInWindow.center).forEach { at ->
            rule.onRoot().performTouchInput { down(at) }; rule.mainClock.advanceTimeBy(1500); shadowOf(Looper.getMainLooper()).idle()
            assertEquals("botão em $at", null, SavedWallpapersMenu.open); rule.onRoot().performTouchInput { cancel() }; settle(300)
        }
    }

    /** As setinhas mandam cada wallpaper para o outro lado, e o menu dos salvos abre onde sobrou espaço. */
    @Test fun arrowsSwapSides() {
        rule.mainClock.autoAdvance = false; fill(WallpaperSlot.HERO, HeroWallpaperStore.file, 3); fill(WallpaperSlot.PORTRAIT, PortraitWallpaperStore.file, 4)
        AllSettings.cryoHeroInfoHidden.save(true); rule.setContent { Launcher() }; settle(1500); save("lados_antes")
        val hero = SavedWallpapersMenu.place(WallpaperSlot.HERO); val portrait = SavedWallpapersMenu.place(WallpaperSlot.PORTRAIT)
        rule.onAllNodesWithContentDescription("Trocar de lado")[0].performClick(); frames(15); save("lados_16x9_no_caminho"); settle(900); save("lados_16x9")
        val right = SavedWallpapersMenu.place(WallpaperSlot.HERO)
        assertEquals("mesma largura", hero.width, right.width, 1f); assertEquals("encosta na direita da linha", portrait.right, right.right, 1f); assertTrue(AllSettings.cryoHomeHeroRight.state)
        rule.onRoot().performTouchInput { down(right.center) }; rule.mainClock.advanceTimeBy(HOLD_WALLPAPER_MS + 60); shadowOf(Looper.getMainLooper()).idle(); rule.onRoot().performTouchInput { up() }; settle(1200); save("lados_16x9_menu"); assertEquals(WallpaperSlot.HERO, SavedWallpapersMenu.open)
        SavedWallpapersMenu.close(); settle(700)
        //9:16: a página desce até as setinhas dele
        rule.onRoot().performTouchInput { down(Offset(width * 0.45f, height * 0.9f)); repeat(12) { moveBy(Offset(0f, -45f)); advanceEventTime(16) }; up() }; settle(1500); save("lados_9x16_antes")
        rule.onAllNodesWithContentDescription("Trocar de lado").let { it[it.fetchSemanticsNodes().size - 1] }.performClick(); frames(15); save("lados_9x16_no_caminho"); settle(900); save("lados_9x16")
        val left = SavedWallpapersMenu.place(WallpaperSlot.PORTRAIT)
        assertEquals("mesma largura", portrait.width, left.width, 1f); assertEquals("encosta na esquerda da linha", hero.left, left.left, 1f); assertTrue(AllSettings.cryoHomePortraitLeft.state)
        rule.onRoot().performTouchInput { down(left.center) }; rule.mainClock.advanceTimeBy(HOLD_WALLPAPER_MS + 60); shadowOf(Looper.getMainLooper()).idle(); rule.onRoot().performTouchInput { up() }; settle(1800); save("lados_9x16_menu"); assertEquals(WallpaperSlot.PORTRAIT, SavedWallpapersMenu.open)
        //puxar para a esquerda mostra os outros
        rule.onRoot().performTouchInput { down(Offset(1500f, 400f)); repeat(20) { moveBy(Offset(-35f, 0f)); advanceEventTime(16) }; up() }; settle(900); save("lados_9x16_puxado")
        SavedWallpapersMenu.close(); settle(700)
        //Modo Descanso: cada wallpaper do lado escolhido, sem os botões
        CryoIdleMode.active = true; settle(1200); save("lados_descanso"); assertEquals(0, rule.onAllNodesWithContentDescription("Trocar de lado").fetchSemanticsNodes().size); CryoIdleMode.active = false; settle(1500)
        rule.onRoot().performTouchInput { down(Offset(width * 0.45f, height * 0.9f)); repeat(12) { moveBy(Offset(0f, -45f)); advanceEventTime(16) }; up() }; settle(1500)
        //e de volta
        rule.onAllNodesWithContentDescription("Trocar de lado").let { it[it.fetchSemanticsNodes().size - 1] }.performClick(); settle(1200)
        assertEquals("volta ao lugar", portrait.left, SavedWallpapersMenu.place(WallpaperSlot.PORTRAIT).left, 1f)
    }

    @Test fun emptyMenu() {
        rule.mainClock.autoAdvance = false; rule.setContent { Launcher() }; settle(1500)
        SavedWallpapersMenu.open(WallpaperSlot.HERO); settle(1200); save("16x9_vazio"); SavedWallpapersMenu.close(); settle(600); SavedWallpapersMenu.open(WallpaperSlot.PORTRAIT); settle(1500); save("9x16_vazio")
    }

    @Test fun mainWallpaperCardAndMenu() {
        fill(WallpaperSlot.MAIN, PathManager.FILE_LAUNCHER_BACKGROUND, 5); var picked = 0; var reset = 0; var opened = 0; var used = 0
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
                    Image(art("w", false, 1).asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    if (opened == 0) Box(Modifier.widthIn(max = 720.dp).cryoGlass(shape = RoundedCornerShape(26.dp), cornerRadius = 26.dp).padding(12.dp)) { MainWallpaperCard(true, { picked++ }, { reset++ }, {}) }
                }
            }
        }
        rule.waitForIdle(); Thread.sleep(400); rule.waitForIdle(); save("cartao_principal")
        rule.onNodeWithText("Resetar").performClick(); assertEquals(1, reset); assertEquals("resetar não abre a galeria", 0, picked)
        rule.onNodeWithText("Plano de fundo do Launcher").performClick(); assertEquals(1, picked); assertEquals(0, used)
    }

    @Test fun mainMenu() {
        fill(WallpaperSlot.MAIN, PathManager.FILE_LAUNCHER_BACKGROUND, 5); var used = 0
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) { SavedMainWallpapersPanel(onUse = { used++ }, onDismiss = {}) }
            }
        }
        rule.waitForIdle(); Thread.sleep(500); rule.waitForIdle(); save("principais"); assertEquals(0, used)
    }
}
