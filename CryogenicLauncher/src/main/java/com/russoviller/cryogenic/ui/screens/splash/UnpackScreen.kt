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

package com.russoviller.cryogenic.ui.screens.splash

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.components.InstallableItem
import com.russoviller.cryogenic.components.jre.Jre
import com.russoviller.cryogenic.ui.base.BaseScreen
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.safeRadialGradient
import com.russoviller.cryogenic.ui.screens.game.BootFont
import com.russoviller.cryogenic.ui.screens.game.BootText
import com.russoviller.cryogenic.ui.screens.game.glass
import com.russoviller.cryogenic.ui.screens.game.overshoot
import com.russoviller.cryogenic.ui.screens.game.smooth
import com.russoviller.cryogenic.viewmodel.SplashBackStackViewModel
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/*
 * A instalação (primeira abertura e quando algo muda numa atualização): um reservatório redondo enche com o total e cada Java tem o
 * tanque dele, que enche com o que já foi extraído de verdade. As peças pequenas acendem embaixo.
 */

/** Peso de cada item no total: os Java são quase tudo o que se instala. */
private fun weightOf(item: InstallableItem) = when { javaOf(item) != null -> 10f; item.name.startsWith("LWJGL") -> 3f; else -> 0.4f }
private fun javaOf(item: InstallableItem): Jre? = Jre.entries.firstOrNull { it.jreName == item.name }
private fun minecraftOf(jre: Jre) = when (jre) { Jre.JRE_8 -> "\u2264 1.16"; Jre.JRE_17 -> "1.17+"; Jre.JRE_21 -> "1.20.5+"; Jre.JRE_25 -> "26.1+" }

/** O andamento suavizado: o progresso de verdade chega em saltos, e o líquido sobe macio. */
@Stable
internal class SetupState(private val items: List<InstallableItem>) {
    val level = List(items.size) { mutableFloatStateOf(0f) }
    var total by mutableFloatStateOf(0f)
    var time by mutableFloatStateOf(0f)
    private var first = true

    private fun goal(i: Int): Float { val it = items[i]; return when (it.state.value) { InstallableItem.State.FINISHED, InstallableItem.State.NOT_EXISTS -> 1f; InstallableItem.State.RUNNING -> it.task.progress.value.coerceIn(0f, 1f); else -> 0f } }
    fun step(dt: Float) {
        time += dt; var sum = 0f; var all = 0f
        for (i in items.indices) {
            val g = goal(i); val v = level[i]; val now = v.floatValue
            val next = if (first) g else now + (g - now) * (1f - exp(-dt * (if (g < now) 12f else if (g >= 1f) 10f else 5f))); val shown = if (kotlin.math.abs(g - next) < 0.0015f) g else next
            if (shown != now) v.floatValue = shown
            val w = weightOf(items[i]); sum += shown * w; all += w
        }
        total = if (all <= 0f) 1f else (sum / all).coerceIn(0f, 1f); first = false
    }
}

@Composable
fun UnpackScreen(
    items: List<InstallableItem>,
    screenViewModel: SplashBackStackViewModel,
    onAgreeClick: () -> Unit = {}
) {
    BaseScreen(
        screenKey = SplashOperation.Unpacking,
        currentKey = screenViewModel.splashScreen.currentKey
    ) { SetupExperience(items, onAgreeClick) }
}

