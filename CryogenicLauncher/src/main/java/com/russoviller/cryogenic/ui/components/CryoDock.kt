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

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.utils.device.CryoUsageMonitor
import com.russoviller.cryogenic.utils.device.rememberGpuReading
import com.russoviller.cryogenic.utils.device.rememberTemperature
import com.russoviller.cryogenic.utils.device.rememberUsagePercent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Altura da barra do jogo (já com a crista do núcleo, que sobe um pouco acima do resto). */
internal val DockHeight = 141.dp
/** Quanto a barra cresce numa tela de [width] x [height]: enche a largura, sem passar de 44% da altura. */
internal fun dockZoom(width: Dp, height: Dp): Float =
    (width * 0.975f / 740.dp).coerceIn(1.12f, 1.7f).coerceAtMost((height * 0.44f / DockHeight).coerceAtLeast(1f))
/** quanto a crista sobe acima da barra */
private val CrestRise = 20.dp
private val CrestWidth = 156.dp
private val DockCorner = 24.dp
private val DockPadding = 9.dp
private val HubWidth = 176.dp
private val RailHeight = 13.dp
private val KeyHeight = 40.dp
private val KeyGap = 5.dp
private val KeyCorner = 11.dp
/** quanto a tecla fica mais alta que a base dela (e desce ao apertar) */
private val KeyTravel = 3.dp
/** espaço em volta das teclas, para o brilho da ligada não ser cortado */
private val GlowRoom = 5.dp
/** a fita de LED no pé da barra */
private val StripHeight = 3.dp

private val IntroEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/** Parte [start]..[end] do progresso de abertura, normalizada para 0..1. */
private fun introStage(p: Float, start: Float, end: Float): Float = ((p - start) / (end - start)).coerceIn(0f, 1f)

/** Sobe e desce dentro de [start]..[end] (0 nas pontas, 1 no meio). */
private fun introBell(p: Float, start: Float, end: Float): Float {
    val t = introStage(p, start, end)
    return if (t <= 0f || t >= 1f) 0f else sin(t * PI.toFloat())
}

/** Saída com pequeno exagero no fim (efeito de "encaixe"). */
private fun backOut(t: Float, overshoot: Float = 1.70158f): Float {
    if (t <= 0f) return 0f
    if (t >= 1f) return 1f
    val u = t - 1f
    return 1f + (overshoot + 1f) * u * u * u + overshoot * u * u
}

/** Floco de neve de seis pontas, centrado na origem. */
internal fun cryoSnowflakePath(radius: Float): Path = Path().apply {
    for (arm in 0 until 6) {
        val a = arm * PI.toFloat() / 3f
        fun at(along: Float, side: Float) = Offset(
            (cos(a) * along - sin(a) * side) * radius,
            (sin(a) * along + cos(a) * side) * radius
        )
        at(0.16f, 0f).let { moveTo(it.x, it.y) }
        at(0.74f, 0f).let { lineTo(it.x, it.y) }
        for ((from, len) in listOf(0.36f to 0.13f, 0.54f to 0.12f)) {
            at(from + len, -len).let { moveTo(it.x, it.y) }
            at(from, 0f).let { lineTo(it.x, it.y) }
            at(from + len, len).let { lineTo(it.x, it.y) }
        }
    }
}

/**
 * A barra do jogo: um teclado gamer de gelo. Teclas largas de cada lado (com a luz saindo por baixo), a fita de LED no pé e, no
 * meio, o núcleo: FPS dentro do anel de CPU e GPU, hora, bateria, CryoMods e a saída.
 */
@Composable
internal fun XModeDock(
    intro: () -> Float,
    topLabel: String,
    onTopAction: () -> Unit,
    leftButtons: List<XModeButton>,
    rightButtons: List<XModeButton>,
    rightPageButtons: List<XModeButton>,
    centerButton: XModeButton?,
    modeLabel: String,
    onOpen: (XModeButton, Boolean) -> Unit
) {
    val rise = with(LocalDensity.current) { 46.dp.toPx() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(DockHeight)
            .graphicsLayer {
                //abre do centro para os lados e sobe, com um leve "respiro" no fim
                val p = intro()
                val t = IntroEase.transform(introStage(p, 0f, 0.55f))
                alpha = introStage(p, 0f, 0.28f)
                scaleX = 0.55f + 0.45f * backOut(introStage(p, 0.04f, 0.6f), 1.1f)
                scaleY = 0.72f + 0.28f * t
                translationY = (1f - t) * rise
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {}
            )
    ) {
        DockShell(intro)
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = DockPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DockWing(
                modifier = Modifier.weight(1f).fillMaxHeight().padding(top = CrestRise),
                buttons = leftButtons,
                onOpen = { onOpen(it, true) },
                intro = intro,
                left = true
            ) { Brand() }
            DockCore(
                modifier = Modifier
                    .width(HubWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val t = IntroEase.transform(introStage(intro(), 0.18f, 0.66f))
                        alpha = t
                        scaleX = 0.8f + 0.2f * t
                        scaleY = 0.8f + 0.2f * t
                    },
                exitLabel = topLabel,
                onExit = onTopAction,
                centerButton = centerButton,
                onOpenCenter = { centerButton?.let { onOpen(it, true) } }
            )
            DockWing(
                modifier = Modifier.weight(1f).fillMaxHeight().padding(top = CrestRise),
                buttons = rightButtons + rightPageButtons,
                onOpen = { onOpen(it, false) },
                intro = intro,
                left = false
            ) { ModeTag(modeLabel) }
        }
    }
}

