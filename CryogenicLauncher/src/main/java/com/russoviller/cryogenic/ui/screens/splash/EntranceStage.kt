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

package com.russoviller.cryogenic.ui.screens.splash

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.CryoLogo
import com.russoviller.cryogenic.ui.components.safeRadialGradient
import com.russoviller.cryogenic.ui.screens.game.BootFont
import com.russoviller.cryogenic.ui.screens.game.BootText
import com.russoviller.cryogenic.ui.screens.game.overshoot
import com.russoviller.cryogenic.ui.screens.game.smooth
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/*
 * O palco da entrada do Launcher: um túnel de anéis de gelo que fica atrás de tudo, da abertura até a instalação. Ele é um só para
 * todas as telas, então nada corta de uma para a outra: entre elas a câmera só acelera para dentro do túnel.
 *
 * O que se mexe lê o relógio na hora de desenhar; nada é recomposto a cada quadro.
 */

internal val DoneGreen = Color(0xFF7CF5A8)
internal val UpdateAmber = Color(0xFFFFC46B)
internal const val RAD = PI.toFloat() / 180f
internal fun polar(c: Offset, r: Float, deg: Float) = Offset(c.x + cos(deg * RAD) * r, c.y + sin(deg * RAD) * r)

@Stable
internal class EntranceState {
    /** segundos desde que o app abriu */
    var time by mutableFloatStateOf(0f)
    /** quanto a câmera já andou dentro do túnel, e a velocidade dela (1 = no máximo) */
    var travel by mutableFloatStateOf(0f)
    var speed by mutableFloatStateOf(0.07f)
    /** quanto o túnel está aceso */
    var light by mutableFloatStateOf(0f)
    /** segundos desde o último clarão */
    var flash by mutableFloatStateOf(9f)
    /** o que as telas pedem */
    var cruise = 0.07f
    var brightness = 1f
    /** para onde o túnel aponta, em fração da tela a partir do meio: a peça principal de cada tela fica no fundo dele */
    var focus by mutableStateOf(Offset.Zero)
    var aim = Offset.Zero
    private var boost = 0f

    /** Acelera de uma vez e volta sozinha para a velocidade de antes. */
    fun rush(power: Float = 1f) { boost = maxOf(boost, power) }
    /** Congela tudo no lugar, com um clarão. */
    fun freeze() { boost = 0f; speed = 0.01f; flash = 0f }
    fun burst() { flash = 0f }

    fun step(dt: Float) {
        time += dt; flash += dt
        boost *= exp(-dt * 1.9f)
        speed += (maxOf(cruise, boost) - speed) * (1f - exp(-dt * 6f))
        travel += speed * dt * 2.4f
        light += (brightness - light) * (1f - exp(-dt * 3.2f))
        val d = aim - focus; if (d.getDistanceSquared() > 1e-8f) focus += d * (1f - exp(-dt * 3.4f))
    }
}

internal val LocalEntrance = staticCompositionLocalOf { EntranceState() }

@Composable
internal fun rememberEntrance(): EntranceState {
    val s = remember { EntranceState() }
    LaunchedEffect(s) {
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now -> val dt = ((now - last) / 1e9f).coerceIn(0f, 0.05f); last = now; s.step(dt) }
    }
    return s
}

/** Mesma composição em qualquer tela deitada: o que muda é o tamanho. */
@Composable
internal fun EntranceFrame(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val base = LocalDensity.current; val k = min(maxHeight / 404.dp, maxWidth / 820.dp).coerceIn(0.55f, 1.7f)
        CompositionLocalProvider(LocalDensity provides Density(base.density * k, min(base.fontScale, 1.05f))) { Box(Modifier.fillMaxSize(), content = content) }
    }
}

