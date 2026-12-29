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
import android.graphics.BitmapFactory
import com.google.android.filament.Box
import com.google.android.filament.Colors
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
import com.google.android.filament.gltfio.FilamentAsset
import com.russoviller.cryogenic.utils.logging.Logger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.exp

/**
 * A poltrona da Hyoka e o jeito que ela vai embora: quando a Hyoka pousa do pulinho, o tecido congela de cima para baixo,
 * vira gelo e se desfaz em neve, que sobe, rodopia e cai em volta dela.
 *
 * São dois materiais próprios (assets/companion/snow, compilados para o Filament 1.82): o da poltrona, que congela e some
 * por uma "frente" que desce, e o das partículas, que se movem sozinhas na GPU a partir do instante em que a frente passa
 * por elas (snow.bin, gerado com a mesma curva de [front]). Se o aparelho não aceitar os materiais, ela some com um fade.
 */
internal class CompanionSnow(private val context: Context) {
    @Volatile private var pixels: Array<ByteBuffer>? = null
    @Volatile private var failed = false
    @Volatile private var closed = false

    private var sofa: FilamentAsset? = null
    private var sofaShown = false
    private var texture: Texture? = null
    private var sofaMaterial: Material? = null
    private var sofaLook: MaterialInstance? = null
    private var snowMaterial: Material? = null
    private var snowLook: MaterialInstance? = null
    private var snowVertices: VertexBuffer? = null
    private var snowIndices: IndexBuffer? = null
    private var snow = 0
    private var snowShown = false
    private val place = FloatArray(16)

    /** A imagem da poltrona já está pronta (ou não vem mais). */
    val ready: Boolean get() = pixels != null || texture != null || failed

    /** Abre a imagem da poltrona fora da thread da tela. */
    fun prepare() {
        Thread({
            runCatching { decode() }
                .onSuccess { if (!closed) pixels = it }
                .onFailure { failed = true; Logger.warning(TAG, "sofa image unavailable", it) }
        }, "HyokaSofa").start()
    }

