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

import android.content.Context
import com.google.android.filament.Box
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Scene
import com.google.android.filament.VertexBuffer
import com.russoviller.cryogenic.utils.logging.Logger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * As partículas dos botões e do menu dela. Só a conta, sem Android: dá para testar fora do aparelho.
 *
 * Juntando o frio, elas vêm de longe em espiral e entram na luz, e os dedos da mão de cima deixam um rastro; quando o botão se
 * abre, um estouro de flocos que perdem força e caem devagar; com ele na palma, uns pontinhos sobem da mão até ele; no toque,
 * faíscas saem de onde o dedo encostou; guardando, ele vira neve.
 */
internal class SparkField(private val random: Random = Random.Default) {
    private class Spark {
        var kind = 0; var age = 0f; var life = 0f; var size = 0f; var white = 0f; var bright = 1f; var spin = 0f; var turn = 0f; var free = true; var drag = 3f; var fall = 0.2f
        val p = FloatArray(3); val v = FloatArray(3)
        //em espiral: distância, ângulo, altura e quanto gira até chegar no meio
        var r0 = 0f; var a0 = 0f; var h0 = 0f; var w = 0f
    }
    private val live = ArrayList<Spark>(MAX)
    private val pool = ArrayList<Spark>()
    private var owe = 0f; private var oweTrail = 0f; private var oweIdle = 0f
    private var phase = 0
    private var waving = false
    private val tip = FloatArray(3); private val tipVel = FloatArray(3); private var tipFresh = true
    private var glow = 0f; private var palmGlow = 0f; private var time = 0f
    private val core = FloatArray(3); private val palm = FloatArray(3)
    val active: Boolean get() = live.isNotEmpty() || glow > 0.01f || palmGlow > 0.01f

    fun clear() { pool += live; live.clear(); glow = 0f; palmGlow = 0f; phase = 0; tipFresh = true; waving = false; owe = 0f; oweTrail = 0f; oweIdle = 0f }

    private fun rnd(a: Float, b: Float) = a + (b - a) * random.nextFloat()
    private fun add(kind: Int, life: Float, size: Float, white: Float): Spark? {
        if (live.size >= MAX) return null
        val s = pool.removeLastOrNull() ?: Spark()
        s.kind = kind; s.age = 0f; s.life = life; s.size = size; s.white = white; s.bright = 1f; s.spin = rnd(-2.6f, 2.6f); s.turn = rnd(0f, TAU); s.free = true; s.drag = 3f; s.fall = 0.2f
        live += s; return s
    }

