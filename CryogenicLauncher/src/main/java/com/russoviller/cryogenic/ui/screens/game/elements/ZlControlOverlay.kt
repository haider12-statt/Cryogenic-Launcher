package com.russoviller.cryogenic.ui.screens.game.elements

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.russoviller.cryogenic.game.control.zl.ZlButton
import com.russoviller.cryogenic.game.control.zl.ZlControlLayout
import com.russoviller.cryogenic.game.control.zl.ZlControlRuntime
import com.russoviller.cryogenic.game.control.zl.ZlJoystick
import kotlin.math.sqrt

@Composable
fun ZlControlOverlay(
    modifier: Modifier = Modifier,
    layout: ZlControlLayout,
    runtime: ZlControlRuntime,
    opacity: Float = 0.55f,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    var drawRevision by remember(runtime) { mutableIntStateOf(0) }
    val redrawVersion = drawRevision
    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(runtime, layout, enabled) {
                if (!enabled) return@pointerInput
                // Record every pointer sequence from its initial DOWN, even if it
                // starts outside a control. Otherwise a finger that begins in the
                // middle of the screen can slide onto a button and activate it.
                val started = LinkedHashSet<Long>()
                val handled = LinkedHashSet<Long>()
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { change ->
                                val id = change.id.value
                                val x = if (size.width > 0) change.position.x / size.width else 0f
                                val y = if (size.height > 0) change.position.y / size.height else 0f
                                when {
                                    change.pressed && id !in started -> {
                                        started += id
                                        if (runtime.pointerDown(id.toInt(), x, y)) {
                                            handled += id
                                            drawRevision++
                                            if (runtime.consumesPointer(id.toInt())) change.consume()
                                        }
                                    }
                                    change.pressed && id in handled -> {
                                        runtime.pointerMove(id.toInt(), x, y)
                                        drawRevision++
                                        if (runtime.consumesPointer(id.toInt())) change.consume()
                                    }
                                    !change.pressed && id in started -> {
                                        if (id in handled) {
                                            val consume = runtime.consumesPointer(id.toInt())
                                            runtime.pointerUp(id.toInt())
                                            handled.remove(id)
                                            if (consume) change.consume()
                                        }
                                        started.remove(id)
                                    }
                                }
                            }
                        }
                    }
                } finally {
                    runtime.releaseAll()
                }
            }
    ) {
        content()
        if (enabled) {
            Canvas(Modifier.fillMaxSize()) {
                if (redrawVersion < 0) return@Canvas
                val w = size.width
                val h = size.height
                val visibleButtons = runtime.visibleButtons() + layout.drawers
                    .filter { runtime.isDrawerOpen(it.id) }
                    .flatMap { it.buttons }
                visibleButtons.forEach { button -> drawButton(button, w, h, opacity) }
                layout.drawers.forEach { drawer ->
                    drawButton(
                        ZlButton(drawer.id, drawer.label, drawer.bounds, emptyList()),
                        w, h, opacity
                    )
                }
                runtime.visibleJoysticks().filter { it.showVisual }.forEach { joystick ->
                    drawJoystick(
                        joystick,
                        w,
                        h,
                        opacity,
                        runtime.joystickPosition(joystick.id),
                        runtime.joystickCenter(joystick.id)
                    )
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawButton(
    button: ZlButton,
    width: Float,
    height: Float,
    globalOpacity: Float
) {
    val left = button.bounds.x * width
    val top = button.bounds.y * height
    val bw = button.bounds.width * width
    val bh = button.bounds.height * height
    val alpha = (button.opacity * globalOpacity).coerceIn(0f, 1f)
    val background = Color(button.backgroundColor)
    val border = Color(button.borderColor)
    val content = Color(button.contentColor)
    val minSide = minOf(bw, bh)
    drawRoundRect(
        color = background.copy(alpha = background.alpha * alpha),
        topLeft = Offset(left, top),
        size = Size(bw, bh),
        cornerRadius = CornerRadius(minSide * button.cornerRadius, minSide * button.cornerRadius)
    )
    drawRoundRect(
        color = border.copy(alpha = border.alpha * alpha),
        topLeft = Offset(left, top),
        size = Size(bw, bh),
        cornerRadius = CornerRadius(minSide * button.cornerRadius, minSide * button.cornerRadius),
        style = Stroke(width = (minSide * button.borderWidth).coerceAtLeast(if (button.borderWidth > 0f) 1f else 0f))
    )
    if (button.label.isNotBlank()) {
        drawIntoCanvas { canvas ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = content.toArgb()
                textAlign = Paint.Align.CENTER
                textSize = (bh * if (button.label.length > 4) .20f else .28f).coerceAtLeast(10f)
                typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
                this.alpha = (content.alpha * alpha * 255).toInt().coerceIn(0, 255)
            }
            canvas.nativeCanvas.drawText(button.label, left + bw / 2f, top + bh / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawJoystick(
    joystick: ZlJoystick,
    width: Float,
    height: Float,
    opacity: Float,
    pointerPosition: Pair<Float, Float>?,
    pointerCenter: Pair<Float, Float>?
) {
    val b = joystick.bounds
    val diameter = minOf(b.width * width, b.height * height)
    val viewRadius = diameter / 2f
    // ZL1 keeps the joystick base at the view center even when its movement
    // origin is auto-defined at the initial touch position.
    val baseX = (b.x + b.width / 2f) * width
    val baseY = (b.y + b.height / 2f) * height
    val movementOriginX = (pointerCenter?.first ?: (b.x + b.width / 2f)) * width
    val movementOriginY = (pointerCenter?.second ?: (b.y + b.height / 2f)) * height
    val baseRadius = viewRadius * .75f
    val knobRadius = viewRadius * .25f
    drawCircle(Color(0xFF17212B).copy(alpha = opacity * .50f), baseRadius, Offset(baseX, baseY))
    drawCircle(Color.White.copy(alpha = opacity * .75f), baseRadius, Offset(baseX, baseY), style = Stroke(width = (viewRadius * .035f).coerceAtLeast(1f)))
    val rawX = pointerPosition?.first?.times(width)?.minus(movementOriginX) ?: 0f
    val rawY = pointerPosition?.second?.times(height)?.minus(movementOriginY) ?: 0f
    val travel = sqrt(rawX * rawX + rawY * rawY)
    val travelScale = if (travel > baseRadius && travel > 0f) baseRadius / travel else 1f
    val knobX = baseX + rawX * travelScale
    val knobY = baseY + rawY * travelScale
    drawCircle(Color(0xFFB8D8F0).copy(alpha = opacity * .82f), knobRadius, Offset(knobX, knobY))
    drawCircle(Color.White.copy(alpha = opacity * .55f), knobRadius, Offset(knobX, knobY), style = Stroke(width = (viewRadius * .025f).coerceAtLeast(1f)))
}
