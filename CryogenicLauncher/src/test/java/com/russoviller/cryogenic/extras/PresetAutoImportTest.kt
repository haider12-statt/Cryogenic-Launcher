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
import com.russoviller.cryogenic.ui.screens.content.settings.PresetAutoImport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Predefinição baixada pela WebPage do Launcher: reconhecida pelo conteúdo, entra na lista uma vez só e não apaga as outras. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class PresetAutoImportTest {
    /** não desenha nada: com ela o Dispatchers.Main nasce igual ao dos testes de tela, que rodam no mesmo processo */
    @get:Rule val rule = androidx.compose.ui.test.junit4.createComposeRule()
    @get:Rule val tmp = TemporaryFolder()
    private val app get() = RuntimeEnvironment.getApplication()

    @Before fun start() {
        PathManager.DIR_FILES_PRIVATE = tmp.newFolder("files")
        PathManager.DIR_BACKGROUND = File(PathManager.DIR_FILES_PRIVATE, "background").apply { mkdirs() }
        PathManager.FILE_LAUNCHER_BACKGROUND = File(PathManager.DIR_BACKGROUND, "background01.file")
        SavedWallpapers.forget()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> wait(block: suspend () -> T): T {
        val job = CoroutineScope(Dispatchers.IO).async { block() }; val end = System.currentTimeMillis() + 20_000
        while (!job.isCompleted && System.currentTimeMillis() < end) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(3) }
        assertTrue("não terminou", job.isCompleted); shadowOf(Looper.getMainLooper()).idle(); return job.getCompleted()
    }
    /** os menus de wallpapers salvos guardam os da predefinição em segundo plano: o teste seguinte só começa depois disso */
    @org.junit.After fun finish() { repeat(2) { wait { SavedWallpapers.keep(WallpaperSlot.MAIN).join() } } }

    private fun cryo(name: String, color: Int): ByteArray {
        val picture = ByteArrayOutputStream().also { o -> Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(Bitmap.CompressFormat.PNG, 100, o) }.toByteArray()
        val out = ByteArrayOutputStream(); out.write("CRYOPRE1".toByteArray())
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("theme.json")); z.write(Json.encodeToString(CryoPreset.serializer(), CryoPreset("x", name, 1L, "CRYOGENIC", 0, "TonalSpot")).toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry(HeroWallpaperStore.file.name)); z.write(picture); z.closeEntry()
        }
        return out.toByteArray()
    }

    @Test fun entersTheListOnceAndKeepsTheOthers() {
        wait { CryoPresets.load() }; val before = CryoPresets.presets.size
        val miku = cryo("Miku", Color.CYAN); val rem = cryo("Rem", Color.BLUE)
        assertTrue(CryoPresets.looksLikePreset(miku.inputStream()))
        assertEquals("Miku", wait { CryoPresets.import(app, once = true) { miku.inputStream() } }.name)
        assertEquals("Rem", wait { CryoPresets.import(app, once = true) { rem.inputStream() } }.name)
        assertEquals("baixar de novo não duplica", "Miku", wait { CryoPresets.import(app, once = true) { miku.inputStream() } }.name)
        assertEquals(listOf("Rem", "Miku"), CryoPresets.presets.map { it.name }.take(2)); assertEquals(before + 2, CryoPresets.presets.size)
        assertTrue(CryoPresets.presets.first().hero != null)
        //importar à mão continua criando uma cópia
        assertEquals("Miku (2)", wait { CryoPresets.import(app, once = false) { miku.inputStream() } }.name)
    }

    @Test fun findsPresetsInsideAZipAndIgnoresTheRest() {
        val zip = ByteArrayOutputStream().also { o ->
            ZipOutputStream(o).use { z ->
                for ((n, b) in listOf("leia.txt" to "oi".toByteArray(), "../../fora/Miku.cryo" to cryo("Miku", Color.RED), "falso.cryo" to "nada disso".toByteArray(), "pasta/Rem.CRYO" to cryo("Rem", Color.GREEN))) { z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() }
            }
        }.toByteArray()
        assertFalse(CryoPresets.looksLikePreset(zip.inputStream()))
        val dir = tmp.newFolder("saida"); val files = PresetAutoImport.unpack(zip.inputStream(), dir)
        assertEquals(2, files.size); assertTrue(files.all { it.parentFile == dir })
        assertEquals(emptyList<File>(), PresetAutoImport.unpack("isto não é um zip".byteInputStream(), dir))
        assertTrue(PresetAutoImport.mayBe("Miku.cryo") && PresetAutoImport.mayBe("download.zip")); assertFalse(PresetAutoImport.mayBe("Cryogenic.apk"))
    }
}
