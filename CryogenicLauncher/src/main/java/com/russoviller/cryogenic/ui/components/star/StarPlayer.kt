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

package com.russoviller.cryogenic.ui.components.star

import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Rotação e lugar (3 linhas x 4 colunas), aplicados da direita para a esquerda. */
internal class Bone(private val m: FloatArray = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f)) {
    operator fun times(o: Bone): Bone {
        val r = FloatArray(12)
        for (i in 0..2) for (j in 0..3) r[i * 4 + j] = m[i * 4] * o.m[j] + m[i * 4 + 1] * o.m[4 + j] + m[i * 4 + 2] * o.m[8 + j] + if (j == 3) m[i * 4 + 3] else 0f
        return Bone(r)
    }
    fun x(px: Float, py: Float, pz: Float, w: Float) = m[0] * px + m[1] * py + m[2] * pz + m[3] * w
    fun y(px: Float, py: Float, pz: Float, w: Float) = m[4] * px + m[5] * py + m[6] * pz + m[7] * w
    fun z(px: Float, py: Float, pz: Float, w: Float) = m[8] * px + m[9] * py + m[10] * pz + m[11] * w
    fun point(p: Vec) = Vec(x(p.x, p.y, p.z, 1f), y(p.x, p.y, p.z, 1f), z(p.x, p.y, p.z, 1f))

    companion object {
        fun move(x: Float, y: Float, z: Float) = Bone(floatArrayOf(1f, 0f, 0f, x, 0f, 1f, 0f, y, 0f, 0f, 1f, z))
        fun scale(k: Float) = Bone(floatArrayOf(k, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, k, 0f))
        /** positivo leva a frente (+z) para cima; num braço ou perna caído, leva ele para a frente */
        fun lift(a: Float): Bone { val c = cos(a); val s = sin(a); return Bone(floatArrayOf(1f, 0f, 0f, 0f, 0f, c, s, 0f, 0f, -s, c, 0f)) }
        /** positivo gira a frente (+z) para a esquerda dele (+x) */
        fun yaw(a: Float): Bone { val c = cos(a); val s = sin(a); return Bone(floatArrayOf(c, 0f, s, 0f, 0f, 1f, 0f, 0f, -s, 0f, c, 0f)) }
        /** positivo inclina o alto para a direita dele (-x) */
        fun roll(a: Float): Bone { val c = cos(a); val s = sin(a); return Bone(floatArrayOf(c, -s, 0f, 0f, s, c, 0f, 0f, 0f, 0f, 1f, 0f)) }
    }
}

/** Uma ondinha que nasceu na água: onde, quando e com que força. */
internal class Ripple(val x: Float, val z: Float, val at: Float, val power: Float)

/**
 * O personagem: a skin da conta no modelo do Minecraft, com os braços, as pernas e o tronco cortados em fatias para dobrarem de leve
 * nas juntas. Ele não anda, ele se vira: os olhos acham a luz, a cabeça vai por cima do ombro, os joelhos cedem, o peito puxa o quadril,
 * o pé esquerdo se abre, o peso passa para ele e o direito dá a volta por fora. No fim o corpo passa um pouco do ponto e se acomoda.
 */
internal class StarPlayer(private val slim: Boolean, private val cape: Boolean) {
    val ripples = ArrayList<Ripple>()

    // ---------------------------------------------------------------- o movimento

    private var clock = START
    private val lookYaw = Spring(-0.10f, 5.2f, 0.92f); private val lookPitch = Spring(-0.24f, 5.0f, 0.86f)
    private val chestYaw = Spring(0f, 13f, 0.62f); private val hipsYaw = Spring(0f, 15f, 0.80f)
    private val crouch = Spring(0f, 11f, 0.7f); private val lean = Spring(0f, 5.2f, 0.62f); private val bank = Spring(0f, 6f, 0.60f)
    /** o lugar do quadril sobre os pés, e quanto do peso está no pé esquerdo (0 a 1) */
    private val overX = Spring(0f, 9f, 0.85f); private val overZ = Spring(0f, 9f, 0.85f); private val weight = Spring(0.5f, 8.5f, 0.85f)
    private val headRoll = Spring(0f, 5f, 0.8f); private val headBack = Spring(0f, 6f, 0.8f)
    private val swing = Spring(0f, 6.2f, 0.34f); private val spread = Spring(0f, 5f, 0.6f)
    private val shield = Spring(0f, 5.4f, 0.70f)
    private val feet = arrayOf(Foot(-1f), Foot(1f))
    private val folds = Array(CAPE_ROWS) { Spring(0.12f, 9.5f - it * 0.55f, 0.30f) }
    private val capeSide = Spring(0f, 4.4f, 0.32f)

