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

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer

/**
 * O volume de um vídeo ou de uma música aplicado no próprio som, antes de ele ir para o Android.
 *
 * Quem grava o som dos apps (a live do Launcher e os gravadores de tela) recebe ele como saiu do player, sem o volume do player: o
 * wallpaper em 0%, na sala da Hyoka, saía inteiro na live. Assim o que é gravado é o mesmo que a pessoa ouve.
 */
@OptIn(UnstableApi::class)
internal class SoundGain : BaseAudioProcessor() {
    /** De 0 a 1. Pode mudar a qualquer momento, em qualquer thread. */
    @Volatile var level = 1f
    private var now = Float.NaN

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val out = replaceOutputBuffer(inputBuffer.remaining())
        val to = level.coerceIn(0f, 1f)
        var gain = if (now.isNaN()) to else now
        if (gain == 1f && to == 1f) out.put(inputBuffer) else {
            val format = inputAudioFormat
            val float = format.encoding == C.ENCODING_PCM_FLOAT
            //chega no volume novo em 20 ms: sem estalo
            val step = 1f / (format.sampleRate * 0.02f)
            var channel = 0
            while (inputBuffer.remaining() >= (if (float) 4 else 2)) {
                if (float) out.putFloat(inputBuffer.float * gain) else out.putShort((inputBuffer.short * gain).toInt().toShort())
                if (++channel < format.channelCount) continue
                channel = 0
                if (gain != to) gain = if (gain < to) minOf(to, gain + step) else maxOf(to, gain - step)
            }
            inputBuffer.position(inputBuffer.limit())
        }
        now = gain
        out.flip()
    }

    override fun onReset() { now = Float.NaN }
}

/** Saída de som com o volume aplicado por [gain]. */
@OptIn(UnstableApi::class)
internal fun gainSink(context: Context, gain: SoundGain, floatOutput: Boolean = false, trackParams: Boolean = false): AudioSink =
    DefaultAudioSink.Builder(context)
        .setEnableFloatOutput(floatOutput)
        .setEnableAudioOutputPlaybackParameters(trackParams)
        .setAudioProcessors(arrayOf(gain))
        .build()

/** Os decodificadores do vídeo, com o som passando por [gain]. */
@OptIn(UnstableApi::class)
internal class GainRenderersFactory(context: Context, private val gain: SoundGain) : DefaultRenderersFactory(context) {
    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
        gainSink(context, gain, enableFloatOutput, enableAudioTrackPlaybackParams)
}