/** Contorno da barra: cantos redondos iguais e a crista do núcleo subindo do meio numa curva só. */
private fun dockOutline(w: Float, h: Float, inset: Float, rise: Float, crest: Float, corner: Float): Path = Path().apply {
    val l = inset; val r = w - inset; val b = h - inset; val top = rise + inset
    val c = (corner - inset).coerceAtLeast(1f)
    val cl = w / 2f - crest / 2f + inset; val cr = w / 2f + crest / 2f - inset
    //a curva que sobe para a crista e a que vira no topo dela
    val k = (top - inset) / 2f
    moveTo(l, top + c)
    arcTo(Rect(l, top, l + 2 * c, top + 2 * c), 180f, 90f, false)
    lineTo(cl - k * 1.6f, top)
    cubicTo(cl - k * 0.5f, top, cl - k * 0.5f, inset, cl + k * 0.9f, inset)
    lineTo(cr - k * 0.9f, inset)
    cubicTo(cr + k * 0.5f, inset, cr + k * 0.5f, top, cr + k * 1.6f, top)
    lineTo(r - c, top)
    arcTo(Rect(r - 2 * c, top, r, top + 2 * c), 270f, 90f, false)
    lineTo(r, b - c)
    arcTo(Rect(r - 2 * c, b - 2 * c, r, b), 0f, 90f, false)
    lineTo(l + c, b)
    arcTo(Rect(l, b - 2 * c, l + 2 * c, b), 90f, 90f, false)
    close()
}

