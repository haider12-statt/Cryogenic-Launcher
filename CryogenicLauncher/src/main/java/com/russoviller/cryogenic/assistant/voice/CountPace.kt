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

package com.russoviller.cryogenic.assistant.voice

import kotlin.math.sqrt

/**
 * "1, 2, e 3!" no ritmo da animação: acha onde começa cada número no áudio e abre silêncio entre eles, para cada dedo subir junto
 * com o número dele. Se os números saírem grudados demais para separar, o áudio fica como veio e quem se ajusta é a animação.
 */
internal object CountPace {
    /** [at] = segundo em que cada número começa no áudio. */
    class Paced(val audio: FloatArray, val rate: Int, val at: FloatArray)

    private const val STEP = 0.01f

    /** [gap] = quanto depois do primeiro número vêm o segundo e o terceiro. null = não deu para achar os três. */
    fun pace(chunks: List<Pair<FloatArray, Int>>, gap: FloatArray): Paced? {
        val rate = chunks.firstOrNull()?.second ?: return null
        if (rate <= 0 || chunks.any { it.second != rate }) return null
        val hop = (rate * STEP).toInt()
        val parts: List<FloatArray>
        if (chunks.size == 3) parts = chunks.map { trim(it.first, hop) ?: return null }
        else {
            val x = trim(chunks.fold(FloatArray(0)) { a, c -> a + c.first }, hop) ?: return null
            val l = level(x, hop); val n = l.size; if (n < 60) return null
            //os três pontos mais baixos: um|dois|e|três
            val low = (12 until n - 18).filter { l[it] <= l[it - 1] && l[it] <= l[it + 1] }.sortedBy { l[it] }.take(26).sorted()
            var best = Float.MAX_VALUE; var c1 = -1; var c2 = -1
            for (i in low) for (j in low) { if (j - i < 18) continue; for (k in low) {
                if (k - j < 6 || k - j > 60) continue
                val s = l[i] + l[j] + l[k]; if (s < best) { best = s; c1 = i; c2 = j }
            } }
            if (c1 < 0) return null
            if (l[c1] > 0.34f || l[c2] > 0.34f) return Paced(x, rate, floatArrayOf(0f, c1 * STEP, third(l.copyOfRange(c2, n)) + c2 * STEP))
            parts = listOf(x.copyOfRange(0, c1 * hop), x.copyOfRange(c1 * hop, c2 * hop), x.copyOfRange(c2 * hop, x.size))
        }
        parts.forEach { fade(it, (rate * 0.012f).toInt()) }
        val first = floatArrayOf(onset(level(parts[0], hop)), onset(level(parts[1], hop)), third(level(parts[2], hop)))
        val from = IntArray(3); val at = FloatArray(3); at[0] = first[0]
        for (k in 1..2) {
            val want = ((first[0] + gap[k - 1] - first[k]) * rate).toInt()
            from[k] = maxOf(want, from[k - 1] + parts[k - 1].size + (rate * 0.03f).toInt()); at[k] = from[k] / rate.toFloat() + first[k]
        }
        val out = FloatArray(from[2] + parts[2].size)
        for (k in 0..2) parts[k].copyInto(out, from[k])
        return Paced(out, rate, at)
    }

    /** força do som por centésimo de segundo (0..1), um pouco alisada */
    private fun level(x: FloatArray, hop: Int): FloatArray {
        val r = FloatArray(x.size / hop) { i -> var s = 0f; for (k in i * hop until (i + 1) * hop) s += x[k] * x[k]; sqrt(s / hop) }
        val top = (r.maxOrNull() ?: 0f).coerceAtLeast(1e-5f)
        return FloatArray(r.size) { i -> var s = 0f; var c = 0; for (k in maxOf(0, i - 1)..minOf(r.size - 1, i + 1)) { s += r[k]; c++ }; s / c / top }
    }

    /** só a parte com voz, com uma sobrinha de cada lado */
    private fun trim(x: FloatArray, hop: Int): FloatArray? {
        val l = level(x, hop); val a = l.indexOfFirst { it > 0.08f }; val b = l.indexOfLast { it > 0.03f }
        return if (a < 0 || b - a < 8) null else x.copyOfRange(maxOf(0, a - 2) * hop, minOf(l.size, b + 6) * hop)
    }

    private fun onset(l: FloatArray): Float = l.indexOfFirst { it > 0.25f }.coerceAtLeast(0) * STEP

    /** O começo do "três": depois do "e" a língua fecha para o T e o som some um instante. */
    private fun third(l: FloatArray): Float {
        val s = l.indexOfFirst { it > 0.25f }.coerceAtLeast(0)
        val v = (s + 6..minOf(s + 50, l.size - 12)).minByOrNull { l[it] } ?: return (s + 20) * STEP
        if (l[v] > 0.5f) return (s + 20) * STEP
        return ((v until l.size).firstOrNull { l[it] > 0.25f } ?: (v + 3)) * STEP
    }

    private fun fade(x: FloatArray, n: Int) {
        val m = minOf(n, x.size / 4)
        for (i in 0 until m) { val g = (i + 1f) / (m + 1f); x[i] *= g; x[x.size - 1 - i] *= g }
    }
}
