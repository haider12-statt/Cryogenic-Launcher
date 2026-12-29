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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlin.math.tan

/** Toca em cada lugar dela com a câmera da sala e o modelo de verdade, parada em pé: cabeça, tronco, mãos e cada um dos pés. */
class CompanionHitTest {
    private val file = ByteBuffer.wrap(File("src/main/assets/companion/hyoka.glb").readBytes()).order(ByteOrder.LITTLE_ENDIAN)
    private val size = file.getInt(12)
    private val json: JsonObject = JsonParser.parseString(String(file.array(), 20, size, Charsets.UTF_8)).asJsonObject
    private val bin = 20 + size + 8
    private val nodes = json.getAsJsonArray("nodes").map { it.asJsonObject }
    private val names = nodes.map { it["name"]?.asString ?: "" }

    /** o primeiro valor de uma trilha da animação */
    private fun first(accessor: Int, n: Int): FloatArray {
        val a = json.getAsJsonArray("accessors")[accessor].asJsonObject; val v = json.getAsJsonArray("bufferViews")[a["bufferView"].asInt].asJsonObject
        val at = bin + (v["byteOffset"]?.asInt ?: 0) + (a["byteOffset"]?.asInt ?: 0)
        return if (a["componentType"].asInt == 5126) FloatArray(n) { file.getFloat(at + it * 4) } else FloatArray(n) { file.getShort(at + it * 2) / 32767f }
    }

    /** cada osso no mundo, no começo de uma animação */
    private fun pose(clip: String): Map<String, DoubleArray> {
        fun arr(o: JsonObject, k: String, d: FloatArray) = o.getAsJsonArray(k)?.map { it.asFloat }?.toFloatArray() ?: d
        val t = nodes.map { arr(it, "translation", floatArrayOf(0f, 0f, 0f)) }.toTypedArray(); val r = nodes.map { arr(it, "rotation", floatArrayOf(0f, 0f, 0f, 1f)) }.toTypedArray(); val s = nodes.map { arr(it, "scale", floatArrayOf(1f, 1f, 1f)) }
        val an = json.getAsJsonArray("animations").map { it.asJsonObject }.first { it["name"].asString == clip }; val sm = an.getAsJsonArray("samplers")
        for (c in an.getAsJsonArray("channels").map { it.asJsonObject }) {
            val tg = c.getAsJsonObject("target"); val out = sm[c["sampler"].asInt].asJsonObject["output"].asInt
            when (tg["path"].asString) { "translation" -> t[tg["node"].asInt] = first(out, 3); "rotation" -> r[tg["node"].asInt] = first(out, 4) }
        }
        val parent = IntArray(nodes.size) { -1 }; nodes.forEachIndexed { i, n -> n.getAsJsonArray("children")?.forEach { parent[it.asInt] = i } }
        fun local(i: Int): Array<DoubleArray> {
            nodes[i].getAsJsonArray("matrix")?.let { m -> return Array(4) { row -> DoubleArray(4) { m[it * 4 + row].asDouble } } }
            val (x, y, z, w) = r[i].map { it.toDouble() }; val k = s[i].map { it.toDouble() }; val l = sqrt(x * x + y * y + z * z + w * w); val a = x / l; val b = y / l; val c = z / l; val d = w / l
            return arrayOf(
                doubleArrayOf((1 - 2 * (b * b + c * c)) * k[0], 2 * (a * b - c * d) * k[1], 2 * (a * c + b * d) * k[2], t[i][0].toDouble()),
                doubleArrayOf(2 * (a * b + c * d) * k[0], (1 - 2 * (a * a + c * c)) * k[1], 2 * (b * c - a * d) * k[2], t[i][1].toDouble()),
                doubleArrayOf(2 * (a * c - b * d) * k[0], 2 * (b * c + a * d) * k[1], (1 - 2 * (a * a + b * b)) * k[2], t[i][2].toDouble()), doubleArrayOf(0.0, 0.0, 0.0, 1.0))
        }
        val world = HashMap<Int, Array<DoubleArray>>()
        fun at(i: Int): Array<DoubleArray> = world.getOrPut(i) { val m = local(i); if (parent[i] < 0) m else { val p = at(parent[i]); Array(4) { a -> DoubleArray(4) { b -> (0..3).sumOf { p[a][it] * m[it][b] } } } } }
        return CompanionHit.BONES.associateWith { n -> val m = at(names.indexOf(n)); doubleArrayOf(m[0][3], m[1][3], m[2][3]) }
    }

