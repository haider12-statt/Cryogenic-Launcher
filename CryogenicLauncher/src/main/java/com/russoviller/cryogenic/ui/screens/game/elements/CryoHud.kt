/*
 * Cryogenic Launcher
 * Copyright (C) 2026 RussoViller and contributors
 * The drag gesture comes from Zalith Launcher 2, Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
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
 */

package com.russoviller.cryogenic.ui.screens.game.elements

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.utils.device.CryoUsageMonitor
import com.russoviller.cryogenic.utils.device.rememberGpuReading
import com.russoviller.cryogenic.utils.device.rememberTemperature
import com.russoviller.cryogenic.utils.device.rememberUsagePercent
import com.russoviller.cryogenic.utils.platform.getTotalMemory
import com.russoviller.cryogenic.utils.platform.getUsedMemory
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * O menu flutuante do jogo: uma cápsula de vidro com o botão do menu numa ponta e, em seguida, as leituras (FPS, CPU, GPU, RAM,
 * temperatura). Tudo sai da mesma grade: casas do mesmo tamanho, número em cima, nome embaixo, os dois no centro da casa; o botão é um
 * círculo com a mesma folga dos três lados, concêntrico com a ponta da cápsula.
 *
 * Dá para arrastar e para abrir o menu tocando em qualquer parte dela, nos números também. Encostada na lateral da tela, a cápsula fica em pé, rente à borda; e fica um pouco mais transparente depois de um tempinho
 * parada. Nada aqui se anima enquanto se joga: só redesenha quando um número muda.
 */

/** Quais leituras aparecem, além do FPS. */
class HudMetrics(val cpu: Boolean = false, val gpu: Boolean = false, val ram: Boolean = false, val temperature: Boolean = false)

/** a espessura da cápsula, a folga em volta do botão e o tamanho de cada casa */
private val THICK = 34.dp
private val GAP = 3.dp
private val CASE = 37.dp
private val CASE_TALL = 29.dp
private val Warm = Color(0xFFFFC46B)
private val Hot = Color(0xFFFF6B7A)

@Composable
fun CryoHud(
    position: Offset,
    onPositionChanged: (Offset) -> Unit,
    opened: Boolean,
    modifier: Modifier = Modifier,
    onSavePos: () -> Unit = {},
    onClick: () -> Unit = {},
    alpha: Float = 1f,
    metrics: HudMetrics = HudMetrics(),
    fps: () -> Int? = { null },
    chart: Boolean = false,
    history: () -> List<Int> = { emptyList() }
) {
    val current by rememberUpdatedState(position)
    val click by rememberUpdatedState(onClick)
    val save by rememberUpdatedState(onSavePos)
    val move by rememberUpdatedState(onPositionChanged)
    var held by remember { mutableStateOf<Offset?>(null) }
    var touches by remember { mutableIntStateOf(0) }
    var awake by remember { mutableStateOf(true) }
    LaunchedEffect(touches, opened) { awake = true; if (!opened) { delay(4_000); awake = false } }
    val presence = animateFloatAsState(if (awake || held != null) 1f else 0.86f, tween(500), label = "hud")
    val press = animateFloatAsState(if (held != null) 1.10f else 1f, tween(140), label = "press")

    //a letra não cresce com a do sistema: aqui ela tem que caber numa linha fina
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1f)) {
        BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { this.alpha = (alpha * presence.value).coerceIn(0f, 1f) }) {
            val px = with(LocalDensity.current) { THICK.toPx() }
            val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
            val maxX by rememberUpdatedState((w - px).coerceAtLeast(0f)); val maxY by rememberUpdatedState((h - px).coerceAtLeast(0f))
            //primeira vez: no alto da tela, no meio
            LaunchedEffect(w, h) { if (current == Offset.Zero && w > 0f) move(Offset((w - px) / 2f, 0f)) }
            fun at(): Offset { val p = held ?: current; return Offset(p.x.coerceIn(0f, maxX), p.y.coerceIn(0f, maxY)) }
            val edge = px * 0.55f
            //na lateral ela fica em pé, rente à borda; no resto da tela, deitada
            val upright by remember(w, h) { derivedStateOf { val p = at(); (p.x < edge || p.x > maxX - edge) && p.y > px && p.y < maxY - px } }
            val leftward by remember(w, h) { derivedStateOf { at().x > maxX * 0.5f + 1f } }
            val upward by remember(w, h) { derivedStateOf { at().y > maxY * 0.5f } }

            //arrasta de qualquer parte, e um toque sem arrastar abre (ou fecha) o menu
            fun grab() = Modifier.pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val from = at(); var moved = Offset.Zero; var dragging = false
                    touches++
                    //arrastar que é cancelado não vale como toque nem salva o lugar
                    val completed = drag(down.id) { change ->
                        moved += change.positionChange()
                        if (!dragging && moved.getDistance() > viewConfiguration.touchSlop) dragging = true
                        if (dragging) held = Offset((from.x + moved.x).coerceIn(0f, maxX), (from.y + moved.y).coerceIn(0f, maxY))
                        change.consume()
                    }
                    //soltou: confere se alguém de cima já usou esse toque
                    val used = !completed || (awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id }?.isConsumed ?: true)
                    if (dragging) { held?.let { move(it) }; held = null; if (!used) save() } else if (!used) click()
                    touches++
                }
            }

            Layout(
                modifier = Modifier.fillMaxSize(),
                content = {
                    //a parte que segura o dedo é sempre a mesma, mesmo que a cápsula vire de lado no meio do arrasto
                    Box(grab()) { Capsule(upright, leftward, upward, metrics, chart, fps, history) }
                    Box(
                        modifier = modifier
                            .focusProperties { canFocus = false }
                            .size(THICK)
                            .graphicsLayer { scaleX = press.value; scaleY = press.value }
                            .then(grab())
                    ) { MenuButton(opened) }
                }
            ) { parts, c ->
                val loose = Constraints(maxWidth = c.maxWidth, maxHeight = c.maxHeight)
                val capsule = parts[0].measure(loose); val button = parts[1].measure(loose)
                layout(c.maxWidth, c.maxHeight) {
                    //o botão ocupa a ponta da cápsula: é ele que fica no lugar escolhido
                    val p = at(); val x = p.x.roundToInt(); val y = p.y.roundToInt()
                    if (upright) capsule.place(x, if (upward) y + button.height - capsule.height else y)
                    else capsule.place(if (leftward) x + button.width - capsule.width else x, y)
                    button.place(x, y)
                }
            }
        }
    }
}