    /** [hand] = pontas dos dedos da mão que faz a mágica (null = não acompanha); [browsing] = ela está passando o dedo no menu. */
    fun update(dt: Float, prop: CompanionErrand.Prop, hand: FloatArray?, browsing: Boolean = false) {
        time += dt
        val now = prop.phase
        for (c in 0..2) { core[c] = prop.center[c]; palm[c] = prop.hand[c] }
        if (now == 2 && phase == 1 || prop.sparkle) { prop.sparkle = false; bloom() }
        if (now == 3 && phase != 3) phase = 3
        if (now == 0 && phase == 3) burst(26, 0.16f, 0.52f, 0.5f)
        phase = now
        val wave = now == 2 && prop.wave >= 0f
        if (wave && !waving) touched(prop)
        waving = wave

        // ---- o que nasce ----
        if (now == 1) {
            val k = (prop.since / 1.3f).coerceIn(0f, 1f)
            owe += dt * (16f + 58f * k)
            while (owe > 1f) { owe -= 1f; spiral(k) }
        }
        if (now == 3) { owe += dt * 60f; while (owe > 1f) { owe -= 1f; crumble(prop) } }
        if (now == 2) { oweIdle += dt * 5.5f; while (oweIdle > 1f) { oweIdle -= 1f; rise() } }
        trail(dt, hand, browsing || now == 1 || (now == 2 && prop.since < 1.5f))
        glow += ((if (now == 1) 0.55f * (prop.since / 1.4f).coerceIn(0f, 1f) else if (now == 3) 0.35f * prop.heat else 0.75f * prop.heat) - glow) * (1f - exp(-dt * 9f))
        palmGlow += ((when (now) { 1 -> if (prop.cup) 0.55f * (prop.since / 0.9f).coerceIn(0f, 1f) else 0f; 2 -> 0.34f + 0.05f * sin(time * 2.1f); else -> 0f }) - palmGlow) * (1f - exp(-dt * 5f))

        // ---- o que anda ----
        var i = 0
        while (i < live.size) {
            val s = live[i]; s.age += dt
            if (s.age >= s.life) { pool += s; live[i] = live[live.size - 1]; live.removeAt(live.size - 1); continue }
            if (s.free) {
                val k = exp(-s.drag * dt)
                for (c in 0..2) s.v[c] *= k
                s.v[1] -= s.fall * dt
                val f = if (s.kind == 2) 0.10f else 0.04f
                s.p[0] += (s.v[0] + f * sin(time * 2.3f + s.a0)) * dt; s.p[1] += s.v[1] * dt; s.p[2] += (s.v[2] + f * cos(time * 1.9f + s.a0)) * dt
                s.turn += s.spin * dt
            } else {
                //espiral: devagar no começo, cada vez mais rápido, e a volta fica mais fechada
                val u = s.age / s.life; val r = s.r0 * (1f - u.pow(2.1f)); val a = s.a0 + s.w * (0.45f * u + 0.55f * u * u * u); val h = s.h0 * (1f - u.pow(1.7f))
                val x = core[0] + r * cos(a); val y = core[1] + h; val z = core[2] + r * sin(a) * 0.8f
                if (s.age > dt * 1.5f) { s.v[0] = (x - s.p[0]) / dt; s.v[1] = (y - s.p[1]) / dt; s.v[2] = (z - s.p[2]) / dt }
                s.p[0] = x; s.p[1] = y; s.p[2] = z
            }
            i++
        }
    }

    private fun spiral(k: Float) {
        val s = add(if (random.nextFloat() < 0.24f) 2 else if (random.nextFloat() < 0.55f) 3 else 0, rnd(0.75f, 1.25f), rnd(0.006f, 0.012f), rnd(0f, 0.5f)) ?: return
        if (s.kind == 2) s.size *= 1.35f
        s.free = false; s.r0 = rnd(0.13f, 0.20f + 0.10f * k); s.a0 = rnd(0f, TAU); s.h0 = rnd(-0.03f, 0.20f); s.w = rnd(3.6f, 6.4f)
        for (c in 0..2) s.v[c] = 0f
    }

    private fun toss(kind: Int, life: Float, size: Float, speed: Float, up: Float): Spark? {
        val s = add(kind, life, size, rnd(0.1f, 0.8f)) ?: return null
        val a = rnd(0f, TAU); val e = rnd(-0.55f, 0.55f); val c = cos(e)
        s.p[0] = core[0]; s.p[1] = core[1]; s.p[2] = core[2]
        s.v[0] = cos(a) * c * speed; s.v[1] = sin(a) * c * speed + up; s.v[2] = sin(e) * speed; s.a0 = rnd(0f, TAU)
        return s
    }

    /** O botão se abriu: flocos e riscos pra todo lado, mais pros lados do que pra cima. */
    private fun bloom() {
        repeat(20) { toss(2, rnd(1.3f, 2.5f), rnd(0.009f, 0.019f), rnd(0.35f, 0.95f), 0.12f)?.let { it.v[0] *= 1.35f; it.drag = 2.7f; it.fall = 0.24f } }
        repeat(18) { toss(3, rnd(0.35f, 0.7f), rnd(0.010f, 0.018f), rnd(0.8f, 1.6f), 0.05f)?.let { it.v[0] *= 1.3f; it.drag = 4.2f; it.fall = 0f } }
        repeat(16) { toss(if (random.nextBoolean()) 1 else 0, rnd(0.8f, 1.7f), rnd(0.008f, 0.020f), rnd(0.2f, 0.75f), 0.08f)?.let { it.v[0] *= 1.4f; it.drag = 2.8f; it.fall = 0.10f } }
    }

