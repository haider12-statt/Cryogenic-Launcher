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
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.google.android.filament.Box
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndexBuffer
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Scene
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import com.google.android.filament.VertexBuffer
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.CryoLiquid
import com.russoviller.cryogenic.ui.components.CryoTheme
import com.russoviller.cryogenic.utils.logging.Logger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * O desenho do botão que a Hyoka traz (quem mexe nele é o [CompanionErrand.Prop]).
 *
 * É uma pílula 3D com material próprio (assets/companion/button, compilado para o Filament 1.82): cheia, com o degradê do
 * tema e o aro branco dos botões do launcher, ou de vidro quando o Liquid Glass está ligado. No clique, uma onda sai de onde
 * o dedo encostou e revela o texto novo; instalando, uma luz corre pela borda. O botão Jogar nasce como uma bolinha de luz no
 * meio de um floco de gelo e se estica até virar botão, com as partículas do [CompanionSparks] em volta.
 */
internal class CompanionButton(private val context: Context) {
    /** Os níveis de um texto, já prontos para a GPU. */
    private class Label(val w: Int, val h: Int, val levels: Array<ByteBuffer>)
    private val nowLabel = java.util.concurrent.atomic.AtomicReference<Label?>(null)
    private val nextLabel = java.util.concurrent.atomic.AtomicReference<Label?>(null)

