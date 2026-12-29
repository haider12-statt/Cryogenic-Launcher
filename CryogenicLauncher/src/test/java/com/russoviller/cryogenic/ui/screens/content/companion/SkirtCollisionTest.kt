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

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** O pano da saia encosta no corpo e desliza por cima dele: pulando, andando ou sendo levada para trás e para os lados, ele nunca entra. */
class SkirtCollisionTest {
    /** o esqueleto e as animações do modelo que vai no app */
    private object Model {
        private val file = ByteBuffer.wrap(File("src/main/assets/companion/hyoka.glb").readBytes()).order(ByteOrder.LITTLE_ENDIAN); private val size = file.getInt(12); private val bin = 20 + size + 8
        private val json = JsonParser.parseString(String(file.array(), 20, size, Charsets.UTF_8)).asJsonObject
        private val nodes = json.getAsJsonArray("nodes").map { it.asJsonObject }
        private val up = IntArray(nodes.size) { -1 }.also { up -> nodes.forEachIndexed { i, n -> n.getAsJsonArray("children")?.forEach { up[it.asInt] = i } } }
        private val hips = nodes.indexOfFirst { it["name"]?.asString == "Hips" }
        /** os ossos, do quadril para as pontas */
        private val order = ArrayList<Int>().also { o -> fun add(i: Int) { o += i; nodes[i].getAsJsonArray("children")?.forEach { add(it.asInt) } }; add(hips) }
        val names = Array(order.size) { nodes[order[it]]["name"].asString }
        val parent = IntArray(order.size) { k -> order.indexOf(up[order[k]]) }
        val rest = Array(order.size) { matrix(nodes[order[it]]) }
        val base = matrix(nodes[up[hips]])
        private fun JsonObject.floats(n: String, or: FloatArray) = getAsJsonArray(n)?.map { it.asFloat }?.toFloatArray() ?: or
        private fun matrix(n: JsonObject) = matrix(n.floats("rotation", floatArrayOf(0f, 0f, 0f, 1f)), n.floats("translation", FloatArray(3)), n.floats("scale", floatArrayOf(1f, 1f, 1f)))
        fun matrix(q: FloatArray, t: FloatArray, s: FloatArray): FloatArray {
            val l = sqrt(q.map { it * it }.sum()); val (x, y, z, w) = q.map { it / l }
            return floatArrayOf(
                (1 - 2 * (y * y + z * z)) * s[0], 2 * (x * y + z * w) * s[0], 2 * (x * z - y * w) * s[0], 0f, 2 * (x * y - z * w) * s[1], (1 - 2 * (x * x + z * z)) * s[1], 2 * (y * z + x * w) * s[1], 0f,
                2 * (x * z + y * w) * s[2], 2 * (y * z - x * w) * s[2], (1 - 2 * (x * x + y * y)) * s[2], 0f, t[0], t[1], t[2], 1f
            )
        }
        private fun read(accessor: Int, n: Int): Array<FloatArray> {
            val a = json.getAsJsonArray("accessors")[accessor].asJsonObject; val v = json.getAsJsonArray("bufferViews")[a["bufferView"].asInt].asJsonObject; val real = a["componentType"].asInt == 5126; val unit = if (real) 4 else 2
            val at = bin + (v["byteOffset"]?.asInt ?: 0) + (a["byteOffset"]?.asInt ?: 0); val step = v["byteStride"]?.asInt ?: (unit * n)
            return Array(a["count"].asInt) { k -> FloatArray(n) { val p = at + k * step + it * unit; if (real) file.getFloat(p) else file.getShort(p) / 32767f } }
        }
        class Track(val bone: Int, val turn: Boolean, val t: Array<FloatArray>, val v: Array<FloatArray>)
        class Clip(val tracks: List<Track>) {
            val length = tracks.maxOf { it.t.last()[0] }
            fun pose(at: Float): Array<FloatArray> {
                val q = arrayOfNulls<FloatArray>(names.size); val p = arrayOfNulls<FloatArray>(names.size)
                for (c in tracks) {
                    val k = c.t.indexOfFirst { it[0] >= at }.let { if (it < 0) c.t.lastIndex else it }.coerceAtLeast(1); val u = ((at - c.t[k - 1][0]) / (c.t[k][0] - c.t[k - 1][0])).coerceIn(0f, 1f); val a = c.v[k - 1]; val b = c.v[k]
                    val sg = if (c.turn && a.indices.sumOf { (a[it] * b[it]).toDouble() } < 0) -1f else 1f
                    val m = FloatArray(a.size) { a[it] * (1 - u) + b[it] * sg * u }; if (c.turn) q[c.bone] = m else p[c.bone] = m
                }
                return Array(names.size) { i ->
                    val n = nodes[order[i]]
                    if (q[i] == null && p[i] == null) rest[i] else matrix(q[i] ?: n.floats("rotation", floatArrayOf(0f, 0f, 0f, 1f)), p[i] ?: n.floats("translation", FloatArray(3)), n.floats("scale", floatArrayOf(1f, 1f, 1f)))
                }
            }
        }
        fun clip(name: String): Clip {
            val a = json.getAsJsonArray("animations").map { it.asJsonObject }.first { it["name"].asString == name }
            return Clip(a.getAsJsonArray("channels").map { it.asJsonObject }.mapNotNull { c ->
                val to = c.getAsJsonObject("target"); val turn = to["path"].asString == "rotation"; if (!turn && to["path"].asString != "translation") return@mapNotNull null
                val s = a.getAsJsonArray("samplers")[c["sampler"].asInt].asJsonObject; Track(order.indexOf(to["node"].asInt), turn, read(s["input"].asInt, 1), read(s["output"].asInt, if (turn) 4 else 3))
            }.filter { it.bone >= 0 })
        }
    }
    private fun mul(a: FloatArray, b: FloatArray) = FloatArray(16) { i -> var s = 0f; for (k in 0..3) s += a[k * 4 + i % 4] * b[i / 4 * 4 + k]; s }
    /** o ponto do mundo [p] no espaço do osso [m] */
    private fun into(m: FloatArray, p: FloatArray): FloatArray { val s = m[0] * m[0] + m[1] * m[1] + m[2] * m[2]; return FloatArray(3) { c -> (0..2).sumOf { (m[c * 4 + it] * (p[it] - m[12 + it])).toDouble() }.toFloat() / s } }
    private fun out(m: FloatArray, p: FloatArray) = FloatArray(3) { c -> m[c] * p[0] + m[4 + c] * p[1] + m[8 + c] * p[2] + m[12 + c] }
    private fun world(base: FloatArray, local: (Int) -> FloatArray): Array<FloatArray> { val w = Array(Model.names.size) { FloatArray(16) }; for (i in w.indices) w[i] = mul(if (Model.parent[i] < 0) base else w[Model.parent[i]], local(i)); return w }