    private fun burst(n: Int, slow: Float, fast: Float, life: Float) {
        repeat(n) { k -> toss(if (k % 3 == 0) 0 else 2, rnd(life + 0.4f, life + 1.5f), rnd(0.007f, 0.015f), rnd(slow, fast), 0.10f)?.let { it.drag = 2.4f; it.fall = 0.30f } }
    }

    /** O dedo encostou: faíscas a partir do ponto do toque. */
    private fun touched(prop: CompanionErrand.Prop) {
        val x = prop.touchX * PLAY; val a = prop.facing / 57.29578f
        repeat(22) { k ->
            toss(if (k % 3 == 0) 1 else if (k % 3 == 1) 3 else 2, rnd(0.35f, 1.0f), rnd(0.007f, 0.015f), rnd(0.30f, 0.95f), 0.05f)?.let {
                it.p[0] += cos(a) * x; it.p[2] -= sin(a) * x; it.drag = 3.6f; it.fall = if (it.kind == 2) 0.3f else 0.05f
                it.p[0] += sin(a) * 0.016f; it.p[2] += cos(a) * 0.016f
            }
        }
    }

    /** Virando neve: os flocos se soltam do corpo do botão e caem. */
    private fun crumble(prop: CompanionErrand.Prop) {
        val s = add(if (random.nextFloat() < 0.7f) 2 else 0, rnd(0.8f, 1.8f), rnd(0.007f, 0.014f), rnd(0.2f, 0.8f)) ?: return
        val a = prop.facing / 57.29578f; val x = rnd(-0.13f, 0.13f) * prop.open.coerceIn(0.15f, 1f)
        s.p[0] = core[0] + cos(a) * x; s.p[1] = core[1] + rnd(-0.03f, 0.03f); s.p[2] = core[2] - sin(a) * x + 0.02f
        s.v[0] = rnd(-0.10f, 0.10f); s.v[1] = rnd(0.0f, 0.16f); s.v[2] = rnd(0f, 0.12f); s.drag = 1.6f; s.fall = 0.34f; s.a0 = rnd(0f, TAU)
    }

    /** Parado na palma: um pontinho ou floquinho sobe da mão e some em volta dele. */
    private fun rise() {
        val s = add(if (random.nextFloat() < 0.35f) 2 else if (random.nextFloat() < 0.5f) 1 else 0, rnd(1.0f, 1.9f), rnd(0.005f, 0.011f), rnd(0.2f, 0.8f)) ?: return
        s.p[0] = palm[0] + rnd(-0.07f, 0.12f); s.p[1] = palm[1] + rnd(0.0f, 0.02f); s.p[2] = palm[2] + rnd(-0.02f, 0.05f)
        s.v[0] = rnd(-0.02f, 0.02f); s.v[1] = rnd(0.06f, 0.13f); s.v[2] = rnd(0f, 0.02f); s.drag = 0.5f; s.fall = 0f; s.a0 = rnd(0f, TAU); s.bright = 0.8f
    }