    private fun decode(): Array<ByteBuffer> {
        val full = context.assets.open("companion/sofa.webp").use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inScaled = false })
        } ?: error("cannot decode sofa.webp")
        var bmp = full
        return Array(LEVELS) { l ->
            if (l > 0) { val half = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true); bmp.recycle(); bmp = half }
            ByteBuffer.allocateDirect(bmp.byteCount).order(ByteOrder.nativeOrder()).also { bmp.copyPixelsToBuffer(it); it.rewind() }
        }.also { bmp.recycle() }
    }

    private fun asset(path: String): ByteBuffer = context.assets.open(path).use { it.readBytes() }
        .let { ByteBuffer.allocateDirect(it.size).order(ByteOrder.nativeOrder()).put(it).also { b -> b.flip() } }

    /** Recebe a poltrona já carregada (fora da cena) e monta os materiais e a neve. */
    fun load(engine: Engine, asset: FilamentAsset?) {
        sofa = asset ?: return
        runCatching {
            val m = asset("companion/snow/sofa.filamat").let { Material.Builder().payload(it, it.remaining()).build(engine) }
            sofaMaterial = m
            sofaLook = m.createInstance().also { it.setParameter("front", OFF) }
            val s = asset("companion/snow/snow.filamat").let { Material.Builder().payload(it, it.remaining()).build(engine) }
            snowMaterial = s
            snowLook = s.createInstance().also { it.setParameter("time", -1f) }
            buildSnow(engine)
        }.onFailure {
            Logger.warning(TAG, "snow materials unavailable, using a plain fade", it)
            snow = 0; sofaLook = null
        }
    }

    /** Cada partícula é um quadradinho virado para a câmera: 11 números no arquivo → 4 vértices. */
    private fun buildSnow(engine: Engine) {
        val src = asset("companion/snow/snow.bin").order(ByteOrder.LITTLE_ENDIAN)
        val n = src.int
        check(n in 1..16_000 && src.remaining() == n * 44) { "bad snow.bin" }
        val v = ByteBuffer.allocateDirect(n * 4 * STRIDE).order(ByteOrder.nativeOrder())
        val i = ByteBuffer.allocateDirect(n * 6 * 2).order(ByteOrder.nativeOrder())
        val p = FloatArray(11)
        for (k in 0 until n) {
            for (c in 0..10) p[c] = src.float
            for (c in 0..3) {
                v.putFloat(p[0]).putFloat(p[1]).putFloat(p[2])
                v.putFloat(if (c == 1 || c == 2) 1f else -1f).putFloat(if (c >= 2) 1f else -1f)
                for (x in 3..10) v.putFloat(p[x])
            }
            for (c in QUAD) i.putShort((k * 4 + c).toShort())
        }
        v.flip(); i.flip()
        val vb = VertexBuffer.Builder().vertexCount(n * 4).bufferCount(1)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, STRIDE)
            .attribute(VertexBuffer.VertexAttribute.UV0, 0, VertexBuffer.AttributeType.FLOAT2, 12, STRIDE)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM0, 0, VertexBuffer.AttributeType.FLOAT4, 20, STRIDE)
            .attribute(VertexBuffer.VertexAttribute.CUSTOM1, 0, VertexBuffer.AttributeType.FLOAT4, 36, STRIDE)
            .build(engine).also { snowVertices = it }
        vb.setBufferAt(engine, 0, v)
        val ib = IndexBuffer.Builder().indexCount(n * 6).bufferType(IndexBuffer.Builder.IndexType.USHORT).build(engine).also { snowIndices = it }
        ib.setBuffer(engine, i)
        val e = EntityManager.get().create()
        RenderableManager.Builder(1).boundingBox(Box(0f, 0.8f, 0.1f, 1.6f, 1.6f, 1.6f))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib).material(0, snowLook!!)
            .culling(false).castShadows(false).receiveShadows(false).build(engine, e)
        snow = e
    }

    /** Quando a imagem chega: manda para a GPU e veste a poltrona. */
    private fun dress(engine: Engine, s: FilamentAsset) {
        val px = pixels ?: return
        pixels = null
        runCatching {
            val size = 1 shl SIZE_BITS
            check(px[0].remaining() == size * size * 4) { "bad sofa.webp size" }
            val t = Texture.Builder().width(size).height(size).levels(LEVELS)
                .sampler(Texture.Sampler.SAMPLER_2D).format(Texture.InternalFormat.SRGB8_A8).build(engine)
            px.forEachIndexed { l, b -> t.setImage(engine, l, Texture.PixelBufferDescriptor(b, Texture.Format.RGBA, Texture.Type.UBYTE)) }
            texture = t
            val sampler = TextureSampler(TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE)
                .apply { anisotropy = 4f }
            val look = sofaLook
            if (look != null) {
                look.setParameter("baseColorMap", t, sampler)
                val rm = engine.renderableManager
                s.entities.filter { rm.hasComponent(it) }.forEach { rm.setMaterialInstanceAt(rm.getInstance(it), 0, look) }
            } else s.instance.materialInstances.forEach { mi ->
                //o sofá é transparente só durante o fade; com depth write ele se desenha como opaco
                mi.setDepthWrite(true)
                if (mi.material.hasParameter("baseColorMap")) mi.setParameter("baseColorMap", t, sampler)
            }
        }.onFailure { failed = true; Logger.warning(TAG, "sofa image upload failed", it) }
    }

    /** [since]: segundos desde que ela começou a se levantar (negativo = ainda sentada). */
    fun update(engine: Engine, scene: Scene, since: Float) {
        val s = sofa ?: return
        if (pixels != null) dress(engine, s)
        val a = since - START
        val gone = since >= 0f && a >= LAST
        val dressed = texture != null
        // ----- poltrona -----
        val look = sofaLook
        val showSofa = dressed && !gone
        if (showSofa) {
            if (look != null) look.setParameter("front", if (since < 0f || a <= 0f) OFF else front(a))
            else {
                val u = ((if (since < 0f) 0f else a - 0.2f) / 1.1f).coerceIn(0f, 1f)
                s.instance.materialInstances.forEach { it.setParameter("baseColorFactor", Colors.RgbaType.LINEAR, 1f, 1f, 1f, 1f - u * u * (3f - 2f * u)) }
            }
            squash(engine, s, since)
        }
        if (showSofa != sofaShown) { if (showSofa) scene.addEntities(s.entities) else scene.removeEntities(s.entities); sofaShown = showSofa }
        // ----- neve -----
        val showSnow = snow != 0 && dressed && since >= 0f && a > 0f && a < SNOW_END
        if (showSnow) snowLook?.setParameter("time", a)
        if (showSnow != snowShown) { if (showSnow) scene.addEntity(snow) else scene.remove(snow); snowShown = showSnow }
    }

    /** A almofada afunda quando ela se empurra e volta balançando quando ela sai. */
    private fun squash(engine: Engine, s: FilamentAsset, since: Float) {
        val q = since - TAKE_OFF
        val c = when {
            since < TAKE_OFF - 0.42f -> 0f
            q < 0f -> ((q + 0.42f) / 0.42f).let { it * it * (3f - 2f * it) } * 0.020f
            else -> 0.020f * exp(-5f * q) * cos(19f * q)
        }
        place.fill(0f)
        place[0] = 1f + 0.35f * c; place[5] = 1f - c; place[10] = 1f + 0.35f * c; place[15] = 1f
        val tm = engine.transformManager
        tm.setTransform(tm.getInstance(s.root), place)
    }

    /** Até onde o gelo já desceu (a mesma curva está em snow.bin). */
    private fun front(a: Float): Float {
        val u = (a / LAST).coerceIn(0f, 1f)
        return FRONT_FROM + (FRONT_TO - FRONT_FROM) * (0.35f * u + 0.65f * u * u * (3f - 2f * u))
    }

    /** Tira tudo da cena; chamar antes de destruir a poltrona. */
    fun leave(scene: Scene) {
        closed = true
        sofa?.let { if (sofaShown) scene.removeEntities(it.entities) }
        if (snowShown) scene.remove(snow)
        sofaShown = false; snowShown = false
    }

    /** Libera os recursos; a poltrona (que usa o material) já tem que ter sido destruída. */
    fun destroy(engine: Engine) {
        sofa = null; pixels = null
        if (snow != 0) { engine.destroyEntity(snow); EntityManager.get().destroy(snow); snow = 0 }
        snowLook?.let { engine.destroyMaterialInstance(it) }; snowLook = null
        sofaLook?.let { engine.destroyMaterialInstance(it) }; sofaLook = null
        snowMaterial?.let { engine.destroyMaterial(it) }; snowMaterial = null
        sofaMaterial?.let { engine.destroyMaterial(it) }; sofaMaterial = null
        snowVertices?.let { engine.destroyVertexBuffer(it) }; snowVertices = null
        snowIndices?.let { engine.destroyIndexBuffer(it) }; snowIndices = null
        texture?.let { engine.destroyTexture(it) }; texture = null
    }

    companion object {
        private const val TAG = "CompanionSnow"
        private const val SIZE_BITS = 11
        private const val LEVELS = 6
        private const val STRIDE = 52
        private val QUAD = intArrayOf(0, 1, 2, 0, 2, 3)
        /** Momentos da animação "stand_up": quando os pés saem do chão e quando a frente fria sai (o gelo aparece logo depois do pouso). */
        private const val TAKE_OFF = 1.52f
        private const val START = 1.42f
        /** Quanto a poltrona leva para sumir e quando o último floco se apaga. */
        private const val LAST = 1.85f
        private const val SNOW_END = 3.35f
        private const val FRONT_FROM = -0.48f
        private const val FRONT_TO = 1.22f
        private const val OFF = -1f
    }
}
