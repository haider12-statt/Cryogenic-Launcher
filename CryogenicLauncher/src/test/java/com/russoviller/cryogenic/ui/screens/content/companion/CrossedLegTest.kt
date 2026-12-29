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

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Sentada de pernas cruzadas: a canela de cima não entra na perna de baixo e as mãos não saem do joelho. */
class CrossedLegTest {
    //nome, pai e posição no mundo (metros), na pose sentada com a canela apoiada. O esqueleto dela é em centímetros (escala 0,01)
    private val bones = listOf(
        Triple("Hips", "", p(0f, .545f, -.04f)),
        Triple("Spine", "Hips", p(0f, .62f, -.045f)), Triple("Spine01", "Spine", p(0f, .70f, -.045f)), Triple("Spine02", "Spine01", p(0f, .78f, -.04f)),
        Triple("neck", "Spine02", p(0f, .90f, -.03f)), Triple("Head", "neck", p(0f, .95f, -.02f)),
        Triple("RightShoulder", "Spine02", p(-.04f, .86f, -.03f)), Triple("RightArm", "RightShoulder", p(-.113f, .856f, -.023f)),
        Triple("RightForeArm", "RightArm", p(-.105f, .745f, .055f)), Triple("RightHand", "RightForeArm", p(.027f, .727f, .141f)),
        Triple("LeftShoulder", "Spine02", p(.04f, .86f, -.03f)), Triple("LeftArm", "LeftShoulder", p(.11f, .854f, -.044f)),
        Triple("LeftForeArm", "LeftArm", p(.165f, .75f, .05f)), Triple("LeftHand", "LeftForeArm", p(.096f, .75f, .158f)),
        Triple("RightUpLeg", "Hips", p(-.047f, .462f, -.04f)), Triple("RightLeg", "RightUpLeg", p(.041f, .663f, .210f)), Triple("RightFoot", "RightLeg", p(.2358f, .3565f, .3064f)),
        Triple("LeftUpLeg", "Hips", p(.051f, .462f, -.04f)), Triple("LeftLeg", "LeftUpLeg", p(.048f, .457f, .292f)), Triple("LeftFoot", "LeftLeg", p(.035f, .175f, .542f)),
    )
    private val names = bones.map { it.first }.toTypedArray()
    private val parent = IntArray(names.size) { i -> names.indexOf(bones[i].second) }
    private val base = FloatArray(16).also { it[0] = .01f; it[5] = .01f; it[10] = .01f; it[15] = 1f }
    private val rest = Array(names.size) { i ->
        val a = bones[i].third; val b = if (parent[i] < 0) p(0f, 0f, 0f) else bones[parent[i]].third
        FloatArray(16).also { m -> m[0] = 1f; m[5] = 1f; m[10] = 1f; m[15] = 1f; for (c in 0..2) m[12 + c] = (a[c] - b[c]) * 100f }
    }

    private fun p(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z)
    private fun at(n: String) = names.indexOf(n)
    private fun mul(a: FloatArray, b: FloatArray) = FloatArray(16) { i -> var s = 0f; for (k in 0..3) s += a[k * 4 + i % 4] * b[i / 4 * 4 + k]; s }
    private fun world(mo: CompanionMotion): Array<FloatArray> {
        val w = Array(names.size) { FloatArray(16) }; val l = FloatArray(16)
        for (i in names.indices) { mo.getLocal(i, l); w[i] = mul(if (parent[i] < 0) base else w[parent[i]], l) }
        return w
    }
    private fun pos(w: Array<FloatArray>, n: String) = w[at(n)].copyOfRange(12, 15)

    /** distância entre dois segmentos (amostrada) */
    private fun gap(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray): Float {
        var best = 9f
        for (i in 0..60) for (j in 0..60) {
            var s = 0f; for (k in 0..2) { val e = a[k] + (b[k] - a[k]) * i / 60f - c[k] - (d[k] - c[k]) * j / 60f; s += e * e }
            best = minOf(best, sqrt(s))
        }
        return best
    }