    private class Foot(val side: Float) {
        var yaw = side * 0.12f; var x = side * 0.135f; var z = -side * 0.030f
        /** quanto ele saiu do chão (0 a 1) e quanto o calcanhar subiu, girando na ponta do pé */
        var raise = 0f; var heel = 0f
    }

    /** Um pé trocando de lugar: sai em [at], leva [time] segundos e dá a volta em torno do pé que ficou. */
    private class Pace(val foot: Int, val at: Float, val time: Float, val x: Float, val z: Float, val yaw: Float, val high: Float) {
        var fromX = 0f; var fromZ = 0f; var fromYaw = 0f; var begun = false; var ended = false
    }
    private val paces = arrayOf(
        Pace(1, 7.84f, 0.42f, 0.045f, -0.225f, 1.72f, 1f),
        Pace(0, 8.27f, 0.47f, 0.300f, -0.120f, FACE - 0.13f, 1.05f),
        Pace(1, 8.90f, 0.30f, 0.020f, -0.205f, FACE + 0.14f, 0.42f)
    )
    /** O pé de apoio não escorrega: gira na ponta, com o calcanhar solto, enquanto o corpo passa por cima dele. */
    private class Pivot(val foot: Int, val from: Float, val to: Float, val turn: Float)
    private val pivots = arrayOf(Pivot(0, 7.92f, 8.27f, 0.80f), Pivot(1, 8.34f, 8.80f, 0.98f))

    /** Vive até [t], em passos curtos e iguais. */
    fun advance(t: Float) { while (clock < t) { step(STEP); clock += STEP } }

    private fun step(dt: Float) {
        val t = clock; val star = StarStory.star(t); val dx = star.x; val dy = star.y - 1.35f; val dz = star.z
        val aim = atan2(dx, dz); val high = atan2(dy, sqrt(dx * dx + dz * dz)).coerceAtMost(0.92f)
        //antes de perceber, ele olha a água; o rosto sobe em dois tempos, como quem confere o que viu
        val seen = 0.45f * step01(StarStory.NOTICE - 0.12f, StarStory.NOTICE + 0.22f, t) + 0.55f * step01(StarStory.NOTICE + 0.30f, StarStory.NOTICE + 0.95f, t)
        lookYaw.to(mix(-0.10f + 0.05f * sin(t * 0.8f), aim, seen), dt); lookPitch.to(mix(-0.24f, high, seen), dt)
        //um instante antes de girar, os joelhos cedem e o corpo dá um tiquinho para o outro lado
        val wind = bump(t, 7.70f, 0.13f)
        chestYaw.to(0.15f * seen * (1f - ease5(7.58f, 8.0f, t)) + (FACE + 0.06f) * ease5(7.60f, 8.90f, t) - wind * 0.13f, dt)
        hipsYaw.to(0.04f * seen * (1f - ease5(7.7f, 8.0f, t)) + FACE * ease5(7.74f, 9.00f, t) - wind * 0.08f, dt)
        val turning = chestYaw.v; val hit = step01(StarStory.BOOM + 0.10f, StarStory.BOOM + 0.35f, t); val gust = step01(8.9f, 11.0f, t)
        pace(t, dt)
        //o peso: sai do pé que vai levantar um pouco antes, e fica mais numa perna quando ele para para olhar
        val stand = 0.5f + 0.06f * sin(t * 0.7f)
        weight.to(when { t < 7.66f -> stand; t < 8.17f -> 0.10f; t < 8.66f -> 0.93f; t < 9.14f -> 0.30f; else -> mix(0.60f, 0.66f + 0.05f * sin(t * 0.8f), gust) }, dt)
        val a = feet[0]; val b = feet[1]; val w = mix(0.5f, weight.x, 0.62f); overX.to(mix(a.x, b.x, w), dt); overZ.to(mix(a.z, b.z, w), dt)
        //cada pé que pousa pede um pouco do joelho
        val land = 0.34f * bump(t, 8.31f, 0.10f) + 0.62f * bump(t, 8.80f, 0.12f) + 0.25f * bump(t, 9.24f, 0.10f)
        crouch.to(0.12f + wind * 1.05f + land + 0.9f * hit + 0.15f * gust, dt)
        lean.to(-0.055f * seen * (1f - ease5(7.6f, 8.1f, t)) + 0.13f * wind + 0.016f * abs(turning) + 0.05f * bump(t, 8.98f, 0.20f) - 0.050f * gust * (1f - hit) + 0.15f * hit, dt)
        //quem gira se inclina para dentro da curva, e a cabeça tomba um pouco para o lado do ombro
        bank.to(-0.030f * turning, dt)
        headRoll.to(0.10f * bump(t, 7.25f, 0.35f) - 0.14f * bump(t, 7.95f, 0.26f) - turning * 0.012f, dt); headBack.to(0.20f * hit, dt)
        swing.to(-turning * 0.150f, dt); spread.to(0.085f + 0.062f * abs(turning) + 0.10f * gust + 0.10f * hit, dt)
        shield.to(step01(StarStory.BOOM - 0.92f, StarStory.BOOM - 0.10f, t), dt)
        //a capa fica para trás no giro, balança com a brisa e é jogada pela luz no fim
        val breeze = 0.10f + 0.06f * sin(t * 1.7f) + 0.10f * gust; var before = breeze + 0.13f * abs(hipsYaw.v) + 0.55f * hit
        for ((i, f) in folds.withIndex()) { val ripple = 0.055f * sin(t * (3.1f + gust * 2.5f + hit * 6f) - i * 0.75f) * (0.5f + i * 0.16f) * (1f + gust + 2f * hit); before = f.to(before * 0.90f + ripple, dt) }
        capeSide.to(-hipsYaw.v * 0.115f, dt)
    }

