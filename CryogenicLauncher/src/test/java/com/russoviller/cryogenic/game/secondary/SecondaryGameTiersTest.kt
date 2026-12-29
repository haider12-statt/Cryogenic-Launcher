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

package com.russoviller.cryogenic.game.secondary

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SecondaryGameTiersTest {
    private fun gib(v: Double) = (v * 1024 * 1024 * 1024).toLong()

    @Test
    fun ramClassesFromReportedMemory() {
        //valores típicos que o Android informa (memória total menos a reservada pelo sistema)
        assertEquals(4, SecondaryGame.deviceRamClassGb(gib(3.6)))
        assertEquals(6, SecondaryGame.deviceRamClassGb(gib(5.5)))
        assertEquals(8, SecondaryGame.deviceRamClassGb(gib(7.4)))
        assertEquals(12, SecondaryGame.deviceRamClassGb(gib(11.2)))
        assertEquals(16, SecondaryGame.deviceRamClassGb(gib(15.0)))
        assertEquals(24, SecondaryGame.deviceRamClassGb(gib(22.8)))
    }

    @Test
    fun onlyTwelveGbOrMore() {
        assertFalse(SecondaryGame.isSupported(gib(5.5)))
        assertFalse(SecondaryGame.isSupported(gib(7.4)))
        assertFalse(SecondaryGame.isSupported(gib(3.6)))
        assertTrue(SecondaryGame.isSupported(gib(11.2)))
        assertTrue(SecondaryGame.isSupported(gib(15.0)))
    }

    @Test
    fun ramLimits() {
        assertEquals(1500, SecondaryGame.maxRamMb(gib(11.2)))
        assertEquals(2048, SecondaryGame.maxRamMb(gib(15.0)))
        assertEquals(3500, SecondaryGame.maxRamMb(gib(22.8)))
        assertEquals(1250, SecondaryGame.clampRam(SecondaryGame.RAM_DEFAULT, gib(11.2)))
        assertEquals(1024, SecondaryGame.clampRam(500, gib(11.2)))
        assertEquals(1500, SecondaryGame.clampRam(3000, gib(11.2)))
        assertEquals(2048, SecondaryGame.clampRam(3000, gib(15.0)))
    }
}
