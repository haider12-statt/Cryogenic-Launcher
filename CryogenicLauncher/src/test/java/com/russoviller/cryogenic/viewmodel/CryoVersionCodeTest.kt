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

package com.russoviller.cryogenic.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CryoVersionCodeTest {
    @Test
    fun order() {
        val p1 = cryoVersionCode("r1.8.3 - Part 1")!!
        val p2 = cryoVersionCode("r1.8.3 - Part 2")!!
        val hf = cryoVersionCode("r1.8.3 - Part 2 HF")!!
        val p3 = cryoVersionCode("r1.8.3 - Part 3")!!
        val next = cryoVersionCode("r1.8.4")!!
        assertTrue(p1 < p2 && p2 < hf && hf < p3 && p3 < next)
        assertEquals(hf, cryoVersionCode("CryogenicLauncher-r1.8.3-Part-2-HF-arm64-v8a.apk"))
        assertEquals(p2, cryoVersionCode("CryogenicLauncher-r1.8.3-Part-2-arm64-v8a-IS.apk"))
        assertEquals(cryoVersionCode("r1.8.3 - Part 3"), cryoVersionCode("r1.8.3-hf-part3")!! - 1)
    }
}
