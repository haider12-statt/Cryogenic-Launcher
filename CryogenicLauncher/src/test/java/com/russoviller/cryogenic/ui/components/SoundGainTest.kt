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

package com.russoviller.cryogenic.ui.components

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** O volume dos wallpapers vale no próprio som: é ele que a live grava. */
class SoundGainTest {
    private fun ready(gain: SoundGain, encoding: Int = C.ENCODING_PCM_16BIT, channels: Int = 2) = gain.apply { configure(AudioProcessor.AudioFormat(48_000, channels, encoding)); flush() }
    private fun play(gain: SoundGain, frames: Int, value: Short = 10_000): List<Short> {
        val data = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder()); repeat(frames * 2) { data.putShort(value) }; data.flip()
        gain.queueInput(data); assertEquals(0, data.remaining()); val out = gain.output; return List(out.remaining() / 2) { out.short }
    }

    @Test fun zeroIsSilence() { val g = ready(SoundGain().apply { level = 0f }); assertTrue(play(g, 500).all { it == 0.toShort() }) }

    @Test fun halfIsHalf() { val g = ready(SoundGain().apply { level = 0.5f }); assertTrue(play(g, 500).all { it == 5_000.toShort() }) }

    @Test fun fullIsUntouched() { val g = ready(SoundGain()); assertTrue(play(g, 500).all { it == 10_000.toShort() }) }

    @Test fun changesWithoutClicks() {
        val g = ready(SoundGain()); play(g, 100); g.level = 0f
        val fade = play(g, 2_000)
        //os dois canais descem juntos, aos poucos, e em 20 ms já é silêncio
        assertTrue(fade[0] > 9_900); for (i in 2 until fade.size step 2) { assertEquals(fade[i], fade[i + 1]); assertTrue(fade[i] <= fade[i - 2]); assertTrue(fade[i - 2] - fade[i] <= 12) }
        assertEquals(0.toShort(), fade[2 * 965]); assertTrue(play(g, 100).all { it == 0.toShort() })
        g.level = 1f; assertEquals(10_000.toShort(), play(g, 2_000).last())
    }

    @Test fun floats() {
        val g = ready(SoundGain().apply { level = 0.25f }, C.ENCODING_PCM_FLOAT, 1); val data = ByteBuffer.allocateDirect(400).order(ByteOrder.nativeOrder()); repeat(100) { data.putFloat(0.8f) }; data.flip()
        g.queueInput(data); val out = g.output; assertEquals(400, out.remaining()); while (out.hasRemaining()) assertEquals(0.2f, out.float, 0.0001f)
    }
}
