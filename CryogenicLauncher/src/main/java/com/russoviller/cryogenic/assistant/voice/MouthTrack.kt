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

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Boca que acompanha a voz de verdade: para cada 10 ms do áudio diz o quanto ela abre (0..1) e o formato
 * (-1 = "u/o", bico; 0 = "a"; 1 = "i/e", esticada). A abertura vem da força da sílaba e o formato vem de onde
 * está a energia do som (os formantes das vogais). Tudo é calculado antes de tocar, então a curva sai macia
 * e sem atraso.
 */
class MouthTrack {
    private var open = FloatArray(0)
    private var form = FloatArray(0)
    @Volatile var frames = 0
        private set

    fun clear() { frames = 0; loud = 0f }
    /** fala chegando aos poucos: o volume e o timbre dela até agora, para os pedaços combinarem entre si */
    private var loud = 0f; private var bodyWas = 0f; private var brightWas = 0f

    /** Segundos de fala já analisados. */
    val seconds: Float get() = frames * STEP

    /** Boca no instante [sec] (interpola entre os quadros); [out] = abertura, formato. */
    fun at(sec: Float, out: FloatArray) {
        out[0] = 0f; out[1] = 0f
        val n = frames; val o = open; val f = form
        val p = sec / STEP
        if (n < 2 || p < 0f || p >= n - 1 || o.size < n || f.size < n) return
        val i = p.toInt(); val u = p - i
        out[0] = o[i] + (o[i + 1] - o[i]) * u
        out[1] = f[i] + (f[i + 1] - f[i]) * u
    }

    /** Junta mais um pedaço de fala no fim: uma frase inteira, ou ([part]) só o que chegou dela até agora. */
    fun append(x: FloatArray, rate: Int, part: Boolean = false) {
        if (x.isEmpty() || rate <= 0) return
        val n = if (part) (x.size / (rate * STEP) + 0.5f).toInt().coerceAtLeast(1) else (x.size / (rate * STEP)).toInt() + 1
        val low = band(x, rate, 260f, 640f, n)
        val mid = band(x, rate, 780f, 1650f, n)
        val high = band(x, rate, 2100f, 4300f, n)
        val amp = FloatArray(n) { sqrt(low[it] * low[it] + mid[it] * mid[it] + 0.7f * high[it] * high[it]) }
        val sorted = amp.copyOf().also { it.sort() }
        var peak = sorted[(n * 0.93f).toInt().coerceIn(0, n - 1)].coerceAtLeast(0.004f)
        val follows = part && loud > 0f
        if (follows) peak = maxOf(peak, loud * 0.94f)
        loud = if (part) peak else 0f
        val a = gauss(FloatArray(n) { (amp[it] / peak).coerceAtMost(1.4f) }, 1.5f)
        //formato das vogais: relação entre as faixas, comparada com o normal desta voz (cada voz tem um timbre)
        val bodyDb = gauss(FloatArray(n) { db(mid[it], low[it]) }, 1.5f)
        val brightDb = gauss(FloatArray(n) { db(high[it], mid[it]) }, 1.5f)
        var bodyMid = median(bodyDb, a); var brightMid = median(brightDb, a)
        if (follows) { bodyMid = bodyWas + (bodyMid - bodyWas) * 0.3f; brightMid = brightWas + (brightMid - brightWas) * 0.3f }
        bodyWas = bodyMid; brightWas = brightMid
        val o = FloatArray(n); val f = FloatArray(n)
        for (i in 0 until n) {
            //sílaba: compara com o ponto mais forte em volta, então a boca fecha um pouco entre uma e outra
            var around = 0f
            for (k in maxOf(0, i - 9)..minOf(n - 1, i + 9)) if (a[k] > around) around = a[k]
            val dip = smooth((a[i] / around.coerceAtLeast(1e-4f) - 0.22f) / 0.55f)
            val body = ((a[i] - 0.07f) / 0.80f).coerceIn(0f, 1f).pow(0.75f)
            val vowelA = smooth((bodyDb[i] - bodyMid) / 9f + 0.45f)
            //"i/e" tem agudo de sobra; "u/o" é quase só grave; "a" tem o meio forte (fica neutro e abre mais)
            val bright = (brightDb[i] - brightMid) / 9f
            val dark = (bodyMid - bodyDb[i]) / 8f
            val shape = if (bright > 0.12f) bright - 0.12f else -(dark + 0.15f).coerceAtLeast(0f) * smooth(0.6f - bright)
            //com som ela nunca fica de boca fechada: o "i" e o "u" são mais fracos, mas também abrem
            o[i] = maxOf(body * (0.38f + 0.62f * dip) * (0.70f + 0.30f * vowelA), 0.30f * smooth((a[i] - 0.08f) / 0.17f))
            f[i] = shape.coerceIn(-1f, 1f) * (1f - 0.5f * vowelA) * smooth(a[i] / 0.25f)
        }
        val os = gauss(o, 2.0f); val fs = gauss(f, 3.5f)
        val at = frames
        if (open.size < at + n) {
            val size = (at + n) * 2
            open = open.copyOf(size); form = form.copyOf(size)
        }
        os.copyInto(open, at); fs.copyInto(form, at)
        frames = at + n
    }