/** A tela em si, sem depender do ViewModel. */
@Composable
internal fun SetupExperience(items: List<InstallableItem>, onInstall: () -> Unit) {
    val stage = LocalEntrance.current; val setup = remember(items) { SetupState(items) }
    LaunchedEffect(setup) {
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now -> val dt = ((now - last) / 1e9f).coerceIn(0f, 0.05f); last = now; setup.step(dt) }
    }
    val states = items.map { it.state.collectAsStateWithLifecycle().value }
    var asked by remember { mutableStateOf(false) }
    val relevant = states.filter { it != InstallableItem.State.NOT_EXISTS }; val done = relevant.count { it == InstallableItem.State.FINISHED }
    val ready = relevant.isNotEmpty() && done == relevant.size; val running = asked && !ready
    LaunchedEffect(running, ready) { stage.brightness = 0.75f; stage.aim = Offset(-0.318f, -0.125f); stage.cruise = if (running) 0.16f else 0.06f; if (ready) stage.burst() }

    EntranceFrame {
        Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Reactor(setup, stage, items, states, done, relevant.size, asked, ready, Modifier.width(272.dp).fillMaxHeight()) { asked = true; stage.rush(0.9f); onInstall() }
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val java = items.indices.filter { javaOf(items[it]) != null }.sortedBy { javaOf(items[it])!!.majorVersion }; val parts = items.indices.filter { javaOf(items[it]) == null }
                Header(Modifier.emerge(setup, 1))
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    java.forEachIndexed { n, i -> Tank(setup, i, javaOf(items[i])!!, states[i], Modifier.weight(1f).fillMaxHeight().emerge(setup, 2 + n)) }
                }
                Parts(setup, items, states, parts, Modifier.fillMaxWidth().emerge(setup, 6))
            }
        }
    }
}

/** sai do fundo do túnel, uma peça depois da outra */
private fun Modifier.emerge(s: SetupState, order: Int): Modifier = graphicsLayer {
    val a = 0.10f + order * 0.075f; val u = overshoot(s.time, a, a + 0.55f, 1.15f); alpha = smooth(s.time, a, a + 0.30f); val k = 0.62f + 0.38f * u; scaleX = k; scaleY = k; translationY = 18.dp.toPx() * (1f - u)
}

@Composable
private fun Header(modifier: Modifier) {
    val ice = CryoGlassColors.Ice
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BootText("CRYO CORE // SETUP", 10.sp, ice, strong = false, spacing = 2.5.sp)
        Spacer(Modifier.weight(1f).height(2.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(ice.copy(alpha = 0.7f), Color.Transparent))))
        BootText(stringResource(R.string.cryo_unpack_subtitle), 17.sp, Color.White, italic = true, fit = 11.sp, brush = Brush.verticalGradient(listOf(Color.White, lerp(Color.White, ice, 0.5f))))
    }
}

// ---------------- reservatório do total ----------------

