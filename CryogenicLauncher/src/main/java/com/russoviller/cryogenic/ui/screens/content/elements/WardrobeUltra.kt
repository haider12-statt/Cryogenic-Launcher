/*
 * Cryogenic Launcher (unofficial modified version of Zalith Launcher 2)
 * Copyright (C) 2026 RussoViller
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

import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.PetModelView
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntSize
import com.russoviller.cryogenic.ui.components.safeRadialGradient
import com.russoviller.petlib.ArmModel
import com.russoviller.petlib.PetAnimation
import com.russoviller.petlib.PetTapReaction

/*
 * Guarda-roupa "Ultra": vidro mais fechado (o fundo quase não aparece) e o personagem vivo ao lado das skins.
 */

/**
 * Janela do guarda-roupa sobre o fundo escurecido: o que está atrás não compete com a tela.
 * (Sem desfoque da janela de trás: ele refazia o fundo a cada quadro da prévia e derrubava o FPS.)
 */
@Composable
fun WardrobeWindowBackdrop() {
    val view = LocalView.current
    com.russoviller.cryogenic.ui.components.CryoTheme.QuietWhileOpen()
    DisposableEffect(view) {
        val window = (view.parent as? DialogWindowProvider)?.window
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0.62f)
        }
        onDispose { }
    }
}

/**
 * Vidro do guarda-roupa. Com Liquid Glass: vidro escuro e denso (quase opaco), película clara,
 * reflexo no topo, chanfro interno e aro de luz; sem Liquid Glass: painel escuro com aro do tema.
 */
fun Modifier.wardrobeGlass(shape: Shape, radius: Dp, liquid: Boolean): Modifier {
    val deep = CryoGlassColors.Deep
    val navy = CryoGlassColors.Navy
    val ice = CryoGlassColors.Ice
    val aurora = CryoGlassColors.Aurora
    val base = this
        .drawBehind {
            //sombra macia embaixo do vidro
            val r = radius.toPx().coerceAtMost(size.minDimension / 2f)
            for (i in 1..4) {
                val grow = i * 2.dp.toPx()
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.14f / i),
                    topLeft = Offset(-grow, -grow + 4.dp.toPx()),
                    size = Size(size.width + grow * 2, size.height + grow * 2),
                    cornerRadius = CornerRadius(r + grow),
                    style = Stroke(2.6.dp.toPx())
                )
            }
        }
        .clip(shape)
    return base.drawWithCache {
        val fill = if (liquid) Brush.verticalGradient(listOf(navy.copy(alpha = 0.86f), deep.copy(alpha = 0.93f), deep.copy(alpha = 0.96f)))
        else Brush.linearGradient(listOf(deep.copy(alpha = 0.95f), navy.copy(alpha = 0.92f), deep.copy(alpha = 0.97f)))
        val band = minOf(size.height * 0.5f, 60.dp.toPx()).coerceAtLeast(1f)
        val sheen = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = if (liquid) 0.20f else 0.08f), Color.White.copy(alpha = 0.03f), Color.Transparent),
            startY = 0f, endY = band
        )
        val glowR = size.minDimension.coerceAtLeast(1f)
        val tint = safeRadialGradient(
            listOf(aurora.copy(alpha = 0.16f), Color.Transparent),
            center = Offset(size.width, 0f),
            radius = glowR
        )
        val tint2 = safeRadialGradient(
            listOf(ice.copy(alpha = 0.12f), Color.Transparent),
            center = Offset(0f, size.height),
            radius = glowR
        )
        //o fundo não muda: os quatro degradês da janela inteira viram uma imagem pequena esticada, em vez de quatro passadas por quadro
        val small = 4f; val iw = (size.width / small).toInt().coerceAtLeast(1); val ih = (size.height / small).toInt().coerceAtLeast(1)
        val glass = ImageBitmap(iw, ih); val whole = size
        CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(glass), Size(iw.toFloat(), ih.toFloat())) {
            scale(iw / whole.width, ih / whole.height, Offset.Zero) {
                drawRect(fill, size = whole); drawCircle(tint, glowR, Offset(whole.width, 0f)); drawCircle(tint2, glowR, Offset(0f, whole.height)); drawRect(sheen, size = Size(whole.width, band))
            }
        }
        val full = IntSize(kotlin.math.ceil(size.width).toInt(), kotlin.math.ceil(size.height).toInt())
        val inset = 3.dp.toPx()
        val bevel = if (liquid && size.minDimension > inset * 4)
            shape.createOutline(Size(size.width - inset * 2, size.height - inset * 2), layoutDirection, this) else null
        val stroke = (if (liquid) 1.8.dp else 1.2.dp).toPx()
        val border = shape.createOutline(Size(size.width - stroke, size.height - stroke), layoutDirection, this)
        val rim = if (liquid) cryoLiquidRimBrush() else Brush.linearGradient(listOf(ice.copy(alpha = 0.7f), ice.copy(alpha = 0.08f), aurora.copy(alpha = 0.45f)))
        onDrawWithContent {
            drawImage(glass, dstSize = full, filterQuality = FilterQuality.Low)
            bevel?.let { translate(inset, inset) { drawOutline(it, Color.White.copy(alpha = 0.10f), style = Stroke(1.4.dp.toPx())) } }
            drawContent()
            translate(stroke / 2f, stroke / 2f) { drawOutline(border, rim, style = Stroke(stroke)) }
        }
    }
}

private fun cryoLiquidRimBrush(): Brush = Brush.verticalGradient(
    listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.18f), CryoGlassColors.Ice.copy(alpha = 0.55f))
)

private const val MODEL_HEIGHT_FRACTION = 0.75f
private const val MODEL_FEET_FRACTION = 0.85f

/**
 * Guarda-roupa: só o personagem, grande, à esquerda (sem palco, luz ou botões em volta).
 * Arraste para girar; toque para ele reagir.
 */
@Composable
fun WardrobeCharacter(
    modifier: Modifier = Modifier,
    skin: ByteArray?,
    cape: ByteArray?,
    arm: ArmModel?,
    frozen: Boolean,
    paused: Boolean
) {
    //a cabeça fica logo abaixo do nome, e os pés quase no fim
    val head = with(LocalDensity.current) { 46.dp.toPx() }
    //numa camada só dele, desenhada pela placa de vídeo: rolar a lista e mexer nos botões não espera por ele, nem ele por isso
    PetModelView(
        modifier = modifier,
        skin = skin,
        cape = cape,
        arm = arm,
        animation = if (frozen) null else PetAnimation.Idle,
        tapReaction = PetTapReaction.Squash,
        gazeEnabled = false,
        maxFps = 30,
        gpuFps = 120,
        superSample = 1f,
        threadCap = 3,
        paused = paused,
        onTop = true,
        behindWindows = false,
        area = { w, h ->
            val feet = h * 0.97f
            val side = (feet - head).coerceAtMost(w * 1.55f) / MODEL_HEIGHT_FRACTION
            Triple(((w - side) / 2f).toInt(), (feet - side * MODEL_FEET_FRACTION).toInt(), side.toInt())
        }
    )
}