    /** quanto (m) o corpo passou da linha do pano no pior ponto; [move] = para onde ela é levada, além da animação */
    private fun worst(name: String, seconds: Float, move: (Float) -> FloatArray = { FloatArray(3) }): Pair<Float, Float> {
        val clip = Model.clip(name); val mo = CompanionMotion(Model.names, Model.parent, Model.rest, Model.base); val sc = CompanionMotion.Scene(); val dt = 1f / 60f; val b = CompanionBody.points
        val rest = world(Model.base) { Model.rest[it] }; val legs = intArrayOf(mo.index("LeftUpLeg"), mo.index("RightUpLeg")); val hip = mo.index("Hips"); val cloth = Array(12) { k -> IntArray(3) { mo.index("Skirt%02d_%s".format(k, listOf("0", "1", "e")[it])) } }
        //cada ponto da pele no espaço do osso, em repouso
        val skin = Array(b.size / CompanionBody.STRIDE) { j -> val p = FloatArray(3) { b[j * CompanionBody.STRIDE + it] }; arrayOf(into(rest[hip], p), into(rest[legs[0]], p), into(rest[legs[1]], p)) }
        var bad = 0f; var at = 0f
        for (f in 0 until (seconds / dt).toInt()) {
            val t = f * dt; val base = Model.base.copyOf(); val m = move(t); for (c in 0..2) base[12 + c] += m[c]
            val pose = clip.pose(if (seconds > clip.length) t % clip.length else t); for (i in pose.indices) if (!mo.isChain(i)) mo.setLocal(i, pose[i]); mo.update(dt, base, sc)
            if (t < 0.3f) continue
            val w = world(base) { i -> FloatArray(16).also { mo.getLocal(i, it) } }; val k = w[hip]; val size = sqrt(k[0] * k[0] + k[1] * k[1] + k[2] * k[2])
            //raiz, meio e barra de cada gomo: distância do eixo e altura, no espaço do quadril (em metros)
            val line = Array(12) { c -> Array(3) { val q = into(k, FloatArray(3) { n -> w[cloth[c][it]][12 + n] }); val a = 6.2831855f * c / 12; floatArrayOf((q[0] * sin(a) + q[2] * kotlin.math.cos(a)) * size, q[1] * size) } }
            for ((j, s) in skin.withIndex()) {
                val o = j * CompanionBody.STRIDE; val l = b[o + 3]; val r = b[o + 4]; val ps = arrayOf(out(k, s[0]), out(w[legs[0]], s[1]), out(w[legs[1]], s[2])); val q = into(k, FloatArray(3) { ps[0][it] * (1 - l - r) + ps[1][it] * l + ps[2][it] * r })
                val u = (atan2(q[0], q[2]) / 6.2831855f * 12 + 12) % 12; val i = u.toInt() % 12; val g = u - u.toInt(); val n = (i + 1) % 12
                val rr = FloatArray(3) { line[i][it][0] * (1 - g) + line[n][it][0] * g }; val yy = FloatArray(3) { line[i][it][1] * (1 - g) + line[n][it][1] * g }; val y = q[1] * size
                val e = if (y > yy[1]) 0 else 1; if (y > yy[e] || y < yy[e + 1]) continue
                val v = (yy[e] - y) / (yy[e] - yy[e + 1]); val over = hypot(q[0], q[2]) * size + b[o + 5] - (rr[e] * (1 - v) + rr[e + 1] * v)
                if (over > bad) { bad = over; at = t }
            }
        }
        return bad to at
    }