/** O corpo da barra. A arte fixa é gravada uma vez numa camada; a cada quadro só entram as luzes e a neve. */
@Composable
private fun DockShell(intro: () -> Float) {
    val liquid = CryoLiquid.on
    val ice = CryoGlassColors.Ice
    val aurora = CryoGlassColors.Aurora
    val navy = CryoGlassColors.Navy
    val deep = CryoGlassColors.Deep
    val clock = rememberInfiniteTransition(label = "dock").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing)),
        label = "light"
    )
    Spacer(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer()
            .drawWithCache {
                val w = size.width; val h = size.height
                val lift = CrestRise.toPx(); val crest = CrestWidth.toPx(); val corner = DockCorner.toPx()
                val shell = dockOutline(w, h, 0f, lift, crest, corner)
                val rim = 1.4.dp.toPx()
                val rimPath = dockOutline(w, h, rim / 2f, lift, crest, corner)
                val art = obtainGraphicsLayer()
                art.record {
                    drawPath(
                        shell,
                        if (liquid) Brush.verticalGradient(listOf(lerp(navy, Color.White, 0.30f).copy(alpha = 0.66f), navy.copy(alpha = 0.72f), deep.copy(alpha = 0.86f)))
                        else Brush.verticalGradient(listOf(lerp(navy, Color.Black, 0.25f).copy(alpha = 0.96f), Color(0xFF020308).copy(alpha = 0.97f)))
                    )
                    clipPath(shell) {
                        //claridade do tema subindo do pé da barra, como a luz de um teclado na mesa
                        for ((x, c) in listOf(w * 0.12f to ice, w * 0.5f to ice, w * 0.88f to aurora)) drawCircle(
                            safeRadialGradient(listOf(c.copy(alpha = if (liquid) 0.30f else 0.26f), Color.Transparent), center = Offset(x, h), radius = h * 0.95f),
                            h * 0.95f, Offset(x, h)
                        )
                        //flocos gravados no fundo, um de cada lado
                        val ink = lerp(ice, Color.White, 0.4f).copy(alpha = if (liquid) 0.09f else 0.07f)
                        val flake = cryoSnowflakePath(h * 0.62f)
                        for ((x, turn) in listOf(w * 0.055f to 12f, w * 0.945f to 48f)) translate(x, h * 0.72f) { rotate(turn, Offset.Zero) { drawPath(flake, ink, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)) } }
                        //reflexo da luz de cima
                        drawRect(
                            Brush.verticalGradient(listOf(Color.White.copy(alpha = if (liquid) 0.22f else 0.06f), Color.Transparent), endY = 30.dp.toPx()),
                            size = Size(w, 30.dp.toPx())
                        )
                    }
                    if (!liquid) {
                        drawPath(rimPath, ice.copy(alpha = 0.10f), style = Stroke(rim * 6f))
                        drawPath(rimPath, ice.copy(alpha = 0.22f), style = Stroke(rim * 3f))
                    }
                    drawPath(
                        rimPath,
                        if (liquid) Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.92f), Color.White.copy(alpha = 0.24f), ice.copy(alpha = 0.60f)))
                        else Brush.linearGradient(listOf(ice, ice.copy(alpha = 0.55f), aurora)),
                        style = Stroke(rim)
                    )
                }
                //a fita de LED: gominhos iguais de ponta a ponta, no pé da barra
                val led = StripHeight.toPx(); val from = corner * 0.95f; val room = w - from * 2f
                val count = (room / 11.dp.toPx()).toInt().coerceIn(12, 90); val pitch = room / count
                val ledY = h - 7.dp.toPx(); val ledRadius = CornerRadius(led / 2f)
                val colors = List(count) { lerp(ice, aurora, it / (count - 1f)) }
                //neve caindo devagar dentro da barra
                val snow = List(16) { i -> floatArrayOf(((i * 0.618034f) % 1f), ((i * 0.381966f) % 1f), 0.7f + (i % 4) * 0.35f, if (i % 3 == 0) 2f else 1f) }
                onDrawBehind {
                    drawLayer(art)
                    val now = clock.value
                    clipPath(shell) {
                        for ((x, y0, r, v) in snow) {
                            val y = (y0 + now * v) % 1f
                            val sway = sin((now * v + x) * 2f * PI.toFloat()) * 5.dp.toPx()
                            drawCircle(Color.White.copy(alpha = 0.34f * sin(y * PI.toFloat())), r.dp.toPx(), Offset(w * x + sway, h * y))
                        }
                    }
                    val ip = intro()
                    //a onda de luz corre do núcleo para as pontas; na abertura ela acende a fita
                    val lit = IntroEase.transform(introStage(ip, 0.2f, 0.85f))
                    for (i in 0 until count) {
                        val far = abs(i - (count - 1) / 2f) / ((count - 1) / 2f)
                        if (far > lit) continue
                        val wave = 0.5f + 0.5f * cos((far * 1.6f - now * 2f) * 2f * PI.toFloat())
                        val at = Offset(from + i * pitch + pitch * 0.14f, ledY)
                        val c = lerp(colors[i], Color.White, 0.45f * wave)
                        val s = Size(pitch * 0.72f, led)
                        drawRoundRect(c.copy(alpha = 0.10f + 0.20f * wave), Offset(at.x - led * 0.6f, at.y - led * 0.8f), Size(s.width + led * 1.2f, led * 2.6f), CornerRadius(led * 1.3f))
                        drawRoundRect(c.copy(alpha = 0.38f + 0.62f * wave), at, s, ledRadius)
                    }
                    if (ip < 1f) {
                        //abertura: duas faixas de gelo saem do centro e varrem a barra até as pontas
                        val sc = introStage(ip, 0.16f, 0.82f)
                        if (sc > 0f && sc < 1f) clipPath(shell) {
                            val band = w * 0.10f
                            for (dir in intArrayOf(-1, 1)) {
                                val x = w / 2f + dir * sc * (w / 2f + band)
                                drawRect(
                                    Brush.horizontalGradient(
                                        listOf(Color.Transparent, ice.copy(alpha = 0.45f * (1f - sc)), Color.White.copy(alpha = 0.6f * (1f - sc)), Color.Transparent),
                                        startX = x - band, endX = x + band
                                    ),
                                    topLeft = Offset(x - band, 0f),
                                    size = Size(band * 2f, h)
                                )
                            }
                        }
                        val flash = introBell(ip, 0.48f, 0.9f)
                        if (flash > 0f) drawPath(rimPath, Color.White.copy(alpha = 0.55f * flash), style = Stroke(rim * 1.6f))
                    }
                    //brilho que corre pela borda
                    val sx = w * (now * 1.3f - 0.15f)
                    drawPath(
                        rimPath,
                        Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = if (liquid) 0.75f else 0.95f), Color.Transparent), startX = sx - w * 0.07f, endX = sx + w * 0.07f),
                        style = Stroke(rim * 1.25f)
                    )
                }
            }
    )
}