    /** Os pés: os que trocam de lugar e o que serve de apoio enquanto isso. */
    private fun pace(t: Float, dt: Float) {
        for (f in feet) { f.raise = 0f; f.heel = 0f }
        for (p in pivots) { val k = ((t - p.from) / (p.to - p.from)); if (k <= 0f || k >= 1f) continue; val f = feet[p.foot]; f.yaw += p.turn * 1.875f * (4f * k * (1f - k)).let { it * it } * dt / (p.to - p.from); f.heel = sin(k * StarStory.TURN) }
        for (p in paces) {
            val k = (t - p.at) / p.time; if (k < 0f || p.ended) continue; val f = feet[p.foot]; val hold = feet[1 - p.foot]
            if (!p.begun) { p.begun = true; p.fromX = f.x; p.fromZ = f.z; p.fromYaw = f.yaw; ripples += Ripple(f.x, f.z, t, 0.40f + 0.25f * p.high) }
            if (k >= 1f) { p.ended = true; f.x = p.x; f.z = p.z; f.yaw = p.yaw; ripples += Ripple(f.x, f.z, t, 0.35f + 0.60f * p.high); continue }
            //a volta: o lugar dele em ângulo e distância do pé que ficou
            val e = ease5(0f, 1f, k); val a0 = atan2(p.fromX - hold.x, p.fromZ - hold.z); var turn = atan2(p.x - hold.x, p.z - hold.z) - a0; while (turn < 0f) turn += 2f * StarStory.TURN; while (turn > StarStory.TURN) turn -= 2f * StarStory.TURN
            val r0 = sqrt((p.fromX - hold.x).let { it * it } + (p.fromZ - hold.z).let { it * it }); val r1 = sqrt((p.x - hold.x).let { it * it } + (p.z - hold.z).let { it * it }); val r = mix(r0, r1, e) + 0.03f * sin(k * StarStory.TURN) * p.high
            f.x = hold.x + sin(a0 + turn * e) * r; f.z = hold.z + cos(a0 + turn * e) * r; f.yaw = mix(p.fromYaw, p.yaw, e)
            //sobe depressa, desce com cuidado
            f.raise = p.high * sin(StarStory.TURN * kotlin.math.sqrt(k).let { 0.62f * it + 0.38f * k }).coerceAtLeast(0f); f.heel = (1f - k * 2.6f).coerceAtLeast(0f) * sin((k * 5f).coerceAtMost(1f) * StarStory.TURN * 0.5f) * 0.8f
        }
    }

    private fun bump(t: Float, at: Float, wide: Float): Float { val k = (t - at) / wide; return if (abs(k) > 3f) 0f else kotlin.math.exp(-k * k) }

    // ---------------------------------------------------------------- a malha

    private class Quad(val part: Int, val rowA: Int, val rowB: Int, val p: FloatArray, val n: Vec, val uv: FloatArray, val skin: Float)
    private val quads = ArrayList<Quad>()
    val indexCount get() = quads.size * 6
    val vertexFloats get() = quads.size * 4 * STRIDE

