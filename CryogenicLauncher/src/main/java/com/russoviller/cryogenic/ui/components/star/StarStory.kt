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

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/*
 * O roteiro da abertura do Liquid Glass, em segundos. Tudo aqui só depende do tempo: a mesma cena sai igual em qualquer aparelho, e
 * dá para desenhar qualquer instante dela sozinho.
 */
internal object StarStory {
    /** a tela do Launcher já escureceu; daqui em diante é a cena */
    const val OPEN = 1.0f
    /** o primeiro brilho, no meio do céu */
    const val GLINT = 1.9f
    /** a estrela acende */
    const val BIRTH = 3.35f
    /** e começa a cair */
    const val FALL = 4.55f
    /** corte: o personagem, na água rasa */
    const val LAND = 6.05f
    /** ele percebe a luz */
    const val NOTICE = 6.75f
    /** a estrela toca o mar */
    const val BOOM = 11.3f
    /** a luz cobre a tela inteira: a interface troca por baixo dela */
    const val WHITE = 12.15f
    /** o vidro começa a abrir */
    const val REVEAL = 12.55f
    const val END = 15.4f

    val IMPACT = Vec(6f, 0f, -168f)
    private val CRADLE = Vec(18f, 232f, -20f)

    /** O caminho da estrela. Antes de [FALL] ela fica quase parada, só flutuando. */
    private val fall = Path3(
        FALL to CRADLE, FALL + 0.35f to CRADLE + Vec(-0.6f, 0.9f, 1.2f), FALL + 0.95f to Vec(20f, 176f, 6f), LAND to Vec(26f, 92f, 34f),
        7.1f to Vec(14f, 44f, 26f), 8.0f to Vec(9.5f, 28f, -8f), 8.9f to Vec(8.5f, 26f, -42f), 9.9f to Vec(8f, 21.5f, -88f), 10.7f to Vec(7f, 12.5f, -132f), BOOM to IMPACT
    )

    fun star(t: Float): Vec {
        if (t < FALL) { val s = step01(GLINT, BIRTH, t); return CRADLE + Vec(sin(t * 1.3f) * 0.10f, sin(t * 1.7f + 1f) * 0.08f, cos(t * 1.1f) * 0.08f) * s }
        return fall.at(t.coerceAtMost(BOOM))
    }

    // ---------------------------------------------------------------- câmera

    private val skyEye = Path3(
        OPEN to CRADLE + Vec(-7f, -9.5f, 34f), GLINT + 0.6f to CRADLE + Vec(-3.4f, -4.2f, 19f), BIRTH to CRADLE + Vec(-0.6f, -1.1f, 8.6f), BIRTH + 0.55f to CRADLE + Vec(0.7f, -0.5f, 9.6f),
        FALL to CRADLE + Vec(2.2f, 1.0f, 9.0f), FALL + 0.45f to CRADLE + Vec(3.6f, 3.4f, 10.5f), FALL + 0.95f to Vec(16.5f, 192f, 21f), LAND to Vec(21f, 112f, 46f)
    )
    private val skyAt = Path3(
        OPEN to CRADLE + Vec(4f, 15f, -40f), GLINT to CRADLE + Vec(1.2f, 3f, -6f), GLINT + 0.8f to CRADLE, BIRTH to CRADLE, FALL to CRADLE, FALL + 0.40f to CRADLE + Vec(-0.4f, 0.4f, 0.8f),
        FALL + 0.95f to Vec(20f, 175f, 5f), LAND to Vec(25f, 90f, 30f)
    )
    private val skyFov = keys(OPEN to 58f, BIRTH to 40f, BIRTH + 0.25f to 47f, FALL to 42f, FALL + 0.6f to 60f, LAND to 74f)
    private val skyRoll = keys(OPEN to 0.10f, BIRTH to -0.05f, FALL to 0.02f, FALL + 0.7f to 0.20f, LAND to 0.34f)

