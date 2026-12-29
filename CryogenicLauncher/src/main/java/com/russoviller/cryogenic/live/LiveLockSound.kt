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

import android.content.Context
import android.os.Process
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.pedro.encoder.Frame
import com.pedro.encoder.input.audio.CustomAudioEffect
import com.pedro.encoder.input.audio.GetMicrophoneData
import com.pedro.encoder.input.sources.audio.AudioSource
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * O som do vídeo da tela bloqueada, que vai direto do player para a live: só quem assiste ouve, o celular fica em silêncio.
 *
 * O player entrega o som um pouco antes da hora (é o que ele deixa guardado para tocar). Essa folga fica guardada aqui também, e a live só
 * começa a tirar quando o vídeo começa a andar: som e imagem saem juntos. O tempo da live e o do player são relógios diferentes; quando a
 * folga muda, a leitura anda um tiquinho mais rápido ou mais devagar, sem cortar nada.
 */
internal class LiveLockSound(private val rate: Int) {
    /** de 0 a 1 (o volume do som interno da live) */
    @Volatile var volume = 1f

    //estéreo: esquerda e direita uma do lado da outra
    private val room = rate * SECONDS
    private var data = ShortArray(0)
    private var head = 0
    private var size = 0
    private var playing = false
    private var ending = false
    /** acabou o que estava guardado: espera a folga voltar, para o som não sair antes da imagem */
    private var waiting = false
    private var gain = 0f
    /** folga média, a que tem que ser mantida e há quantas amostras ela está sendo medida */
    private var level = 0f
    private var goal = -1f
    private var measured = 0
    private val last = FloatArray(2)
    private var at = 0.0
    private var from = 0

    /** Outro vídeo vai começar: o som do anterior vai embora. */
    @Synchronized fun open() { head = 0; size = 0; gain = 0f; playing = false; ending = false; waiting = false; goal = -1f; measured = 0; level = 0f; at = 0.0; from = 0; last.fill(0f); if (data.isEmpty()) data = ShortArray(room * 2) }
    /** O vídeo está andando ou parou um instante: o que está guardado espera junto. */
    @Synchronized fun play(on: Boolean) { playing = on && !ending }
    /** A tela foi aberta: o som some aos poucos. */
    @Synchronized fun close() { playing = false; ending = true }
    /** Quanto som está guardado (amostras). */
    val kept: Int @Synchronized get() = size

    /** O som que o player acabou de decodificar. */
    @Synchronized fun push(pcm: ByteBuffer, float: Boolean, channels: Int, sampleRate: Int) {
        if (channels <= 0 || sampleRate <= 0 || ending || data.isEmpty()) return
        if (sampleRate != from) { from = sampleRate; at = 0.0 }
        val step = sampleRate.toDouble() / rate; val wide = if (float) 4 else 2
        while (pcm.remaining() >= wide * channels) {
            var l = 0f; var r = 0f
            for (c in 0 until channels) {
                val v = if (float) pcm.float * 32767f else pcm.short.toFloat()
                when {
                    channels == 1 -> { l = v; r = v }
                    c == 0 -> l += v
                    c == 1 -> r += v
                    //5.1: o do meio (a voz) vai para os dois lados, o grave fica de fora
                    c == 2 -> { l += v * 0.7f; r += v * 0.7f }
                    c == 3 && channels >= 6 -> Unit
                    c % 2 == 0 -> l += v * 0.5f
                    else -> r += v * 0.5f
                }
            }
            //as amostras da live que caem entre a de antes e esta
            while (at < 1.0) { val k = at.toFloat(); put(last[0] + (l - last[0]) * k, last[1] + (r - last[1]) * k); at += step }
            at -= 1.0
            last[0] = l; last[1] = r
        }
    }
    private fun put(l: Float, r: Float) {
        //ninguém está tirando: a mais antiga sai
        if (size == room) { head = (head + 1) % room; size-- }
        val i = (head + size) % room * 2
        data[i] = l.toInt().coerceIn(-32768, 32767).toShort(); data[i + 1] = r.toInt().coerceIn(-32768, 32767).toShort(); size++
    }