    init {
        val arm = if (slim) 3 else 4
        for (over in 0..1) {
            val e = if (over == 0) 0f else 0.27f
            box(HEAD, -4f, 24f, -4f, 8, 8, 8, if (over == 0) 0 else 32, 0, if (over == 0) 0f else 0.5f, 1)
            box(BODY, -4f, 12f, -2f, 8, 12, 4, 16, if (over == 0) 16 else 32, e, 6)
            box(RIGHT_ARM, -4f - arm, 12f, -2f, arm, 12, 4, 40, if (over == 0) 16 else 32, e, 12)
            box(LEFT_ARM, 4f, 12f, -2f, arm, 12, 4, if (over == 0) 32 else 48, 48, e, 12)
            box(RIGHT_LEG, -4f, 0f, -2f, 4, 12, 4, 0, if (over == 0) 16 else 32, e, 12)
            box(LEFT_LEG, 0f, 0f, -2f, 4, 12, 4, if (over == 0) 16 else 0, 48, e, 12)
        }
        if (cape) for (i in 0 until CAPE_ROWS) {
            val y0 = 16f - i * 2f; val v0 = (1f + i * 2f) / 32f; val v1 = (3f + i * 2f) / 32f
            fun side(z: Float, n: Vec, u0: Float, u1: Float, flip: Boolean) { val a = if (flip) 5f else -5f; quads += Quad(CAPE, i, i + 1, floatArrayOf(a, y0, z, -a, y0, z, -a, y0 - 2f, z, a, y0 - 2f, z), n, floatArrayOf(u0 / 64f, v0, u1 / 64f, v0, u1 / 64f, v1, u0 / 64f, v1), 1f) }
            side(-1f, Vec(0f, 0f, -1f), 1f, 11f, true); side(0f, Vec(0f, 0f, 1f), 12f, 22f, false)
            for (s in listOf(-1f, 1f)) quads += Quad(CAPE, i, i + 1, floatArrayOf(5f * s, y0, -1f, 5f * s, y0, 0f, 5f * s, y0 - 2f, 0f, 5f * s, y0 - 2f, -1f), Vec(s, 0f, 0f), if (s < 0) floatArrayOf(11f / 64f, v0, 12f / 64f, v0, 12f / 64f, v1, 11f / 64f, v1) else floatArrayOf(1f / 64f, v0, 0f, v0, 0f, v1, 1f / 64f, v1), 1f)
        }
    }

    /** Uma caixa da skin, cortada em [rows] fatias de cima para baixo. */
    private fun box(part: Int, x: Float, y: Float, z: Float, w: Int, h: Int, d: Int, u: Int, v: Int, e: Float, rows: Int) {
        val x0 = x - e; val x1 = x + w + e; val z0 = z - e; val z1 = z + d + e; val top = y + h + e; val tall = h + 2 * e
        fun uv(a: Float, b: Float, c: Float, f: Float) = floatArrayOf(a / 64f, b / 64f, c / 64f, b / 64f, c / 64f, f / 64f, a / 64f, f / 64f)
        for (i in 0 until rows) {
            val ya = top - tall * i / rows; val yb = top - tall * (i + 1) / rows; val va = v + d + h * i / rows.toFloat(); val vb = v + d + h * (i + 1) / rows.toFloat()
            fun wall(ax: Float, az: Float, bx: Float, bz: Float, n: Vec, ua: Int, ub: Int) { quads += Quad(part, i, i + 1, floatArrayOf(ax, ya, az, bx, ya, bz, bx, yb, bz, ax, yb, az), n, uv(ua.toFloat(), va, ub.toFloat(), vb), 0f) }
            wall(x0, z1, x1, z1, Vec(0f, 0f, 1f), u + d, u + d + w); wall(x1, z0, x0, z0, Vec(0f, 0f, -1f), u + d + w + d, u + d + w + d + w)
            wall(x0, z0, x0, z1, Vec(-1f, 0f, 0f), u, u + d); wall(x1, z1, x1, z0, Vec(1f, 0f, 0f), u + d + w, u + d + w + d)
        }
        quads += Quad(part, 0, 0, floatArrayOf(x0, top, z0, x1, top, z0, x1, top, z1, x0, top, z1), Vec(0f, 1f, 0f), uv((u + d).toFloat(), v.toFloat(), (u + d + w).toFloat(), (v + d).toFloat()), 0f)
        quads += Quad(part, rows, rows, floatArrayOf(x0, top - tall, z1, x1, top - tall, z1, x1, top - tall, z0, x0, top - tall, z0), Vec(0f, -1f, 0f), uv((u + d + w).toFloat(), (v + d).toFloat(), (u + d + w + w).toFloat(), v.toFloat()), 0f)
    }