// ---------------- os trilhos de cima (marca, modo e páginas) ----------------
@Composable
private fun Brand() {
    Icon(painterResource(R.drawable.ic_cryo_snowflake), null, Modifier.size(12.dp), tint = CryoGlassColors.Ice)
    Text(
        text = "CRYOGENIC",
        style = MaterialTheme.typography.labelSmall.copy(
            brush = Brush.verticalGradient(listOf(Color.White, CryoGlassColors.Ice)),
            fontStyle = FontStyle.Italic, fontSize = 10.5.sp, lineHeight = 12.sp, letterSpacing = 0.6.sp
        ),
        fontWeight = FontWeight.Black, maxLines = 1, softWrap = false
    )
}

@Composable
private fun ModeTag(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic, fontSize = 10.5.sp, lineHeight = 12.sp, letterSpacing = 0.6.sp),
        fontWeight = FontWeight.Black, color = CryoGlassColors.Aurora, maxLines = 1, softWrap = false
    )
}

/** Riscos inclinados e uma linha fina até o fim do trilho; [flip] = começa da direita. */
@Composable
private fun Stripes(modifier: Modifier, flip: Boolean) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora
    Canvas(modifier.fillMaxHeight()) {
        val line = 2.dp.toPx(); val step = 5.dp.toPx(); val tall = size.height * 0.56f; val lean = 3.dp.toPx(); val mid = size.height / 2f
        fun x(v: Float) = if (flip) size.width - v else v
        val color = if (flip) aurora else ice
        for (i in 0 until 4) {
            val at = line + i * step
            if (at + lean > size.width) return@Canvas
            val lo = if (flip) at + lean else at; val hi = if (flip) at else at + lean
            drawLine(color.copy(alpha = 1f - i * 0.2f), Offset(x(lo), mid + tall / 2f), Offset(x(hi), mid - tall / 2f), line, StrokeCap.Round)
        }
        val start = line + 4 * step + 3.dp.toPx()
        if (start < size.width) drawLine(
            Brush.horizontalGradient(if (flip) listOf(Color.Transparent, color.copy(alpha = 0.55f)) else listOf(color.copy(alpha = 0.55f), Color.Transparent)),
            Offset(x(start), mid), Offset(x(size.width), mid), 1.dp.toPx(), StrokeCap.Round
        )
    }
}

