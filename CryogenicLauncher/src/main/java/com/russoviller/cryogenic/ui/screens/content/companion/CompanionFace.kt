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
import com.google.android.filament.Engine
import com.google.android.filament.MaterialInstance
import com.google.android.filament.Texture
import com.google.android.filament.TextureSampler
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Rosto da Hyoka em quadros contínuos (como um boneco Live2D): a pálpebra desce e sobe de verdade, um olho de cada vez se
 * precisar (piscadela), o olhinho feliz fecha e abre, o olho arregala no susto, olha para baixo quando ela está distraída, e a boca passa por todas as aberturas e formatos.
 *
 * As imagens (assets/companion/face) são tiras com os quadros de cada pedaço do rosto. O rosto tem uma textura só; quando
 * um pedaço muda, só ele é enviado para a GPU (com os níveis menores já prontos, então não cintila de longe).
 */
internal class CompanionFace(private val context: Context) {
    private class Strip(val x: Int, val y: Int, val w: Int, val h: Int, val levels: Array<ByteBuffer>)
    private class Data(val size: Int, val base: Array<ByteBuffer>, val eyes: Array<Strip>, val blinkFrames: Int, val happyFrames: Int, val wideFrames: Int, val downFrames: Int, val madFrames: Int,
                       val mouth: Strip, val mouthOpen: Int, val mouthForms: Int)

    @Volatile private var data: Data? = null
    @Volatile private var closed = false
    private var texture: Texture? = null
    private val shown = intArrayOf(-1, -1)
    private var shownMouth = -1

    /** Prepara as imagens fora da thread da tela. */
    fun prepare() {
        Thread({
            runCatching { load() }
                .onSuccess { if (!closed) data = it }
                .onFailure { com.russoviller.cryogenic.utils.logging.Logger.warning(TAG, "face frames unavailable", it) }
        }, "HyokaFace").start()
    }

    val ready: Boolean get() = data != null

    private fun load(): Data {
        val rig = context.assets.open("$DIR/rig.txt").bufferedReader().readLines().filter { it.isNotBlank() }
            .associate { l -> l.split(' ').let { p -> p[0] to p.drop(1).map { it.toInt() } } }
        fun strip(name: String): Strip {
            val r = rig.getValue(name)
            return Strip(r[0], r[1], r[2], r[3], levels("$DIR/$name.webp", r[3]).second)
        }
        val (size, base) = levels("$DIR/base.webp", 0)
        val e = rig.getValue("eye0"); val m = rig.getValue("mouth")
        return Data(size, base, arrayOf(strip("eye0"), strip("eye1")), e[4], e[5], e[6], e[7], e[8], strip("mouth"), m[4], m[5])
    }

