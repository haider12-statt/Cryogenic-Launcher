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

package com.russoviller.cryogenic.game.account

import android.app.Application
import android.graphics.Bitmap
import com.russoviller.cryogenic.game.account.wardrobe.SkinLibrary
import com.russoviller.cryogenic.game.account.wardrobe.SkinModelType
import com.russoviller.cryogenic.path.PathManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class SkinLibraryTest {
    private val wide = SkinModelType.STEVE
    private val slim = SkinModelType.ALEX
    private lateinit var work: File

    @Before
    fun setUp() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        app.applicationInfo.nativeLibraryDir = app.filesDir.absolutePath
        PathManager.refreshPaths(app)
        File(PathManager.DIR_FILES_PRIVATE, "skin_library").deleteRecursively()
        work = File(app.cacheDir, "skins_test").apply { deleteRecursively(); mkdirs() }
    }

    /** skin de uma cor só; [touch] muda uns poucos pixels, como quando o servidor regrava o PNG */
    private fun skin(name: String, color: Int, touch: Int = 0): File {
        val b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        b.eraseColor(color)
        repeat(touch) { b.setPixel(it, 0, 0xFF000000.toInt()) }
        return File(work, name).also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test
    fun skinInUseStaysDeleted() {
        val account = skin("account.png", 0xFFAA5500.toInt())
        SkinLibrary.save(skin("other.png", 0xFF3355AA.toInt()), wide)
        val shelf = SkinLibrary.open(account, slim)
        assertEquals(2, shelf.entries.size)
        val inUse = shelf.entries.first { it.file == shelf.inUse }
        assertEquals(slim, inUse.model)

        assertTrue(SkinLibrary.delete(inUse))
        repeat(3) {
            val again = SkinLibrary.open(account, slim)
            assertEquals(1, again.entries.size)
            assertNull(again.inUse)
        }
        //a mesma skin regravada pelo servidor (outros bytes) também não volta
        assertEquals(1, SkinLibrary.open(skin("account.png", 0xFFAA5500.toInt(), touch = 5), slim).entries.size)
        //a conta continua com a skin dela
        assertTrue(account.isFile)
    }

    @Test
    fun everySkinCanBeDeletedAndComesBackOnlyWhenChosen() {
        val account = skin("account.png", 0xFFAA5500.toInt())
        val files = (0 until 6).map { skin("s$it.png", 0xFF000000.toInt() or (it * 40 shl 8) or 0x40) }
        files.forEachIndexed { i, f -> SkinLibrary.save(f, if (i % 2 == 0) wide else slim) }
        var shelf = SkinLibrary.open(account, wide)
        assertEquals(7, shelf.entries.size)
        while (shelf.entries.isNotEmpty()) {
            val left = shelf.entries.size - 1
            assertTrue(SkinLibrary.delete(shelf.entries.first()))
            shelf = SkinLibrary.open(account, wide)
            assertEquals(left, shelf.entries.size)
        }
        //importar ou aplicar de novo traz a skin de volta, e ela pode ser apagada outra vez
        SkinLibrary.save(account, slim)
        shelf = SkinLibrary.open(account, slim)
        assertEquals(listOf(shelf.inUse), shelf.entries.map { it.file })
        assertEquals(SkinLibrary.find(account), shelf.inUse)
        assertTrue(SkinLibrary.delete(shelf.entries.single()))
        assertTrue(SkinLibrary.open(account, slim).entries.isEmpty())
    }

    @Test
    fun newAccountSkinStillEntersByItself() {
        val first = skin("account.png", 0xFFAA5500.toInt())
        SkinLibrary.delete(SkinLibrary.open(first, wide).entries.single())
        val shelf = SkinLibrary.open(skin("account.png", 0xFF22CC66.toInt()), wide)
        assertEquals(1, shelf.entries.size)
        assertEquals(shelf.entries.single().file, shelf.inUse)
    }
}
