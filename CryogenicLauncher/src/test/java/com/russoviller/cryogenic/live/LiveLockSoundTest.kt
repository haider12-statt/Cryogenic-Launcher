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

package com.russoviller.cryogenic.live

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** O som do vídeo da tela bloqueada: inteiro para quem assiste, silêncio no celular. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class LiveLockSoundTest {
    private val rate = 48_000; private val block = rate / 50
    private fun tone(from: Int, count: Int, sampleRate: Int, channels: Int, hz: Double = 440.0): ByteBuffer = ByteBuffer.allocateDirect(count * channels * 2).order(ByteOrder.nativeOrder()).apply {
        for (i in 0 until count) { val v = (sin(2 * PI * hz * (from + i) / sampleRate) * 10_000).toInt().toShort(); repeat(channels) { putShort(v) } }; flip()
    }
    /** toca [seconds] de um tom com o player [lead] na frente; devolve o que foi para a live (lado esquerdo) */
    private fun live(sound: LiveLockSound, seconds: Int, sampleRate: Int, channels: Int, lead: Double = 0.4, drift: Double = 0.0): ShortArray {
        val out = ShortArray(seconds * rate); val pcm = ShortArray(block * 2); var sent = 0; val chunk = sampleRate / 40
        sound.open()
        for (n in 0 until seconds * 50) {
            while (sent < (n / 50.0 * (1 + drift) + lead) * sampleRate) { sound.push(tone(sent, chunk, sampleRate, channels), false, channels, sampleRate); sent += chunk }
            if (n == 0) { assertFalse(sound.pull(pcm, block)); sound.play(true) }
            assertTrue("acabou em $n", sound.pull(pcm, block))
            for (f in 0 until block) { out[n * block + f] = pcm[f * 2]; assertEquals(pcm[f * 2], pcm[f * 2 + 1]) }
        }
        return out
    }
    /** quanto do som é o tom pedido (a altura dele) e o maior salto entre duas amostras */
    private fun check(s: ShortArray, what: String) {
        var a = 0.0; var b = 0.0; val part = s.copyOfRange(rate, 2 * rate)
        for (i in part.indices) { a += part[i] * sin(2 * PI * 440 * i / rate); b += part[i] * kotlin.math.cos(2 * PI * 440 * i / rate) }
        assertEquals(what, 10_000.0, 2 * kotlin.math.hypot(a, b) / part.size, 250.0)
        assertTrue("$what estalou", (rate / 10 until s.size).all { abs(s[it] - s[it - 1]) < 700 })
    }

    @Test fun theWholeSoundReachesTheLive() {
        for ((hz, ch) in listOf(48_000 to 2, 44_100 to 2, 48_000 to 1, 22_050 to 1)) check(live(LiveLockSound(rate), 5, hz, ch), "$hz Hz $ch")
    }

    @Test fun differentClocksNeverCutTheSound() {
        for (drift in listOf(-0.0004, 0.0004)) { val sound = LiveLockSound(rate); check(live(sound, 180, 48_000, 2, drift = drift), "relógio $drift"); assertTrue("sobrou ${sound.kept}", sound.kept in rate / 5..rate * 7 / 10) }
    }

    @Test fun aStallNeverLeavesTheSoundAheadOfThePicture() {
        val sound = LiveLockSound(rate); val pcm = ShortArray(block * 2); var sent = 0; sound.open(); val kept = ArrayList<Int>()
        //o celular engasgou 0,8 s no segundo 3 (o vídeo e o som param juntos) e a live ficou sem ler 0,6 s no segundo 8
        for (n in 0 until 700) {
            val film = if (n < 150) n else if (n < 190) 150 else n - 40
            while (sent < (film / 50.0 + 0.4) * rate) { sound.push(tone(sent, 480, rate, 2), false, 2, rate); sent += 480 }
            sound.play(true); if (n !in 400 until 430) sound.pull(pcm, block); kept += sound.kept
        }
        for (n in listOf(140, 380, 690)) assertTrue("$n: ${kept[n]}", kept[n] in (rate * 0.33).toInt()..(rate * 0.47).toInt())
        assertTrue(pcm.any { abs(it.toInt()) > 9_000 })
    }

    @Test fun volumePauseAndTheEnd() {
        val sound = LiveLockSound(rate); val pcm = ShortArray(block * 2); sound.open(); sound.push(tone(0, rate, rate, 2), false, 2, rate); sound.play(true)
        repeat(5) { sound.pull(pcm, block) }; assertTrue(pcm.any { abs(it.toInt()) > 9_000 })
        sound.volume = 0f; repeat(2) { sound.pull(pcm, block) }; assertTrue(pcm.all { it.toInt() == 0 }); sound.volume = 1f
        //parou um instante: o som guardado espera
        sound.play(false); sound.pull(pcm, block); val kept = sound.kept; assertFalse(sound.pull(pcm, block)); assertEquals(kept, sound.kept); sound.play(true); assertTrue(sound.pull(pcm, block))
        //a tela abriu: some aos poucos e não volta mais
        sound.close(); assertTrue(sound.pull(pcm, block)); assertEquals(0, pcm.last().toInt()); assertFalse(sound.pull(pcm, block)); assertEquals(0, sound.kept)
        sound.push(tone(0, 100, rate, 2), false, 2, rate); sound.play(true); assertFalse(sound.pull(pcm, block))
    }

    @Test fun thePhoneOnlyGetsSilence() {
        for (float in listOf(false, true)) {
            val sound = LiveLockSound(rate); sound.open(); val tap = LiveLockSound.Tap(sound)
            tap.configure(AudioProcessor.AudioFormat(rate, 2, if (float) C.ENCODING_PCM_FLOAT else C.ENCODING_PCM_16BIT)); tap.flush(AudioProcessor.StreamMetadata.DEFAULT); assertTrue(tap.isActive)
            val input = if (!float) tone(0, 1_001, rate, 2) else ByteBuffer.allocateDirect(1_001 * 8).order(ByteOrder.nativeOrder()).apply { repeat(2_002) { putFloat(0.3f) }; flip() }
            val bytes = input.remaining(); tap.queueInput(input); val out = tap.output
            assertEquals(0, input.remaining()); assertEquals(bytes, out.remaining()); while (out.hasRemaining()) assertEquals(0, out.get().toInt())
            assertTrue("${sound.kept}", sound.kept in 1_000..1_002); sound.play(true); val pcm = ShortArray(1_600); sound.pull(pcm, 800); assertTrue(pcm.any { abs(it.toInt()) > 9_000 })
        }
    }

    @Test fun olderPhonesMixItWithTheMicrophone() {
        val sound = LiveLockSound(rate); val mix = LiveLockSound.OverMic(sound); val voice = ByteArray(block * 4) { if (it % 2 == 0) 100 else 0 }
        assertArrayEquals(voice.copyOf(), mix.process(voice.copyOf()))
        sound.open(); sound.push(ByteBuffer.allocateDirect(rate * 4).order(ByteOrder.nativeOrder()).apply { repeat(rate * 2) { putShort(1_000) }; flip() }, false, 2, rate); sound.play(true)
        repeat(2) { mix.process(voice.copyOf()) }; val out = mix.process(voice.copyOf()); assertEquals(1_100, (out[400].toInt() and 0xFF) or (out[401].toInt() shl 8))
    }
}
