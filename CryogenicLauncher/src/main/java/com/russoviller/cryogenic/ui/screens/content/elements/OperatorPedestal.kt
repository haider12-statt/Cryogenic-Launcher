/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.russoviller.cryogenic.ui.screens.content.elements

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.cryoSnowflakePath
import com.russoviller.cryogenic.ui.components.safeRadialGradient
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** quanto o círculo do piso achata: a altura dos olhos de quem vê o personagem */
private const val TILT = 0.205f
private const val BASE_SCALE = 1.15f
private const val TURN = (PI * 2).toFloat()

/** medidas do pedestal, as mesmas para o que fica atrás e para o que fica na frente do personagem */
private class PedestalSpec(size: Size, density: Density, feetInset: Dp) {
    val dp = density.density
    val cx = size.width / 2f
    /** topo do disco de cima: a linha em que os pés encostam */
    val y = size.height - feetInset.value * dp
    val r = minOf(size.width * 0.38f, 100f * dp)
    val ry = r * TILT
    val wall = 7.5f * dp
    val baseY = y + wall + 2.5f * dp
    val baseR = r * BASE_SCALE
    val baseWall = 5.5f * dp

    fun oval(cy: Float, radius: Float) = Rect(cx - radius, cy - radius * TILT, cx + radius, cy + radius * TILT)

    /** parede de um disco vista de frente */
    fun wall(cy: Float, radius: Float, height: Float) = Path().apply {
        moveTo(cx - radius, cy)
        lineTo(cx - radius, cy + height)
        arcTo(oval(cy + height, radius), 180f, -180f, false)
        lineTo(cx + radius, cy)
        arcTo(oval(cy, radius), 0f, 180f, false)
        close()
    }

    fun rim(angle: Float, cy: Float, radius: Float) = Offset(cx + cos(angle) * radius, cy + sin(angle) * radius * TILT)
}

private fun DrawScope.ovalStroke(rect: Rect, brush: Brush, width: Float) =
    drawOval(brush, rect.topLeft, rect.size, style = Stroke(width))

private fun DrawScope.frontArc(rect: Rect, brush: Brush, width: Float) =
    drawArc(brush, 0f, 180f, false, rect.topLeft, rect.size, style = Stroke(width, cap = StrokeCap.Round))

/**
 * O pedestal onde o personagem pisa: dois discos de gelo, um sobre o outro, com um anel de luz entre eles,
 * um floco de neve gravado no piso e névoa fria escorrendo. [time] vai de 0 a 1 e recomeça sem emenda.
 */