    /** Os dedos deixam um rastro brilhante quando a mão anda depressa. */
    private fun trail(dt: Float, hand: FloatArray?, on: Boolean) {
        if (hand == null) { tipFresh = true; return }
        if (tipFresh) { tipFresh = false; hand.copyInto(tip); tipVel.fill(0f); return }
        for (c in 0..2) tipVel[c] = (hand[c] - tip[c]) / max(dt, 1e-3f)
        val fast = sqrt(tipVel[0] * tipVel[0] + tipVel[1] * tipVel[1] + tipVel[2] * tipVel[2])
        if (on && fast > 0.10f && fast < 6f) {
            oweTrail += dt * min(120f, 26f + fast * 95f)
            while (oweTrail > 1f) {
                oweTrail -= 1f
                val s = add(if (random.nextFloat() < 0.18f) 2 else if (random.nextFloat() < 0.25f) 1 else 0, rnd(0.45f, 1.05f), rnd(0.006f, 0.013f), rnd(0.1f, 0.8f)) ?: return
                //espalhadas pelo caminho que o dedo fez neste quadro: sem buracos no rastro
                val f = random.nextFloat()
                for (c in 0..2) { s.p[c] = tip[c] + (hand[c] - tip[c]) * f + rnd(-0.006f, 0.006f); s.v[c] = tipVel[c] * 0.12f + rnd(-0.03f, 0.03f) }
                s.drag = 2.2f; s.fall = 0.14f; s.a0 = rnd(0f, TAU)
            }
        }
        hand.copyInto(tip)
    }

    /** Escreve os quadradinhos (4 vértices de 9 números cada) e devolve quantos são. */
    fun write(out: ByteBuffer): Int {
        var n = 0
        fun quad(p: FloatArray, dy: Float, sx: Float, sy: Float, turn: Float, bright: Float, look: Float) {
            val c = cos(turn); val s = sin(turn)
            for (k in 0..3) {
                val x = if (k == 1 || k == 2) 1f else -1f; val y = if (k >= 2) 1f else -1f
                out.putFloat(p[0]).putFloat(p[1] + dy).putFloat(p[2]).putFloat(x).putFloat(y)
                out.putFloat(x * sx * c - y * sy * s).putFloat(x * sx * s + y * sy * c).putFloat(bright).putFloat(look)
            }
            n++
        }
        if (palmGlow > 0.01f) quad(palm, 0.004f, 0.105f, 0.030f, 0.06f, palmGlow, 4.05f)
        if (glow > 0.01f) quad(core, 0f, 0.150f, 0.120f, 0f, glow, 4.15f)
        for (s in live) {
            val u = s.age / s.life
            val fade = if (s.free) smooth(u / 0.10f) * (1f - smooth((u - 0.45f) / 0.55f)) else smooth(u / 0.28f) * (1f - smooth((u - 0.90f) / 0.10f))
            val blink = if (s.kind == 1) 0.55f + 0.45f * sin(s.age * 13f + s.a0) else 1f
            val size = s.size * when { s.kind == 1 -> 1.5f * (0.6f + 0.4f * blink); s.free -> 1f - 0.25f * u; else -> 1.1f - 0.45f * u }
            var turn = s.turn; var sx = size; var sy = size
            if (s.kind == 3) {
                val v = sqrt(s.v[0] * s.v[0] + s.v[1] * s.v[1]); turn = atan2(s.v[1], s.v[0])
                sx = size * (1.2f + min(3.4f, v * 3.2f)); sy = size * 0.34f
            }
            quad(s.p, 0f, sx, sy, turn, (fade * s.bright * (0.4f + 0.6f * blink)).coerceIn(0f, 1f), s.kind + (s.white + (if (s.free) 0f else 0.4f * u)).coerceIn(0f, 0.98f))
        }
        return n
    }
    private fun smooth(x: Float): Float { val k = x.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }

    companion object {
        const val MAX = 210
        /** as partículas e os dois clarões */
        const val QUADS = MAX + 2
        const val FLOATS = 9
        private const val TAU = (2 * PI).toFloat()
        private const val PLAY = 0.60f
    }
}

/** Desenha as partículas do [SparkField] numa malha só, refeita a cada quadro. */
internal class CompanionSparks(private val context: Context) {
    private val field = SparkField()
    private var material: Material? = null
    private var look: MaterialInstance? = null
    private var vertices: VertexBuffer? = null
    private var indices: IndexBuffer? = null
    private var entity = 0
    private var shown = false
    /** O motor lê a memória um ou mais quadros depois e avisa quando terminou: nunca se escreve numa que ainda está em uso. */
    private class Page {
        val data: ByteBuffer = ByteBuffer.allocateDirect(SparkField.QUADS * 4 * STRIDE).order(ByteOrder.nativeOrder())
        val busy = AtomicBoolean(false)
        val done = Runnable { busy.set(false) }
    }
    private val pages = ArrayList<Page>()
    private val rightNow = Executor { it.run() }
    private fun page(): Page? = pages.firstOrNull { !it.busy.get() } ?: if (pages.size < 6) Page().also { pages += it } else null

