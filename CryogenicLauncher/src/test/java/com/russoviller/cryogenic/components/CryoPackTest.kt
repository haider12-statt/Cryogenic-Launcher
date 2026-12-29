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

package com.russoviller.cryogenic.components

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.russoviller.cryogenic.components.jre.Jre
import com.russoviller.cryogenic.components.jre.UnpackJreTask
import com.russoviller.cryogenic.game.multirt.RuntimesManager
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.utils.device.Architecture
import com.russoviller.cryogenic.ZLApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * Instala os quatro Java e os dois LWJGL a partir dos pacotes de verdade do APK, todos ao mesmo tempo, como na primeira abertura.
 * Com -Dcryo.jreDir=<pasta> os arquivos ficam lá, para comparar com os pacotes antigos.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CryoPackTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var work: File

    @Before
    fun setUp() {
        work = System.getProperty("cryo.jreDir")?.let { File(it).apply { mkdirs() } } ?: Files.createTempDirectory("pack").toFile()
        PathManager.DIR_MULTIRT = File(work, "runtimes").apply { mkdirs() }
        PathManager.DIR_COMPONENTS = File(work, "components").apply { mkdirs() }
        PathManager.DIR_NATIVE_LIB = File(work, "lib").apply { mkdirs() }.absolutePath
        File(PathManager.DIR_NATIVE_LIB, "libawt_xawt.so").writeText("x")
        ZLApplication.DEVICE_ARCHITECTURE = Architecture.ARCH_ARM64
    }

    @Test
    fun installsEverythingAtOnce() {
        val jres = Jre.entries.map { UnpackJreTask(context, it) }; val lwjgl = listOf(Components.LWJGL333, Components.LWJGL341).map { UnpackComponentsTask(context, it) }
        assertTrue(jres.none { it.isCheckFailed() }); assertTrue(jres.all { it.checkState() == InstallableItem.State.NOT_STARTED })
        assertTrue(lwjgl.all { it.checkState() == InstallableItem.State.NOT_STARTED })
        val t = System.nanoTime()
        runBlocking { (jres + lwjgl).map { async(Dispatchers.IO) { it.run() } }.awaitAll() }
        println("PACK instalou em %.1f s".format((System.nanoTime() - t) / 1e9))
        assertTrue(jres.all { it.checkState() == InstallableItem.State.FINISHED && it.progress.value == 1f }); assertTrue(lwjgl.all { it.checkState() == InstallableItem.State.FINISHED })
        assertTrue(PathManager.DIR_MULTIRT.list()!!.none { it.startsWith(".") })
        assertEquals(listOf(8, 17, 21, 25), RuntimesManager.getRuntimes(forceLoad = true).map { it.javaVersion }.sorted())
        java.util.zip.ZipFile(File(PathManager.DIR_COMPONENTS, "lwjgl/3.4.1/lwjgl.jar")).use { z -> assertTrue(z.getEntry("org/lwjgl/system/Library.class") != null) }

        //apagou uma configuração e estragou outra: conserta só as duas
        val home = File(PathManager.DIR_MULTIRT, "Internal-21"); val a = File(home, "conf/security/java.security"); val b = File(home, "conf/net.properties")
        val before = a.readBytes(); val net = b.readBytes(); a.delete(); b.writeText("x"); val s = System.nanoTime()
        assertEquals(2, RuntimesManager.repairRuntimeConfig(context, "Internal-21"))
        println("PACK consertou em %.2f s".format((System.nanoTime() - s) / 1e9))
        assertTrue(before.contentEquals(a.readBytes())); assertTrue(net.contentEquals(b.readBytes())); assertEquals(0, RuntimesManager.repairRuntimeConfig(context, "Internal-21"))
        if (System.getProperty("cryo.jreDir") == null) work.deleteRecursively()
    }

    @Test
    fun refusesDamagedData() {
        val good = context.assets.open("app_runtime/lwjgl/jars.xz").use { it.readBytes() }; val out = File(work, "damaged")
        fun read(b: ByteArray) = CryoPack.read(b.inputStream(), mapOf("3.4.1" to CryoPack.Target(out)))
        val bad = good.copyOf(); for (i in 0 until 256) bad[bad.size / 2 + i] = (bad[bad.size / 2 + i].toInt() xor 0x5A).toByte()
        for (b in listOf(bad, good.copyOf(good.size / 3), "<html>404</html>".toByteArray())) try { read(b); fail("aceitou dados estragados") } catch (e: IOException) { println("PACK recusou: ${e.javaClass.simpleName} ${e.message}") }
        //um grupo que ninguém pediu não é gravado
        out.deleteRecursively(); assertEquals(0, CryoPack.read(good.inputStream(), emptyMap())); assertFalse(out.exists())
    }

    @Test
    fun oneExtractionServesEveryone() {
        val shared = SharedExtraction(); var runs = 0; val seen = java.util.Collections.synchronizedMap(HashMap<String, Float>())
        runBlocking {
            listOf("a", "b", "c").map { g ->
                async(Dispatchers.IO) { shared.take(g, { setOf("a", "b", "c") }, { true }, { seen[g] = it }) { all, report -> runs++; kotlinx.coroutines.delay(100); all.forEach { report(it, 1f) } } }
            }.awaitAll()
        }
        assertEquals(1, runs); assertEquals(mapOf("a" to 1f, "b" to 1f, "c" to 1f), seen.toMap())
        //deu errado: todos os que esperavam recebem o erro de uma vez, e a próxima tentativa começa do zero
        val failing = SharedExtraction(); var tries = 0
        runBlocking {
            val errors = listOf("a", "b").map { g -> async(Dispatchers.IO) { runCatching { failing.take(g, { setOf("a", "b") }, { true }, {}) { _, _ -> tries++; kotlinx.coroutines.delay(150); throw IOException("cheio") } }.exceptionOrNull() } }.awaitAll()
            assertEquals(listOf("cheio", "cheio"), errors.map { it?.message }); assertEquals(1, tries)
            failing.take("a", { emptySet() }, { true }, {}) { _, _ -> tries++ }; assertEquals(2, tries)
        }
    }
}