// ---------------- o núcleo ----------------
/** O meio da barra: hora e bateria na crista, FPS dentro do anel, CPU e GPU dos lados, CryoMods e saída embaixo. */
@Composable
private fun DockCore(
    modifier: Modifier,
    exitLabel: String,
    onExit: () -> Unit,
    centerButton: XModeButton?,
    onOpenCenter: () -> Unit
) {
    val fps by rememberFps()
    val cpu by rememberUsagePercent(true) { CryoUsageMonitor.cpuPercent() }
    val gpu by rememberGpuReading(true)
    val playing = fps > 0
    Column(
        modifier = modifier.padding(top = 4.dp, bottom = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(modifier = Modifier.height(15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            if (playing) CrestText(rememberClockText()) else Icon(painterResource(R.drawable.ic_cryo_snowflake), null, Modifier.size(13.dp), tint = CryoGlassColors.Ice)
            Battery()
            Temperature()
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CoreMeter("CPU", cpu?.let { "$it%" } ?: "…", cpu, Modifier.weight(1f))
            CoreRing(cpu, gpu?.percent) {
                if (playing) {
                    Text(
                        text = "$fps",
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = if (fps > 999) 17.sp else 21.sp, lineHeight = 21.sp),
                        fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, softWrap = false
                    )
                    Text(
                        text = "FPS",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, lineHeight = 9.sp, letterSpacing = 1.sp),
                        fontWeight = FontWeight.Black, color = CryoGlassColors.Ice, maxLines = 1
                    )
                } else Text(
                    modifier = Modifier.padding(horizontal = 11.dp),
                    text = rememberClockText(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, softWrap = false,
                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 14.sp, stepSize = 0.5.sp)
                )
            }
            val now = gpu
            CoreMeter(
                label = if (now?.percent == null && now?.mhz != null) "GPU MHz" else "GPU",
                text = when {
                    now == null || now.pending -> "…"
                    now.percent != null -> "${now.percent}%"
                    now.mhz != null -> "${now.mhz}"
                    else -> "--"
                },
                percent = now?.percent, modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth().height(32.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (centerButton != null) CoreKey(centerButton.iconRes, centerButton.label, if (centerButton.active) KeyTone.ON else KeyTone.PLAIN, onOpenCenter)
            CoreKey(R.drawable.ic_close, exitLabel, KeyTone.EXIT, onExit)
        }
    }
}

/** de onde vem o FPS (as prévias trocam por um valor fixo) */
internal var dockFps: () -> Int = { org.lwjgl.glfw.CallbackBridge.getCurrentFps() }

/** FPS do jogo agora (0 = sem jogo na tela), lido uma vez por segundo. */
@Composable
private fun rememberFps(): State<Int> = produceState(0) {
    while (true) {
        value = withContext(Dispatchers.Default) { runCatching(dockFps).getOrDefault(0) }
        delay(1_000L)
    }
}

@Composable
private fun CrestText(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 14.sp),
    fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, softWrap = false
)

@Composable
private fun Battery() {
    val (battery, charging) = rememberBattery()
    if (battery < 0) return
    val color = when {
        charging -> Color(0xFF7CF5A8)
        battery <= 15 -> CryoDanger
        else -> CryoGlassColors.Ice
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        BatteryPill(battery, color)
        CrestText("$battery%")
    }
}

/** A temperatura do aparelho, com um termômetro que enche e esquenta de cor. */
@Composable
private fun Temperature() {
    val heat by rememberTemperature(true)
    val now = heat ?: return
    val hot = introStage(now, 38f, 45f); val color = lerp(CryoGlassColors.Ice, CryoDanger, hot)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Canvas(Modifier.size(width = 7.dp, height = 13.dp)) {
            val line = 1.dp.toPx(); val bulb = size.width / 2f; val tube = 1.9.dp.toPx(); val c = Offset(size.width / 2f, size.height - bulb)
            drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(c.x - tube, line / 2f), Size(tube * 2f, size.height - bulb * 1.4f), CornerRadius(tube), Stroke(line))
            drawCircle(Color.White.copy(alpha = 0.85f), bulb - line / 2f, c, style = Stroke(line))
            val top = line * 1.5f + (size.height - bulb * 2.4f) * (1f - ((now - 15f) / 35f).coerceIn(0f, 1f))
            drawCircle(color, bulb - line * 1.3f, c); drawLine(color, c, Offset(c.x, top + line), line * 1.7f, StrokeCap.Round)
        }
        CrestText("${now.roundToInt()}°")
    }
}

@Composable
private fun BatteryPill(level: Int, color: Color) {
    Canvas(Modifier.size(width = 23.dp, height = 11.dp)) {
        val body = Size(size.width - 3.dp.toPx(), size.height)
        val line = 1.1.dp.toPx()
        drawRoundRect(
            Color.White.copy(alpha = 0.85f), Offset(line / 2f, line / 2f), Size(body.width - line, body.height - line),
            CornerRadius(body.height * 0.36f), Stroke(line)
        )
        drawRoundRect(
            Color.White.copy(alpha = 0.85f), Offset(body.width + 0.8.dp.toPx(), size.height * 0.31f), Size(1.8.dp.toPx(), size.height * 0.38f),
            CornerRadius(1.dp.toPx())
        )
        val inset = 2.3.dp.toPx()
        val room = body.width - inset * 2f
        val h = body.height - inset * 2f
        drawRoundRect(color, Offset(inset, inset), Size((room * level / 100f).coerceIn(h * 0.5f, room), h), CornerRadius(h * 0.34f))
    }
}

private val Hot = Color(0xFFFF9A5A)

@Composable
private fun CoreMeter(label: String, text: String, percent: Int?, modifier: Modifier) {
    val hot = introStage((percent ?: 0) / 100f, 0.8f, 0.95f)
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 10.5.sp, letterSpacing = 0.6.sp),
            fontWeight = FontWeight.Black, color = CryoGlassColors.Aurora, maxLines = 1, softWrap = false
        )
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.5.sp, lineHeight = 17.sp),
            fontWeight = FontWeight.Black, color = lerp(Color.White, Hot, hot), maxLines = 1, softWrap = false
        )
    }
}

