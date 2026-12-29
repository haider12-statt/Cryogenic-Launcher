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

import com.google.gson.JsonParser
import com.russoviller.cryogenic.assistant.HyokaLines
import com.russoviller.cryogenic.assistant.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** Mexeram no cabelo dela, com ela de costas em qualquer ângulo: ela olha pelo ombro mais perto e o rosto acha a pessoa. */
class CompanionTouchTest {
    /** quanto o rosto dela já vira na animação, medido no modelo */
    private val drawn = 125f

    @Test fun looksOverTheNearestShoulder() {
        for (turns in listOf(-720f, -360f, 0f, 360f, 1080f)) {
            assertEquals(1, CompanionTouch.side(turns - 100f)); assertEquals(1, CompanionTouch.side(turns - 170f))
            assertEquals(-1, CompanionTouch.side(turns + 100f)); assertEquals(-1, CompanionTouch.side(turns + 170f))
            for (yaw in 90..270 step 5) {
                val y = turns + yaw; val side = CompanionTouch.side(y); val face = y + side * drawn + CompanionTouch.extra(y, side)
                val off = abs(((face % 360f) + 540f) % 360f - 180f)
                assertTrue("giro $yaw: o rosto ficou a $off graus da pessoa", off < 40f)
            }
        }
    }

    /** tocaram num pé por trás: bem de costas ela mexe o pé que foi tocado, e o rosto acha a pessoa do mesmo jeito */
    @Test fun movesTheFootThatWasTouched() {
        for (yaw in listOf(180f, 160f, 200f, -180f, 540f)) { assertEquals(1, CompanionTouch.heelSide(yaw, true)); assertEquals(-1, CompanionTouch.heelSide(yaw, false)) }
        for (yaw in listOf(100f, 140f, 220f, 260f)) for (left in listOf(true, false)) assertEquals(CompanionTouch.side(yaw), CompanionTouch.heelSide(yaw, left))
        for (yaw in 90..270 step 5) for (left in listOf(true, false)) {
            val side = CompanionTouch.heelSide(yaw.toFloat(), left); val face = yaw + side * drawn + CompanionTouch.extra(yaw.toFloat(), side)
            val off = abs(((face % 360f) + 540f) % 360f - 180f); assertTrue("giro $yaw: o rosto ficou a $off graus da pessoa", off < 40f)
        }
    }

    /** ela não dá um pulo de lado se ainda vier girando um pouco quando a animação começa */
    @Test fun turnsSmoothlyWithTheBody() {
        var last = CompanionTouch.extra(150f, -1); for (i in 1..70) { val now = CompanionTouch.extra(150f + i, -1); assertTrue(abs(now - last) < 1.1f); last = now }
    }

    @Test fun everyReactionHasItsAnimation() {
        val file = ByteBuffer.wrap(File("src/main/assets/companion/hyoka.glb").readBytes()).order(ByteOrder.LITTLE_ENDIAN); val size = file.getInt(12)
        val json = JsonParser.parseString(String(file.array(), 20, size, Charsets.UTF_8)).asJsonObject; val accessors = json.getAsJsonArray("accessors")
        val length = json.getAsJsonArray("animations").map { it.asJsonObject }.associate { a -> a["name"].asString to accessors[a.getAsJsonArray("samplers")[0].asJsonObject["input"].asInt].asJsonObject.getAsJsonArray("max")[0].asFloat }
        for (l in Lang.entries) for (spot in HyokaLines.Spot.entries) for (t in HyokaLines.touches(spot, l)) for (n in if (spot.behind) listOf(CompanionTouch.sided(t.scene, 1), CompanionTouch.sided(t.scene, -1)) else listOf(t.scene)) {
            assertTrue("$n sem animação", n in length); val s = CompanionTouch.SCENES[n]; assertTrue("$n sem rosto", s != null)
            //o rosto volta para a frente antes de a próxima animação entrar
            assertEquals(n, 0f, s!!.looking(length.getValue(n) - 0.5f), 0f)
        }
        //as falas soltas que têm uma animação só delas
        for (l in Lang.entries) for (n in HyokaLines.remarks(l).mapNotNull { it.anim }) assertTrue("$n sem animação", n in length)
        assertTrue("secret" in CompanionTouch.SCENES)
        assertEquals("cabelo, costas e pés por trás: quatro reações cada, para os dois lados", 24, CompanionTouch.BEHIND.size)
        for (n in CompanionTouch.BEHIND.keys) { var last = 0f; for (i in 0..700) { val v = CompanionTouch.BEHIND.getValue(n).looking(i / 100f); assertTrue(abs(v - last) < 0.05f); last = v } }
    }

    /** Nenhum osso vira de um quadro para o outro: um cotovelo ou um punho que troca de lado de repente aparece na tela como um tranco. */
    @Test fun noJointSnaps() {
        val file = ByteBuffer.wrap(File("src/main/assets/companion/hyoka.glb").readBytes()).order(ByteOrder.LITTLE_ENDIAN); val size = file.getInt(12); val bin = 20 + size + 8
        val json = JsonParser.parseString(String(file.array(), 20, size, Charsets.UTF_8)).asJsonObject; val views = json.getAsJsonArray("bufferViews"); val nodes = json.getAsJsonArray("nodes")
        fun read(accessor: Int, n: Int): Array<FloatArray> {
            val a = json.getAsJsonArray("accessors")[accessor].asJsonObject; val v = views[a["bufferView"].asInt].asJsonObject; val real = a["componentType"].asInt == 5126; val unit = if (real) 4 else 2
            val at = bin + (v["byteOffset"]?.asInt ?: 0) + (a["byteOffset"]?.asInt ?: 0); val step = v["byteStride"]?.asInt ?: (unit * n)
            return Array(a["count"].asInt) { k -> FloatArray(n) { val p = at + k * step + it * unit; if (real) file.getFloat(p) else file.getShort(p) / 32767f } }
        }
        val bad = ArrayList<String>()
        for (an in json.getAsJsonArray("animations").map { it.asJsonObject }) for (c in an.getAsJsonArray("channels").map { it.asJsonObject }) {
            val to = c.getAsJsonObject("target"); if (to["path"].asString != "rotation") continue
            val s = an.getAsJsonArray("samplers")[c["sampler"].asInt].asJsonObject; val t = read(s["input"].asInt, 1); val q = read(s["output"].asInt, 4); var worst = 0.0; var at = 0f
            for (k in 1 until t.size) {
                val dt = t[k][0] - t[k - 1][0]; if (dt < 0.004f) continue
                val v = Math.toDegrees(2 * kotlin.math.acos(abs((0..3).sumOf { (q[k][it] * q[k - 1][it]).toDouble() }).coerceAtMost(1.0))) / dt; if (v > worst) { worst = v; at = t[k][0] }
            }
            if (worst > 2_400) bad += "${an["name"].asString}: ${nodes[to["node"].asInt].asJsonObject["name"].asString} a ${worst.toInt()} graus/s em $at"
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }
}
