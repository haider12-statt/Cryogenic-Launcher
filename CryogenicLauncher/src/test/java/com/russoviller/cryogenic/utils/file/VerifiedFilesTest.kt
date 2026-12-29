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

package com.russoviller.cryogenic.utils.file

import android.app.Application
import com.russoviller.cryogenic.game.launch.FileWarmUp
import com.russoviller.cryogenic.game.launch.Launcher
import com.russoviller.cryogenic.game.version.download.DownloadTask
import com.russoviller.cryogenic.ui.preview.ShadowMMKV
import org.apache.commons.codec.digest.DigestUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.random.Random

/** Abrir o jogo sem reler o que já foi conferido, mas sem deixar passar um arquivo trocado ou estragado. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class VerifiedFilesTest {
    @get:Rule val tmp = TemporaryFolder()
    private val now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun made(name: String, size: Int) = tmp.newFile(name).apply { writeBytes(Random(size).nextBytes(size)); setLastModified(1_700_000_000_000L) }

    @Test
    fun theHashIsTheSameAsBefore() {
        for (n in listOf(0, 1, 4095, 4096, 4097, 262_144, 1_000_003)) { val f = made("h$n", n); assertTrue(compareSHA1(f, f.inputStream().use { DigestUtils.sha1Hex(it) })); assertFalse(compareSHA1(f, "0".repeat(40))) }
    }

    @Test
    fun onlyUntouchedFilesAreSkipped() {
        val list = File(tmp.root, "list"); val f = made("a.jar", 5000); val hash = f.inputStream().use { DigestUtils.sha1Hex(it) }
        VerifiedFiles { list }.apply { load(now); assertFalse(known(f, hash)); remember(f, hash); save() }
        //outra abertura (outro processo) reconhece
        val v = VerifiedFiles { list }; v.load(now + day); assertTrue(v.known(f, hash)); assertEquals(hash, v.noteOf(f))
        //a versão passou a pedir outro arquivo
        assertFalse(v.known(f, "1".repeat(40)))
        //mesmo tamanho, outra data; outro tamanho, mesma data; apagado
        f.setLastModified(1_700_000_005_000L); assertFalse(v.known(f, hash)); f.setLastModified(1_700_000_000_000L); assertTrue(v.known(f, hash))
        f.appendBytes(byteArrayOf(1)); f.setLastModified(1_700_000_000_000L); assertFalse(v.known(f, hash))
        f.delete(); assertFalse(v.known(f, hash)); assertEquals(null, v.noteOf(f))
    }

    @Test
    fun everythingIsCheckedAgainAfterAWeekOrACrash() {
        val list = File(tmp.root, "list"); val f = made("a.jar", 64)
        fun fresh(at: Long) = VerifiedFiles { list }.apply { load(at) }
        fresh(now).apply { remember(f, "x"); save() }
        //usar todo dia não empurra o prazo
        fresh(now + 5 * day).apply { assertTrue(known(f, "x")); remember(f, "x"); save() }
        assertTrue(fresh(now + 6 * day).known(f, "x")); assertFalse(fresh(now + 8 * day).known(f, "x"))
        //relógio do celular voltou
        assertFalse(fresh(now - day).known(f, "x"))
        fresh(now).forget(); assertFalse(list.exists()); assertFalse(fresh(now).known(f, "x"))
        //lista cortada no meio
        fresh(now).apply { remember(f, "x"); save() }; list.writeBytes(list.readBytes().copyOf(30)); assertFalse(fresh(now).known(f, "x"))
    }

    @Test
    fun aDamagedFileIsNeverRemembered() {
        val v = VerifiedFiles { File(tmp.root, "list") }.apply { load(now) }; val f = made("a.jar", 9000); val hash = f.inputStream().use { DigestUtils.sha1Hex(it) }
        fun task() = DownloadTask(urls = listOf("https://example.invalid/a.jar"), verifyIntegrity = true, targetFile = f, sha1 = hash)
        assertTrue(task().existingFileValid(v)); assertTrue(v.known(f, hash))
        f.writeBytes(ByteArray(9000)); assertFalse(task().existingFileValid(v)); assertFalse(v.known(f, hash))
    }

    @Test
    fun readingAheadRespectsTheMemory() {
        val mb = 1024L * 1024
        assertEquals(0L, FileWarmUp.budget(8000 * mb, low = true)); assertEquals(0L, FileWarmUp.budget(500 * mb, low = false))
        assertEquals(200 * mb, FileWarmUp.budget(800 * mb, low = false)); assertEquals(384 * mb, FileWarmUp.budget(6000 * mb, low = false))
        val a = made("a", 10); val b = made("b", 100); val c = made("c", 20)
        assertEquals(listOf(a, c), FileWarmUp.pick(listOf(a, a, b, c, File(tmp.root, "none")), 40))
        assertEquals(5120, Launcher.startingHeap(5120, modest = false)); assertEquals(1024, Launcher.startingHeap(2048, modest = true)); assertEquals(512, Launcher.startingHeap(700, modest = true)); assertEquals(400, Launcher.startingHeap(400, modest = true))
    }
}
