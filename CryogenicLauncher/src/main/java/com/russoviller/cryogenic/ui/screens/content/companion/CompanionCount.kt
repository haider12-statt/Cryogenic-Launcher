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

package com.russoviller.cryogenic.ui.screens.content.companion

/**
 * Estica ou encolhe o tempo da animação de contar para cada dedo subir na hora em que a voz fala o número dele.
 * [real] = quando cada batida precisa acontecer; [clip] = quando ela acontece na animação. Entre uma e outra a velocidade muda
 * macio (nunca volta nem dá tranco) e fora delas o tempo corre normal.
 */
internal class BeatWarp(private val real: FloatArray, private val clip: FloatArray) {
    private val n = real.size
    private val slope = FloatArray(n)
    init {
        val d = FloatArray(n - 1) { (clip[it + 1] - clip[it]) / (real[it + 1] - real[it]).coerceAtLeast(0.05f) }
        slope[0] = 1f; slope[n - 1] = 1f
        for (i in 1 until n - 1) slope[i] = if (d[i - 1] <= 0f || d[i] <= 0f) 0f else 2f * d[i - 1] * d[i] / (d[i - 1] + d[i])
        //com inclinação até 3x a do trecho a curva nunca anda para trás
        for (i in 0 until n) { if (i > 0) slope[i] = minOf(slope[i], 3f * d[i - 1]); if (i < n - 1) slope[i] = minOf(slope[i], 3f * d[i]) }
    }

    /** o tempo da animação no instante [t] */
    fun at(t: Float): Float {
        if (t <= real[0]) return clip[0] + (t - real[0])
        if (t >= real[n - 1]) return clip[n - 1] + (t - real[n - 1])
        var i = 0; while (t > real[i + 1]) i++
        val h = real[i + 1] - real[i]; val u = (t - real[i]) / h; val u2 = u * u; val u3 = u2 * u
        return (2 * u3 - 3 * u2 + 1) * clip[i] + (u3 - 2 * u2 + u) * h * slope[i] + (-2 * u3 + 3 * u2) * clip[i + 1] + (u3 - u2) * h * slope[i + 1]
    }

    companion object {
        /** quando cada dedo sobe no clip "count" (as batidas CB do clips.py) */
        val BEATS = floatArrayOf(1.20f, 2.00f, 2.92f)
        /** da ordem de falar até o som sair de verdade */
        const val SOUND = 0.07f

        /** [voice] = segundo de cada número no áudio (null = sem voz: a animação corre no tempo dela). */
        fun of(voice: FloatArray?): BeatWarp? {
            if (voice == null || voice.size < 3) return null
            val b = BEATS; val r = FloatArray(5); val c = FloatArray(5)
            r[1] = b[0]; r[2] = r[1] + (voice[1] - voice[0]).coerceIn(0.45f, 1.6f); r[3] = r[2] + (voice[2] - voice[1]).coerceIn(0.45f, 1.8f)
            for (k in 0..2) c[k + 1] = b[k]
            r[0] = b[0] - 0.5f; c[0] = b[0] - 0.5f; r[4] = r[3] + 0.6f; c[4] = b[2] + 0.6f
            return BeatWarp(r, c)
        }
    }
    /** quando a batida [k] (0..2) acontece de verdade */
    fun beat(k: Int) = real[k + 1]
}
