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

package com.russoviller.cryogenic.ui.components

import android.graphics.HardwareRenderer
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.os.Build
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutDirection
import androidx.compose.ui.node.requireView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Um pedaço do desenho gravado à parte. Quando só ele muda, só ele é gravado de novo e só o lugar dele é redesenhado: os textos,
 * os ícones e os outros vidros em volta continuam como estavam.
 */
@RequiresApi(Build.VERSION_CODES.Q)
internal class Sheet {
    private val node = RenderNode("CryoSheet")
    private val scope = CanvasDrawScope()

    /** Nada gravado ainda, ou o Android jogou a gravação fora com o Launcher em segundo plano. */
    val empty: Boolean get() = !node.hasDisplayList()

    /** [pad] = quanto o desenho passa das bordas. Dentro de [block] o tamanho é o do elemento, sem ele. */
    fun record(density: Density, direction: LayoutDirection, width: Int, height: Int, pad: Int = 0, block: DrawScope.() -> Unit) {
        node.setPosition(-pad, -pad, width + pad, height + pad)
        val canvas = node.beginRecording()
        try {
            canvas.translate(pad.toFloat(), pad.toFloat())
            scope.draw(density, direction, Canvas(canvas), Size(width.toFloat(), height.toFloat()), block)
        } finally {
            node.endRecording()
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    fun effect(effect: RenderEffect?) { node.setRenderEffect(effect) }

    fun draw(canvas: Canvas) = canvas.nativeCanvas.drawRenderNode(node)

    /** É tudo o que [renderer] desenha. */
    fun fill(renderer: HardwareRenderer) = renderer.setContentRoot(node)

    companion object {
        val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        /** Fotos da tela em software (sem GPU) não aceitam uma gravação. */
        fun fits(canvas: Canvas): Boolean = supported && canvas.nativeCanvas.isHardwareAccelerated
    }
}

/** Uma [Sheet] mudou fora da fase de desenho: pede um quadro, sem marcar nada mais para gravar. */
@RequiresApi(Build.VERSION_CODES.O)
internal fun View.redrawSoon() { parent?.onDescendantInvalidated(this, this) }

/** O que é desenhado por [alone]. Precisa ter equals (data class): igual = nada é refeito. */
internal interface AlonePainter {
    /** quanto o desenho passa das bordas, em pixels */
    fun Density.outset(): Float = 0f
    fun DrawScope.paint()
}

/**
 * Desenha atrás do conteúdo, numa gravação só dele. É para o que se mexe sem parar (degradê, neon, gota): antes cada passo fazia o
 * painel inteiro ser gravado de novo. Com [alone] desligado ele é desenhado direto, para o que fica parado.
 */
internal fun Modifier.alone(painter: AlonePainter, alone: Boolean = true): Modifier = this then AloneElement(painter, alone)

private data class AloneElement(val painter: AlonePainter, val alone: Boolean) : ModifierNodeElement<AloneNode>() {
    override fun create() = AloneNode(painter, alone)
    override fun update(node: AloneNode) = node.change(painter, alone)
}

private class AloneNode(private var painter: AlonePainter, private var alone: Boolean) : Modifier.Node(), DrawModifierNode, ObserverModifierNode {
    private var sheet: Sheet? = null
    private var width = 0
    private var height = 0
    private var scale = 0f
    private var stale = true

    fun change(painter: AlonePainter, alone: Boolean) {
        this.painter = painter
        this.alone = alone
        stale = true
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        val canvas = drawContext.canvas
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && alone && Sheet.fits(canvas)) {
            val own = sheet ?: Sheet().also { sheet = it }
            val w = size.width.roundToInt()
            val h = size.height.roundToInt()
            if (w > 0 && h > 0) {
                if (stale || w != width || h != height || density != scale || own.empty) {
                    width = w
                    height = h
                    scale = density
                    record(own)
                }
                own.draw(canvas)
            }
        } else {
            sheet = null
            with(painter) { paint() }
        }
        drawContent()
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun record(own: Sheet) {
        stale = false
        observeReads {
            val density = requireDensity()
            val pad = with(painter) { ceil(density.outset()).toInt() }
            own.record(density, requireLayoutDirection(), width, height, pad) { with(painter) { paint() } }
        }
    }

    override fun onObservedReadsChanged() {
        val own = sheet ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !isAttached || width <= 0) return
        record(own)
        requireView().redrawSoon()
    }

    override fun onDetach() {
        sheet = null
        stale = true
        width = 0
    }
}