@Composable
internal fun EntranceStage(state: EntranceState, modifier: Modifier = Modifier) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val deep = CryoGlassColors.Deep; val navy = CryoGlassColors.Navy
    Box(modifier) {
        Spacer(Modifier.fillMaxSize().drawWithCache {
            val c = Offset(size.width / 2f, size.height / 2f); val r = size.maxDimension * 0.62f
            val base = safeRadialGradient(0f to lerp(navy, ice, 0.10f), 0.35f to lerp(deep, navy, 0.55f), 1f to lerp(deep, Color.Black, 0.62f), center = c, radius = r)
            onDrawBehind { drawRect(base) }
        })
        //a luz no fim do túnel
        Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = (state.light * (0.62f + 0.10f * sin(state.time * 1.3f) + 0.5f * state.speed)).coerceIn(0f, 1f); translationX = state.focus.x * size.width; translationY = state.focus.y * size.height; clip = false; compositingStrategy = CompositingStrategy.ModulateAlpha }.drawWithCache {
            val c = Offset(size.width / 2f, size.height / 2f); val h = size.height
            val glow = safeRadialGradient(0f to ice.copy(alpha = 0.50f), 0.30f to ice.copy(alpha = 0.20f), 0.62f to aurora.copy(alpha = 0.07f), 1f to Color.Transparent, center = c, radius = h * 0.86f)
            onDrawBehind { drawCircle(glow, h * 0.86f, c) }
        })
        Spacer(Modifier.fillMaxSize().drawWithCache {
            val w = size.width; val h = size.height; val c0 = Offset(w / 2f, h / 2f); val far = kotlin.math.hypot(w, h) / 2f
            //dois cometas de luz em cada anel; o desenho do anel é sempre o mesmo, só muda de tamanho e de ângulo
            val led = Brush.sweepGradient(0f to Color.Transparent, 0.16f to ice.copy(alpha = 0.35f), 0.30f to ice, 0.345f to lerp(ice, Color.White, 0.55f), 0.352f to Color.Transparent, 0.52f to Color.Transparent, 0.70f to aurora.copy(alpha = 0.35f), 0.82f to aurora, 0.865f to lerp(aurora, Color.White, 0.55f), 0.872f to Color.Transparent, 1f to Color.Transparent, center = c0)
            val edge = safeRadialGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.72f), center = c0, radius = far)
            onDrawBehind {
                val t = state.time; val on = state.light; val sp = state.speed
                //o ponto de fuga passeia de leve, como uma câmera na mão
                val aim = Offset(state.focus.x * w, state.focus.y * h); val sway = Offset(sin(t * 0.37f) * h * 0.020f, cos(t * 0.29f) * h * 0.016f)
                for (i in RINGS - 1 downTo 0) {
                    val z = ((i - state.travel * 1.0f) % RINGS + RINGS) % RINGS / RINGS; val near = (1f - z)
                    val r = far * 1.18f * (0.055f / (0.045f + z * 0.95f)).pow(0.92f); if (r > far * 1.7f || r < 3f) continue
                    val a = smooth(near, 0.02f, 0.45f) * (1f - 0.55f * smooth(near, 0.72f, 0.92f)) * (1f - smooth(near, 0.90f, 1f)) * on; if (a <= 0.01f) continue
                    val seed = (((i - kotlin.math.floor(state.travel).toInt()) % RINGS) + RINGS) % RINGS; val dir = if (i % 2 == 0) 1f else -1f
                    val th = (h * 0.0045f + r * 0.012f).coerceAtMost(h * 0.030f); val move = aim + sway * z
                    rotate(i * 73f + dir * t * (14f + 7f * (i % 3)) + seed * 19f, c0 + move) {
                        translateBy(move) {
                            drawCircle(ice.copy(alpha = 0.08f * a), r, c0, style = Stroke(th * 0.7f))
                            drawCircle(led, r, c0, 0.13f * a, Stroke(th * 4.6f)); drawCircle(led, r, c0, 0.80f * a, Stroke(th))
                        }
                    }
                }
                //neve vindo de encontro à câmera: um pontinho devagar, um risco quando acelera
                for (i in 0 until SNOW) {
                    val seed = (i * 0.61803f) % 1f; val z = 1f - ((state.travel * (0.10f + 0.05f * (i % 4)) + t * 0.018f + seed) % 1f); val ang = i * 137.508f + 6f * sin(t * 0.3f + i)
                    val spread = 0.10f + 0.95f * ((i * 0.7548f) % 1f); val rad = far * spread * 0.16f / (0.06f + z); if (rad > far * 1.15f) continue
                    val a = on * smooth(1f - z, 0f, 0.30f) * (0.35f + 0.55f * ((i * 0.37f) % 1f)); val p = polar(c0 + aim + sway * z, rad, ang)
                    val col = if (i % 5 == 0) aurora else if (i % 2 == 0) ice else Color.White; val size = h * (0.0016f + 0.0030f * (1f - z) * (1f + (i % 3) * 0.4f))
                    if (sp > 0.16f) { val q = polar(c0 + aim + sway * z, rad - (rad * 0.42f + h * 0.02f) * (sp - 0.10f).coerceAtMost(1f), ang); drawLine(col.copy(alpha = a * 0.75f), q, p, size * 1.25f, StrokeCap.Round) }
                    else { drawCircle(col.copy(alpha = a * 0.18f), size * 3.2f, p); drawCircle(col.copy(alpha = a), size, p) }
                }
                drawRect(edge)
                val f = state.flash
                if (f < 0.9f) {
                    val k = (1f - f / 0.9f).pow(2.2f); val u = 1f - (1f - f / 0.9f).pow(3)
                    drawRect(safeRadialGradient(0f to Color.White.copy(alpha = 0.90f * k), 0.45f to ice.copy(alpha = 0.55f * k), 1f to ice.copy(alpha = 0.10f * k), center = c0 + aim, radius = far), blendMode = BlendMode.Plus)
                    drawCircle(Color.White.copy(alpha = 0.75f * k), far * 1.1f * u, c0 + aim, style = Stroke(h * 0.035f * (1f - u) + 1f))
                }
            }
        })
        EntranceFrame { EntranceNotice(Modifier.align(Alignment.BottomCenter)) }
    }
}