/** O anel do núcleo: gominhos de luz, a CPU subindo pela esquerda e a GPU pela direita, com um anel de gelo girando por dentro. */
@Composable
internal fun CoreRing(cpu: Int?, gpu: Int?, content: @Composable () -> Unit) {
    val left = animateFloatAsState((cpu ?: 0) / 100f, tween(700), label = "cpu")
    val right = animateFloatAsState((gpu ?: 0) / 100f, tween(700), label = "gpu")
    val turn = rememberInfiniteTransition(label = "core").animateFloat(0f, 360f, infiniteRepeatable(tween(14_000, easing = LinearEasing)), label = "turn")
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora
    val liquid = CryoLiquid.on
    Box(modifier = Modifier.size(70.dp), contentAlignment = Alignment.Center) {
        Spacer(Modifier.fillMaxSize().drawWithCache {
            val r = size.minDimension / 2f; val c = Offset(size.width / 2f, size.height / 2f)
            val tick = 4.dp.toPx(); val out = r - tick / 2f
            val glow = safeRadialGradient(0f to ice.copy(alpha = if (liquid) 0.34f else 0.28f), 1f to Color.Transparent, center = c, radius = r)
            val glass = if (liquid) Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), CryoGlassColors.Deep.copy(alpha = 0.55f)))
                else Brush.verticalGradient(listOf(CryoGlassColors.Navy, Color(0xFF020308)))
            val inner = r - 8.5.dp.toPx(); val dash = inner - 0.5.dp.toPx()
            onDrawBehind {
                drawCircle(glow, r, c)
                drawCircle(glass, inner, c)
                rotate(turn.value, c) {
                    for (i in 0 until 6) drawArc(
                        lerp(ice, Color.White, if (i % 2 == 0) 0.5f else 0f).copy(alpha = 0.75f), i * 60f, if (i % 2 == 0) 34f else 12f, false,
                        Offset(c.x - dash, c.y - dash), Size(dash * 2f, dash * 2f), style = Stroke(1.4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                val n = 11
                for (side in 0..1) {
                    val v = if (side == 0) left.value else right.value
                    val hot = introStage(v, 0.78f, 0.95f)
                    for (i in 0 until n) {
                        //de baixo para cima, deixando um respiro embaixo e em cima
                        val a = 22f + i * (138f / (n - 1))
                        val deg = if (side == 0) 90f + a else 90f - a
                        val f = ((v * n) - i).coerceIn(0f, 1f)
                        val on = lerp(lerp(ice, aurora, i / (n - 1f)), lerp(CryoDanger, Hot, i / (n - 1f)), hot)
                        val rad = deg * PI.toFloat() / 180f
                        val at = Offset(c.x + cos(rad) * out, c.y + sin(rad) * out)
                        if (f > 0f) drawCircle(on.copy(alpha = 0.28f * f), tick, at)
                        rotate(deg, at) {
                            drawRoundRect(lerp(Color.White.copy(alpha = 0.16f), on, f), Offset(at.x - tick * 0.5f, at.y - tick * 0.36f), Size(tick, tick * 0.72f), CornerRadius(tick * 0.36f))
                        }
                    }
                }
            }
        })
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

@Composable
private fun RowScope.CoreKey(iconRes: Int, label: String, tone: KeyTone, onClick: () -> Unit) {
    KeyCap(modifier = Modifier.weight(1f).fillMaxHeight(), tone = tone, onClick = onClick) { ink ->
        Icon(painterResource(iconRes), null, Modifier.size(15.dp), tint = ink)
        Spacer(Modifier.width(4.dp))
        Text(
            modifier = Modifier.weight(1f, fill = false),
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Black,
            color = ink,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 6.5.sp, maxFontSize = 11.5.sp, stepSize = 0.25.sp)
        )
    }
}

// ---------------- as teclas ----------------
internal enum class KeyTone { PLAIN, ON, EXIT, WARN }

/**
 * Uma tecla de teclado gamer: a base fica embaixo com a luz vazando, e a capa desce quando apertam. No Liquid Glass a capa é de
 * vidro (a luz de cima brilha nela); no neon ela é escura, com o contorno aceso.
 */
@Composable
private fun KeyCap(
    modifier: Modifier,
    tone: KeyTone,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable RowScope.(Color) -> Unit
) {
    val liquid = CryoLiquid.on
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val down = animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 60 else 170), label = "key")
    val fade = if (enabled) 1f else 0.38f
    val light = when (tone) { KeyTone.EXIT, KeyTone.WARN -> CryoDanger; else -> CryoGlassColors.Ice }
    val gradient = cryoGradient()
    val deep = CryoGlassColors.Deep; val navy = CryoGlassColors.Navy; val aurora = CryoGlassColors.Aurora
    Row(
        modifier = modifier
            .drawWithCache {
                val travel = KeyTravel.toPx(); val radius = CornerRadius(KeyCorner.toPx()); val cap = Size(size.width, size.height - travel); val line = 1.1.dp.toPx()
                val lit = tone == KeyTone.ON
                val base = when {
                    lit -> Brush.horizontalGradient(listOf(light.copy(alpha = 0.95f), aurora.copy(alpha = 0.95f)))
                    tone == KeyTone.EXIT -> Brush.verticalGradient(listOf(Color(0xFF5E0C22), Color(0xFF8E1534)))
                    liquid -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f * fade), light.copy(alpha = 0.42f * fade)))
                    else -> Brush.horizontalGradient(listOf(light.copy(alpha = 0.55f * fade), (if (tone == KeyTone.WARN) light else aurora).copy(alpha = 0.55f * fade)))
                }
                val top = when {
                    lit -> gradient
                    tone == KeyTone.EXIT -> Brush.verticalGradient(listOf(Color(0xFFF0557A), Color(0xFFB21C45)))
                    liquid -> Brush.verticalGradient(listOf(lerp(navy, Color.White, 0.42f).copy(alpha = 0.74f * fade), lerp(navy, Color.White, 0.12f).copy(alpha = 0.74f * fade)))
                    else -> Brush.verticalGradient(listOf(lerp(navy, light, 0.16f).copy(alpha = fade), lerp(deep, Color.Black, 0.35f).copy(alpha = fade)))
                }
                val edge = when {
                    lit || tone == KeyTone.EXIT -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.25f)))
                    liquid -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.85f * fade), Color.White.copy(alpha = 0.12f * fade)))
                    else -> Brush.verticalGradient(listOf(light.copy(alpha = 0.90f * fade), light.copy(alpha = 0.22f * fade)))
                }
                //brilho em volta da tecla ligada
                val halo = GlowRoom.toPx()
                onDrawBehind {
                    if (lit) for (k in 3 downTo 1) { val g = halo * k / 3f; drawRoundRect(light.copy(alpha = 0.13f), Offset(-g, -g), Size(size.width + 2 * g, size.height + 2 * g), CornerRadius(radius.x + g)) }
                    drawRoundRect(base, Offset(0f, travel), cap, radius)
                    val y = travel * 0.8f * down.value
                    translate(0f, y) {
                        //a capa tapa a base por inteiro: o vidro não pode mostrar a borda de baixo por dentro
                        if (liquid && !lit && tone != KeyTone.EXIT) drawRoundRect(deep.copy(alpha = 0.55f), Offset.Zero, cap, radius)
                        drawRoundRect(top, Offset.Zero, cap, radius)
                        if (down.value > 0f) drawRoundRect(light.copy(alpha = 0.35f * down.value), Offset.Zero, cap, radius)
                        drawRoundRect(edge, Offset(line / 2f, line / 2f), Size(cap.width - line, cap.height - line), CornerRadius(radius.x - line / 2f), style = Stroke(line))
                    }
                }
            }
            .clip(RoundedCornerShape(KeyCorner))
            .clickable(interactionSource = touch, indication = null, enabled = enabled, onClick = onClick)
            .graphicsLayer { translationY = KeyTravel.toPx() * 0.8f * down.value }
            .padding(start = 6.dp, end = 5.dp, bottom = KeyTravel),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        content(
            when (tone) {
                KeyTone.ON -> CryoGlassColors.Deep
                KeyTone.WARN -> lerp(CryoDanger, Color.White, 0.35f).copy(alpha = fade)
                else -> Color.White.copy(alpha = fade)
            }
        )
    }
}

