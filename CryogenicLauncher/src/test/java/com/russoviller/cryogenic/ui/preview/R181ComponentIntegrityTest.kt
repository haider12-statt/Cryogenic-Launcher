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
import com.russoviller.cryogenic.components.ComponentIntegrity
import com.russoviller.cryogenic.components.Components
import com.russoviller.cryogenic.components.UnpackComponentsTask
import com.russoviller.cryogenic.path.PathManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class R181ComponentIntegrityTest {
    @Test
    fun damagedJarIsDetectedAndRepaired() = runBlocking {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        app.applicationInfo.nativeLibraryDir = app.filesDir.absolutePath
        PathManager.refreshPaths(app)
        UnpackComponentsTask(app, Components.LAUNCHER).run()
        assertTrue(ComponentIntegrity.damagedFiles(app, Components.LAUNCHER).isEmpty())
        val jar = File(PathManager.DIR_COMPONENTS, "launcher/MioLibPatcher.jar")
        //corrompe um byte no meio (mesmo tamanho)
        RandomAccessFile(jar, "rw").use { it.seek(jar.length() / 2); val b = it.read(); it.seek(jar.length() / 2); it.write(b xor 0x5A) }
        assertEquals(listOf("MioLibPatcher.jar"), ComponentIntegrity.damagedFiles(app, Components.LAUNCHER))
        //arquivo faltando
        File(PathManager.DIR_COMPONENTS, "launcher/MioLaunchWrapper.jar").delete()
        assertEquals(2, ComponentIntegrity.damagedFiles(app, Components.LAUNCHER).size)
        UnpackComponentsTask(app, Components.LAUNCHER).run()
        assertTrue(ComponentIntegrity.damagedFiles(app, Components.LAUNCHER).isEmpty())
        println("INTEGRITY_OK")
    }
}