/**
 * De onde o Launcher veio e o que ele tem de próprio, no rodapé de todas as telas da entrada. A primeira parte é a identificação que os
 * termos do Zalith Launcher 2 pedem das versões modificadas: não tirar.
 */
@Composable
internal fun EntranceNotice(modifier: Modifier = Modifier) {
    val text = buildAnnotatedString {
        withStyle(SpanStyle(color = Color.White.copy(alpha = 0.92f))) { append(stringResource(R.string.cryo_entry_notice)) }
        withStyle(SpanStyle(color = CryoGlassColors.Ice.copy(alpha = 0.85f))) { append("  \u2022  "); append(stringResource(R.string.cryo_entry_original)) }
    }
    Text(
        text, modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
        style = TextStyle(fontFamily = BootFont, fontWeight = FontWeight.SemiBold, fontSize = 9.5.sp, lineHeight = 11.sp, textAlign = TextAlign.Center),
        autoSize = TextAutoSize.StepBased(minFontSize = 6.sp, maxFontSize = 9.5.sp, stepSize = 0.25.sp)
    )
}
private const val RINGS = 13
private const val SNOW = 74
private inline fun androidx.compose.ui.graphics.drawscope.DrawScope.translateBy(o: Offset, block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) { drawContext.transform.translate(o.x, o.y); block(); drawContext.transform.translate(-o.x, -o.y) }