    /** Lê a imagem e já calcula os níveis menores (metade e um quarto); [frameH] = altura de cada quadro da tira. */
    private fun levels(path: String, frameH: Int): Pair<Int, Array<ByteBuffer>> {
        val bmp = context.assets.open(path).use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inScaled = false })
        } ?: error("cannot decode $path")
        var w = bmp.width; var h = bmp.height
        check(w % 4 == 0 && h % 4 == 0 && frameH % 4 == 0) { "bad size $path" }
        val first = ByteBuffer.allocateDirect(bmp.byteCount).order(ByteOrder.nativeOrder())
        bmp.copyPixelsToBuffer(first); first.rewind(); bmp.recycle()
        val size = w
        var src = ByteArray(w * h * 4).also { first.get(it); first.rewind() }
        val out = arrayListOf(first)
        repeat(LEVELS - 1) {
            val nw = w / 2; val nh = h / 2
            val dst = ByteArray(nw * nh * 4)
            for (y in 0 until nh) for (x in 0 until nw) {
                val a = (y * 2 * w + x * 2) * 4; val b = a + w * 4; val o = (y * nw + x) * 4
                for (c in 0..3) dst[o + c] = (((src[a + c].toInt() and 255) + (src[a + 4 + c].toInt() and 255) +
                    (src[b + c].toInt() and 255) + (src[b + 4 + c].toInt() and 255) + 2) shr 2).toByte()
            }
            out += ByteBuffer.allocateDirect(dst.size).order(ByteOrder.nativeOrder()).also { it.put(dst); it.rewind() }
            src = dst; w = nw; h = nh
        }
        return size to out.toTypedArray()
    }

    /** Liga a textura animada no material do rosto. Devolve false se este aparelho não aceitar (fica o rosto antigo). */
    fun bind(engine: Engine, material: MaterialInstance): Boolean {
        val d = data ?: return false
        if (!material.material.hasParameter("baseColorMap")) return false
        val t = Texture.Builder().width(d.size).height(d.size).levels(LEVELS)
            .sampler(Texture.Sampler.SAMPLER_2D).format(Texture.InternalFormat.SRGB8_A8).build(engine)
        for (l in 0 until LEVELS) t.setImage(engine, l, pixels(d.base[l].duplicate()))
        material.setParameter("baseColorMap", t, TextureSampler(
            TextureSampler.MinFilter.LINEAR_MIPMAP_LINEAR, TextureSampler.MagFilter.LINEAR, TextureSampler.WrapMode.CLAMP_TO_EDGE))
        texture = t
        return true
    }

    private fun pixels(b: ByteBuffer) = Texture.PixelBufferDescriptor(b, Texture.Format.RGBA, Texture.Type.UBYTE)

    private fun send(engine: Engine, s: Strip, frame: Int) {
        val t = texture ?: return
        for (l in 0 until LEVELS) {
            val w = s.w shr l; val h = s.h shr l; val bytes = w * h * 4
            val b = s.levels[l].duplicate()
            b.position(frame * bytes); b.limit((frame + 1) * bytes)
            t.setImage(engine, l, s.x shr l, s.y shr l, w, h, pixels(b.slice()))
        }
    }

    fun destroy(engine: Engine) {
        closed = true
        texture?.let { engine.destroyTexture(it) }
        texture = null; data = null
    }

    // ---------------------------------------------------------------------------------------------
    // movimento

    private var blinkAt = 1.4f
    private var blinkStart = -10f
    private var blinkSpeed = 1f
    private var again = false
    private val wink = Spring(16f)
    private val shut = Spring(13f)
    private val happy = Spring(15f)
    private val squint = Spring(7f)
    private val wide = Spring(30f)
    private val down = Spring(13f)
    private val cross = Spring(18f)
    private val suspect = Spring(12f)
    private val open = Spring(34f)
    private val form = Spring(20f)
    private var squintAt = 3f
    private var squintTo = 0f

    /**
     * [voiceOpen]/[voiceForm]: boca vinda da voz. [happyFace]: carinha feliz. [eyesShut]: olhos fechados de propósito.
     * [winkNow]: piscadela com o olho esquerdo dela. [smile]: sorrisinho com a boca fechada (0..1).
     * [grin]: quanto a carinha feliz abre a boca quando ela está calada; falando, a boca é sempre da voz.
     * [scared]: olho arregalado de susto (0..1). [lookDown]: olhando para alguma coisa mais embaixo (0..1). [mad]: brava, com a pálpebra
     * descendo na direção do nariz (0..1); com [smile] negativo a boca fechada vira um bico. [sly]: olhar desconfiado, meio fechado (0..1).
     */
    fun update(engine: Engine, t: Float, dt: Float, voiceOpen: Float, voiceForm: Float, happyFace: Boolean, eyesShut: Boolean,
               winkNow: Boolean, smile: Float, grin: Float = 0.62f, speaking: Boolean = false, scared: Float = 0f, lookDown: Float = 0f, mad: Float = 0f, sly: Float = 0f) {
        val d = data ?: return
        if (texture == null) return
        // ----- pálpebras -----
        if (t >= blinkAt) {
            blinkStart = t
            //de vez em quando uma piscada mais lenta; às vezes duas seguidas
            blinkSpeed = if (Random.nextFloat() < 0.16f) 0.62f else 0.92f + Random.nextFloat() * 0.2f
            again = !again && Random.nextFloat() < 0.16f
            blinkAt = t + if (again) 0.36f / blinkSpeed else 2.1f + Random.nextFloat() * 3.4f
        }
        if (t >= squintAt) {
            //olhar vivo: a pálpebra relaxa ou abre um tiquinho
            squintTo = if (Random.nextFloat() < 0.45f) 0f else 0.03f + Random.nextFloat() * 0.09f
            squintAt = t + 1.2f + Random.nextFloat() * 2.6f
        }
        val rest = squint.to(squintTo, dt)
        val hold = shut.to(if (eyesShut) 1f else 0f, dt)
        val w = wink.to(if (winkNow) 1f else 0f, dt)
        val joy = happy.to(if (happyFace) 1f else 0f, dt)
        val fear = wide.to(scared, dt)
        val low = down.to(lookDown, dt)
        val angry = cross.to(mad, dt)
        val narrow = suspect.to(sly, dt) * SLY_LID
        for (k in 0..1) {
            //o segundo olho vem um quase nada depois, como na vida real
            val b = blink((t - blinkStart - k * 0.008f) * blinkSpeed)
            val lid = max(max(b, hold), if (k == 1) w else w * 0.10f)
            val half = max(rest, narrow); val c = (half + (1f - half) * lid).coerceIn(0f, 1f)
            val afraid = (fear * d.wideFrames).roundToInt().coerceIn(0, d.wideFrames); val away = (low * d.downFrames).roundToInt().coerceIn(0, d.downFrames)
            val frown = (angry * d.madFrames).roundToInt().coerceIn(0, d.madFrames)
            val frame = when {
                joy > 0.03f -> d.blinkFrames + (max(joy, lid) * (d.happyFrames - 1)).roundToInt().coerceIn(0, d.happyFrames - 1)
                //arregalado ou olhando pra baixo; a piscada passa por cima, com a pálpebra descendo de onde ela estiver
                afraid > 0 && lid < 0.16f -> d.blinkFrames + d.happyFrames + afraid - 1
                away > 0 && lid < DOWN_LID * low + 0.04f -> d.blinkFrames + d.happyFrames + d.wideFrames + away - 1
                frown > 0 && lid < 0.24f -> d.blinkFrames + d.happyFrames + d.wideFrames + d.downFrames + frown - 1
                else -> (c * (d.blinkFrames - 1)).roundToInt().coerceIn(0, d.blinkFrames - 1)
            }
            if (frame != shown[k]) { send(engine, d.eyes[k], frame); shown[k] = frame }
        }
        // ----- boca -----
        val o = open.to(max(voiceOpen, if (happyFace && !speaking) grin else 0f), dt).coerceIn(0f, 1f)
        //falando feliz: o formato continua sendo o da vogal, só que puxado pro sorriso
        val f = form.to(if (voiceOpen > 0.02f && (speaking || !happyFace)) (if (happyFace) voiceForm * 0.65f + 0.35f else voiceForm)
            else if (happyFace) 1f else smile, dt).coerceIn(-1f, 1f)
        val io = (o * (d.mouthOpen - 1)).roundToInt()
        val jf = ((f + 1f) * 0.5f * (d.mouthForms - 1)).roundToInt()
        val m = jf * d.mouthOpen + io
        if (m != shownMouth) { send(engine, d.mouth, m); shownMouth = m }
    }

    /** Piscada: desce rápido e macio, encosta um instante e sobe mais devagar, assentando no fim. */
    private fun blink(x: Float): Float = when {
        x <= 0f -> 0f
        x < DOWN -> ease(x / DOWN)
        x < DOWN + HOLD -> 1f
        x < DOWN + HOLD + UP -> { val u = 1f - (x - DOWN - HOLD) / UP; ease(u) * (0.55f + 0.45f * u) }
        else -> 0f
    }

    private fun ease(x: Float): Float { val c = x.coerceIn(0f, 1f); return c * c * (3f - 2f * c) }

    /** Mola sem balanço: chega macio em qualquer taxa de quadros. */
    private class Spring(private val w: Float) {
        private var x = 0f
        private var v = 0f
        fun to(target: Float, dt: Float): Float {
            val e = exp(-w * dt); val d = x - target; val q = (v + w * d) * dt
            v = (v - w * q) * e; x = target + (d + q) * e
            return x
        }
    }

    private companion object {
        const val TAG = "CompanionFace"
        const val DIR = "companion/face"
        const val LEVELS = 3
        const val DOWN = 0.105f
        const val HOLD = 0.035f
        const val UP = 0.21f
        /** quanto a pálpebra já está descida quando ela olha para baixo */
        const val DOWN_LID = 0.31f
        /** ...e quando ela está desconfiada */
        const val SLY_LID = 0.34f
    }
}
