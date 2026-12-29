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

import com.russoviller.cryogenic.assistant.HerMenu
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * O dedo da Hyoka em cima do menu que flutua do lado dela. Diz, a cada quadro, em que ponto da tela a ponta do indicador tem que estar e a
 * quantos centímetros do vidro; quem dobra o braço até lá é o [CompanionMotion]. Encostado, é a ponta do dedo de verdade que empurra a
 * lista ([follow]); no fim da passada ela solta com embalo e a lista ainda desliza até a parada.
 *
 * Trabalha nos pontos da própria lista: se o menu balança no ar, o dedo vai junto. Não depende do Android.
 */
internal class MenuFinger {
    /** O menu aberto, do jeito que o dedo dela enxerga. Os pontos são [x, y] em pixels, trocados no lugar. */
    interface Page {
        val width: Float
        val height: Float
        fun toStage(p: FloatArray): Boolean
        fun toList(p: FloatArray): Boolean
        /** quanto falta para a parada desta passada (positivo = descer a lista) */
        val left: Float
        /** o que ela vai tocar: esquerda, direita e altura do meio */
        fun spot(out: FloatArray): Boolean
        /** o dedo segurou a lista: ela para onde está */
        fun hold()
        fun drag(by: Float)
        /** soltou: a lista desliza sozinha até a parada */
        fun glide(seconds: Float)
        /** onde o dedo está encostado e quanto ele aperta (0 = solto) */
        fun press(x: Float, y: Float, amount: Float)
    }
    private enum class Kind { FREE, DRAG, POKE }
    /** Um trecho do caminho: chega em (x, y) com a velocidade (vx, vy), a [lift] metros do vidro. */
    private class Leg(val time: Float, val x: Float, val y: Float, val vx: Float, val vy: Float, val lift: Float, val kind: Kind = Kind.FREE)

    var page: Page? = null
    /** quanto o braço obedece (0 = a animação manda), onde a ponta do dedo tem que ficar (pixels da sala) e a que distância do vidro (metros) */
    var weight = 0f; private set
    var lift = HIGH; private set
    val at = FloatArray(2)
    /** encostado no vidro */
    var touching = false; private set

    private var ramp = 0f
    private var clock = 0f
    private var placed = false
    private val p = FloatArray(2); private val v = FloatArray(2)
    private val from = FloatArray(5)
    private val legs = ArrayDeque<Leg>()
    private var leg: Leg? = null
    private var legTime = 0f
    private var pass = -1; private var held = false; private var aimed = -1f
    private var dragging = false; private var lastY = Float.NaN; private var late = 0f
    private val q = FloatArray(2); private val s = FloatArray(3)
    private var glow = 0f

    fun reset() { weight = 0f; ramp = 0f; lift = HIGH; placed = false; legs.clear(); leg = null; pass = -1; held = false; aimed = -1f; dragging = false; touching = false; glow = 0f }

    /**
     * Um quadro. [sx], [sy] = o ombro dela na tela, [reach] = até onde o dedo chega dali (pixels).
     */
    fun step(dt: Float, e: CompanionErrand, sx: Float, sy: Float, reach: Float) {
        val pg = page?.takeIf { it.width > 0f && it.height > 0f }; val stage = e.stage
        clock += dt
        val near = when (stage) {
            CompanionErrand.Stage.OPEN -> e.menuOpen
            CompanionErrand.Stage.SEARCH, CompanionErrand.Stage.LOOK, CompanionErrand.Stage.PICK -> true
            else -> false
        }
        ramp = if (near && pg != null) min(1f, ramp + dt / RISE) else max(0f, ramp - dt / FALL)
        weight = ramp * ramp * ramp * (ramp * (6f * ramp - 15f) + 10f)
        if (ramp == 0f) { if (!near) reset(); return }
        if (pg == null || !near) { touching = false; dragging = false; if (pg != null && glow > 0f) { glow = 0f; pg.press(p[0], p[1], 0f) }; return }

        //começa perto da beirada do menu, de onde a mão veio
        if (!placed) { placed = true; p[0] = pg.width * 0.12f; p[1] = pg.height * 0.60f; v.fill(0f); lift = HIGH }
        val unit = pg.height
        when (stage) {
            CompanionErrand.Stage.SEARCH -> {
                if (pass != e.menuPass) {
                    pass = e.menuPass; held = false; dragging = false; legs.clear()
                    begin(pg, e.menuWay, sx, sy, reach)
                }
                if (!held && e.grabbed) { held = true; grab(pg, e.menuWay, e.menuNext, sx, sy, reach) }
                aimed = -1f
            }
            CompanionErrand.Stage.PICK -> if (aimed < 0f || e.stageTime < aimed) {
                legs.clear(); leg = null; dragging = false
                if (goal(pg, sx, sy, reach)) {
                    val gx = q[0]; val gy = q[1]; val back = 0.17f
                    //recua um tiquinho, mira e encosta; aperta e solta
                    legs += Leg(back, p[0] + (gx - p[0]) * 0.40f - 0.05f * unit, p[1] + (gy - p[1]) * 0.45f, (gx - p[0]) * 1.4f, (gy - p[1]) * 1.4f, HIGH)
                    legs += Leg(HerMenu.REACH - back, gx, gy, 0f, 0f, 0f, Kind.POKE)
                    legs += Leg(0.13f, gx, gy, 0f, 0f, -PUSH)
                    legs += Leg(0.24f, gx - 0.06f * unit, gy + 0.02f * unit, 0f, 0f, HIGH)
                }
                aimed = e.stageTime
            } else aimed = e.stageTime
            else -> aimed = -1f
        }
        advance(dt, pg, sx, sy, reach)
        touching = (dragging || lift <= 0.002f) && ramp > 0.6f
        val to = if (touching) 1f else 0f
        if (glow != to || to > 0f) { glow = if (to > glow) min(1f, glow + dt * 12f) else max(0f, glow - dt * 6f); pg.press(p[0], p[1], glow) }
        q[0] = p[0]; q[1] = p[1]
        if (pg.toStage(q)) { at[0] = q[0]; at[1] = q[1] }
    }