@Composable
private fun DockKey(button: XModeButton, width: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tone = when { button.active -> KeyTone.ON; button.danger -> KeyTone.WARN; else -> KeyTone.PLAIN }
    val room = width - KeyIcon - 4.dp - 11.dp
    val size = rememberLabelSize(button.label, room)
    KeyCap(modifier = modifier.width(width).height(KeyHeight), tone = tone, enabled = button.enabled, onClick = onClick) { ink ->
        Icon(painterResource(button.iconRes), null, Modifier.size(KeyIcon), tint = if (tone == KeyTone.PLAIN) lerp(ink, CryoGlassColors.Ice, 0.45f).copy(alpha = ink.alpha) else ink)
        Spacer(Modifier.width(4.dp))
        Text(
            modifier = Modifier.weight(1f),
            text = button.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = size, lineHeight = size * 1.12f, letterSpacing = 0.sp),
            fontWeight = FontWeight.Bold,
            color = ink,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
private val KeyIcon = 20.dp

/** O maior tamanho em que nenhuma palavra do nome é cortada no meio e ele cabe em duas linhas. */
@Composable
private fun rememberLabelSize(label: String, room: Dp): TextUnit {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp, fontWeight = FontWeight.Bold)
    return remember(label, room, density, style) {
        val px = with(density) { room.toPx() }
        var size = 11.5f
        while (size > 7f) {
            val st = style.copy(fontSize = size.sp)
            val whole = label.split(' ').all { measurer.measure(it, st, softWrap = false, maxLines = 1).size.width <= px }
            if (whole && measurer.measure(label, st, constraints = Constraints(maxWidth = px.toInt().coerceAtLeast(1))).lineCount <= 2) break
            size -= 0.25f
        }
        size.sp
    }
}

/**
 * Asa de teclas: o trilho em cima ([head] e as páginas) e duas fileiras com quantas colunas couberem. O que não cabe vai para
 * outra página, trocada por arraste ou tocando nas bolinhas.
 */
@Composable
private fun DockWing(
    modifier: Modifier,
    buttons: List<XModeButton>,
    onOpen: (XModeButton) -> Unit,
    intro: () -> Float,
    left: Boolean,
    head: @Composable () -> Unit
) {
    BoxWithConstraints(modifier = modifier) {
        val columns = ((maxWidth + KeyGap) / 86.dp).toInt().coerceIn(1, 4)
        val cell = (maxWidth - KeyGap * (columns - 1)) / columns
        val pages = buttons.chunked(columns * 2)
        val pager = rememberPagerState(pageCount = { pages.size.coerceAtLeast(1) })
        val scope = rememberCoroutineScope()
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 7.dp, start = 4.dp, end = 4.dp).height(RailHeight).graphicsLayer { alpha = introStage(intro(), 0.4f, 0.75f) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (left) head()
                if (left) Stripes(Modifier.weight(1f), flip = false)
                if (pages.size > 1) PageDots(pages.size, pager.currentPage) { scope.launch { pager.animateScrollToPage(it) } }
                if (!left) Stripes(Modifier.weight(1f), flip = true)
                if (!left) head()
            }
            HorizontalPager(
                state = pager,
                //a tecla ligada brilha para fora dela: a página não pode cortar rente
                modifier = Modifier.align(Alignment.CenterHorizontally).requiredWidth(this@BoxWithConstraints.maxWidth + GlowRoom * 2).weight(1f),
                contentPadding = PaddingValues(horizontal = GlowRoom),
                pageSpacing = 16.dp,
                beyondViewportPageCount = 1,
                userScrollEnabled = pages.size > 1,
                key = { it }
            ) { page -> WingPage(pages.getOrElse(page) { emptyList() }, columns, cell, onOpen, intro, left) }
        }
    }
}