    /** a canela [out] graus para fora em volta da dobradiça do joelho */
    private fun calf(out: Float): FloatArray {
        val t = FloatArray(3) { bones[at("RightLeg")].third[it] - bones[at("RightUpLeg")].third[it] }; val f = FloatArray(3) { bones[at("RightFoot")].third[it] - bones[at("RightLeg")].third[it] }
        val h = floatArrayOf(t[1] * f[2] - t[2] * f[1], t[2] * f[0] - t[0] * f[2], t[0] * f[1] - t[1] * f[0]); val l = sqrt(h[0] * h[0] + h[1] * h[1] + h[2] * h[2])
        val x = h[0] / l; val y = h[1] / l; val z = h[2] / l; val a = -out * 0.017453292f; val c = cos(a); val s = sin(a); val m = rest[at("RightLeg")].copyOf()
        m[0] = c + x * x * (1 - c); m[1] = y * x * (1 - c) + z * s; m[2] = z * x * (1 - c) - y * s
        m[4] = x * y * (1 - c) - z * s; m[5] = c + y * y * (1 - c); m[6] = z * y * (1 - c) + x * s
        m[8] = x * z * (1 - c) + y * s; m[9] = y * z * (1 - c) - x * s; m[10] = c + z * z * (1 - c)
        return m
    }

    private fun run(fps: Int, seconds: Float, out: (Float) -> Float, each: (Float, Array<FloatArray>) -> Unit) {
        val mo = CompanionMotion(names, parent, rest, base); val sc = CompanionMotion.Scene().apply { seated = true; onSofa = true; life = 1f }
        for (f in 0 until (fps * seconds).toInt()) {
            val t = f / fps.toFloat()
            for (i in names.indices) mo.setLocal(i, if (names[i] == "RightLeg") calf(out(t)) else rest[i])
            mo.update(1f / fps, base, sc); each(t, world(mo))
        }
    }

    @Test
    fun `the leg falls on the other one and does not go into it`() {
        val thigh = gap(bones[at("RightLeg")].third, bones[at("RightFoot")].third, bones[at("LeftUpLeg")].third, bones[at("LeftLeg")].third)
        val shin = gap(bones[at("RightLeg")].third, bones[at("RightFoot")].third, bones[at("LeftLeg")].third, bones[at("LeftFoot")].third)
        for (fps in listOf(30, 60, 144)) {
            var worst = 9f; var widest = 0f
            //cai de 20 graus de uma vez: a mola passaria do ponto
            run(fps, 6f, { t -> if (t % 1.2f < 0.6f) 20f else 0f }) { _, w ->
                val a = gap(pos(w, "RightLeg"), pos(w, "RightFoot"), pos(w, "LeftUpLeg"), pos(w, "LeftLeg")) - thigh
                val b = gap(pos(w, "RightLeg"), pos(w, "RightFoot"), pos(w, "LeftLeg"), pos(w, "LeftFoot")) - shin
                worst = minOf(worst, a, b); widest = maxOf(widest, a)
            }
            assertTrue("$fps fps: entrou ${-worst * 1000} mm", worst > -0.0022f)
            assertTrue("$fps fps: a perna tem que balançar ($widest)", widest > 0.02f)
        }
    }

    @Test
    fun `the hands stay on the knee while the body moves`() {
        for (hand in listOf("RightHand", "LeftHand")) {
            val home = bones[at(hand)].third; var worst = 0f
            run(60, 8f, { 5f }) { _, w -> val q = pos(w, hand); worst = maxOf(worst, sqrt((0..2).sumOf { ((q[it] - home[it]) * (q[it] - home[it])).toDouble() }).toFloat()) }
            assertTrue("$hand saiu ${worst * 1000} mm do lugar", worst < 0.001f)
        }
    }
}