@Composable
private fun Reactor(setup: SetupState, stage: EntranceState, items: List<InstallableItem>, states: List<InstallableItem.State>, done: Int, count: Int, asked: Boolean, ready: Boolean, modifier: Modifier, onInstall: () -> Unit) {
    val ice0 = CryoGlassColors.Ice; val aurora0 = CryoGlassColors.Aurora; val deep = CryoGlassColors.Deep; val tone by animateFloatAsState(if (ready) 1f else 0f, tween(450), label = "tone"); val go = animateFloatAsState(if (asked) 1f else 0f, tween(500), label = "go")
    val ice = lerp(ice0, DoneGreen, tone); val aurora = lerp(aurora0, Color(0xFFD7FFE6), tone)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth().emerge(setup, 0), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { reservoir(setup, go.value, ice, aurora, deep) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val pct by remember(setup) { derivedStateOf { (setup.total * 100f + 0.001f).toInt().coerceIn(0, 100) } }
                Row(verticalAlignment = Alignment.Bottom) { BootText("${if (ready) 100 else pct}", 56.sp, Color.White, Modifier.shade(), italic = true); BootText("%", 22.sp, Color.White.copy(alpha = 0.85f), Modifier.padding(start = 2.dp, bottom = 9.dp), italic = true) }
            }
            Row(Modifier.align(Alignment.BottomCenter).offset(y = 2.dp).clip(CircleShape).drawWithCache {
                val sw = 1.6.dp.toPx(); onDrawBehind { drawRect(Color(0xF0060912)); drawRoundRect(ice, Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), CornerRadius(size.height / 2f), style = Stroke(sw)) }
            }.padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BootText("$done", 16.sp, Color.White); BootText("/ $count", 12.sp, ice)
            }
        }
        //antes: o que é e o botão. depois: o que está sendo feito agora
        val now = items.indices.filter { states[it] == InstallableItem.State.RUNNING }.maxByOrNull { weightOf(items[it]) }
        Text(
            when { ready -> stringResource(R.string.cryo_unpack_state_done); asked && now != null -> items[now].summary ?: items[now].name; asked -> stringResource(R.string.splash_screen_installing).substringBefore('\n'); else -> stringResource(R.string.splash_screen_unpack_desc) },
            Modifier.fillMaxWidth().height(if (asked) 28.dp else 64.dp).emerge(setup, 3),
            style = TextStyle(fontFamily = BootFont, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, lineHeight = 1.22.em, color = Color.White.copy(alpha = 0.76f), textAlign = TextAlign.Center), maxLines = if (asked) 2 else 5, overflow = TextOverflow.Ellipsis, autoSize = TextAutoSize.StepBased(7.5.sp, 10.5.sp, 0.25.sp)
        )
        if (!asked) EntranceButton(stage, stringResource(R.string.splash_screen_agree).uppercase(), R.drawable.ic_download_2_filled, true, true, onInstall, Modifier.fillMaxWidth().height(48.dp).emerge(setup, 5), iconFirst = true)
        else Box(Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).drawBehind {
            val h = size.height; val sw = 1.5.dp.toPx(); drawRect(Color(0xC0060912)); val w = size.width * setup.total
            drawRect(Brush.horizontalGradient(listOf(ice.copy(alpha = 0.55f), aurora.copy(alpha = 0.75f)), 0f, size.width), size = Size(w, h))
            val x = ((setup.time * 0.6f) % 1.5f - 0.25f) * size.width; if (!ready) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.32f), Color.Transparent), x - h, x + h), Offset(x - h, 0f), Size(h * 2f, h))
            drawRoundRect(ice.copy(alpha = 0.85f), Offset(sw / 2f, sw / 2f), Size(size.width - sw, h - sw), CornerRadius(h / 2f), style = Stroke(sw))
        }, contentAlignment = Alignment.Center) {
            Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ready) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), tint = Color.White)
                BootText(if (ready) stringResource(R.string.cryo_unpack_state_done) else now?.let { items[it].name } ?: stringResource(R.string.cryo_unpack_state_running), 15.sp, Color.White, spacing = 0.5.sp, fit = 10.sp)
            }
        }
    }
}