/** peça desenhada uma vez, que depois só gira */
@Composable
private fun BoxScope.Spin(angle: () -> Float, alpha: () -> Float = { 1f }, scale: () -> Float = { 1f }, draw: androidx.compose.ui.draw.CacheDrawScope.() -> androidx.compose.ui.draw.DrawResult) {
    Spacer(Modifier.fillMaxSize().align(Alignment.Center).graphicsLayer { rotationZ = angle(); this.alpha = alpha(); val k = scale(); scaleX = k; scaleY = k; compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache(draw))
}

/**
 * A logo dentro de um anel de LED, com garras que andam em passos. [open] = 0..1 abrindo; [charge] = quanto do mostrador está aceso.
 */
@Composable
internal fun LogoCore(state: EntranceState, modifier: Modifier = Modifier, open: () -> Float = { 1f }, charge: () -> Float = { 1f }, tint: () -> Float = { 0f }) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val deep = CryoGlassColors.Deep; val navy = CryoGlassColors.Navy
    Box(modifier.graphicsLayer { clip = false }, contentAlignment = Alignment.Center) {
        Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = (0.75f + 0.15f * sin(state.time * 2f)) * open().coerceIn(0f, 1f); scaleX = 1.45f; scaleY = 1.45f; compositingStrategy = CompositingStrategy.ModulateAlpha }.drawWithCache {
            val r = size.minDimension / 2f; val g = safeRadialGradient(0f to ice.copy(alpha = 0.55f), 0.5f to ice.copy(alpha = 0.22f), 0.75f to aurora.copy(alpha = 0.09f), 1f to Color.Transparent, center = Offset(size.width / 2f, size.height / 2f), radius = r)
            onDrawBehind { drawCircle(g, r) }
        })
        Spin({ 0f }, { (open() * 3f).coerceIn(0f, 1f) }, { 0.2f + 0.8f * open() }) {
            val r = size.minDimension / 2f; val c = Offset(size.width / 2f, size.height / 2f)
            val plate = safeRadialGradient(0f to lerp(navy, ice, 0.22f), 0.7f to deep, 1f to Color(0xFF020409), center = c, radius = r * 0.80f)
            val rim = Brush.sweepGradient(listOf(Color(0xFF05070D), lerp(deep, Color.White, 0.42f), Color(0xFF05070D), lerp(deep, ice, 0.40f), Color(0xFF05070D), lerp(deep, Color.White, 0.30f), Color(0xFF05070D)), c)
            onDrawBehind { drawCircle(plate, r * 0.80f, c); drawCircle(rim, r * 0.775f, c, style = Stroke(r * 0.045f)); drawCircle(ice.copy(alpha = 0.30f), r * 0.80f, c, style = Stroke(r * 0.006f)) }
        }
        CryoLogo(Modifier.fillMaxSize(0.70f).graphicsLayer { val k = (0.2f + 0.8f * open()) * (1f + 0.012f * sin(state.time * 2f)); scaleX = k; scaleY = k; alpha = (open() * 2f).coerceIn(0f, 1f); rotationZ = -90f * (1f - open().coerceAtMost(1f)) })
        for (layer in 0..1) Spin({ state.time * (if (layer == 0) 150f else -92f) }, { open().coerceIn(0f, 1f) * (if (layer == 0) 1f else 0.7f) }) {
            val r = size.minDimension / 2f; val c = Offset(size.width / 2f, size.height / 2f); val a = if (layer == 0) ice else aurora; val b = if (layer == 0) aurora else ice
            val sweep = Brush.sweepGradient(0f to Color.Transparent, 0.26f to a.copy(alpha = 0.5f), 0.44f to b, 0.49f to Color.White, 0.497f to Color.Transparent, 0.62f to Color.Transparent, 0.80f to a.copy(alpha = 0.4f), 0.93f to b, 0.975f to Color.White, 0.982f to Color.Transparent, 1f to Color.Transparent, center = c)
            val rr = r * (if (layer == 0) 0.815f else 0.735f); val th = r * (if (layer == 0) 0.020f else 0.012f)
            onDrawBehind { drawCircle(sweep, rr, c, 0.11f, Stroke(th * 6.5f)); drawCircle(sweep, rr, c, 0.22f, Stroke(th * 3.2f)); drawCircle(sweep, rr, c, 1f, Stroke(th)) }
        }
        //garras: param, giram um passo, param
        Spin({ val q = state.time / 2.6f; val n = kotlin.math.floor(q); (n + overshoot(q - n, 0f, 0.28f, 1.4f)) * 60f - 120f * (1f - open()) }, { open().coerceIn(0f, 1f) }, { 1.30f - 0.30f * open() }) {
            val r = size.minDimension / 2f; val c = Offset(size.width / 2f, size.height / 2f); val rr = r * 0.895f; val box = Offset(c.x - rr, c.y - rr); val sz = Size(rr * 2f, rr * 2f)
            onDrawBehind {
                for (i in 0 until 3) {
                    val a = i * 120f; val col = if (i == 1) aurora else ice
                    drawArc(col.copy(alpha = 0.20f), a, 46f, false, box, sz, style = Stroke(r * 0.075f, cap = StrokeCap.Round)); drawArc(Color(0xFF070B14), a, 46f, false, box, sz, style = Stroke(r * 0.048f, cap = StrokeCap.Round))
                    drawArc(col, a, 46f, false, box, sz, style = Stroke(r * 0.027f, cap = StrokeCap.Round)); drawArc(Color.White.copy(alpha = 0.85f), a + 4f, 8f, false, box, sz, style = Stroke(r * 0.010f, cap = StrokeCap.Round))
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f; if (r < 2f) return@Canvas; val n = 48; val lit = charge() * n; val g = tint(); val on = open().coerceIn(0f, 1f); val chase = ((state.time * 0.45f) % 1f) * (n + 12) - 6
            for (i in 0 until n) {
                val f = i / n.toFloat(); val deg = -90f + 360f * f; val l = (lit - i).coerceIn(0f, 1f); val near = maxOf(0f, 1f - kotlin.math.abs(i - chase) / 5f); val col = lerp(lerp(ice, aurora, if (f < 0.5f) f * 2f else 2f - f * 2f), DoneGreen, g)
                drawLine(lerp(Color.White.copy(alpha = 0.14f), lerp(col, Color.White, 0.2f + 0.6f * near), l).let { it.copy(alpha = it.alpha * on) }, polar(center, r * (if (i % 6 == 0) 0.955f else 0.968f), deg), polar(center, r * (0.998f + 0.012f * near), deg), r * 0.018f, StrokeCap.Round)
            }
        }
    }
}