    /** Chega na lista para começar a passada: embaixo para descer, em cima para voltar. */
    private fun begin(pg: Page, way: Int, sx: Float, sy: Float, reach: Float) {
        fit(pg, pg.width * SIDE, pg.height * (if (way >= 0) LOW else TOP), 0f, sx, sy, reach)
        legs += Leg(HerMenu.GRAB, q[0], q[1], 0f, 0f, 0f)
        leg = null
    }

    /** Segura a lista e arrasta, cada vez mais rápido, até soltar com embalo; depois a mão volta pelo ar. */
    private fun grab(pg: Page, way: Int, next: Int, sx: Float, sy: Float, reach: Float) {
        pg.hold()
        val left = pg.left; val pull = min(abs(left) * 0.72f, pg.height * PULL); val dir = if (left != 0f) sign(left) else way.toFloat()
        //pontos primeiro: [fit] usa o mesmo rascunho
        val y1 = p[1] - dir * pull; fit(pg, pg.width * SIDE, y1, 0f, sx, sy, reach); val x1 = q[0]
        val over = (2f * pull / HerMenu.DRAG * OFF / 3f); val y2 = (y1 - dir * over).coerceIn(-0.05f * pg.height, 1.02f * pg.height); fit(pg, pg.width * SIDE, y2, 0f, sx, sy, reach); val x2 = q[0]
        fit(pg, pg.width * SIDE, pg.height * (if (next == 0) 0.62f else if (next > 0) LOW else TOP), 0f, sx, sy, reach); val x3 = q[0]; val y3 = q[1]
        legs.clear(); leg = null
        legs += Leg(HerMenu.DRAG, x1, y1, 2f * (x1 - p[0]) / HerMenu.DRAG, -dir * 2f * pull / HerMenu.DRAG, 0f, Kind.DRAG)
        legs += Leg(OFF, x2, y2, 0f, 0f, HIGH)
        legs += Leg(HerMenu.SWIPE - HerMenu.GRAB - HerMenu.DRAG - OFF, x3 - 0.04f * pg.width, y3, 0f, 0f, HIGH)
        dragging = pull > 0.5f; lastY = Float.NaN; late = 0f
    }

    private fun advance(dt: Float, pg: Page, sx: Float, sy: Float, reach: Float) {
        var rest = dt
        while (rest > 0f) {
            val l = leg ?: legs.removeFirstOrNull()?.also { leg = it; legTime = 0f; from[0] = p[0]; from[1] = p[1]; from[2] = v[0]; from[3] = v[1]; from[4] = lift }
            if (l == null) { hover(rest, pg, sx, sy, reach); return }
            val go = min(rest, l.time - legTime); legTime += go; rest -= go
            val u = (legTime / l.time).coerceIn(0f, 1f); val uu = u * u; val u3 = uu * u
            val a = 2f * u3 - 3f * uu + 1f; val b = (u3 - 2f * uu + u) * l.time; val c = 3f * uu - 2f * u3; val d = (u3 - uu) * l.time
            p[0] = a * from[0] + b * from[2] + c * l.x + d * l.vx; p[1] = a * from[1] + b * from[3] + c * l.y + d * l.vy
            val a1 = (6f * uu - 6f * u) / l.time; val b1 = 3f * uu - 4f * u + 1f; val d1 = 3f * uu - 2f * u
            v[0] = a1 * from[0] + b1 * from[2] - a1 * l.x + d1 * l.vx; v[1] = a1 * from[1] + b1 * from[3] - a1 * l.y + d1 * l.vy
            lift = from[4] + (l.lift - from[4]) * (if (l.kind == Kind.POKE) uu else c)
            if (legTime >= l.time - 1e-5f) { leg = null; if (l.kind == Kind.DRAG) release(pg, l) }
        }
    }