/** bola de vidro que enche com o líquido, com LED e mostrador em volta */
private fun DrawScope.reservoir(s: SetupState, go: Float, ice: Color, aurora: Color, deep: Color) {
    val r = size.minDimension / 2f * 0.98f; val c = center; val t = s.time; if (r < 4f) return
    drawCircle(safeRadialGradient(0f to ice.copy(alpha = 0.34f), 0.7f to ice.copy(alpha = 0.10f), 1f to Color.Transparent, center = c, radius = r * 1.25f), r * 1.25f, c, alpha = 0.7f + 0.2f * sin(t * 2f) + 0.1f * go)
    val g = r * 0.745f; drawCircle(safeRadialGradient(0f to lerp(deep, ice, 0.10f), 1f to Color(0xFF04070F), center = c, radius = g), g, c)
    val glass = Path().apply { addOval(Rect(c, g)) }
    clipPath(glass) { liquid(Rect(c.x - g, c.y - g, c.x + g, c.y + g), s.total.coerceIn(0.03f, 1.06f), t, ice, aurora, 0.35f + 0.65f * go, 14) }
    drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), c.y - g, c.y), g * 0.97f, c); drawArc(Color.White.copy(alpha = 0.55f), 205f, 42f, false, Offset(c.x - g * 0.88f, c.y - g * 0.88f), Size(g * 1.76f, g * 1.76f), style = Stroke(r * 0.018f, cap = StrokeCap.Round))
    drawCircle(ice.copy(alpha = 0.45f), g, c, style = Stroke(r * 0.010f)); drawCircle(Color(0xFF0A1120), r * 0.80f, c, style = Stroke(r * 0.055f))
    //cometas: correm mais depois que a instalação começa
    val spin = t * (70f + 190f * go)
    for (k in 0..1) { val a0 = spin * (if (k == 0) 1f else -0.6f) + k * 180f; val col = if (k == 0) ice else aurora; val rr = r * 0.80f
        for (q in 0 until 10) { val f = q / 10f; drawArc(lerp(col, Color.White, f * f).copy(alpha = f * f), a0 + q * 7f, 7.6f, false, Offset(c.x - rr, c.y - rr), Size(rr * 2f, rr * 2f), style = Stroke(r * 0.026f, cap = StrokeCap.Round)) } }
    val n = 60; val lit = s.total * n; val chase = ((t * 0.42f) % 1f) * (n + 14) - 7
    for (i in 0 until n) {
        val f = i / (n - 1f); val deg = 118f + 304f * f; val on = (lit - i).coerceIn(0f, 1f); val near = (1f - kotlin.math.abs(i - chase) / 6f).coerceAtLeast(0f) * go; val col = lerp(ice, aurora, f)
        if (on > 0f) drawLine(col.copy(alpha = 0.25f * on), polar(c, r * 0.90f, deg), polar(c, r * 0.985f, deg), r * 0.042f, StrokeCap.Round)
        drawLine(if (on > 0f) lerp(col, Color.White, 0.15f + 0.6f * near) else Color.White.copy(alpha = 0.15f + 0.35f * near), polar(c, r * (if (i % 10 == 0) 0.885f else 0.905f), deg), polar(c, r * (0.97f + 0.02f * near), deg), r * 0.018f, StrokeCap.Round)
    }
}

/** o líquido gelado: duas ondas, bolhas subindo e a luz na superfície */
private fun DrawScope.liquid(box: Rect, level: Float, t: Float, ice: Color, aurora: Color, move: Float, bubbles: Int) {
    val h = box.height; val w = box.width; val top = box.bottom - h * level; val amp = h * 0.022f * (0.35f + 0.65f * move) * (if (level > 0.985f) 0f else 1f)
    fun wave(p: Path, phase: Float, k: Float) { p.moveTo(box.left, box.bottom); for (i in 0..24) { val u = i / 24f; p.lineTo(box.left + w * u, top + amp * k * (sin(u * 7.2f + t * 2.6f + phase) + 0.5f * sin(u * 13f - t * 1.9f + phase))) }; p.lineTo(box.right, box.bottom); p.close() }
    drawPath(Path().apply { wave(this, 1.9f, 1.5f) }, lerp(ice, aurora, 0.5f).copy(alpha = 0.38f))
    drawPath(Path().apply { wave(this, 0f, 1f) }, Brush.verticalGradient(listOf(lerp(aurora, Color.White, 0.10f).copy(alpha = 0.92f), lerp(ice, Color.Black, 0.18f).copy(alpha = 0.88f), lerp(ice, Color.Black, 0.70f).copy(alpha = 0.95f)), top, box.bottom + h * 0.05f))
    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.Transparent), top, top + h * 0.07f), Offset(box.left, top), Size(w, h * 0.07f))
    for (i in 0 until bubbles) {
        val seed = (i * 0.61803f) % 1f; val u = (t * (0.16f + 0.07f * (i % 4)) * (0.4f + 0.6f * move) + seed) % 1f; val y = box.bottom - (box.bottom - top) * u; val x = box.left + w * (0.12f + 0.76f * ((i * 0.7548f) % 1f)) + sin(t * 2f + i) * w * 0.015f; val a = sin(u * PI.toFloat()) * (0.35f + 0.65f * move)
        drawCircle(Color.White.copy(alpha = 0.55f * a), w * (0.007f + 0.005f * (i % 3)), Offset(x, y)); drawCircle(Color.White.copy(alpha = 0.14f * a), w * (0.018f + 0.010f * (i % 3)), Offset(x, y))
    }
}