    /** Força (RMS por quadro) da faixa de [lo] a [hi] Hz: dois filtros passa-banda em sequência. */
    private fun band(x: FloatArray, rate: Int, lo: Float, hi: Float, n: Int): FloatArray {
        val out = FloatArray(n)
        val top = minOf(hi, rate * 0.45f)
        if (lo >= top) return out
        val f0 = sqrt(lo * top); val q = f0 / (top - lo)
        val w = 2.0 * PI * f0 / rate; val alpha = sin(w) / (2.0 * q)
        val a0 = 1.0 + alpha
        val b0 = (alpha / a0).toFloat(); val a1 = (-2.0 * cos(w) / a0).toFloat(); val a2 = ((1.0 - alpha) / a0).toFloat()
        var x1 = 0f; var x2 = 0f; var y1 = 0f; var y2 = 0f
        var u1 = 0f; var u2 = 0f; var v1 = 0f; var v2 = 0f
        val hop = rate * STEP
        var frame = 0; var sum = 0f; var count = 0
        for (i in x.indices) {
            val y = b0 * (x[i] - x2) - a1 * y1 - a2 * y2
            x2 = x1; x1 = x[i]; y2 = y1; y1 = y
            val v = b0 * (y - u2) - a1 * v1 - a2 * v2
            u2 = u1; u1 = y; v2 = v1; v1 = v
            sum += v * v; count++
            if (i + 1 >= (frame + 1) * hop) {
                if (frame < n) out[frame] = sqrt(sum / count)
                frame++; sum = 0f; count = 0
            }
        }
        if (count > 0 && frame < n) out[frame] = sqrt(sum / count)
        return out
    }

    private fun gauss(x: FloatArray, sigma: Float): FloatArray {
        val r = (sigma * 2.6f).toInt().coerceAtLeast(1)
        val k = FloatArray(r + 1) { exp(-0.5f * (it / sigma) * (it / sigma)) }
        return FloatArray(x.size) { i ->
            var s = 0f; var w = 0f
            for (d in -r..r) { val j = i + d; if (j in x.indices) { val g = k[if (d < 0) -d else d]; s += x[j] * g; w += g } }
            s / w
        }
    }

    private fun db(a: Float, b: Float) = 20f * log10((a + 1e-5f) / (b + 1e-5f))

    /** Valor do meio só dos quadros em que ela está falando. */
    private fun median(v: FloatArray, amp: FloatArray): Float {
        val s = v.filterIndexed { i, _ -> amp[i] > 0.25f }.sorted()
        return if (s.isEmpty()) 0f else s[s.size / 2]
    }

    private fun smooth(v: Float): Float { val c = v.coerceIn(0f, 1f); return c * c * (3f - 2f * c) }

    companion object { const val STEP = 0.01f }
}