    private val landEye = Path3(
        LAND to Vec(0.62f, 1.28f, 1.95f), 6.9f to Vec(0.18f, 1.20f, 2.20f), 7.7f to Vec(-0.72f, 0.96f, 3.35f), 8.4f to Vec(-1.22f, 0.84f, 3.92f), 9.1f to Vec(-1.62f, 0.82f, 4.12f), 10.1f to Vec(-1.90f, 0.92f, 4.38f), 11.1f to Vec(-1.76f, 1.06f, 4.10f), WHITE to Vec(-1.50f, 1.20f, 3.40f)
    )
    private val landAt = Path3(
        LAND to Vec(0.10f, 1.30f, 0f), 6.9f to Vec(0.10f, 1.36f, 0f), 7.7f to Vec(0.00f, 1.30f, -0.6f), 8.4f to Vec(0.10f, 1.56f, -2f), 9.1f to Vec(0.36f, 2.10f, -4.6f), 10.1f to Vec(0.95f, 2.45f, -8f), 11.1f to Vec(1.25f, 2.20f, -10f), WHITE to Vec(0.98f, 2.0f, -10f)
    )
    private val landFov = keys(LAND to 38f, 7.0f to 41f, 7.9f to 50f, 8.4f to 52f, 9.6f to 57f, 11.0f to 54f, WHITE to 48f)
    private val landRoll = keys(LAND to -0.16f, 6.9f to -0.08f, 8.2f to 0.035f, 9.8f to 0.015f, WHITE to -0.03f)

    fun onLand(t: Float) = t >= LAND

    /** Quanto a câmera treme agora (de 0 a 1): o acender, a queda e o impacto. */
    fun shake(t: Float): Float {
        fun kick(at: Float, power: Float, fade: Float) = if (t < at) 0f else power * exp(-(t - at) / fade)
        return kick(BIRTH, 0.55f, 0.22f) + kick(FALL + 0.1f, 0.35f, 0.5f) + kick(BOOM + 0.28f, 1f, 0.7f) + 0.22f * step01(9.6f, BOOM, t) * (if (t < BOOM) 1f else 0f)
    }

    fun view(t: Float, aspect: Float): View {
        val land = onLand(t)
        //na mão: respiração lenta e um tremor fino por cima
        val hand = if (land) 0.012f else 0.05f; val s = shake(t) * (if (land) 0.045f else 0.16f)
        val drift = Vec(sin(t * 0.9f) + 0.5f * sin(t * 2.1f + 1f), sin(t * 1.15f + 2f) + 0.4f * sin(t * 2.6f), 0f) * hand
        val jolt = Vec(sin(t * 61f) + sin(t * 37f + 1f), sin(t * 53f + 2f) + sin(t * 43f), sin(t * 47f)) * s
        val eye = (if (land) landEye else skyEye).at(t) + drift * 0.6f + jolt * 0.4f
        val at = (if (land) landAt else skyAt).at(t) + drift + jolt
        return View(eye, at, (if (land) landFov else skyFov).at(t), (if (land) landRoll else skyRoll).at(t) + s * 0.25f * sin(t * 41f), aspect)
    }

    // ---------------------------------------------------------------- luz e intensidades

    /** O tamanho da estrela: um pontinho que pulsa, junta luz e acende de uma vez. */
    fun size(t: Float): Float {
        if (t < GLINT) return 0f
        val grow = 0.05f + 0.17f * step01(GLINT, BIRTH, t); val pulse = 1f + 0.35f * exp(-((t - 2.45f) / 0.10f).let { it * it }) + 0.55f * exp(-((t - 2.95f) / 0.11f).let { it * it })
        val lit = if (t < BIRTH) 0f else 0.20f * (1f - exp(-(t - BIRTH) * 9f)) + 0.42f * exp(-(t - BIRTH) / 0.24f)
        return step01(GLINT, GLINT + 0.35f, t) * (grow * pulse + lit)
    }

    /** A luz dela batendo no mundo. */
    fun glow(t: Float): Float = if (t < LAND) 1f else 0.32f + 0.68f * step01(LAND, 7.7f, t) + 2.6f * step01(BOOM, BOOM + 0.5f, t)

    /** O clarão que cobre tudo. */
    fun flash(t: Float): Float {
        val birth = if (t < BIRTH) 0f else 0.34f * exp(-(t - BIRTH) / 0.13f)
        val cut = 0.95f * exp(-((t - LAND) / (if (t < LAND) 0.10f else 0.19f)).let { it * it })
        return birth + cut + step01(BOOM + 0.12f, WHITE - 0.05f, t).let { it * it }
    }

    /** O vidro abrindo: 0 fechado, 1 a tela inteira. */
    fun reveal(t: Float): Float { val k = ((t - REVEAL) / 2.05f).coerceIn(0f, 1f); return 1f - (1f - k) * (1f - k) * (1f - k) }

    /** Faixas de cinema. */
    fun bars(t: Float): Float = 0.095f * ease5(OPEN, OPEN + 0.9f, t) * (1f - ease5(BOOM + 0.1f, WHITE, t))

    const val TURN = PI.toFloat()
}