/** sombra macia atrás do texto: ele continua legível quando o líquido passa por trás */
private fun Modifier.shade(): Modifier = graphicsLayer { clip = false }.drawWithCache {
    val r = maxOf(size.width, size.height) * 0.78f; val c = Offset(size.width / 2f, size.height / 2f); val g = safeRadialGradient(0f to Color(0x8A04070F), 0.55f to Color(0x4204070F), 1f to Color.Transparent, center = c, radius = r)
    onDrawBehind { drawCircle(g, r, c) }
}

// ---------------- tanques dos Java ----------------

@Composable
private fun toneOf(state: InstallableItem.State): Pair<Color, String> = when (state) {
    InstallableItem.State.NOT_STARTED -> CryoGlassColors.Ice to stringResource(R.string.cryo_unpack_state_new)
    InstallableItem.State.PENDING -> UpdateAmber to stringResource(R.string.cryo_unpack_state_update)
    InstallableItem.State.RUNNING -> CryoGlassColors.Ice to stringResource(R.string.cryo_unpack_state_running)
    InstallableItem.State.FINISHED -> DoneGreen to stringResource(R.string.cryo_unpack_state_done)
    InstallableItem.State.NOT_EXISTS -> Color.White.copy(alpha = 0.4f) to stringResource(R.string.cryo_unpack_state_missing)
}

@Composable
private fun Tank(setup: SetupState, index: Int, jre: Jre, state: InstallableItem.State, modifier: Modifier) {
    val (tone, label) = toneOf(state); val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val deep = CryoGlassColors.Deep; val level = setup.level[index]
    val finished = animateFloatAsState(if (state == InstallableItem.State.FINISHED) 1f else 0f, tween(500), label = "ok"); val moving = animateFloatAsState(if (state == InstallableItem.State.RUNNING) 1f else 0f, tween(400), label = "move")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height; val rr = CornerRadius(30.dp.toPx()); val sw = 1.6.dp.toPx(); val t = setup.time + index * 1.7f; val ok = finished.value; val mv = moving.value; val a = lerp(ice, DoneGreen, ok); val b = lerp(aurora, Color(0xFFA9FBC6), ok)
                val shell = Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, rr)) }
                if (mv > 0.01f) drawRoundRect(tone.copy(alpha = 0.16f * mv * (0.8f + 0.2f * sin(t * 4f))), Offset(-4.dp.toPx(), -4.dp.toPx()), Size(w + 8.dp.toPx(), h + 8.dp.toPx()), CornerRadius(34.dp.toPx()), style = Stroke(8.dp.toPx()))
                clipPath(shell) {
                    drawRect(Brush.verticalGradient(listOf(lerp(deep, ice, 0.10f).copy(alpha = 0.92f), Color(0xF004070F))))
                    val v = level.floatValue; if (v > 0.002f) liquid(Rect(0f, 0f, w, h), 0.02f + v * 1.02f, t, a, b, 0.15f + 0.85f * mv, 9)
                    //reflexos do vidro
                    drawRect(Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent), 0f, w * 0.30f), size = Size(w * 0.30f, h)); drawRoundRect(Color.White.copy(alpha = 0.40f), Offset(w * 0.09f, h * 0.14f), Size(w * 0.030f, h * 0.30f), CornerRadius(w * 0.02f))
                }
                //marcas de nível
                for (i in 1..4) { val y = h * (0.12f + 0.152f * i); drawLine(Color.White.copy(alpha = 0.30f), Offset(w - 10.dp.toPx(), y), Offset(w - (if (i % 2 == 0) 20 else 16).dp.toPx(), y), 1.5.dp.toPx(), StrokeCap.Round) }
                drawRoundRect(Brush.verticalGradient(listOf(lerp(tone, Color.White, 0.4f), tone.copy(alpha = 0.55f), lerp(tone, aurora, 0.5f))), Offset(sw / 2f, sw / 2f), Size(w - sw, h - sw), rr, alpha = 0.55f + 0.45f * maxOf(mv, ok), style = Stroke(sw))
            }
            Column(Modifier.shade(), horizontalAlignment = Alignment.CenterHorizontally) {
                BootText("JAVA", 11.sp, Color.White.copy(alpha = 0.88f), spacing = 3.sp)
                BootText("${jre.majorVersion}", 40.sp, Color.White, italic = true)
                Box(Modifier.clip(CircleShape).background(Color(0xB0060912)).padding(horizontal = 9.dp, vertical = 2.5.dp)) { BootText(minecraftOf(jre), 10.sp, Color.White) }
            }
            val pct by remember(level) { derivedStateOf { (level.floatValue * 100f + 0.001f).toInt().coerceIn(0, 100) } }
            if (state == InstallableItem.State.RUNNING) BootText("$pct%", 13.sp, Color.White, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
            if (state == InstallableItem.State.FINISHED) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).size(24.dp).graphicsLayer { val k = overshoot(finished.value, 0f, 1f); scaleX = k; scaleY = k }.clip(CircleShape).background(DoneGreen), contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp), tint = CryoGlassColors.Deep) }
        }
        BootText(label, 9.5.sp, tone, spacing = 1.2.sp, fit = 6.5.sp)
    }
}

