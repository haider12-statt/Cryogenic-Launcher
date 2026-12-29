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

package com.russoviller.cryogenic.extras

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import com.russoviller.cryogenic.filemanager.ui.components.HeroWallpaperStore
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.ui.preview.ShadowMMKV
import kotlinx.coroutines.Job
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

/** Os menus de wallpapers salvos: o que entra neles, a ordem, apagar sem mexer nas predefinições e o que volta ao reabrir o Launcher. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class SavedWallpapersTest {
    @get:Rule val tmp = TemporaryFolder()
    private val hero = WallpaperSlot.HERO

    @Before fun start() {
        PathManager.DIR_FILES_PRIVATE = tmp.newFolder("files")
        PathManager.DIR_BACKGROUND = File(PathManager.DIR_FILES_PRIVATE, "background").apply { mkdirs() }
        PathManager.FILE_LAUNCHER_BACKGROUND = File(PathManager.DIR_BACKGROUND, "background01.file")
        SavedWallpapers.forget()
    }

    private fun picture(color: Int, file: File, stamp: Long = 1_700_000_000_000L + color.toLong().and(0xFFFFFF)) = file.apply {
        parentFile?.mkdirs()
        val b = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888); b.eraseColor(color)
        outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        setLastModified(stamp)
    }
    private fun Job.finish() { val end = System.currentTimeMillis() + 15_000; while (!isCompleted && System.currentTimeMillis() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(2) }; assertTrue("não terminou", isCompleted); shadowOf(Looper.getMainLooper()).idle() }
    private fun ids(slot: WallpaperSlot = hero) = SavedWallpapers.lists[slot].orEmpty().map { it.id }
    private fun library() = File(PathManager.DIR_FILES_PRIVATE, "wallpaper_library").walk().filter { it.isFile }.associate { it.name to it.readBytes().contentHashCode() }
    private fun preset(id: String, color: Int): CryoPreset {
        val ref = CryoWallpaperLibrary.store(picture(color, tmp.newFile()))
        return CryoPreset(id, id, 1000L, "CRYOGENIC", 0, "TonalSpot", hero = ref, portrait = ref)
    }

    @Test fun everyWallpaperPutThereIsKeptNewestFirstAndOnlyOnce() {
        for (c in listOf(Color.RED, Color.GREEN, Color.RED)) { picture(c, HeroWallpaperStore.file); SavedWallpapers.keep(hero).finish(); Thread.sleep(3) }
        assertEquals(2, ids().size)
        assertEquals("o que está na tela é o primeiro", ids().first(), SavedWallpapers.shown[hero])
        assertTrue(ids(WallpaperSlot.PORTRAIT).isEmpty())
        assertTrue(SavedWallpapers.thumb(SavedWallpapers.lists[hero]!!.first()).isFile)
    }

    @Test fun choosingOnePutsItBackOnTheScreen() {
        val red = picture(Color.RED, HeroWallpaperStore.file).readBytes(); SavedWallpapers.keep(hero).finish(); val first = SavedWallpapers.lists[hero]!!.single()
        picture(Color.BLUE, HeroWallpaperStore.file); SavedWallpapers.keep(hero).finish()
        SavedWallpapers.use(hero, first, null).finish()
        assertArrayEquals(red, HeroWallpaperStore.file.readBytes())
        assertEquals(first.id, SavedWallpapers.shown[hero]); assertEquals("escolher não muda a ordem", 1, ids().indexOf(first.id))
        SavedWallpapers.refresh().finish(); assertEquals(2, ids().size)
    }

    @Test fun deletingNeverTouchesThePresetsNorTheScreen() {
        val p = preset("a", Color.CYAN); SavedWallpapers.keep(p).finish()
        HeroWallpaperStore.file.parentFile!!.mkdirs(); CryoWallpaperLibrary.restore(p.hero!!, HeroWallpaperStore.file); SavedWallpapers.applied(p).finish()
        val before = library(); val screen = HeroWallpaperStore.file.readBytes(); val item = SavedWallpapers.lists[hero]!!.single()
        assertEquals("a mesma imagem no 9:16 é outro menu", 1, ids(WallpaperSlot.PORTRAIT).size)
        SavedWallpapers.delete(hero, item).finish()
        assertTrue(ids().isEmpty()); assertEquals("continua no menu 9:16", 1, ids(WallpaperSlot.PORTRAIT).size); assertTrue(SavedWallpapers.thumb(item).isFile)
        assertEquals(before, library()); assertArrayEquals(screen, HeroWallpaperStore.file.readBytes())
        SavedWallpapers.delete(WallpaperSlot.PORTRAIT, item).finish()
        assertEquals("não sobra arquivo dos menus", 0, File(PathManager.DIR_FILES_PRIVATE, "saved_wallpapers").list()!!.size)
        assertEquals(before, library())
    }

    @Test fun whatWasDeletedOnlyComesBackIfThePersonPutsItAgain() {
        val p = preset("a", Color.MAGENTA); CryoWallpaperLibrary.restore(p.hero!!, HeroWallpaperStore.file.apply { parentFile!!.mkdirs() })
        SavedWallpapers.refresh().finish(); SavedWallpapers.delete(hero, SavedWallpapers.lists[hero]!!.single()).finish()
        SavedWallpapers.refresh().finish(); assertTrue("reabrir o menu não traz de volta", ids().isEmpty())
        SavedWallpapers.forget(); SavedWallpapers.refresh().finish(); assertTrue("reabrir o Launcher também não", ids().isEmpty())
        SavedWallpapers.applied(p).finish(); assertTrue("aplicar a predefinição também não", ids().isEmpty())
        SavedWallpapers.keep(p).finish(); assertEquals("instalar uma predefinição com ele traz", 1, ids().size)
        SavedWallpapers.delete(hero, SavedWallpapers.lists[hero]!!.single()).finish()
        SavedWallpapers.keep(hero).finish(); assertEquals("escolher de novo na galeria traz", 1, ids().size)
    }

    @Test fun theListsAreStillThereAfterReopeningTheLauncher() {
        for (c in listOf(Color.RED, Color.GREEN, Color.BLUE)) { picture(c, HeroWallpaperStore.file); SavedWallpapers.keep(hero).finish(); Thread.sleep(3) }
        val was = ids(); SavedWallpapers.forget(); assertTrue(ids().isEmpty())
        SavedWallpapers.refresh().finish(); assertEquals(was, ids()); assertEquals(was.first(), SavedWallpapers.shown[hero])
    }

    @Test fun aDamagedListIsReadFromTheCopyBeforeIt() {
        for (c in listOf(Color.RED, Color.GREEN)) { picture(c, HeroWallpaperStore.file); SavedWallpapers.keep(hero).finish(); Thread.sleep(3) }
        SavedWallpapers.refresh().finish(); val dir = File(PathManager.DIR_FILES_PRIVATE, "saved_wallpapers"); val files = dir.list()!!.toSet()
        File(PathManager.DIR_FILES_PRIVATE, "saved_wallpapers.json").writeText("{estragado"); SavedWallpapers.forget(); SavedWallpapers.refresh().finish()
        assertEquals(2, ids().size); assertEquals(files, dir.list()!!.toSet())
        //as duas estragadas: a lista recomeça, mas nenhum arquivo é apagado
        File(PathManager.DIR_FILES_PRIVATE, "saved_wallpapers.json").writeText("x"); File(PathManager.DIR_FILES_PRIVATE, "saved_wallpapers.json.bak").writeText("x"); SavedWallpapers.forget(); SavedWallpapers.refresh().finish()
        assertTrue(dir.list()!!.toSet().containsAll(files))
    }

    @Test fun aHalfFinishedCopyIsCleanedUp() {
        picture(Color.RED, HeroWallpaperStore.file); SavedWallpapers.keep(hero).finish()
        val dir = File(PathManager.DIR_FILES_PRIVATE, "saved_wallpapers"); File(dir, "take-1.tmp").writeText("x"); File(dir, "perdido.file").writeText("x")
        SavedWallpapers.forget(); SavedWallpapers.refresh().finish()
        assertFalse(File(dir, "take-1.tmp").exists()); assertFalse(File(dir, "perdido.file").exists()); assertEquals(1, ids().size)
    }

    @Test fun theSameFolderCodeGivesTheSameIdsReadingOnceOrTwice() {
        val f = picture(Color.YELLOW, tmp.newFile()); val a = WallpaperFolder("um"); val b = WallpaperFolder("dois")
        assertEquals(a.store(f), b.take(f)); assertArrayEquals(f.readBytes(), b.file(b.take(f)!!.id).readBytes())
        val text = tmp.newFile().apply { writeText("não é imagem") }; assertEquals(null, b.take(text)); assertEquals(2, b.dir.list()!!.size)
    }
}
