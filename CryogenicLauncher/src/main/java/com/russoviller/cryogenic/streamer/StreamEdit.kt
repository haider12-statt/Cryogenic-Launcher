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

package com.russoviller.cryogenic.streamer

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import kotlin.math.roundToInt

/** O ajuste de posição (widgets, imagens e textos): a mesma tela, a mesma barra e as mesmas molduras para os três. */
object StreamEdit {
    /** a pessoa está arrastando ou esticando alguma coisa agora: a barra some do caminho */
    var moving by mutableStateOf(false)
    /** a barra foi escondida no olhinho */
    var barHidden by mutableStateOf(false)

    private var place by mutableStateOf<Offset?>(null)
    /** Onde a barra está, de 0 a 1 no espaço livre da tela (começa no meio de cima). */
    fun bar(): Offset = place ?: runCatching {
        AllSettings.cryoStreamEditBar.getValue().split(';').map { it.toFloat() }.let { Offset(it[0].coerceIn(0f, 1f), it[1].coerceIn(0f, 1f)) }
    }.getOrDefault(Offset(0.5f, 0f)).also { place = it }
    fun moveBar(to: Offset) { place = Offset(to.x.coerceIn(0f, 1f), to.y.coerceIn(0f, 1f)) }
    fun saveBar() { val p = bar(); AllSettings.cryoStreamEditBar.save("${p.x};${p.y}") }
}

/** Tela do ajuste: escurece um pouco o jogo, põe as molduras em [items] e a barra por cima. */
@Composable
internal fun StreamEditSurface(
    modifier: Modifier,
    hint: String,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
    onDone: () -> Unit,
    /** guarda e troca para o editor completo (os dois formatos da live) */
    onEditor: (() -> Unit)? = null,
    items: @Composable BoxScope.(screenW: Float, screenH: Float) -> Unit
) {
    DisposableEffect(Unit) { onDispose { StreamEdit.moving = false; StreamEdit.barHidden = false } }
    //mexendo em alguma coisa, ou com a barra escondida, a tela aparece limpa
    val shade by animateFloatAsState(if (StreamEdit.barHidden || StreamEdit.moving) 0f else 0.30f, tween(160), label = "shade")
    BoxWithConstraints(
        modifier = modifier
            .background(Color.Black.copy(alpha = shade))
            .clickable(indication = null, interactionSource = null) {}
    ) {
        items(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        StreamEditBar(hint = hint, secondary = secondary, onSecondary = onSecondary, onEditor = onEditor, onDone = onDone)
    }
}

/** Tela do recorte: fundo escuro, a imagem ou página inteira em [content] e a mesma barra. */
@Composable
internal fun StreamCropSurface(modifier: Modifier, onAll: () -> Unit, onDone: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DisposableEffect(Unit) { onDispose { StreamEdit.moving = false; StreamEdit.barHidden = false } }
    Box(modifier.background(Color.Black.copy(alpha = 0.88f)).clickable(indication = null, interactionSource = null) {}) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.height(52.dp))
            content()
        }
        StreamEditBar(hint = stringResource(R.string.cryo_stream_crop_hint), secondary = stringResource(R.string.cryo_stream_crop_all), onSecondary = onAll, onDone = onDone)
    }
}

/**
 * A barra do ajuste. Arrastar qualquer parte dela leva para outro canto (fica guardado); ela fica quase invisível enquanto a pessoa
 * mexe em alguma coisa; e o olhinho esconde ela de vez, deixando só um botãozinho para trazer de volta.
 */