    private val eye = doubleArrayOf(0.0, 0.98, 4.2)
    private val h = 1080.0; private val w = 1100.0
    /** a câmera da sala: lookAt(0, .98, 4.2 -> 0, .80, .25), 28 graus */
    private fun screen(p: DoubleArray): FloatArray {
        val l = sqrt(0.18 * 0.18 + 3.95 * 3.95); val fy = -0.18 / l; val fz = -3.95 / l
        val y = p[1] - eye[1]; val z = p[2] - eye[2]; val depth = y * fy + z * fz; val up = y * -fz + z * fy; val k = h / 2 / tan(Math.toRadians(14.0))
        return floatArrayOf((w / 2 + p[0] / depth * k).toFloat(), (h / 2 - up / depth * k).toFloat())
    }

    @Test fun everyBoneIsInTheModel() { for (b in CompanionHit.BONES) assertTrue("$b não existe no hyoka.glb", b in names) }

    @Test fun eachPlaceAnswers() {
        val b = pose("idle"); val hit = CompanionHit(b::get, ::screen, eye)
        fun tap(p: DoubleArray, dx: Float = 0f, dy: Float = 0f) = screen(p).let { hit.test(it[0] + dx, it[1] + dy) }
        fun mix(p: DoubleArray, q: DoubleArray, u: Double) = DoubleArray(3) { p[it] + (q[it] - p[it]) * u }
        for ((side, id) in listOf("Left" to CompanionHit.LEFT_FOOT, "Right" to CompanionHit.RIGHT_FOOT)) {
            val ankle = b.getValue(side + "Foot"); val toe = b.getValue(side + "ToeBase"); val knee = b.getValue(side + "Leg")
            //cano, tornozelo, meio, bico, e a sola; e uns pixels para cada lado, que dedo não é mira
            for (p in listOf(mix(ankle, knee, 0.25), ankle, mix(ankle, toe, 0.5), toe, mix(ankle, toe, 1.4))) for (dx in listOf(-28f, 0f, 28f)) assertEquals("$side ${p.toList()} $dx", id, tap(p, dx))
        }
        assertTrue("o pé esquerdo dela aparece do lado direito", screen(b.getValue("LeftFoot"))[0] > screen(b.getValue("RightFoot"))[0])
        assertEquals(CompanionHit.HEAD, tap(b.getValue("Head"), dy = -60f))
        assertEquals(CompanionHit.BODY, tap(mix(b.getValue("neck"), b.getValue("Hips"), 0.6)))
        assertEquals(CompanionHit.BODY, tap(b.getValue("RightHand")))
        //de costas, a cabeça inteira e o cabelo até o ombro são do cabelo; as costas e os braços vistos por trás não fazem ela pular
        val turned = b.mapValues { (_, p) -> doubleArrayOf(-p[0], p[1], 0.68 - p[2]) }; val behind = CompanionHit(turned::get, ::screen, eye)
        fun back(p: DoubleArray, dx: Float = 0f, dy: Float = 0f) = screen(p).let { behind.test(it[0] + dx, it[1] + dy) }
        val head = turned.getValue("Head")
        for (up in listOf(0.26, 0.14, 0.05, -0.04)) for (dx in listOf(-40f, 0f, 40f)) assertEquals("cabelo em $up, $dx", CompanionHit.HEAD_BACK, back(doubleArrayOf(head[0], head[1] + up, head[2]), dx))
        for (u in listOf(0.3, 0.5, 0.6)) assertEquals("costas em $u", CompanionHit.BACK, back(mix(turned.getValue("neck"), turned.getValue("Hips"), u)))
        for (n in listOf("LeftArm", "RightArm")) assertEquals("$n por trás", CompanionHit.BACK, back(turned.getValue(n), dy = 20f))
        for (n in listOf("LeftHand", "RightHand")) assertEquals("$n por trás", CompanionHit.NONE, back(turned.getValue(n)))
        //da cintura para baixo não é mais costas
        for (u in listOf(0.93, 0.99, 1.1, 1.3)) assertEquals("abaixo da cintura em $u", CompanionHit.NONE, back(mix(turned.getValue("neck"), turned.getValue("Hips"), u)))
        //girando: o tronco responde enquanto a pessoa vê a frente dela, e para de responder quando só vê as costas
        for (deg in 0..355 step 5) {
            val c = kotlin.math.cos(Math.toRadians(deg.toDouble())); val q = kotlin.math.sin(Math.toRadians(deg.toDouble()))
            val r = b.mapValues { (_, p) -> doubleArrayOf(p[0] * c + (p[2] - 0.34) * q, p[1], 0.34 - p[0] * q + (p[2] - 0.34) * c) }
            val got = CompanionHit(r::get, ::screen, eye).let { h -> screen(mix(r.getValue("neck"), r.getValue("Hips"), 0.6)).let { h.test(it[0], it[1]) } }
            if (deg <= 80 || deg >= 280) assertEquals("giro $deg", CompanionHit.BODY, got) else if (deg in 100..260) assertEquals("giro $deg", CompanionHit.BACK, got)
        }
        //de lado, a metade de trás do corpo é costas e a da frente não: vale para os dois lados
        for ((deg, front) in listOf(90 to 1, 100 to 1, 80 to 1, 270 to -1, 260 to -1, 280 to -1)) {
            val c = kotlin.math.cos(Math.toRadians(deg.toDouble())); val q = kotlin.math.sin(Math.toRadians(deg.toDouble()))
            val r = b.mapValues { (_, p) -> doubleArrayOf(p[0] * c + (p[2] - 0.34) * q, p[1], 0.34 - p[0] * q + (p[2] - 0.34) * c) }
            val h = CompanionHit(r::get, ::screen, eye); val m = screen(mix(r.getValue("neck"), r.getValue("Hips"), 0.5))
            assertEquals("de lado $deg, atrás", CompanionHit.BACK, h.test(m[0] - front * 34f, m[1])); assertEquals("de lado $deg, na frente", CompanionHit.BODY, h.test(m[0] + front * 34f, m[1]))
        }
        //os pés por trás são outra coisa: de costas a bota inteira; de lado, só a metade do calcanhar
        for ((side, id) in listOf("Left" to CompanionHit.LEFT_HEEL, "Right" to CompanionHit.RIGHT_HEEL)) {
            val ankle = turned.getValue(side + "Foot"); val toe = turned.getValue(side + "ToeBase"); val knee = turned.getValue(side + "Leg")
            for (p in listOf(mix(ankle, knee, 0.25), ankle, mix(ankle, toe, 0.5))) for (dx in listOf(-24f, 0f, 24f)) assertEquals("$side por trás ${p.toList()} $dx", id, back(p, dx))
        }
        for (deg in listOf(90, 270)) {
            val c = kotlin.math.cos(Math.toRadians(deg.toDouble())); val q = kotlin.math.sin(Math.toRadians(deg.toDouble()))
            val r = b.mapValues { (_, p) -> doubleArrayOf(p[0] * c + (p[2] - 0.34) * q, p[1], 0.34 - p[0] * q + (p[2] - 0.34) * c) }; val h = CompanionHit(r::get, ::screen, eye)
            val near = if (deg == 90) "Right" else "Left"; val ankle = screen(r.getValue(near + "Foot")); val tip = screen(mix(r.getValue(near + "Foot"), r.getValue(near + "ToeBase"), 1.5))
            assertTrue("calcanhar de lado $deg", h.test(ankle[0], ankle[1]) in listOf(CompanionHit.LEFT_HEEL, CompanionHit.RIGHT_HEEL))
            assertTrue("bico de lado $deg", h.test(tip[0], tip[1]) in listOf(CompanionHit.LEFT_FOOT, CompanionHit.RIGHT_FOOT))
        }
        //saia e pernas não têm reação, nem o fundo
        assertEquals(CompanionHit.NONE, tap(mix(b.getValue("Hips"), b.getValue("LeftLeg"), 0.6)))
        assertEquals(CompanionHit.NONE, hit.test(40f, 900f))
    }

    /** O botão do Discord na palma: o toque vale em cima dele (mesmo torto) e um pouquinho para fora, nunca longe. */
    @Test fun theButtonOnHerPalm() {
        val c = floatArrayOf(500f, 400f); val r = floatArrayOf(620f, 420f); val u = floatArrayOf(493f, 358f)
        CompanionHit.within(500f, 400f, c, r, u)!!.let { (x, y) -> assertEquals(0f, x, 0.01f); assertEquals(0f, y, 0.01f) }
        CompanionHit.within(560f, 410f, c, r, u)!!.let { (x, y) -> assertEquals(0.5f, x, 0.01f); assertEquals(0f, y, 0.01f) }
        assertTrue(CompanionHit.within(630f, 422f, c, r, u) != null && CompanionHit.within(491f, 346f, c, r, u) != null)
        for ((x, y) in listOf(660f to 426f, 500f to 480f, 500f to 330f, 340f to 380f)) assertEquals("$x $y", null, CompanionHit.within(x, y, c, r, u))
        assertEquals(null, CompanionHit.within(500f, 400f, c, c, c)); assertEquals(null, CompanionHit.within(1f, 1f, c, null, u))
    }
}