    /** no pulo a parte de trás abre para fora e sobe junto com a da frente (as coxas iam para a frente e puxavam ela para dentro), só até onde ainda cobre */
    @Test fun theBackOpensTogetherWithTheFront() {
        for (n in listOf("jump", "jump_b", "hi_happy")) {
            val clip = Model.clip(n); val mo = CompanionMotion(Model.names, Model.parent, Model.rest, Model.base); val sc = CompanionMotion.Scene(); val dt = 1f / 60f
            fun panel(k: Int) = IntArray(2) { mo.index("Skirt%02d_%s".format(k, if (it == 0) "0" else "e")) }
            val front = panel(0); val back = listOf(5, 6, 7).map { panel(it) }; var frontMost = 0f; var backMost = 0f; var backIn = 0f; val hips = mo.index("Hips")
            for (f in 0 until (clip.length / dt).toInt()) {
                val pose = clip.pose(f * dt); for (i in pose.indices) if (!mo.isChain(i)) mo.setLocal(i, pose[i]); mo.update(dt, Model.base, sc); if (f < 18) continue
                val w = world(Model.base) { i -> FloatArray(16).also { mo.getLocal(i, it) } }
                //ângulo da raiz até a barra, para fora do quadril (0 = pendendo reto)
                fun open(p: IntArray): Float { val r = w[p[0]]; val e = w[p[1]]; val ox = r[12] - w[hips][12]; val oz = r[14] - w[hips][14]; val l = hypot(ox, oz); return Math.toDegrees(atan2(((e[12] - r[12]) * ox + (e[14] - r[14]) * oz) / l, r[13] - e[13]).toDouble()).toFloat() }
                frontMost = maxOf(frontMost, open(front)); val b = back.map { open(it) }; backMost = maxOf(backMost, b.max()); backIn = minOf(backIn, b.min())
            }
            println("%-9s frente %.0f, trás %.0f, para dentro %.0f graus".format(n, frontMost, backMost, backIn))
            assertTrue("$n: a parte de trás quase não abriu ($backMost)", backMost > 42f); assertTrue("$n: abriu demais atrás ($backMost)", backMost < 66f); assertTrue("$n: foi puxada para dentro ($backIn)", backIn > -14f)
        }
    }