    fun indices(out: ShortBuffer) { for (q in quads.indices) for (k in ORDER) out.put((q * 4 + k).toShort()) }

    /** Escreve os vértices na pose de agora: lugar, normal, textura e se é a capa. */
    fun write(out: FloatBuffer) {
        val bones = pose()
        for (q in quads) {
            val rows = bones[q.part]
            for (k in 0..3) {
                val b = rows[if (k < 2) q.rowA else q.rowB]; val x = q.p[k * 3]; val y = q.p[k * 3 + 1]; val z = q.p[k * 3 + 2]
                out.put(b.x(x, y, z, 1f)); out.put(b.y(x, y, z, 1f)); out.put(b.z(x, y, z, 1f))
                val nx = b.x(q.n.x, q.n.y, q.n.z, 0f); val ny = b.y(q.n.x, q.n.y, q.n.z, 0f); val nz = b.z(q.n.x, q.n.y, q.n.z, 0f); val l = 1f / max(1e-6f, sqrt(nx * nx + ny * ny + nz * nz))
                out.put(nx * l); out.put(ny * l); out.put(nz * l); out.put(q.uv[k * 2]); out.put(q.uv[k * 2 + 1]); out.put(q.skin)
            }
        }
    }

    /** Onde fica o meio do peito agora (a câmera e a sombra seguem ele). */
    var middle = Vec(0f, 1f, 0f); private set

    /** Onde cada perna entra na água: x e z de uma, x e z da outra. */
    fun stance(): FloatArray = floatArrayOf(feet[0].x, feet[0].z, feet[1].x, feet[1].z)

    private fun pose(): Array<Array<Bone>> {
        val t = clock; val breath = sin(t * 1.85f); val low = crouch.x * 0.055f
        //o quadril cai um pouco para o lado da perna que está no ar, e o tronco compensa
        val drop = (weight.x - 0.5f) * 0.11f
        val hips = Bone.move(overX.x, GROUND + 12f * PX - low + breath * 0.0022f, overZ.x) * Bone.yaw(hipsYaw.x) * Bone.roll(drop + bank.x * 0.5f)
        val root = hips * Bone.scale(PX) * Bone.move(0f, -12f, 0f)
        val twist = chestYaw.x - hipsYaw.x; val bend = lean.x + breath * 0.012f
        fun spine(k: Float) = root * Bone.move(0f, 12f, 0f) * Bone.yaw(twist * k) * Bone.lift(bend * k) * Bone.roll((bank.x * 0.6f - drop * 1.35f) * k) * Bone.move(0f, -12f, 0f)
        val chest = spine(1f)
        val body = Array(7) { i -> spine(step01(0f, 1f, 1f - i / 6f)) }
        middle = chest.point(Vec(0f, 20f, 0f))
        val neckYaw = (lookYaw.x - chestYaw.x).let { 1.12f * kotlin.math.tanh(it / 1.12f) }
        val head = chest * Bone.move(0f, 24f + breath * 0.05f, 0f) * Bone.yaw(neckYaw) * Bone.lift(lookPitch.x - bend + headBack.x * 0.4f) * Bone.roll(headRoll.x) * Bone.move(0f, -24f, 0f)
        fun arm(side: Float): Array<Bone> {
            val up = if (side < 0) shield.x else 0f; val rest = 0.045f * sin(t * 1.4f + side)
            val lift = rest - swing.x * side + 1.95f * up; val out = (spread.x + 0.012f * breath) * (1f - 0.4f * up) - 0.30f * up; val elbow = 0.20f + 0.55f * abs(swing.x) + 0.10f * abs(chestYaw.v) + 0.95f * up + 0.25f * spread.x
            val shoulder = chest * Bone.move(side * 5f, 22f + breath * 0.10f, 0f) * Bone.roll(side * out) * Bone.yaw(-side * 0.10f + up * 0.42f) * Bone.lift(lift)
            return Array(13) { i -> val k = step01(4.2f, 7.8f, i.toFloat()); shoulder * Bone.move(0f, -4f, 0f) * Bone.lift(elbow * k) * Bone.move(-side * 5f, -18f, 0f) }
        }
        fun leg(f: Foot): Array<Bone> {
            //a perna gira quase inteira no quadril, para onde o pé aponta; só um resto torce no joelho
            val joint = root.point(Vec(f.side * 2f, 12f, 0f)); val foot = Vec(f.x, GROUND + f.raise * 0.088f + f.heel * 0.022f, f.z); val mid = hipsYaw.x + 0.72f * (f.yaw - hipsYaw.x)
            val d = Bone.yaw(-mid).point(foot - joint); val far = d.len(); val knee = 2f * acos((far / (12f * PX)).coerceIn(0.2f, 1f))
            val roll = atan2(d.x, sqrt(d.y * d.y + d.z * d.z)); val lift = atan2(d.z, -d.y)
            val top = Bone.move(joint.x, joint.y, joint.z) * Bone.yaw(mid) * Bone.roll(roll) * Bone.lift(lift + knee * 0.5f) * Bone.scale(PX)
            return Array(13) { i ->
                val k = step01(4.2f, 7.8f, i.toFloat()); val turn = mix((hipsYaw.x - mid) * 0.45f, f.yaw - mid, k)
                top * Bone.move(0f, -6f, 0f) * Bone.lift(-knee * k) * Bone.move(0f, 6f, 0f) * Bone.yaw(turn) * Bone.move(-f.side * 2f, -12f, 0f)
            }
        }
        val back = ArrayList<Bone>(); var at = chest * Bone.move(0f, 24f, -2.1f) * Bone.roll(capeSide.x * 0.35f)
        for (i in 0..CAPE_ROWS) { back += at * Bone.move(0f, -(16f - i * 2f), 0f); if (i < CAPE_ROWS) at = at * Bone.lift(-(if (i == 0) folds[0].x else (folds[i].x - folds[i - 1].x) + folds[i].x * 0.10f)) * Bone.roll(capeSide.x * 0.10f) * Bone.move(0f, -2f, 0f) }
        return arrayOf(arrayOf(head, head), body, arm(-1f), arm(1f), leg(feet[0]), leg(feet[1]), back.toTypedArray())
    }