/** Botão da entrada: o principal é uma cápsula cheia com um brilho correndo; o outro é de vidro. */
@Composable
internal fun EntranceButton(state: EntranceState, text: String, icon: Int?, primary: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, iconFirst: Boolean = false) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val deep = CryoGlassColors.Deep
    val touch = remember { MutableInteractionSource() }; val pressed by touch.collectIsPressedAsState()
    val press = animateFloatAsState(if (pressed) 0.94f else 1f, spring(0.5f, 700f), label = "press"); val on = animateFloatAsState(if (enabled) 1f else 0.42f, label = "on")
    Box(
        modifier.graphicsLayer { scaleX = press.value; scaleY = press.value; alpha = on.value; clip = false }.drawWithCache {
            val h = size.height; val w = size.width; val cr = CornerRadius(h / 2f); val sw = 1.5.dp.toPx();
            val fill = Brush.horizontalGradient(listOf(lerp(ice, Color.White, 0.12f), ice, aurora)); val glass = Brush.verticalGradient(listOf(ice.copy(alpha = 0.18f), deep.copy(alpha = 0.55f)))
            val rim = Brush.horizontalGradient(listOf(ice, aurora)); val shape = androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, w, h, cr)) }
            onDrawBehind {
                if (primary) {
                    val beat = 0.5f + 0.5f * sin(state.time * 3.1f)
                    for (q in 1..5) { val o = q * 3.2.dp.toPx(); drawRoundRect(ice.copy(alpha = (0.085f + 0.035f * beat) * (1f - (q - 1) / 5.5f)), Offset(-o, -o), Size(w + o * 2f, h + o * 2f), CornerRadius(h)) }
                    drawRoundRect(ice.copy(alpha = 0.30f * (1f - beat)), Offset(-5.dp.toPx() * beat, -5.dp.toPx() * beat), Size(w + 10.dp.toPx() * beat, h + 10.dp.toPx() * beat), CornerRadius(h), style = Stroke(sw))
                    drawRoundRect(fill, cornerRadius = cr)
                    val x = ((state.time * 0.55f) % 1.9f - 0.35f) * w; val b = h * 0.55f
                    drawContext.canvas.save(); drawContext.canvas.clipPath(shape)
                    drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.60f), Color.Transparent), Offset(x - b, 0f), Offset(x + b, h * 0.7f)))
                    drawContext.canvas.restore()
                    drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(sw / 2f, sw / 2f), Size(w - sw, h - sw), cr, style = Stroke(sw))
                } else { drawRoundRect(glass, cornerRadius = cr); drawRoundRect(rim, Offset(sw / 2f, sw / 2f), Size(w - sw, h - sw), cr, alpha = 0.65f, style = Stroke(sw)) }
            }
        }.clip(CircleShape).clickable(touch, null, enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(Modifier.padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            val ink = if (primary) CryoGlassColors.Deep else Color.White
            val pic: @Composable () -> Unit = { icon?.let { Icon(painterResource(it), null, Modifier.size(18.dp).graphicsLayer { if (primary && !iconFirst) translationX = 2.5.dp.toPx() * sin(state.time * 4f) }, tint = ink) } }
            if (iconFirst) pic()
            BootText(text, 15.sp, ink, spacing = 0.6.sp, fit = 9.sp, modifier = Modifier.weight(1f, fill = false))
            if (!iconFirst) pic()
        }
    }
}