@Composable
private fun PageDots(count: Int, current: Int, go: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .clickable { go((current + 1) % count) }
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        repeat(count) { i ->
            val on = i == current
            val w by animateDpAsState(if (on) 18.dp else 6.dp, label = "dot")
            Box(
                Modifier
                    .size(width = w, height = 6.dp)
                    .clip(CircleShape)
                    .background(if (on) CryoGlassColors.Ice else Color.White.copy(alpha = 0.35f))
            )
        }
    }
}

/** Uma página: as teclas descem em colunas; se couberem numa fileira só, ficam no meio da altura. */
@Composable
private fun WingPage(
    buttons: List<XModeButton>,
    columns: Int,
    cell: Dp,
    onOpen: (XModeButton) -> Unit,
    intro: () -> Float,
    left: Boolean
) {
    val pop = with(LocalDensity.current) { 12.dp.toPx() }
    val single = buttons.size <= columns
    val stacks = if (single) buttons.map { listOf(it) } else buttons.chunked(2)
    Row(
        modifier = Modifier.fillMaxSize().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(KeyGap, if (left) Alignment.End else Alignment.Start)
    ) {
        stacks.forEachIndexed { col, stack ->
            //as teclas acendem do núcleo para as pontas
            val order = if (left) stacks.size - 1 - col else col
            Column(verticalArrangement = Arrangement.spacedBy(KeyGap), modifier = Modifier.padding(top = if (single) (KeyHeight + KeyGap) / 2 else 0.dp)) {
                stack.forEachIndexed { row, button ->
                    val start = 0.32f + order * 0.07f + row * 0.04f
                    DockKey(
                        modifier = Modifier.graphicsLayer {
                            val ip = intro()
                            val t = introStage(ip, start, start + 0.3f)
                            alpha = introStage(ip, start, start + 0.16f)
                            val grow = 0.5f + 0.5f * IntroEase.transform(t)
                            scaleX = grow
                            scaleY = grow
                            translationY = (1f - backOut(t, 2.2f)) * pop
                        },
                        button = button,
                        width = cell,
                        onClick = { onOpen(button) }
                    )
                }
            }
        }
    }
}
