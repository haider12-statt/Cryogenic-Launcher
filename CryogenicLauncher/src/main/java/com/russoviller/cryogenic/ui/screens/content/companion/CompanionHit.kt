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

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Onde o dedo tocou nela. [bone]: posição de um osso no mundo; [screen]: um ponto do mundo em pixels; [cam]: de onde a pessoa olha.
 * Todo osso usado aqui tem que estar em [BONES]: é essa lista que a tela 3D acompanha.
 */
internal class CompanionHit(private val bone: (String) -> DoubleArray?, private val screen: (DoubleArray) -> FloatArray?, private val cam: DoubleArray) {
    private fun at(name: String): DoubleArray? { check(name in BONES) { name }; return bone(name) }
    private var x = 0f
    private var y = 0f

    /** raio em pixels de r metros na profundidade de p */
    private fun pxRad(p: DoubleArray, r: Double): Float {
        val a = screen(p) ?: return 0f
        val b = screen(doubleArrayOf(p[0], p[1] + r, p[2])) ?: return 0f
        return abs(a[1] - b[1])
    }

    /** onde o último toque aceito por [near] caiu: o ponto do meio, no mundo, e quanto o dedo está para o lado dele (-1 a 1, à direita na tela) */
    private var mid = DoubleArray(3)
    private var side = 0.0

    /** o toque está a menos de r metros do segmento a-b? caps=false: só a faixa entre as pontas */
    private fun near(a: DoubleArray?, b: DoubleArray?, r: Double, caps: Boolean): Boolean {
        if (a == null || b == null) return false
        val sa = screen(a) ?: return false
        val sb = screen(b) ?: return false
        val vx = sb[0] - sa[0]; val vy = sb[1] - sa[1]
        val l2 = (vx * vx + vy * vy).coerceAtLeast(1e-4f)
        var u = ((x - sa[0]) * vx + (y - sa[1]) * vy) / l2
        if (!caps && (u < 0f || u > 1f)) return false
        u = u.coerceIn(0f, 1f)
        val px = sa[0] + vx * u - x; val py = sa[1] + vy * u - y
        val at = along(a, b, u.toDouble()); val rp = pxRad(at, r)
        if (px * px + py * py > rp * rp) return false
        mid = at; side = (-px / rp).toDouble().coerceIn(-0.9, 0.9)
        return true
    }
    private fun along(a: DoubleArray, b: DoubleArray, u: Double) = DoubleArray(3) { a[it] + (b[it] - a[it]) * u }

    /**
     * O último toque caiu nas costas? O peito aponta para onde a linha dos ombros está virada: de frente nada é costas, de costas tudo é.
     * De lado, o corpo é redondo: vale para que lado aponta a pele no ponto tocado (a metade de trás é costas, a da frente não).
     */
    private fun onTheBack(): Boolean {
        val l = at("LeftArm") ?: return false; val r = at("RightArm") ?: return false
        val fl = hypot(l[2] - r[2], l[0] - r[0]).coerceAtLeast(1e-6); val fx = -(l[2] - r[2]) / fl; val fz = (l[0] - r[0]) / fl
        val el = hypot(cam[0] - mid[0], cam[2] - mid[2]).coerceAtLeast(1e-6); val ex = (cam[0] - mid[0]) / el; val ez = (cam[2] - mid[2]) / el
        val seen = fx * ex + fz * ez
        if (seen > SIDEWAYS) return false
        if (seen < -SIDEWAYS) return true
        //(ez, -ex) = a direita da tela, vista daqui
        return side * (ez * fx - ex * fz) + sqrt(1 - side * side) * seen < 0.0
    }

    /** O toque pegou o pé por trás? A bota de costas para a câmera é toda calcanhar; de lado, é a metade de trás dela. [on] = o meio dela na tela */
    private fun heel(ankle: DoubleArray, tip: DoubleArray, mid: DoubleArray, on: FloatArray): Boolean {
        val fx = tip[0] - ankle[0]; val fz = tip[2] - ankle[2]; val ex = cam[0] - mid[0]; val ez = cam[2] - mid[2]
        val seen = (fx * ex + fz * ez) / (hypot(fx, fz) * hypot(ex, ez)).coerceAtLeast(1e-9)
        if (seen > SIDEWAYS) return false
        if (seen < -SIDEWAYS) return true
        val front = screen(tip) ?: return false
        return (x - on[0]) * (front[0] - on[0]) < 0f
    }