    /** Soltou: a lista segue na velocidade do dedo e vai parando. */
    private fun release(pg: Page, l: Leg) {
        dragging = false
        val rest = abs(pg.left); val speed = abs(l.vy).coerceAtLeast(1f)
        if (rest > 0.5f) pg.glide((3f * rest / speed).coerceIn(0.26f, 0.68f))
    }

    /** Esperando: a mão fica no ar perto do que ela achou, sem congelar. */
    private fun hover(dt: Float, pg: Page, sx: Float, sy: Float, reach: Float) {
        if (goal(pg, sx, sy, reach)) { s[0] = q[0]; s[1] = q[1] } else { fit(pg, pg.width * SIDE, pg.height * 0.56f, 0f, sx, sy, reach); s[0] = q[0]; s[1] = q[1] }
        val h = pg.height
        val x = s[0] - 0.09f * h + 0.014f * h * sin(clock * 1.7f); val y = s[1] + 0.05f * h + 0.022f * h * sin(clock * 2.3f + 0.7f)
        spring(0, x, dt); spring(1, y, dt); lift += (HIGH - lift) * (1f - exp(-9f * dt))
    }
    private fun spring(c: Int, to: Float, dt: Float) { val w = 7.5f; val e = exp(-w * dt); val d = p[c] - to; val k = (v[c] + w * d) * dt; v[c] = (v[c] - w * k) * e; p[c] = to + (d + k) * e }

    /** o ponto do que ela vai tocar que o braço alcança melhor */
    private fun goal(pg: Page, sx: Float, sy: Float, reach: Float): Boolean {
        //a linha certa ainda está fora do menu: não há para onde apontar
        if (!pg.spot(s) || s[2] < 0f || s[2] > pg.height) return false
        val room = s[1] - s[0]
        fit(pg, s[0] + min(room * 0.5f, pg.width * AIM), s[2], s[0] + min(room * 0.24f, pg.height * 0.12f), sx, sy, reach); return true
    }
    /** Traz ([x], [y]) para dentro do alcance do braço, sem passar de [least] para a esquerda. */
    private fun fit(pg: Page, x: Float, y: Float, least: Float, sx: Float, sy: Float, reach: Float) {
        q[0] = x; q[1] = y
        if (reach > 0f && pg.toStage(q)) {
            val dy = q[1] - sy; val far = sx + sqrt(max(0f, reach * reach - dy * dy)) - q[0]
            q[0] = if (far < 0f) max(min(x, max(least, pg.width * 0.05f)), x + far) else x
        } else q[0] = x
        q[1] = y
    }

    /** Onde a ponta do dedo dela ficou de verdade neste quadro (pixels da sala): encostada, é ela que leva a lista. */
    fun follow(x: Float, y: Float) {
        val pg = page ?: return
        if (!dragging) return
        q[0] = x; q[1] = y
        if (!pg.toList(q)) return
        val dy = if (lastY.isNaN()) 0f else lastY - q[1]; lastY = q[1]
        //o 3D aparece na tela um quadro depois da lista: ela espera por ele
        val by = late; late = dy; val left = pg.left
        //nunca passa da parada, nem anda para trás com um tremidinho do braço
        if (left == 0f || by * left <= 0f) return
        pg.drag(if (abs(by) > abs(left)) left else by)
    }

    companion object {
        /** a mão no ar (metros) e quanto o dedo afunda no toque */
        private const val HIGH = 0.042f
        private const val PUSH = 0.010f
        /** quanto tempo o braço leva para ir da animação até o menu, e para voltar */
        private const val RISE = 0.62f
        private const val FALL = 0.36f
        /** onde o dedo encosta: de lado (parte da largura), embaixo, em cima, e o maior arrasto (partes da altura) */
        private const val SIDE = 0.27f
        private const val AIM = 0.27f
        private const val LOW = 0.80f
        private const val TOP = 0.22f
        private const val PULL = 0.52f
        /** quanto o dedo ainda segue no ar depois de soltar (segundos) */
        private const val OFF = 0.20f
    }
}