/** Cristal de gelo que cresce do meio da tela até as bordas e some. [u] = 0..1 crescendo; [fade] = quanto ainda aparece. */
@Composable
internal fun IceBloom(modifier: Modifier, u: () -> Float, fade: () -> Float) {
    val ice = CryoGlassColors.Ice
    //cada galho: distância do centro onde nasce, tamanho e ângulo em relação ao braço
    Canvas(modifier) {
        val g = u(); val a = fade(); if (g <= 0f || a <= 0.01f) return@Canvas
        val far = kotlin.math.hypot(size.width, size.height) / 2f * 1.05f; val tip = far * g; val th = size.height * 0.0060f
        for (arm in 0 until 6) {
            val deg = arm * 60f + 30f
            drawLine(ice.copy(alpha = 0.22f * a), center, polar(center, tip, deg), th * 4.5f, StrokeCap.Round); drawLine(lerp(ice, Color.White, 0.6f).copy(alpha = 0.95f * a), center, polar(center, tip, deg), th, StrokeCap.Round)
            for (k in 1..9) {
                val from = far * k / 10f; if (from > tip) break
                val len = ((tip - from) * 0.75f).coerceAtMost(far * (0.24f - 0.012f * k)); val p = polar(center, from, deg)
                for (s in intArrayOf(-1, 1)) {
                    val q = polar(p, len, deg + s * 60f); drawLine(ice.copy(alpha = 0.16f * a), p, q, th * 2.8f, StrokeCap.Round); drawLine(lerp(ice, Color.White, 0.45f).copy(alpha = 0.80f * a), p, q, th * 0.65f, StrokeCap.Round)
                    if (len > far * 0.09f) { val m = polar(p, len * 0.55f, deg + s * 60f); drawLine(Color.White.copy(alpha = 0.55f * a), m, polar(m, len * 0.32f, deg), th * 0.45f, StrokeCap.Round) }
                }
            }
        }
    }
}