// ---------------- o botão ----------------
/** O círculo de gelo com o símbolo do Cryogenic; com o menu aberto, vira o X de fechar. */
@Composable
private fun MenuButton(opened: Boolean) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora
    Box(Modifier.fillMaxSize().padding(GAP), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(Brush.linearGradient(listOf(lerp(ice, Color.White, 0.25f), ice, aurora), Offset.Zero, Offset(size.width, size.height)), r)
            drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.75f), Color.Transparent)), r - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
        }
        Icon(painterResource(if (opened) R.drawable.ic_close else R.drawable.ic_cryo_snowflake), null, Modifier.size(18.dp), tint = CryoGlassColors.Deep)
    }
}

// ---------------- a cápsula ----------------
/** Uma leitura: [hot] = 0 normal, 1 no limite (o número esquenta de cor). */
internal class HudCell(val label: String, val value: String, val hot: Float = 0f)

/** as prévias trocam as leituras por valores fixos */
internal var hudSample: List<HudCell>? = null

@Composable
private fun Capsule(upright: Boolean, leftward: Boolean, upward: Boolean, metrics: HudMetrics, chart: Boolean, fps: () -> Int?, history: () -> List<Int>) {
    val cpu by rememberUsagePercent(metrics.cpu) { CryoUsageMonitor.cpuPercent() }
    val gpu by rememberGpuReading(metrics.gpu)
    val ram by rememberRam(metrics.ram)
    val heat by rememberTemperature(metrics.temperature)
    fun limit(v: Float, a: Float, b: Float) = ((v - a) / (b - a)).coerceIn(0f, 1f)
    val cells = ArrayList<HudCell>(5)
    fps()?.let { cells += HudCell("FPS", if (it > 0) "$it" else "–", if (it > 0) limit(-it.toFloat(), -45f, -25f) else 0f) }
    val line = chart && cells.isNotEmpty()
    val sample = hudSample
    if (sample != null) cells += sample
    else {
        if (metrics.cpu) cells += HudCell("CPU", cpu?.let { "$it%" } ?: "–", limit((cpu ?: 0).toFloat(), 75f, 95f))
        if (metrics.gpu) {
            val g = gpu
            val clock = g?.percent == null && g?.mhz != null
            cells += HudCell(if (clock) "MHz" else "GPU", if (clock) "${g?.mhz}" else g?.percent?.let { "$it%" } ?: if (g == null || g.pending) "–" else "N/D", limit((g?.percent ?: 0).toFloat(), 85f, 99f))
        }
        if (metrics.ram) cells += HudCell("RAM", ram?.let { "$it%" } ?: "–", limit((ram ?: 0).toFloat(), 80f, 95f))
        if (metrics.temperature) cells += HudCell("TEMP", heat?.let { "${it.roundToInt()}°" } ?: "–", limit(heat ?: 0f, 39f, 45f))
    }

    val ice = CryoGlassColors.Ice; val navy = CryoGlassColors.Navy; val deep = CryoGlassColors.Deep
    val glass = Modifier.drawWithCache {
        val round = CornerRadius(size.minDimension / 2f)
        val fill = Brush.verticalGradient(listOf(lerp(navy, ice, 0.10f).copy(alpha = 0.66f), deep.copy(alpha = 0.72f)))
        val rim = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), ice.copy(alpha = 0.22f)))
        val s = 1.dp.toPx()
        onDrawBehind { drawRoundRect(fill, cornerRadius = round); drawRoundRect(rim, Offset(s / 2f, s / 2f), Size(size.width - s, size.height - s), CornerRadius(round.x - s / 2f), style = Stroke(s)) }
    }
    //a ponta redonda pede uma folga a mais; o lugar do botão fica vazio
    val end = 5.dp; val none = 0.dp; val full = cells.isNotEmpty()
    if (upright) Column(
        modifier = glass.width(THICK).padding(top = if (upward) (if (full) end else none) else THICK, bottom = if (upward) THICK else if (full) end else none),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        for (c in cells) { if (c.label == "FPS" && line) Case(c, Modifier.size(THICK, CASE_TALL)) { Spark(history(), Modifier.size(25.dp, 9.dp)) } else Case(c, Modifier.size(THICK, CASE_TALL)) }
    } else Row(
        modifier = glass.height(THICK).padding(start = if (leftward) (if (full) end else none) else THICK, end = if (leftward) THICK else if (full) end else none),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (c in cells) {
            Case(c, Modifier.size(CASE, THICK))
            if (c.label == "FPS" && line) Graph(history())
        }
    }
}