    private var bodyMaterial: Material? = null
    private var haloMaterial: Material? = null
    private var body: MaterialInstance? = null
    private var halo: MaterialInstance? = null
    private val vertices = ArrayList<VertexBuffer>()
    private val indices = ArrayList<IndexBuffer>()
    private var bodyEntity = 0
    private var haloEntity = 0
    private var shown = false
    /** texto de agora, o que vem no próximo clique e o que a onda está revelando */
    private var current: Texture? = null
    private var next: Texture? = null
    private var revealing: Texture? = null
    private var waveOn = false
    private var power = 0f
    private var busy = 0f
    private var clock = 0f
    private val sparks = CompanionSparks(context)
    private val tint = FloatArray(3)
    //só depois do Filament.init(): o construtor do TextureSampler já chama código nativo
    private val sampler by lazy {
        TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE).apply { anisotropy = 4f }
    }

    val ready: Boolean get() = bodyEntity != 0 && haloEntity != 0

    private fun asset(path: String): ByteBuffer = context.assets.open(path).use { it.readBytes() }
        .let { ByteBuffer.allocateDirect(it.size).order(ByteOrder.nativeOrder()).put(it).also { b -> b.flip() } }

    fun load(engine: Engine) {
        runCatching {
            bodyMaterial = asset("companion/button/button.filamat").let { Material.Builder().payload(it, it.remaining()).build(engine) }
            haloMaterial = asset("companion/button/halo.filamat").let { Material.Builder().payload(it, it.remaining()).build(engine) }
            val b = bodyMaterial!!.createInstance().also { body = it }
            val h = haloMaterial!!.createInstance().also { halo = it }
            val (v, i) = pill()
            val m = 0.240f; val x = CompanionErrand.W / 2f + m; val y = CompanionErrand.H / 2f + m; val z = -CompanionErrand.D / 2f - 0.002f
            val quad = floatArrayOf(-x, -y, z, x, -y, z, x, y, z, -x, y, z)
            haloEntity = entity(engine, quad, 3, shortArrayOf(0, 1, 2, 0, 2, 3), h, 5)
            bodyEntity = entity(engine, v, 6, i, b, 6)
            sparks.load(engine)
        }.onFailure { Logger.warning(TAG, "button materials unavailable", it) }
    }

    private fun entity(engine: Engine, v: FloatArray, floats: Int, i: ShortArray, look: MaterialInstance, priority: Int): Int {
        val vb = VertexBuffer.Builder().vertexCount(v.size / floats).bufferCount(1)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, floats * 4)
            .also { if (floats == 6) it.attribute(VertexBuffer.VertexAttribute.CUSTOM0, 0, VertexBuffer.AttributeType.FLOAT3, 12, floats * 4) }
            .build(engine).also { vertices += it }
        vb.setBufferAt(engine, 0, ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).also { b -> v.forEach { b.putFloat(it) }; b.flip() })
        val ib = IndexBuffer.Builder().indexCount(i.size).bufferType(IndexBuffer.Builder.IndexType.USHORT).build(engine).also { indices += it }
        ib.setBuffer(engine, ByteBuffer.allocateDirect(i.size * 2).order(ByteOrder.nativeOrder()).also { b -> i.forEach { b.putShort(it) }; b.flip() })
        val e = EntityManager.get().create()
        RenderableManager.Builder(1).boundingBox(Box(0f, 0f, 0f, 0.4f, 0.3f, 0.1f))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib).material(0, look)
            .culling(false).castShadows(false).receiveShadows(false).priority(priority).build(engine, e)
        engine.transformManager.create(e)
        return e
    }

    /** A malha: anéis em volta da pílula, da frente para trás, com a quina arredondada (posição + normal). */
    private fun pill(): Pair<FloatArray, ShortArray> {
        val w = CompanionErrand.W; val h = CompanionErrand.H; val d = CompanionErrand.D
        val v = ArrayList<Float>(); val i = ArrayList<Short>()
        val n = 2 * (AROUND + 1); val half = (PI / 2).toFloat()
        fun ring(k: Int, front: Boolean) {
            val f = half * k / BEVEL_STEPS; val inset = BEVEL * (1f - sin(f)); val s = if (front) 1f else -1f
            var nr = sin(f) / BEVEL; var nz = cos(f) / (d / 2f) * s; val l = sqrt(nr * nr + nz * nz); nr /= l; nz /= l
            val r = h / 2f - inset
            for (j in 0 until n) {
                val left = j > AROUND
                val a = PI.toFloat() * (if (left) j - AROUND - 1 else j) / AROUND + if (left) half else -half
                val c = cos(a); val q = sin(a)
                v += (if (left) -1f else 1f) * (w / 2f - h / 2f) + r * c; v += r * q; v += d / 2f * cos(f) * s
                v += nr * c; v += nr * q; v += nz
            }
        }
        for (k in 0..BEVEL_STEPS) ring(k, true)
        for (k in BEVEL_STEPS - 1 downTo 0) ring(k, false)
        val rings = 2 * BEVEL_STEPS + 1
        fun tri(a: Int, b: Int, c: Int) { i += a.toShort(); i += b.toShort(); i += c.toShort() }
        for (k in 0 until rings - 1) for (j in 0 until n) {
            val a = k * n + j; val b = k * n + (j + 1) % n
            tri(a, a + n, b); tri(b, a + n, b + n)
        }
        val front = v.size / 6; listOf(0f, 0f, d / 2f, 0f, 0f, 1f, 0f, 0f, -d / 2f, 0f, 0f, -1f).forEach { v += it }
        for (j in 0 until n) {
            val o = (j + 1) % n
            tri(front, j, o); tri(front + 1, (rings - 1) * n + o, (rings - 1) * n + j)
        }
        return v.toFloatArray() to i.toShortArray()
    }

    // ---------------- texto ----------------
    /** Texto do botão (só a tinta, em branco sobre transparente); [later] = aparece com a onda do próximo clique. */
    fun label(ink: Bitmap, later: Boolean) {
        var bmp = ink
        val levels = Array(LEVELS) { l ->
            if (l > 0) bmp = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
            ByteBuffer.allocateDirect(bmp.byteCount).order(ByteOrder.nativeOrder()).also { bmp.copyPixelsToBuffer(it); it.rewind() }
        }
        (if (later) nextLabel else nowLabel).set(Label(ink.width, ink.height, levels))
    }

    private fun upload(engine: Engine, l: Label): Texture? = runCatching {
        val t = Texture.Builder().width(l.w).height(l.h).levels(LEVELS).sampler(Texture.Sampler.SAMPLER_2D).format(Texture.InternalFormat.RGBA8).build(engine)
        l.levels.forEachIndexed { k, b -> t.setImage(engine, k, Texture.PixelBufferDescriptor(b, Texture.Format.RGBA, Texture.Type.UBYTE)) }
        t
    }.onFailure { Logger.warning(TAG, "button label failed", it) }.getOrNull()

    private fun drop(engine: Engine, t: Texture?) { if (t != null) engine.destroyTexture(t) }

    /** Os textos na GPU sempre antes de soltar os velhos: o material nunca aponta para uma textura destruída. */
    private fun labels(engine: Engine, look: MaterialInstance, wave: Boolean) {
        val trash = ArrayList<Texture?>()
        nowLabel.getAndSet(null)?.let { l -> upload(engine, l)?.let { trash += current; trash += revealing; revealing = null; current = it } }
        nextLabel.getAndSet(null)?.let { l -> upload(engine, l)?.let { trash += next; next = it } }
        if (wave && !waveOn) {
            //outro clique antes da onda acabar: o texto que estava chegando já vale
            revealing?.let { trash += current; current = it }
            revealing = next; next = null
        } else if (!wave && waveOn) revealing?.let { trash += current; current = it; revealing = null }
        waveOn = wave
        val c = current ?: return
        look.setParameter("labelA", c, sampler)
        look.setParameter("labelB", revealing ?: c, sampler)
        trash.forEach { drop(engine, it) }
    }

    // ---------------- cores ----------------
    private fun lin(c: Float): Float = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
    private fun MaterialInstance.color(name: String, c: Color) = setParameter(name, lin(c.red), lin(c.green), lin(c.blue))

    /** As cores do tema e o jeito do botão (cheio ou Liquid Glass), como estão agora. */
    private fun dress(look: MaterialInstance, around: MaterialInstance) {
        val g = CryoTheme.spec.gradient?.takeIf { it.isNotEmpty() } ?: listOf(CryoGlassColors.IceSoft, CryoGlassColors.Ice, CryoGlassColors.Aurora)
        val five = List(5) { k -> val p = k / 4f * (g.size - 1); val a = min(p.toInt(), g.size - 1); lerp(g[a], g[min(a + 1, g.size - 1)], p - a) }
        look.setParameter("grad", MaterialInstance.FloatElement.FLOAT4, FloatArray(20) { n -> five[n / 4].let { when (n % 4) { 0 -> lin(it.red); 1 -> lin(it.green); 2 -> lin(it.blue); else -> 1f } } }, 0, 5)
        val light = five.map { 0.2126f * lin(it.red) + 0.7152f * lin(it.green) + 0.0722f * lin(it.blue) }.average()
        look.color("ice", CryoGlassColors.Ice); look.color("navy", CryoGlassColors.Navy)
        look.color("ink", if (light < 0.12) Color.White else CryoGlassColors.Deep)
        look.setParameter("glass", if (CryoLiquid.on) 1f else 0f)
        around.color("color", CryoGlassColors.Ice)
    }

    // ---------------- quadro ----------------
    /** [matrix] = onde ele está (null = guardado); [working] = a luz corre pela borda; [browsing] = ela está no menu; [hand] = pontas dos dedos da mão que mexe. */
    fun update(engine: Engine, scene: Scene, prop: CompanionErrand.Prop, matrix: FloatArray?, working: Boolean, browsing: Boolean, hand: FloatArray?, dt: Float) {
        val look = body ?: return; val around = halo ?: return
        if (!ready) return
        val u = prop.wave
        labels(engine, look, matrix != null && u >= 0f)
        val show = matrix != null && current != null
        if (show && matrix != null) {
            if (!shown) { dress(look, around); clock = 0f; power = 0f; busy = 0f }
            clock += dt
            val tm = engine.transformManager
            tm.setTransform(tm.getInstance(bodyEntity), matrix); tm.setTransform(tm.getInstance(haloEntity), matrix)
            busy += ((if (working) 1f else 0f) - busy) * (1f - exp(-dt * 3f))
            power += ((if (prop.held) 0.15f else 0.34f) - power) * (1f - exp(-dt * 3.5f))
            look.setParameter("time", clock)
            look.setParameter("phase", if (AllSettings.cryoGradientAnimated.state) CryoTheme.gradientPhase.floatValue else 0f)
            look.setParameter("touch", prop.touchX, prop.touchY)
            look.setParameter("wave", if (u < 0f) -1f else 0.001f + REACH * (1f - (1f - (u / CompanionErrand.WAVE_TIME).coerceIn(0f, 1f)).pow(2.2f)))
            look.setParameter("glow", prop.glow); look.setParameter("busy", busy); look.setParameter("gone", prop.gone)
            look.setParameter("open", prop.open); look.setParameter("seed", prop.seed); look.setParameter("heat", prop.heat)
            around.setParameter("open", prop.open); around.setParameter("seed", prop.seed); around.setParameter("heat", prop.heat)
            around.setParameter("flake", prop.flake); around.setParameter("flakeTurn", prop.flakeTurn); around.setParameter("flakeGlow", prop.flakeGlow); around.setParameter("flakeSize", prop.flakeSize)
            around.setParameter("power", (power * (1f + 0.14f * sin(clock * 2.1f)) + 0.5f * prop.glow + 0.45f * prop.heat) * (1f - prop.gone) * min(1f, prop.seed * 3f))
            //o anel de luz: no clique e quando ele surge da palma da mão
            val ring = if (u >= 0f) u else prop.born
            around.setParameter("wave", if (ring < 0f) -1f else (ring / (if (u >= 0f) 0.6f else 0.85f)).coerceIn(0.001f, 1f))
            around.setParameter("reach", if (u >= 0f) 0.135f else 0.215f)
        }
        val ice = CryoGlassColors.Ice; tint[0] = lin(ice.red); tint[1] = lin(ice.green); tint[2] = lin(ice.blue)
        sparks.update(engine, scene, prop, browsing, hand, tint, dt)
        if (show != shown) {
            if (show) { scene.addEntity(haloEntity); scene.addEntity(bodyEntity) } else { scene.remove(haloEntity); scene.remove(bodyEntity) }
            shown = show
        }
    }

    fun leave(scene: Scene) {
        if (shown) { scene.remove(haloEntity); scene.remove(bodyEntity) }
        shown = false
        sparks.leave(scene)
    }

    fun destroy(engine: Engine) {
        for (e in intArrayOf(bodyEntity, haloEntity)) if (e != 0) { engine.destroyEntity(e); EntityManager.get().destroy(e) }
        bodyEntity = 0; haloEntity = 0
        sparks.destroy(engine)
        body?.let { engine.destroyMaterialInstance(it) }; body = null
        halo?.let { engine.destroyMaterialInstance(it) }; halo = null
        bodyMaterial?.let { engine.destroyMaterial(it) }; bodyMaterial = null
        haloMaterial?.let { engine.destroyMaterial(it) }; haloMaterial = null
        vertices.forEach { engine.destroyVertexBuffer(it) }; vertices.clear()
        indices.forEach { engine.destroyIndexBuffer(it) }; indices.clear()
        drop(engine, current); drop(engine, next); drop(engine, revealing)
        current = null; next = null; revealing = null; nowLabel.set(null); nextLabel.set(null)
    }

    private companion object {
        const val TAG = "CompanionButton"
        const val LEVELS = 5
        /** quina arredondada (a mesma medida usada para as mãos não atravessarem) e detalhe da malha */
        const val BEVEL = 0.020f
        const val BEVEL_STEPS = 8
        const val AROUND = 24
        /** até onde a onda chega (metros) */
        const val REACH = 0.46f
    }
}
