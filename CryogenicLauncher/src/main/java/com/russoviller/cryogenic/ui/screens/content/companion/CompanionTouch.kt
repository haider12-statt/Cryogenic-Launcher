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

/**
 * O rosto e a voz de cada reação ao toque, em segundos da animação (os tempos são os do moods.py): quando a fala entra, os olhos
 * fechados, a cara de brava ([mad], com bico), os olhos arregalados ([wide]), o sorriso de olhinho fechado ([joy]), a piscadela
 * ([wink]) e o símbolo de raiva na testa ([mark]). [look] = de costas, enquanto ela está com o rosto virado para a pessoa.
 */
internal class CompanionTouch(
    val voiceAt: Float,
    private val shut: List<ClosedFloatingPointRange<Float>> = emptyList(),
    private val mad: List<ClosedFloatingPointRange<Float>> = emptyList(),
    private val wide: ClosedFloatingPointRange<Float>? = null,
    val mark: ClosedFloatingPointRange<Float>? = null,
    private val joy: ClosedFloatingPointRange<Float>? = null,
    private val wink: ClosedFloatingPointRange<Float>? = null,
    private val look: ClosedFloatingPointRange<Float>? = null,
    private val sly: List<ClosedFloatingPointRange<Float>> = emptyList()
) {
    fun eyesShut(t: Float) = shut.any { t in it }
    fun mad(t: Float) = mad.any { t in it }
    fun wide(t: Float) = wide != null && t in wide
    /** olhar desconfiado: as pálpebras descem um pouco */
    fun sly(t: Float) = sly.any { t in it }
    fun joy(t: Float) = joy != null && t in joy
    fun winking(t: Float) = wink != null && t in wink
    /** quanto do rosto já está virado para a pessoa, de 0 a 1 */
    fun looking(t: Float): Float = if (look == null) 0f else ease((t - look.start) / 0.55f) * ease((look.endInclusive - t) / 0.60f)

    companion object {
        private fun ease(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
        /** as animações de costas viram o rosto até aqui; o que faltar (ou sobrar) para achar a pessoa a tela completa, um pouco */
        private const val DRAWN = 150f
        private const val SHARE = 0.85f
        private const val MOST = 48f
        /** para que lado ela olha: o do ombro mais perto da pessoa. [yaw] = o giro dela na tela, em graus (0 = de frente) */
        fun side(yaw: Float): Int = if (((-yaw % 360f) + 360f) % 360f <= 180f) 1 else -1
        /** Tocaram num pé por trás: com ela bem de costas, olha pelo ombro daquele pé, que é o que ela mexe; virada para um lado, pelo mais perto. */
        fun heelSide(yaw: Float, left: Boolean): Int = if (kotlin.math.abs(((yaw % 360f) + 360f) % 360f - 180f) <= FACING_AWAY) { if (left) 1 else -1 } else side(yaw)
        private const val FACING_AWAY = 25f
        /** o nome da animação de costas para aquele lado */
        fun sided(scene: String, side: Int) = scene + if (side > 0) "_l" else "_r"
        /** Quanto o rosto vira além do que a animação desenhou, para achar a pessoa de qualquer ângulo em que ela tenha ficado. */
        fun extra(yaw: Float, side: Int): Float {
            val need = (((-yaw * side) % 360f) + 360f) % 360f
            return side * ((need.coerceIn(80f, 200f) - DRAWN) * SHARE).coerceIn(-MOST, MOST)
        }

        /** tocaram no cabelo, nas costas ou nos pés dela por trás: fala por cima do ombro, e durante estas ninguém gira ela */
        val BEHIND = mapOf(
            "hair_look" to CompanionTouch(0.62f, joy = 3.05f..4.95f, look = 0.30f..5.35f),
            "hair_fix" to CompanionTouch(0.42f, mad = listOf(0.35f..4.70f), mark = 0.80f..3.00f, look = 0.25f..3.30f),
            "hair_jump" to CompanionTouch(0.10f, shut = listOf(0.05f..0.40f), wide = 0.40f..1.25f, mad = listOf(1.25f..4.20f), mark = 1.40f..3.80f, look = 0.55f..4.30f),
            "hair_soft" to CompanionTouch(0.40f, joy = 1.55f..2.45f, wink = 2.95f..3.65f, look = 1.00f..4.45f),
            "back_who" to CompanionTouch(0.50f, wide = 0.05f..0.70f, joy = 4.05f..4.50f, wink = 3.42f..4.02f, look = 0.32f..4.60f),
            "back_push" to CompanionTouch(0.24f, wide = 0.05f..1.55f, mad = listOf(1.62f..4.95f), mark = 1.85f..4.10f, look = 1.62f..5.15f),
            "back_bug" to CompanionTouch(0.20f, shut = listOf(0.05f..0.28f, 2.78f..4.10f), wide = 0.28f..2.70f, joy = 4.95f..6.20f, look = 4.20f..6.65f),
            "back_straight" to CompanionTouch(0.42f, wide = 0.05f..0.62f, wink = 3.10f..3.85f, look = 1.28f..4.70f),
            "heel_step" to CompanionTouch(0.20f, shut = listOf(0.04f..0.30f), wide = 0.30f..1.20f, mad = listOf(1.20f..5.30f), mark = 2.40f..4.90f, look = 0.52f..5.50f),
            "heel_mouse" to CompanionTouch(0.14f, wide = 0.05f..2.55f, shut = listOf(2.70f..3.60f), sly = listOf(4.40f..5.75f), look = 3.72f..6.10f),
            "heel_kick" to CompanionTouch(0.44f, sly = listOf(0.50f..2.30f), wink = 3.72f..4.40f, look = 0.28f..4.80f),
            "heel_snow" to CompanionTouch(0.40f, joy = 4.36f..5.35f, look = 0.30f..5.60f)
        ).flatMap { (n, s) -> listOf(sided(n, 1) to s, sided(n, -1) to s) }.toMap()

        /** nome da animação no hyoka.glb */
        val SCENES = BEHIND + mapOf(
            "head_who" to CompanionTouch(0.42f, wide = 0.06f..0.62f),
            "head_stop" to CompanionTouch(0.46f, shut = listOf(0.05f..0.44f), mad = listOf(0.44f..3.55f), mark = 0.62f..3.30f),
            "head_hide" to CompanionTouch(0.40f, shut = listOf(0.10f..1.86f), mad = listOf(1.80f..4.15f), mark = 2.05f..3.90f),
            "foot_left" to CompanionTouch(0.45f, shut = listOf(2.62f..3.72f), mad = listOf(0.35f..4.60f), wide = 0.05f..0.35f, mark = 0.80f..2.50f),
            "foot_right" to CompanionTouch(0.12f, mad = listOf(0.95f..3.90f), wide = 0.02f..0.90f, mark = 1.30f..3.60f),
            //"Pergunta algo logo seu besta!": a fala é do AssistantBrain
            "angry" to CompanionTouch(-1f, shut = listOf(0.12f..0.40f, 2.30f..3.02f), mad = listOf(0.40f..3.95f), mark = 0.45f..3.40f),
            //"tem uns Launchers aí...": espia dos dois lados, cochicha com a mão do lado da boca e confere de novo; a fala também é dele
            "secret" to CompanionTouch(-1f, sly = listOf(0.12f..0.92f, 2.34f..2.92f, 3.66f..4.16f, 4.95f..6.75f))
        )
    }
}