    /** as duas mechas da frente balançam com o cabelo, sobem no pulo e nunca passam por cima do rosto */
    @Test fun theFrontLocksMoveButNeverCoverHerFace() {
        for ((n, least) in listOf("idle" to 1f, "wave" to 4f, "back_twirl" to 6f, "hair_look_l" to 4f, "hi_happy" to 40f, "jump" to 40f, "jump_b" to 40f)) {
            val clip = Model.clip(n); val mo = CompanionMotion(Model.names, Model.parent, Model.rest, Model.base); val sc = CompanionMotion.Scene(); val dt = 1f / 60f; val head = mo.index("Head")
            val rest = world(Model.base) { Model.rest[it] }; val size = sqrt(rest[head][0] * rest[head][0] + rest[head][1] * rest[head][1] + rest[head][2] * rest[head][2]); var near = 1f; var most = 0f
            for (f in 0 until (clip.length / dt).toInt()) {
                val pose = clip.pose(f * dt); for (i in pose.indices) if (!mo.isChain(i)) mo.setLocal(i, pose[i]); mo.update(dt, Model.base, sc); if (f < 18) continue
                val w = world(Model.base) { i -> FloatArray(16).also { mo.getLocal(i, it) } }
                for ((k, sd) in listOf("LockL" to 1f, "LockR" to -1f)) {
                    fun at(m: Array<FloatArray>, b: String) = into(m[head], FloatArray(3) { c -> m[mo.index(k + b)][12 + c] })
                    val a = at(w, "_0"); val e = at(w, "_e"); val a0 = at(rest, "_0"); val e0 = at(rest, "_e"); val d = FloatArray(3) { e[it] - a[it] }; val d0 = FloatArray(3) { e0[it] - a0[it] }
                    fun len(v: FloatArray) = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
                    most = maxOf(most, Math.toDegrees(kotlin.math.acos(((d[0] * d0[0] + d[1] * d0[1] + d[2] * d0[2]) / len(d) / len(d0)).coerceIn(-1f, 1f)).toDouble()).toFloat())
                    near = minOf(near, at(w, "_1")[0] * sd * size, at(w, "_2")[0] * sd * size, e[0] * sd * size)
                }
            }
            println("%-12s balança até %.0f graus, a %.0f mm do meio do rosto".format(n, most, near * 1000))
            assertTrue("$n: as mechas quase não se mexem ($most)", most > least); assertTrue("$n: a mecha passou por cima do rosto ($near)", near > 0.018f)
        }
    }

    @Test fun theSkirtNeverEntersHerBody() {
        val all = ArrayList<String>()
        for (n in listOf("jump", "jump_b", "hi_happy", "hair_look_l", "foot_left", "foot_right", "back_bug_l", "back_push_r", "heel_kick_l", "back_twirl")) { val (d, t) = worst(n, Model.clip(n).length); println("%-12s %.1f mm em %.2f s".format(n, d * 1000, t)); if (d > 0.003f) all += "$n: ${d * 1000} mm em $t" }
        assertTrue("a saia entrou no corpo\n" + all.joinToString("\n"), all.isEmpty())
    }

    /** levada depressa para trás, para a frente e para os lados: o pano fica para trás por inércia, mas para no corpo */
    @Test fun movingBackwardsAndSideways() {
        val back = worst("idle", 4f) { t -> floatArrayOf(0f, 0f, 0.20f * sin(t * 7f)) }; val side = worst("idle", 4f) { t -> floatArrayOf(0.20f * sin(t * 7f), 0f, 0f) }; val hop = worst("idle", 4f) { t -> floatArrayOf(0.12f * sin(t * 5f), 0.10f * kotlin.math.abs(sin(t * 6f)), 0.12f * kotlin.math.cos(t * 5f)) }
        println("para trás %.1f mm, para os lados %.1f mm, pulando %.1f mm".format(back.first * 1000, side.first * 1000, hop.first * 1000))
        assertTrue("para trás: $back", back.first < 0.004f); assertTrue("para os lados: $side", side.first < 0.004f); assertTrue("pulando: $hop", hop.first < 0.004f)
    }
}