    fun load(engine: Engine) {
        runCatching {
            val src = context.assets.open("companion/button/spark.filamat").use { it.readBytes() }
                .let { ByteBuffer.allocateDirect(it.size).order(ByteOrder.nativeOrder()).put(it).also { b -> b.flip() } }
            material = Material.Builder().payload(src, src.remaining()).build(engine)
            val l = material!!.createInstance().also { look = it }
            val vb = VertexBuffer.Builder().vertexCount(SparkField.QUADS * 4).bufferCount(1)
                .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, STRIDE)
                .attribute(VertexBuffer.VertexAttribute.UV0, 0, VertexBuffer.AttributeType.FLOAT2, 12, STRIDE)
                .attribute(VertexBuffer.VertexAttribute.CUSTOM0, 0, VertexBuffer.AttributeType.FLOAT4, 20, STRIDE)
                .build(engine).also { vertices = it }
            val order = ByteBuffer.allocateDirect(SparkField.QUADS * 6 * 2).order(ByteOrder.nativeOrder())
            for (k in 0 until SparkField.QUADS) for (c in QUAD) order.putShort((k * 4 + c).toShort())
            order.flip()
            val ib = IndexBuffer.Builder().indexCount(SparkField.QUADS * 6).bufferType(IndexBuffer.Builder.IndexType.USHORT).build(engine).also { indices = it }
            ib.setBuffer(engine, order)
            val e = EntityManager.get().create()
            RenderableManager.Builder(1).boundingBox(Box(0f, 1f, 0.3f, 2f, 2f, 2f))
                .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib).material(0, l)
                .culling(false).castShadows(false).receiveShadows(false).priority(7).build(engine, e)
            entity = e
        }.onFailure { Logger.warning("CompanionSparks", "spark material unavailable", it); entity = 0 }
    }

    fun update(engine: Engine, scene: Scene, prop: CompanionErrand.Prop, browsing: Boolean, hand: FloatArray?, color: FloatArray, dt: Float) {
        val vb = vertices ?: return
        if (entity == 0) return
        if (prop.palm || prop.sparkle || browsing || field.active) field.update(dt, prop, hand, browsing)
        val show = field.active
        val page = if (show) page() else null
        if (page != null) {
            val b = page.data; b.clear(); val n = field.write(b); b.flip()
            page.busy.set(true); vb.setBufferAt(engine, 0, b, 0, 0, rightNow, page.done)
            look?.setParameter("color", color[0], color[1], color[2])
            val rm = engine.renderableManager
            rm.setGeometryAt(rm.getInstance(entity), 0, RenderableManager.PrimitiveType.TRIANGLES, vb, indices!!, 0, n * 6)
        }
        if (show != shown) { if (show) scene.addEntity(entity) else scene.remove(entity); shown = show }
    }

    fun leave(scene: Scene) { if (shown) scene.remove(entity); shown = false; field.clear() }

    fun destroy(engine: Engine) {
        if (entity != 0) { engine.destroyEntity(entity); EntityManager.get().destroy(entity); entity = 0 }
        look?.let { engine.destroyMaterialInstance(it) }; look = null
        material?.let { engine.destroyMaterial(it) }; material = null
        vertices?.let { engine.destroyVertexBuffer(it) }; vertices = null
        indices?.let { engine.destroyIndexBuffer(it) }; indices = null
    }

    private companion object {
        const val STRIDE = SparkField.FLOATS * 4
        val QUAD = intArrayOf(0, 1, 2, 0, 2, 3)
    }
}