// ---------------- peças pequenas ----------------

@Composable
private fun Parts(setup: SetupState, items: List<InstallableItem>, states: List<InstallableItem.State>, which: List<Int>, modifier: Modifier) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val deep = CryoGlassColors.Deep; val columns = 4
    Box(modifier) {
        Spacer(Modifier.matchParentSize().glass(24.dp, ice, aurora, deep)); Spacer(Modifier.matchParentSize().drawBehind { val sw = 1.2.dp.toPx(); drawRoundRect(Brush.linearGradient(listOf(ice.copy(alpha = 0.55f), Color.White.copy(alpha = 0.10f), aurora.copy(alpha = 0.55f)), Offset.Zero, Offset(size.width, size.height)), Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), CornerRadius(24.dp.toPx()), style = Stroke(sw)) })
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            which.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { i -> Part(setup, i, items[i].name, states[i], Modifier.weight(1f)) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun Part(setup: SetupState, index: Int, name: String, state: InstallableItem.State, modifier: Modifier) {
    val (tone, _) = toneOf(state); val on = animateFloatAsState(if (state == InstallableItem.State.FINISHED) 1f else 0f, tween(420), label = "on"); val level = setup.level[index]
    Row(modifier.height(30.dp).clip(CircleShape).drawBehind {
        drawRect(Color.White.copy(alpha = 0.06f)); val v = level.floatValue; if (v > 0f) drawRect(Brush.horizontalGradient(listOf(tone.copy(alpha = 0.34f), tone.copy(alpha = 0.10f)), 0f, size.width), size = Size(size.width * v, size.height))
        val sw = 1.2.dp.toPx(); drawRoundRect(tone.copy(alpha = 0.35f + 0.35f * on.value), Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), CornerRadius(size.height / 2f), style = Stroke(sw))
    }.padding(start = 6.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f; val v = on.value; drawCircle(tone.copy(alpha = 0.20f), r); if (v > 0f) drawCircle(DoneGreen, r * overshoot(v, 0f, 1f))
                if (state == InstallableItem.State.RUNNING) drawArc(Color.White, setup.time * 320f, 110f, false, Offset(1.5.dp.toPx(), 1.5.dp.toPx()), Size(size.width - 3.dp.toPx(), size.height - 3.dp.toPx()), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round)) else if (v < 1f) drawCircle(tone, r * 0.36f, alpha = 1f - v)
            }
            if (state == InstallableItem.State.FINISHED) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(13.dp).graphicsLayer { alpha = on.value }, tint = CryoGlassColors.Deep)
        }
        BootText(name, 10.sp, Color.White, Modifier.weight(1f), fit = 6.sp)
    }
}
