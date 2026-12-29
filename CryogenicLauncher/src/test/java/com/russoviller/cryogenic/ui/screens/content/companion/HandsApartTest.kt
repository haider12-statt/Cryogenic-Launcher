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

/** Batendo palma depressa, as molas dos braços levariam uma mão para dentro da outra: elas se encostam e param. */
class HandsApartTest {
    //nome, pai e posição no mundo (metros): em pé, com as palmas quase juntas na frente do peito
    private val bones = listOf(
        Triple("Hips", "", p(0f, .945f, 0f)), Triple("Spine", "Hips", p(0f, 1.02f, 0f)), Triple("neck", "Spine", p(0f, 1.30f, 0f)), Triple("Head", "neck", p(0f, 1.34f, 0f)),
        Triple("LeftShoulder", "Spine", p(.04f, 1.27f, 0f)), Triple("LeftArm", "LeftShoulder", p(.11f, 1.27f, 0f)), Triple("LeftForeArm", "LeftArm", p(.20f, 1.12f, .05f)), Triple("LeftHand", "LeftForeArm", p(.024f, 1.18f, .19f)),
        Triple("LeftFingers1", "LeftHand", p(.020f, 1.24f, .20f)), Triple("LeftFingers2", "LeftFingers1", p(.018f, 1.262f, .204f)),
        Triple("RightShoulder", "Spine", p(-.04f, 1.27f, 0f)), Triple("RightArm", "RightShoulder", p(-.11f, 1.27f, 0f)), Triple("RightForeArm", "RightArm", p(-.20f, 1.12f, .05f)), Triple("RightHand", "RightForeArm", p(-.024f, 1.18f, .19f)),
        Triple("RightFingers1", "RightHand", p(-.020f, 1.24f, .20f)), Triple("RightFingers2", "RightFingers1", p(-.018f, 1.262f, .204f)),
    )
    private val names = bones.map { it.first }.toTypedArray()
    private val parent = IntArray(names.size) { i -> names.indexOf(bones[i].second) }
    private val base = FloatArray(16).also { it[0] = .01f; it[5] = .01f; it[10] = .01f; it[15] = 1f }
    private val rest = Array(names.size) { i ->
        val a = bones[i].third; val b = if (parent[i] < 0) p(0f, 0f, 0f) else bones[parent[i]].third
        FloatArray(16).also { m -> m[0] = 1f; m[5] = 1f; m[10] = 1f; m[15] = 1f; for (c in 0..2) m[12 + c] = (a[c] - b[c]) * 100f }
    }
    private fun p(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z)
    private fun mul(a: FloatArray, b: FloatArray) = FloatArray(16) { i -> var s = 0f; for (k in 0..3) s += a[k * 4 + i % 4] * b[i / 4 * 4 + k]; s }
    /** o antebraço aberto [deg] graus em volta do eixo vertical */
    private fun open(i: Int, deg: Float): FloatArray { val a = deg * 0.017453292f; return rest[i].copyOf().also { it[0] = cos(a); it[2] = -sin(a); it[8] = sin(a); it[10] = cos(a) } }

    @Test fun clappingHandsTouchAndStop() {
        val mo = CompanionMotion(names, parent, rest, base); val sc = CompanionMotion.Scene().also { it.life = 0f }; val dt = 1f / 60f
        val eL = names.indexOf("LeftForeArm"); val eR = names.indexOf("RightForeArm"); var least = 9f; var most = 0f; var jump = 0f; var before = Float.NaN
        for (f in 0 until 240) {
            //abre e fecha duas vezes por segundo
            val a = 34f * (0.5f - 0.5f * cos(f * dt * 2f * 6.2831855f))
            for (i in names.indices) mo.setLocal(i, when (i) { eL -> open(i, a); eR -> open(i, -a); else -> rest[i] })
            mo.update(dt, base, sc)
            val w = Array(names.size) { FloatArray(16) }; val l = FloatArray(16)
            for (i in names.indices) { mo.getLocal(i, l); w[i] = mul(if (parent[i] < 0) base else w[parent[i]], l) }
            for (n in listOf("Hand", "Fingers1", "Fingers2")) least = minOf(least, w[names.indexOf("Left$n")][12] - w[names.indexOf("Right$n")][12])
            val gap = w[names.indexOf("LeftHand")][12] - w[names.indexOf("RightHand")][12]; most = maxOf(most, gap)
            if (!before.isNaN()) jump = maxOf(jump, sqrt((gap - before) * (gap - before))); before = gap
        }
        println("menor folga %.1f mm, maior %.0f mm, maior passo %.1f mm".format(least * 1000, most * 1000, jump * 1000))
        assertTrue("uma mão entrou na outra: $least", least > 0.017f)
        assertTrue("as mãos pararam de abrir: $most", most > 0.12f)
        assertTrue("tranco: $jump", jump < 0.05f)
    }

    /** palmas juntas (🙏): o corpo balança, as molas dos braços também, e as mãos continuam encostadas como foram desenhadas */
    @Test fun joinedPalmsStayTogether() {
        val mo = CompanionMotion(names, parent, rest, base); val sc = CompanionMotion.Scene().also { it.life = 0f }; val dt = 1f / 60f
        val eL = names.indexOf("LeftForeArm"); val eR = names.indexOf("RightForeArm"); val aL = names.indexOf("LeftArm"); val aR = names.indexOf("RightArm"); val sp = names.indexOf("Spine")
        fun gap(m: (Int) -> FloatArray): Float { val w = Array(names.size) { FloatArray(16) }; for (i in names.indices) w[i] = mul(if (parent[i] < 0) base else w[parent[i]], m(i)); val a = w[names.indexOf("LeftHand")]; val b = w[names.indexOf("RightHand")]; return sqrt((12..14).map { (a[it] - b[it]) * (a[it] - b[it]) }.sum()) }
        var worst = 0f
        for (f in 0 until 200) {
            val turn = 14f * sin(f * dt * 2.5f * 6.2831855f); val arm = 6f * sin(f * dt * 3.5f * 6.2831855f)
            val drawn = Array(names.size) { i -> when (i) { eL -> open(i, -3f); eR -> open(i, 3f); sp -> open(i, turn); aL, aR -> open(i, arm); else -> rest[i] } }
            for (i in names.indices) mo.setLocal(i, drawn[i]); mo.update(dt, base, sc)
            if (f > 40) worst = maxOf(worst, kotlin.math.abs(gap { i -> FloatArray(16).also { mo.getLocal(i, it) } } - gap { drawn[it] }))
        }
        println("palmas: maior diferença %.1f mm".format(worst * 1000))
        assertTrue("as palmas se soltaram: $worst", worst < 0.006f)
    }
}
