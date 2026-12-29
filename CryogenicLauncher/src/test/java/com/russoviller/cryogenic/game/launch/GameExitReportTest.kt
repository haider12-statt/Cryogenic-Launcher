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

package com.russoviller.cryogenic.game.launch

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.russoviller.cryogenic.path.PathManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowActivityManager
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class GameExitReportTest {
    private lateinit var app: Application
    private lateinit var log: File

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        PathManager.DIR_LAUNCHER_LOGS = Files.createTempDirectory("logs").toFile()
        log = File(Files.createTempDirectory("game").toFile(), "latest_game.log").apply { writeText("[game] loaded\n") }
    }

    private fun exit(reason: Int, ts: Long, process: String = app.packageName + ":game") {
        val am = app.getSystemService(ActivityManager::class.java)
        shadowOf(am).addApplicationExitInfo(
            ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder()
                .setProcessName(process).setReason(reason).setTimestamp(ts).setPss(3_000_000).setRss(3_500_000)
                .setDescription("lmkd").build()
        )
    }

    @Test
    fun lowMemoryIsReportedOnceAndWrittenToTheLog() {
        GameExitReport.markSessionStart(app, log)
        exit(ApplicationExitInfo.REASON_LOW_MEMORY, System.currentTimeMillis() + 5_000)
        val r = GameExitReport.check(app)
        assertEquals(GameExitReport.Kind.LOW_MEMORY, r?.kind)
        assertEquals(log.absolutePath, r?.logPath)
        val text = log.readText()
        assertTrue(text, text.contains("Reason: LOW_MEMORY") && text.contains("PSS 2929 MB"))
        assertTrue(File(PathManager.DIR_LAUNCHER_LOGS, "last_game_exit.log").readText().contains("LOW_MEMORY"))
        //uma vez só
        assertNull(GameExitReport.check(app))
    }

    @Test
    fun normalExitAndOldExitsAreIgnored() {
        exit(ApplicationExitInfo.REASON_LOW_MEMORY, 1_000) //de uma partida antiga
        GameExitReport.markSessionStart(app, log)
        exit(ApplicationExitInfo.REASON_EXIT_SELF, System.currentTimeMillis() + 5_000)
        assertNull(GameExitReport.check(app))
        assertFalse(log.readText().contains("Cryogenic Launcher"))
    }

    @Test
    fun nativeCrashIsReported() {
        GameExitReport.markSessionStart(app, log)
        exit(ApplicationExitInfo.REASON_CRASH_NATIVE, System.currentTimeMillis() + 5_000)
        assertEquals(GameExitReport.Kind.NATIVE_CRASH, GameExitReport.check(app)?.kind)
        assertTrue(log.readText().contains("native crash"))
    }

    @Test
    fun launcherKillAndRecentsSwipeAreNotCrashes() {
        for (reason in listOf(ApplicationExitInfo.REASON_SIGNALED, ApplicationExitInfo.REASON_OTHER, ApplicationExitInfo.REASON_CRASH)) {
            GameExitReport.markSessionStart(app, log)
            exit(reason, System.currentTimeMillis() + 5_000)
            assertNull("reason $reason", GameExitReport.check(app))
        }
        assertFalse(log.readText().contains("Cryogenic Launcher"))
    }
}