    fun test(px: Float, py: Float): Int {
        x = px; y = py
        val head = at("Head") ?: return NONE
        val hc = doubleArrayOf(head[0], head[1] + 0.14, head[2])
        val c = screen(hc) ?: return NONE
        val rad = pxRad(hc, 0.17); val dx = x - c[0]; val dy = y - c[1]
        //frente ou trás: para onde o rosto aponta comparado com a câmera
        val back = at("headfront")?.let { f -> (f[0] - head[0]) * (cam[0] - head[0]) + (f[2] - head[2]) * (cam[2] - head[2]) < 0.0 } == true
        if (dx * dx + dy * dy <= rad * rad) return if (back) HEAD_BACK else HEAD
        //de costas o cabelo cobre até o ombro
        if (back && near(hc, doubleArrayOf(head[0], head[1] + 0.07, head[2]), 0.16, caps = true)) return HEAD_BACK
        //tronco: do pescoço até a cintura (o cinto), sem descer pra saia. As costas vão só até a altura da cintura
        val waist = at("Hips")?.let { doubleArrayOf(it[0], it[1] + 0.02, it[2]) }
        if (near(at("neck") ?: head, waist, 0.14, caps = false)) return if (!onTheBack()) BODY else if (waist != null && mid[1] > waist[1] + 0.07) BACK else NONE
        //braços e mãos (as mangas são fofas: raio maior em cima)
        for (sd in SIDES) {
            val el = at(sd + "ForeArm"); val wr = at(sd + "Hand")
            //por trás, o ombro ainda é costas; o antebraço e a mão, não
            if (near(at(sd + "Arm"), el, 0.08, caps = true)) return if (onTheBack()) BACK else BODY
            if (near(el, wr, 0.07, caps = true)) return if (onTheBack()) NONE else BODY
            if (el != null && wr != null) {
                val l = sqrt((0..2).sumOf { (wr[it] - el[it]) * (wr[it] - el[it]) }).coerceAtLeast(1e-6)
                if (near(wr, along(wr, DoubleArray(3) { wr[it] + (wr[it] - el[it]) / l }, 0.10), 0.05, caps = true)) return if (onTheBack()) NONE else BODY
            }
        }
        //pés: a bota inteira, do cano até o bico; vale o mais perto do dedo e, com um na frente do outro, o que está na frente
        var foot = NONE; var best = Float.MAX_VALUE
        for (sd in SIDES) {
            val ankle = at(sd + "Foot") ?: continue; val toe = at(sd + "ToeBase") ?: continue
            val tip = along(ankle, toe, 1.6); val top = at(sd + "Leg")?.let { along(ankle, it, 0.38) } ?: ankle
            if (!near(ankle, toe, 0.10, caps = true) && !near(toe, tip, 0.085, caps = true) && !near(ankle, top, 0.085, caps = true)) continue
            val mid = along(ankle, tip, 0.5); val on = screen(mid) ?: continue
            val far = sqrt((0..2).sumOf { (mid[it] - cam[it]) * (mid[it] - cam[it]) })
            val score = abs(x - on[0]) / pxRad(mid, 0.10).coerceAtLeast(1f) + (far * 8.0).toFloat()
            if (score < best) {
                best = score
                foot = if (heel(ankle, tip, mid, on)) { if (sd == "Left") LEFT_HEEL else RIGHT_HEEL } else if (sd == "Left") LEFT_FOOT else RIGHT_FOOT
            }
        }
        return foot
    }

    companion object {
        const val NONE = 0
        /** tronco, braços e mãos, pela frente */
        const val BODY = 1
        const val HEAD = 2
        /** o cabelo, com ela de costas */
        const val HEAD_BACK = 3
        /** os pés são os dela: de frente, o esquerdo aparece do lado direito da tela */
        const val LEFT_FOOT = 4
        const val RIGHT_FOOT = 5
        /** as costas e os ombros vistos por trás, com ela de costas ou de lado */
        const val BACK = 6
        /** os pés vistos por trás, com ela de costas ou de lado */
        const val LEFT_HEEL = 7
        const val RIGHT_HEEL = 8
        /**
         * O toque em (x, y) caiu num retângulo do espaço? [c] = o meio dele na tela, [r] e [u] = o meio da borda direita e da de cima.
         * Devolve onde, de -1 a 1 em cada eixo. Um dedo é grosso: passa um pouco da borda e ainda vale.
         */
        fun within(x: Float, y: Float, c: FloatArray?, r: FloatArray?, u: FloatArray?): Pair<Float, Float>? {
            if (c == null || r == null || u == null) return null
            val ax = r[0] - c[0]; val ay = r[1] - c[1]; val bx = u[0] - c[0]; val by = u[1] - c[1]; val d = ax * by - ay * bx
            if (abs(d) < 1f) return null
            val px = x - c[0]; val py = y - c[1]; val s = (px * by - py * bx) / d; val t = (ax * py - ay * px) / d
            return if (abs(s) <= 1.15f && abs(t) <= 1.45f) s.coerceIn(-0.9f, 0.9f) to t.coerceIn(-0.8f, 0.8f) else null
        }
        /** (cosseno) até uns 60 graus de frente é frente, e de costas é costas; no meio, depende de que metade do corpo foi tocada */
        private const val SIDEWAYS = 0.5
        private val SIDES = listOf("Left", "Right")
        val BONES: Set<String> = setOf("Head", "headfront", "neck", "Hips") + SIDES.flatMap { s -> listOf("Arm", "ForeArm", "Hand", "Leg", "Foot", "ToeBase").map { s + it } }
    }
}