@Composable
internal fun OperatorPedestal(feetInset: Dp, time: () -> Float) {
    val ice = CryoGlassColors.Ice
    val soft = CryoGlassColors.IceSoft
    val aurora = CryoGlassColors.Aurora
    val deep = CryoGlassColors.Deep

    //o que não se mexe
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val s = PedestalSpec(size, this, feetInset)
            val dp = s.dp
            val left = s.cx - s.baseR
            val right = s.cx + s.baseR
            val dark = lerp(deep, Color.Black, 0.45f)
            val floor = s.oval(s.baseY + s.baseWall + 3f * dp, s.baseR * 1.12f)
            val shadow = safeRadialGradient(0f to Color.Black.copy(alpha = 0.55f), 0.7f to Color.Black.copy(alpha = 0.38f), 1f to Color.Transparent, center = Offset.Zero, radius = floor.width / 2f)

            //parede com volume: escura nas pontas, com um reflexo forte de um lado e um fraco do outro
            fun side(strength: Float) = Brush.horizontalGradient(
                0f to lerp(dark, ice, 0.18f),
                0.14f to lerp(deep, ice, 0.55f * strength),
                0.27f to lerp(ice, Color.White, 0.70f * strength),
                0.36f to lerp(deep, ice, 0.80f * strength),
                0.60f to lerp(deep, ice, 0.42f * strength),
                0.82f to lerp(deep, aurora, 0.75f * strength),
                0.92f to lerp(aurora, Color.White, 0.30f * strength),
                1f to lerp(dark, aurora, 0.18f),
                startX = left, endX = right
            )
            val baseWall = s.wall(s.baseY, s.baseR, s.baseWall)
            val baseSide = side(0.62f)
            val baseFace = s.oval(s.baseY, s.baseR)
            val baseTop = safeRadialGradient(0f to soft, 0.80f to lerp(deep, ice, 0.75f), 0.90f to lerp(deep, ice, 0.35f), 1f to lerp(deep, ice, 0.22f), center = Offset.Zero, radius = s.baseR)
            val baseRim = Brush.horizontalGradient(
                0f to ice.copy(alpha = 0.35f), 0.27f to Color.White.copy(alpha = 0.85f), 0.55f to ice.copy(alpha = 0.40f),
                0.9f to aurora.copy(alpha = 0.75f), 1f to aurora.copy(alpha = 0.3f), startX = left, endX = right
            )

            val gap = s.oval(s.y + s.wall + 1.2f * dp, s.r * 1.005f)
            val gapGlow = Brush.horizontalGradient(listOf(ice.copy(alpha = 0.10f), ice.copy(alpha = 0.42f), aurora.copy(alpha = 0.42f), aurora.copy(alpha = 0.10f)), startX = left, endX = right)
            val gapCore = Brush.horizontalGradient(listOf(soft, Color.White, soft), startX = left, endX = right)

            val discWall = s.wall(s.y, s.r, s.wall)
            val discSide = side(1f)
            val ribs = (1 until 15).map { s.rim(it * PI.toFloat() / 15f, s.y, s.r) }
            val top = s.oval(s.y, s.r)
            val face = safeRadialGradient(
                0f to lerp(ice, Color.White, 0.45f), 0.30f to lerp(deep, ice, 0.78f), 0.72f to lerp(deep, ice, 0.38f), 1f to lerp(deep, ice, 0.20f),
                center = Offset.Zero, radius = s.r
            )
            //reflexo da luz de cima no fundo do piso
            val sheen = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.38f), Color.Transparent), startY = s.y - s.ry, endY = s.y - s.ry * 0.1f)
            val rim = Brush.horizontalGradient(
                0f to Color.White.copy(alpha = 0.55f), 0.25f to Color.White, 0.55f to soft.copy(alpha = 0.75f), 0.88f to Color.White.copy(alpha = 0.9f), 1f to aurora.copy(alpha = 0.6f),
                startX = s.cx - s.r, endX = s.cx + s.r
            )
            val ticks = Path().apply {
                for (i in 0 until 48) {
                    val a = i * TURN / 48f
                    val from = if (i % 4 == 0) 0.835f else 0.865f
                    moveTo(cos(a) * s.r * from, sin(a) * s.r * from)
                    lineTo(cos(a) * s.r * 0.905f, sin(a) * s.r * 0.905f)
                }
            }

            onDrawBehind {
                fun flat(cy: Float, block: DrawScope.() -> Unit) = withTransform({ translate(s.cx, cy); scale(1f, TILT, Offset.Zero) }, block)

                flat(floor.center.y) { drawCircle(shadow, floor.width / 2f, Offset.Zero) }

                //disco de baixo
                drawPath(baseWall, baseSide)
                flat(s.baseY) { drawCircle(baseTop, s.baseR, Offset.Zero) }
                ovalStroke(baseFace, baseRim, 1.1f * dp)

                //luz entre os dois discos
                frontArc(gap, gapGlow, 6f * dp)
                frontArc(gap, gapGlow, 3.2f * dp)

                //disco de cima
                drawPath(discWall, discSide)
                for (p in ribs) drawLine(Color.White.copy(alpha = 0.16f), p.copy(y = p.y + 1.2f * dp), p.copy(y = p.y + s.wall - 0.6f * dp), 0.8f * dp)
                frontArc(gap.translate(0f, -0.9f * dp), gapCore, 1.3f * dp)
                flat(s.y) {
                    drawCircle(face, s.r, Offset.Zero)
                    for ((k, a) in listOf(0.94f to 0.55f, 0.80f to 0.40f)) drawCircle(soft.copy(alpha = a), s.r * k, Offset.Zero, style = Stroke(1.6f * dp))
                    drawPath(ticks, soft.copy(alpha = 0.55f), style = Stroke(1.5f * dp, cap = StrokeCap.Round))
                }
                drawOval(sheen, top.topLeft, top.size)
                ovalStroke(top, rim, 1.5f * dp)
            }
        }
    )

    //o que se mexe: o floco girando no piso, as luzes na borda e nas laterais
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val s = PedestalSpec(size, this, feetInset)
            val dp = s.dp
            val flake = cryoSnowflakePath(s.r)
            val feet = safeRadialGradient(0f to Color.Black.copy(alpha = 0.60f), 0.55f to Color.Black.copy(alpha = 0.34f), 1f to Color.Transparent, center = Offset.Zero, radius = s.r * 0.60f)
            //claridade que sobe do gelo, por trás das pernas
            val haloR = s.r * 0.98f
            val halo = safeRadialGradient(0f to soft.copy(alpha = 0.34f), 0.45f to ice.copy(alpha = 0.16f), 1f to Color.Transparent, center = Offset.Zero, radius = haloR)
            val spark = safeRadialGradient(listOf(Color.White.copy(alpha = 0.75f), ice.copy(alpha = 0.28f), Color.Transparent), center = Offset.Zero, radius = 11f * dp)
            val lamp = safeRadialGradient(0f to Color.White, 0.22f to Color.White.copy(alpha = 0.9f), 0.34f to ice.copy(alpha = 0.55f), 1f to Color.Transparent, center = Offset.Zero, radius = 4.6f * dp)
            val top = s.oval(s.y, s.r)
            onDrawBehind {
                val t = time()
                withTransform({ translate(s.cx, s.y - 6f * dp); scale(1f, 0.42f, Offset.Zero) }) {
                    drawCircle(halo, haloR, Offset.Zero, alpha = 0.85f + 0.15f * sin(t * 2f * TURN))
                }
                withTransform({ translate(s.cx, s.y); scale(1f, TILT, Offset.Zero) }) {
                    withTransform({ rotate(t * 60f + 15f, Offset.Zero) }) {
                        for ((w, a) in listOf(13f to 0.10f, 9.5f to 0.14f, 6.5f to 0.22f)) drawPath(flake, ice.copy(alpha = a), style = Stroke(w * dp, cap = StrokeCap.Round))
                        drawPath(flake, Color.White.copy(alpha = 0.82f), style = Stroke(3f * dp, cap = StrokeCap.Round))
                    }
                    //sombra dos pés: o que faz o personagem parecer apoiado
                    drawCircle(feet, s.r * 0.60f, Offset.Zero)
                }

                //dois brilhos correndo pela borda, um de cada lado, com um rastro
                for (k in 0 until 2) {
                    val head = t * 360f + k * 180f
                    //cada passada é mais curta que a anterior e todas acabam na cabeça: o rastro some aos poucos
                    for (i in 1..10) {
                        val len = 72f * i / 10f
                        drawArc(Color.White.copy(alpha = 0.17f), head - len, len, false, top.topLeft, top.size, style = Stroke((2.6f - 0.11f * i) * dp))
                    }
                    val p = s.rim(Math.toRadians(head.toDouble()).toFloat(), s.y, s.r)
                    withTransform({ translate(p.x, p.y) }) { drawCircle(spark, 11f * dp, Offset.Zero) }
                }

                //pontos de luz na parede do disco de baixo, acendendo do meio para as pontas
                for (i in -4..4) {
                    val p = s.rim(PI.toFloat() / 2f - i * 0.30f, s.baseY + s.baseWall * 0.55f, s.baseR)
                    val lit = 0.5f + 0.5f * cos((t * 4f - abs(i) * 0.11f) * TURN)
                    withTransform({ translate(p.x, p.y) }) { drawCircle(lamp, 4.6f * dp, Offset.Zero, alpha = 0.30f + 0.70f * lit) }
                }
            }
        }
    )
}

/** o que passa na frente do personagem: a névoa fria escorrendo do piso */
@Composable
internal fun OperatorPedestalFront(feetInset: Dp, time: () -> Float) {
    val soft = CryoGlassColors.IceSoft
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val s = PedestalSpec(size, this, feetInset)
            val dp = s.dp
            val fog = safeRadialGradient(listOf(Color.White.copy(alpha = 0.34f), soft.copy(alpha = 0.15f), Color.Transparent), center = Offset.Zero, radius = s.r * 0.36f)
            onDrawBehind {
                val t = time()
                for (i in 0 until 7) {
                    val phase = i / 7f
                    val a = PI.toFloat() * (0.18f + 0.75f * phase) + sin((t + phase) * TURN) * 0.16f
                    val p = s.rim(a, s.y + s.wall * 0.7f, s.r * 1.02f)
                    val breath = 0.55f + 0.45f * sin((t * 2f + phase * 3f) * TURN)
                    withTransform({ translate(p.x, p.y + 2f * dp * breath); scale(1f, 0.26f, Offset.Zero) }) {
                        drawCircle(fog, s.r * 0.36f, Offset.Zero, alpha = breath.coerceIn(0f, 1f))
                    }
                }
            }
        }
    )
}