    companion object {
        const val STRIDE = 9
        /** o fundo de areia onde ele pisa, logo abaixo da água */
        const val GROUND = -0.22f
        private const val PX = 1.8f / 32f
        private const val START = StarStory.LAND - 0.8f
        private const val STEP = 1f / 120f
        /** para onde ele termina virado: quase de costas, com um resto de perfil */
        private const val FACE = 2.84f
        private const val CAPE_ROWS = 8
        private const val HEAD = 0; private const val BODY = 1; private const val RIGHT_ARM = 2; private const val LEFT_ARM = 3; private const val RIGHT_LEG = 4; private const val LEFT_LEG = 5; private const val CAPE = 6
        private val ORDER = intArrayOf(0, 2, 1, 0, 3, 2)

        /** A skin num quadrado de 64: as antigas (64x32) ganham o braço e a perna esquerdos, e a camada de baixo nunca é transparente. */
        fun skin(pixels: IntArray, w: Int, h: Int): IntArray {
            val k = (w / 64).coerceAtLeast(1); val out = IntArray(64 * 64)
            for (y in 0 until 64) for (x in 0 until 64) if (y * k < h && x * k < w) out[y * 64 + x] = pixels[y * k * w + x * k]
            if (h * 2 == w) for ((su, du, dv) in listOf(Triple(0, 16, 48), Triple(40, 32, 48))) {
                fun copy(sx: Int, sy: Int, dx: Int, dy: Int, rw: Int, rh: Int) { for (y in 0 until rh) for (x in 0 until rw) out[(dy + y) * 64 + dx + x] = out[(sy + y) * 64 + sx + rw - 1 - x] }
                copy(su + 4, 16, du + 4, dv, 4, 4); copy(su + 8, 16, du + 8, dv, 4, 4); copy(su, 20, du + 8, dv + 4, 4, 12); copy(su + 4, 20, du + 4, dv + 4, 4, 12); copy(su + 8, 20, du, dv + 4, 4, 12); copy(su + 12, 20, du + 12, dv + 4, 4, 12)
            }
            fun solid(x: Int, y: Int, a: Int, b: Int) { for (j in y until y + b) for (i in x until x + a) out[j * 64 + i] = out[j * 64 + i] or (0xFF shl 24) }
            solid(0, 0, 32, 16); solid(0, 16, 56, 16); solid(16, 48, 32, 16)
            return out
        }

        fun isSlim(skin: IntArray, w: Int, h: Int) = w == 64 && h == 64 && (skin[20 * 64 + 54] ushr 24) == 0
    }
}