    /** Tira [frames] amostras (estéreo) para a live; false = silêncio. */
    @Synchronized fun pull(out: ShortArray, frames: Int): Boolean {
        val loud = if (playing) volume.coerceIn(0f, 1f) else 0f
        if (size == 0 || (!playing && gain == 0f)) { if (ending) { size = 0; data = ShortArray(0) }; gain = 0f; waiting = waiting || (playing && level > 0f); return false }
        val keep = if (goal > 0f) goal.toInt() else rate / 4
        if (waiting) { if (size < keep) return false; waiting = false; level = size.toFloat() }
        //a live ficou parada um tempo: o que passou da hora vai embora
        if (goal > 0f && size > keep + rate / 4) { head = (head + size - keep) % room; size = keep; level = goal; gain = 0f }
        level = if (measured == 0) size.toFloat() else level + (size - level) * (frames / (rate * 1.5f)).coerceAtMost(1f)
        if (goal < 0f) { measured += frames; if (measured > rate) goal = level }
        val off = if (goal < 0f) 0f else level - goal; val bend = rate * 0.03f
        val want = (if (off > bend) frames + 1 else if (off < -bend) frames - 1 else frames).coerceAtMost(size)
        val dry = want < frames - 1; val ramp = 1f / (rate * 0.012f)
        for (f in 0 until frames) {
            val p = if (want == frames || dry) f.toFloat() else f * (want - 1f) / (frames - 1f).coerceAtLeast(1f)
            val i = p.toInt()
            if (i >= want) { out[f * 2] = 0; out[f * 2 + 1] = 0; continue }
            val k = p - i; val a = (head + i) % room * 2; val b = (head + minOf(i + 1, want - 1)) % room * 2
            //acabando: some aos poucos em vez de estalar
            val to = if (dry && want - f < 480) 0f else loud
            gain = if (gain < to) minOf(to, gain + ramp) else maxOf(to, gain - ramp)
            for (c in 0..1) out[f * 2 + c] = ((data[a + c] + (data[b + c] - data[a + c]) * k) * gain).toInt().toShort()
        }
        head = (head + want) % room; size -= want
        if (dry) { gain = 0f; waiting = true }
        return true
    }

    /** O player manda o som para cá, e para o celular vai silêncio: ele continua contando o tempo do vídeo. */
    @OptIn(UnstableApi::class)
    internal class Tap(private val sound: LiveLockSound) : BaseAudioProcessor() {
        override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
            if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
            return inputAudioFormat
        }
        override fun queueInput(inputBuffer: ByteBuffer) {
            val n = inputBuffer.remaining(); if (n == 0) return
            sound.push(inputBuffer.duplicate().order(ByteOrder.nativeOrder()), inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
            inputBuffer.position(inputBuffer.limit())
            val quiet = replaceOutputBuffer(n)
            while (quiet.position() + 8 <= n) quiet.putLong(0L)
            while (quiet.position() < n) quiet.put(0)
            quiet.flip()
        }
    }

    /** Os decodificadores do vídeo da tela bloqueada. */
    @OptIn(UnstableApi::class)
    internal class Renderers(context: Context, private val sound: LiveLockSound) : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
            DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(Tap(sound))).build()
    }

    /** Android 8 e 9, onde a live só tem o microfone: o som do vídeo entra junto com a voz. */
    internal class OverMic(private val sound: LiveLockSound) : CustomAudioEffect() {
        private var mine = ShortArray(0)
        override fun process(pcm: ByteArray): ByteArray {
            val frames = pcm.size / 4; if (mine.size < frames * 2) mine = ShortArray(frames * 2)
            if (!sound.pull(mine, frames)) return pcm
            for (i in 0 until frames * 2) {
                val v = CryoLiveAudioSource.softClip(((pcm[i * 2].toInt() and 0xFF) or (pcm[i * 2 + 1].toInt() shl 8)) + mine[i].toFloat())
                pcm[i * 2] = v.toByte(); pcm[i * 2 + 1] = (v shr 8).toByte()
            }
            return pcm
        }
    }

    /** Android 8 e 9 sem microfone: a live é muda, a não ser pelo vídeo da tela bloqueada. */
    internal class Alone(private val sound: LiveLockSound) : AudioSource() {
        @Volatile private var running = false
        private var thread: Thread? = null
        override fun create(sampleRate: Int, isStereo: Boolean, echoCanceler: Boolean, noiseSuppressor: Boolean) = true
        override fun start(getMicrophoneData: GetMicrophoneData) {
            if (running) return
            running = true
            thread = Thread({
                runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }
                val frames = sampleRate / 50; val pcm = ShortArray(frames * 2); val channels = if (isStereo) 2 else 1; val clock = SampleClock(sampleRate); var next = System.nanoTime()
                while (running) {
                    val out = ByteArray(frames * channels * 2)
                    if (sound.pull(pcm, frames)) for (i in 0 until frames * channels) { val v = pcm[if (channels == 2) i else i * 2].toInt(); out[i * 2] = v.toByte(); out[i * 2 + 1] = (v shr 8).toByte() }
                    runCatching { getMicrophoneData.inputPCMData(Frame(out, 0, out.size, clock.next(frames))) }
                    next += 20_000_000L; val rest = next - System.nanoTime()
                    if (rest > 0) Thread.sleep(rest / 1_000_000, (rest % 1_000_000).toInt()) else next = System.nanoTime()
                }
            }, "CryoLiveQuiet").apply { start() }
        }
        override fun stop() { running = false; runCatching { thread?.join(300) }; thread = null }
        override fun isRunning() = running
        override fun release() { stop() }
    }

    private companion object { const val SECONDS = 4 }
}