@Composable
private fun StreamEditBar(hint: String, secondary: String?, onSecondary: () -> Unit, onEditor: (() -> Unit)? = null, onDone: () -> Unit) {
    val ice = CryoGlassColors.Ice
    BoxWithConstraints(Modifier.fillMaxSize().padding(8.dp)) {
        val w = constraints.maxWidth; val h = constraints.maxHeight
        var size by remember { mutableStateOf(IntSize.Zero) }
        val room by rememberUpdatedState(Offset((w - size.width).coerceAtLeast(1).toFloat(), (h - size.height).coerceAtLeast(1).toFloat()))
        val ghost by animateFloatAsState(if (StreamEdit.moving) 0.07f else if (StreamEdit.barHidden) 0.55f else 1f, tween(140), label = "bar")
        val holder = Modifier
            .offset { val p = StreamEdit.bar(); IntOffset((p.x * room.x).roundToInt(), (p.y * room.y).roundToInt()) }
            .onSizeChanged { size = it }
            .graphicsLayer { alpha = ghost }
            .pointerInput(Unit) {
                detectDragGestures(onDragEnd = { StreamEdit.saveBar() }, onDragCancel = { StreamEdit.saveBar() }) { change, drag ->
                    change.consume()
                    val p = StreamEdit.bar()
                    StreamEdit.moveBar(Offset(p.x + drag.x / room.x, p.y + drag.y / room.y))
                }
            }
        if (StreamEdit.barHidden) {
            Box(
                modifier = holder
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(CryoGlassColors.Deep.copy(alpha = 0.75f))
                    .border(1.5.dp, ice.copy(alpha = 0.8f), CircleShape)
                    .clickable { StreamEdit.barHidden = false },
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(R.drawable.ic_visibility_outlined), stringResource(R.string.cryo_stream_bar_show), Modifier.size(22.dp), tint = ice)
            }
        } else {
            Row(
                modifier = holder
                    .clip(CircleShape)
                    .background(CryoGlassColors.Deep.copy(alpha = 0.94f))
                    .border(1.dp, ice.copy(alpha = 0.6f), CircleShape)
                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(painterResource(R.drawable.ic_drag_handle), null, Modifier.size(20.dp), tint = ice.copy(alpha = 0.8f))
                Text(
                    modifier = Modifier.weight(1f, fill = false).widthIn(max = 300.dp),
                    text = hint,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .border(1.dp, ice.copy(alpha = 0.6f), CircleShape)
                        .clickable { StreamEdit.barHidden = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(painterResource(R.drawable.ic_visibility_off_outlined), stringResource(R.string.cryo_stream_bar_hide), Modifier.size(18.dp), tint = ice)
                }
                if (onEditor != null) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .border(1.dp, ice.copy(alpha = 0.6f), CircleShape)
                            .clickable(onClick = onEditor)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(painterResource(R.drawable.ic_cryo_formats), null, Modifier.size(16.dp), tint = ice)
                        Text(stringResource(R.string.cryo_stream_editor_open), color = ice, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }
                if (secondary != null) {
                    Text(
                        modifier = Modifier
                            .clip(CircleShape)
                            .border(1.dp, ice.copy(alpha = 0.6f), CircleShape)
                            .clickable(onClick = onSecondary)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        text = secondary,
                        color = ice,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
                Text(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ice)
                        .clickable(onClick = onDone)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    text = stringResource(R.string.cryo_stream_done),
                    color = CryoGlassColors.Deep,
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1
                )
            }
        }
    }
}

/** Moldura de uma coisa na tela: arrastar move, o canto estica. [onCrop] null = não dá para recortar. */
@Composable
internal fun StreamEditFrame(
    modifier: Modifier,
    key: Any,
    number: Int,
    liveOnly: Boolean,
    onCrop: (() -> Unit)?,
    onMove: (Offset) -> Unit,
    onResize: (Offset) -> Unit,
    onEnd: () -> Unit,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val ice = CryoGlassColors.Ice
    val move by rememberUpdatedState(onMove); val resize by rememberUpdatedState(onResize); val end by rememberUpdatedState(onEnd)
    var mine by remember { mutableStateOf(false) }
    //mexendo em outra coisa: esta moldura também sai do caminho
    val fade by animateFloatAsState(if (StreamEdit.moving && !mine) 0.25f else 1f, tween(140), label = "frame")
    fun stop() { mine = false; StreamEdit.moving = false; end() }
    Box(
        modifier = modifier
            .border(2.dp, ice.copy(alpha = fade), RoundedCornerShape(10.dp))
            .pointerInput(key) {
                detectDragGestures(onDragStart = { mine = true; StreamEdit.moving = true }, onDragEnd = ::stop, onDragCancel = ::stop) { change, drag -> change.consume(); move(drag) }
            }
    ) {
        content()
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .wrapContentSize(Alignment.TopStart, unbounded = true)
                .graphicsLayer { alpha = if (mine) 0.15f else fade }
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(CryoGlassColors.Deep.copy(alpha = 0.88f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("$number", color = ice, fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelMedium)
                if (liveOnly) Icon(painterResource(R.drawable.ic_cryo_on_air), stringResource(R.string.cryo_stream_where_live), Modifier.size(14.dp), tint = OnAir)
            }
            if (onCrop != null) Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(ice)
                    .clickable(onClick = onCrop),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(R.drawable.ic_cryo_crop), stringResource(R.string.cryo_stream_crop), Modifier.size(15.dp), tint = CryoGlassColors.Deep)
            }
        }
        // alça de tamanho
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(30.dp)
                .graphicsLayer { alpha = if (mine) 0.35f else fade }
                .clip(RoundedCornerShape(10.dp))
                .background(ice)
                .pointerInput(key) {
                    detectDragGestures(onDragStart = { mine = true; StreamEdit.moving = true }, onDragEnd = ::stop, onDragCancel = ::stop) { change, drag -> change.consume(); resize(drag) }
                },
            contentAlignment = Alignment.Center
        ) {
            Text(text = "⤡", color = CryoGlassColors.Deep, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge)
        }
    }
}

/** A cor do "ao vivo" no modo streamer. */
internal val OnAir = Color(0xFFFF4D6A)