/** Uma casa: o número e, embaixo, o nome (ou o gráfico, quando a cápsula está em pé), os dois no meio. */
@Composable
private fun Case(c: HudCell, modifier: Modifier, under: (@Composable () -> Unit)? = null) = Column(modifier, Arrangement.Center, Alignment.CenterHorizontally) {
    val color = if (c.hot < 0.5f) lerp(Color.White, Warm, c.hot * 2f) else lerp(Warm, Hot, c.hot * 2f - 1f)
    val size = if (c.value.length > 3) 11.sp else 13.sp
    //o "°" não conta para o meio: o número é que fica centralizado com o nome
    Row(Modifier.height(15.dp), verticalAlignment = Alignment.CenterVertically) { if (c.value.endsWith("°")) HudText("°", size * 0.5f, Color.Transparent); HudText(c.value, size, color) }
    if (under != null) under() else HudText(c.label, 7.sp, CryoGlassColors.Ice)
}

@Composable
private fun Graph(values: List<Int>) = Box(Modifier.size(58.dp, THICK), contentAlignment = Alignment.Center) { Spark(values, Modifier.size(50.dp, 17.dp)) }

/** O FPS dos últimos segundos, numa linha. */
@Composable
private fun Spark(values: List<Int>, modifier: Modifier) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora
    Canvas(modifier) {
        if (values.size < 2) { drawLine(ice.copy(alpha = 0.5f), Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1.2.dp.toPx(), StrokeCap.Round); return@Canvas }
        val mid = (values.max() + values.min()) / 2f; val half = max(5f, (values.max() - values.min()) / 2f); val top = mid + half; val floor = mid - half
        val dot = 1.7.dp.toPx(); val step = (size.width - dot) / (values.size - 1); val path = Path(); var end = Offset.Zero
        for ((i, v) in values.withIndex()) {
            val p = Offset(i * step, dot + (size.height - dot * 2f) * (1f - (v - floor) / (top - floor).coerceAtLeast(1f)))
            if (i == 0) path.moveTo(p.x, p.y) else { val m = (end.x + p.x) / 2f; path.cubicTo(m, end.y, m, p.y, p.x, p.y) }
            end = p
        }
        drawPath(path, Brush.horizontalGradient(listOf(ice.copy(alpha = 0.35f), ice, aurora)), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(Color.White, dot, end)
    }
}

/** Letra com sombra (legível em cima da neve ou do céu do jogo), algarismos da mesma largura e a linha justa, para centralizar de verdade. */
@Composable
private fun HudText(text: String, size: TextUnit, color: Color) = Text(
    text = text,
    style = MaterialTheme.typography.labelMedium.copy(fontSize = size, lineHeight = size * 1.08f, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None), letterSpacing = 0.sp, fontFeatureSettings = "tnum", textAlign = TextAlign.Center, shadow = if (color.alpha == 0f) null else Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 1f), 2.5f)),
    fontWeight = FontWeight.Black, color = color, maxLines = 1, softWrap = false
)

/** RAM do aparelho em uso (%). */
@Composable
private fun rememberRam(enabled: Boolean): State<Int?> {
    val context = LocalContext.current
    return rememberUsagePercent(enabled) { runCatching { (getUsedMemory(context) * 100.0 / getTotalMemory(context)).roundToInt() }.getOrNull() }
}
