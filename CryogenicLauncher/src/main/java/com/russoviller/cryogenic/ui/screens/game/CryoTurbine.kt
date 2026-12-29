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

package com.russoviller.cryogenic.ui.screens.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.safeRadialGradient
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * A turbina de gelo da tela de abertura do jogo: ventoinha com LED em volta (RedMagic), mostrador segmentado e garras que giram em
 * passos de servo (ROG) e, no meio, um floco de neve aceso.
 *
 * O jogo está carregando ao mesmo tempo e precisa do processador e da placa de vídeo: o que é pesado é desenhado uma vez só, em
 * poucas camadas guardadas, e a cada quadro só o ângulo delas muda. A tela anda a no máximo 60 quadros por segundo (30 nos aparelhos
 * simples, que também recebem menos partículas).
 *
 * Tudo gira em volta do mesmo centro e a tela fica de frente: com a perspectiva balançando, o miolo parecia sair do meio.
 */

internal val CryoReady = Color(0xFF7CF5A8)
private const val RAD = PI.toFloat() / 180f

/** 0..1 suave entre [a] e [b] */
internal fun smooth(x: Float, a: Float, b: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
/** passa um pouco do ponto e volta */
internal fun overshoot(x: Float, a: Float, b: Float, k: Float = 1.7f): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f) - 1f; return t * t * ((k + 1f) * t + k) + 1f }

@Stable
internal class TurbineState(/** aparelho simples: metade dos quadros e das partículas */ val lite: Boolean = false) {
    /** segundos desde que a tela abriu */
    var time by mutableFloatStateOf(0f)
    var fan by mutableFloatStateOf(0f)
    /** 0 = parada, 1 = girando no máximo */
    var rush by mutableFloatStateOf(0f)
    var led by mutableFloatStateOf(0f)
    var claws by mutableFloatStateOf(0f)
    /** quanto do mostrador está aceso */
    var charge by mutableFloatStateOf(0f)
    /** 0..1 depois que o jogo aparece */
    var ready by mutableFloatStateOf(0f)
    /** segundos desde a última onda de energia */
    var wave by mutableFloatStateOf(9f)

    private var speed = 0f; private var clawV = 0f; private var clawTo = 0f; private var nextClaw = 2.4f; private var nextWave = IGNITE; private var turboAt = -1f

    fun step(dt: Float, goal: Float, isReady: Boolean) {
        val t = time + dt; time = t
        if (isReady && turboAt < 0f) { turboAt = t; wave = 0f; nextWave = t + 3.4f }
        val turbo = if (turboAt < 0f) 0f else exp(-(t - turboAt) * 1.1f)
        ready = if (turboAt < 0f) 0f else smooth(t - turboAt, 0f, 0.55f)
        //acelera, dá um estouro na ignição e assenta
        val want = 1500f * smooth(t, 0.20f, IGNITE) * (1f - 0.70f * smooth(t, IGNITE + 0.25f, IGNITE + 1.7f)) + 1100f * turbo
        speed += (want - speed) * (1f - exp(-dt * 5f)); fan = (fan + speed * dt) % 360f
        rush = (speed / 1500f).coerceIn(0f, 1f)
        led = (led + (150f + 330f * rush) * dt) % 360f
        //garras: andam em passos, como um servo
        if (t > nextClaw) { nextClaw = t + 2.3f; clawTo += if (((t / 2.3f).toInt()) % 3 == 0) -30f else 60f }
        val first = -140f * (1f - smooth(t, 0.35f, 1.25f))
        clawV += ((clawTo - claws0) * 95f - clawV * 11.5f) * dt; claws0 += clawV * dt; claws = claws0 + first
        charge += (goal - charge) * (1f - exp(-dt * 1.8f))
        wave += dt
        if (t > nextWave) { nextWave = t + 4.2f; wave = 0f }
    }
    private var claws0 = 0f

    companion object { /** quando o núcleo acende (e as informações saem dele) */ const val IGNITE = 0.95f }
}

@Composable
internal fun rememberTurbine(goal: () -> Float, isReady: Boolean, lite: Boolean = false): TurbineState {
    val s = remember { TurbineState(lite) }; val done by rememberUpdatedState(isReady)
    LaunchedEffect(s) {
        //numa tela de 90 ou 120 Hz, os quadros do meio não mudam nada: nada é redesenhado neles
        val pace = (if (lite) 1f / 30f else 1f / 60f) - 0.003f
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now -> val dt = (now - last) / 1e9f; if (dt >= pace) { last = now; s.step(dt.coerceAtMost(0.05f), goal(), done) } }
    }
    return s
}

private fun at(c: Offset, r: Float, deg: Float) = Offset(c.x + cos(deg * RAD) * r, c.y + sin(deg * RAD) * r)

/** uma peça que é desenhada uma vez e depois só gira */
@Composable
private fun BoxScope.Piece(spin: () -> Float, alpha: () -> Float = { 1f }, scale: () -> Float = { 1f }, draw: androidx.compose.ui.draw.CacheDrawScope.() -> androidx.compose.ui.draw.DrawResult) {
    Spacer(Modifier.fillMaxSize().align(Alignment.Center).graphicsLayer {
        rotationZ = spin(); this.alpha = alpha(); val k = scale(); scaleX = k; scaleY = k; compositingStrategy = CompositingStrategy.Offscreen
    }.drawWithCache(draw))
}

@Composable
internal fun CryoTurbine(state: TurbineState, modifier: Modifier = Modifier) {
    val ice0 = CryoGlassColors.Ice; val aurora0 = CryoGlassColors.Aurora; val deep = CryoGlassColors.Deep; val navy = CryoGlassColors.Navy
    Box(
        modifier.graphicsLayer {
            //entra virada de lado, assenta de frente e não sai mais do lugar
            val t = state.time; val side = 1f - smooth(t, 0.05f, 0.9f)
            rotationY = -58f * side; rotationX = 14f * side; cameraDistance = 34f
            val k = 0.55f + 0.45f * overshoot(t, 0.05f, 0.95f, 1.2f); scaleX = k; scaleY = k; alpha = smooth(t, 0f, 0.35f); clip = false
        },
        contentAlignment = Alignment.Center
    ) {
        // ---- brilho atrás de tudo ----
        Glow(1.42f, listOf(0f to ice0.copy(alpha = 0.55f), 0.45f to ice0.copy(alpha = 0.26f), 0.72f to aurora0.copy(alpha = 0.13f), 1f to Color.Transparent)) {
            (0.72f + 0.18f * sin(state.time * 1.9f) + 0.5f * exp(-state.wave * 2.4f)) * smooth(state.time, 0.3f, TurbineState.IGNITE)
        }
        // ---- parado atrás das pás: prato escuro, borda metálica, grelha e os riscos apagados do mostrador ----
        Piece({ 0f }) {
            val r = size.minDimension / 2f; val c = Offset(size.width / 2f, size.height / 2f)
            val plate = safeRadialGradient(0f to lerp(navy, ice0, 0.10f), 0.62f to deep, 1f to Color(0xFF020409), center = c, radius = r * 0.83f)
            val rim = Brush.sweepGradient(listOf(Color(0xFF05070D), lerp(deep, Color.White, 0.42f), Color(0xFF05070D), lerp(deep, ice0, 0.38f), Color(0xFF05070D), lerp(deep, Color.White, 0.30f), Color(0xFF05070D)), c)
            onDrawBehind {
                drawCircle(plate, r * 0.83f, c)
                drawCircle(rim, r * 0.805f, c, style = Stroke(r * 0.040f))
                drawCircle(Color.Black.copy(alpha = 0.6f), r * 0.78f, c, style = Stroke(r * 0.012f))
                drawCircle(ice0.copy(alpha = 0.28f), r * 0.826f, c, style = Stroke(r * 0.005f))
                for (k in 1..5) drawCircle(ice0.copy(alpha = 0.055f), r * (0.28f + k * 0.085f), c, style = Stroke(r * 0.004f))
                for (i in 0 until 36) drawLine(ice0.copy(alpha = 0.05f), at(c, r * 0.30f, i * 10f), at(c, r * 0.76f, i * 10f), r * 0.004f)
            }
        }
        // ---- ventoinha: uma imagem nítida e outra já borrada pelo giro; a velocidade decide quanto aparece de cada uma ----
        val grow = { 0.75f + 0.25f * smooth(state.time, 0.15f, 0.75f) }
        Piece({ state.fan - 5f * state.rush }, { smooth(state.time, 0.15f, 0.6f) * (0.25f + 0.60f * state.rush) }, grow) {
            val fan = Fan(this, ice0, aurora0, deep, navy)
            onDrawBehind { for (g in 4 downTo 0) fan.draw(this, turn = -g * 6.5f, alpha = 0.42f) }
        }
        Piece({ state.fan }, { smooth(state.time, 0.15f, 0.6f) * (1f - 0.42f * state.rush) }, grow) {
            val fan = Fan(this, ice0, aurora0, deep, navy)
            onDrawBehind { fan.draw(this, 0f, 1f) }
        }
        // ---- garras ----
        Piece({ state.claws }, { smooth(state.time, 0.4f, 0.9f) }, { 1.25f - 0.25f * overshoot(state.time, 0.4f, 1.15f) }) {
            val r = size.minDimension / 2f; val c = Offset(size.width / 2f, size.height / 2f); val rr = r * 0.900f; val box = Offset(c.x - rr, c.y - rr); val sz = Size(rr * 2f, rr * 2f)
            onDrawBehind {
                for (i in 0 until 3) {
                    val a = i * 120f; val col = if (i == 1) aurora0 else ice0
                    drawArc(col.copy(alpha = 0.20f), a, 52f, false, box, sz, style = Stroke(r * 0.072f, cap = StrokeCap.Round))
                    drawArc(Color(0xFF070B14), a, 52f, false, box, sz, style = Stroke(r * 0.046f, cap = StrokeCap.Round))
                    drawArc(col, a, 52f, false, box, sz, style = Stroke(r * 0.026f, cap = StrokeCap.Round))
                    drawArc(Color.White.copy(alpha = 0.85f), a + 4f, 9f, false, box, sz, style = Stroke(r * 0.010f, cap = StrokeCap.Round))
                    for (k in 0..2) drawCircle(col.copy(alpha = 0.8f - k * 0.2f), r * 0.010f, at(c, rr, a + 62f + k * 6f))
                }
            }
        }
        // ---- LED, líquido gelado e mostrador: só a coroa é pintada, sem camada do tamanho da ventoinha ----
        Dial(state, ice0, aurora0)
        // ---- parado na frente das pás: a luz que elas atravessam e o miolo com o floco, bem no centro ----
        Piece({ 0f }, { smooth(state.time, 0.1f, 0.6f) }) {
            val r = size.minDimension / 2f; val c = Offset(size.width / 2f, size.height / 2f); val w = Color.White
            val sheen = Brush.sweepGradient(0f to Color.Transparent, 0.07f to Color.Transparent, 0.13f to aurora0.copy(alpha = 0.19f), 0.19f to Color.Transparent, 0.56f to Color.Transparent, 0.63f to w.copy(alpha = 0.22f), 0.70f to Color.Transparent, 1f to Color.Transparent, center = c)
            val dome = safeRadialGradient(0f to lerp(navy, ice0, 0.55f), 0.55f to lerp(deep, navy, 0.6f), 1f to Color(0xFF03050B), center = c, radius = r * 0.285f)
            onDrawBehind {
                drawCircle(sheen, r * 0.76f, c)
                drawCircle(Color.Black.copy(alpha = 0.45f), r * 0.325f, c); drawCircle(dome, r * 0.285f, c); drawCircle(w.copy(alpha = 0.16f), r * 0.283f, c, style = Stroke(r * 0.005f))
            }
        }
        Glow(0.40f, listOf(0f to lerp(ice0, Color.White, 0.6f).copy(alpha = 0.85f), 0.35f to ice0.copy(alpha = 0.60f), 0.68f to ice0.copy(alpha = 0.18f), 1f to Color.Transparent)) {
            (0.50f + 0.12f * sin(state.time * 2.3f) + 0.5f * exp(-state.wave * 3f)) * smooth(state.time, 0.3f, TurbineState.IGNITE)
        }
        Piece({ 0f }, { smooth(state.time, 0.4f, 1.0f) }) { onDrawBehind { flake(ice0) } }
        Canvas(Modifier.fillMaxSize()) { frost(state, ice0, aurora0) }
    }
}

/** um clarão redondo no centro: o desenho é fixo, só a força dele muda */
@Composable
private fun BoxScope.Glow(size: Float, stops: List<Pair<Float, Color>>, strength: () -> Float) {
    Spacer(Modifier.fillMaxSize().align(Alignment.Center).graphicsLayer { alpha = strength().coerceIn(0f, 1f); scaleX = size; scaleY = size }.drawWithCache {
        val r = this.size.minDimension / 2f; val g = safeRadialGradient(*stops.toTypedArray(), center = Offset(this.size.width / 2f, this.size.height / 2f), radius = r)
        onDrawBehind { drawCircle(g, r) }
    })
}

/** as onze pás, com tudo que é caro já calculado */
private class Fan(size: Size, ice0: Color, aurora0: Color, deep: Color, navy: Color) {
    constructor(scope: androidx.compose.ui.draw.CacheDrawScope, ice0: Color, aurora0: Color, deep: Color, navy: Color) : this(scope.size, ice0, aurora0, deep, navy)

    private val r = size.minDimension / 2f; private val c = Offset(size.width / 2f, size.height / 2f)
    private val blade = blade(c, r); private val edge = bladeEdge(c, r)
    private val tail = Path().apply { val d = at(c, r * 0.738f, 53.5f); val e = at(c, r * 0.33f, 23.5f); val d1 = at(c, r * 0.61f, 37.6f); val d2 = at(c, r * 0.45f, 27.2f); moveTo(d.x, d.y); cubicTo(d1.x, d1.y, d2.x, d2.y, e.x, e.y) }
    private val body = safeRadialGradient(0.30f to lerp(deep, Color.Black, 0.35f), 0.60f to lerp(navy, ice0, 0.20f), 0.86f to lerp(navy, lerp(ice0, aurora0, 0.35f), 0.60f), 1f to lerp(lerp(ice0, aurora0, 0.5f), Color.White, 0.40f), center = c, radius = r * 0.765f)
    private val lit = safeRadialGradient(0.36f to ice0.copy(alpha = 0.10f), 0.80f to lerp(ice0, Color.White, 0.45f), 1f to Color.White, center = c, radius = r * 0.765f)
    private val tint = safeRadialGradient(0.42f to Color.Transparent, 1f to aurora0.copy(alpha = 0.95f), center = c, radius = r * 0.765f)
    private val back = safeRadialGradient(0.4f to Color.Black.copy(alpha = 0.75f), 1f to Color.Black.copy(alpha = 0.10f), center = c, radius = r * 0.765f)
    private val halo = aurora0.copy(alpha = 0.20f)

    fun draw(scope: DrawScope, turn: Float, alpha: Float) = with(scope) {
        for (i in 0 until BLADES) rotate(turn + i * 360f / BLADES, c) {
            rotate(4.5f, c) { drawPath(blade, back, alpha) }
            drawPath(blade, body, alpha)
            drawPath(edge, halo, alpha, Stroke(r * 0.030f, cap = StrokeCap.Round))
            drawPath(edge, lit, alpha, Stroke(r * 0.0105f, cap = StrokeCap.Round))
            drawPath(tail, tint, alpha, Stroke(r * 0.0065f, cap = StrokeCap.Round))
        }
    }
}

/** a coroa em volta: cometas de LED, líquido com bolhas e o mostrador que acende conforme o jogo carrega */
@Composable
private fun BoxScope.Dial(state: TurbineState, ice0: Color, aurora0: Color) {
    Spacer(Modifier.fillMaxSize().align(Alignment.Center).drawWithCache {
        val r = size.minDimension / 2f; val c = Offset(size.width / 2f, size.height / 2f); val w = Color.White; val clear = Color.Transparent
        val outer = Brush.sweepGradient(0f to clear, 0.22f to ice0.copy(alpha = 0.55f), 0.40f to aurora0, 0.488f to w, 0.496f to clear, 0.5f to clear, 0.72f to ice0.copy(alpha = 0.55f), 0.90f to aurora0, 0.988f to w, 0.996f to clear, 1f to clear, center = c)
        val inner = Brush.sweepGradient(0f to w, 0.05f to aurora0, 0.22f to clear, 0.62f to clear, 0.622f to w, 0.68f to ice0, 0.82f to clear, 0.999f to clear, 1f to w, center = c)
        val green = Brush.sweepGradient(listOf(CryoReady.copy(alpha = 0.55f), CryoReady, w, CryoReady.copy(alpha = 0.55f), CryoReady, w, CryoReady.copy(alpha = 0.55f)), c)
        val flow = Brush.sweepGradient(listOf(clear, ice0.copy(alpha = 0.55f), aurora0.copy(alpha = 0.75f), clear, ice0.copy(alpha = 0.35f), aurora0.copy(alpha = 0.30f), clear), c)
        val big = r * 0.845f; val small = r * 0.300f; val th0 = r * 0.018f; val th1 = r * 0.011f; val soft0 = Stroke(th0 * 4.6f); val soft1 = Stroke(th1 * 4.6f); val line0 = Stroke(th0); val line1 = Stroke(th1); val tube = Stroke(r * 0.026f)
        val foam = List(14) { i -> at(c, r * 0.805f + r * 0.006f * ((i * 7) % 3 - 1), i * 47f + (i * i % 13)) to r * (0.0045f + 0.0024f * (i % 4)) }
        onDrawBehind {
            if (r < 2f) return@onDrawBehind
            val t = state.time; val on = smooth(t, 0.35f, 1f); val done = state.ready
            fun ring(turn: Float, brush: Brush, rad: Float, soft: Stroke, line: Stroke, a: Float) { if (a > 0.004f) rotate(turn, c) { drawCircle(brush, rad, c, 0.17f * a, soft); drawCircle(brush, rad, c, a, line) } }
            val wet = smooth(t, 0.7f, 1.3f)
            if (wet > 0f) rotate(38f * t + 0.10f * state.fan, c) {
                drawCircle(flow, r * 0.805f, c, 0.85f * wet, tube)
                for ((p, br) in foam) drawCircle(w, br, p, 0.75f * wet)
            }
            ring(state.led, outer, big, soft0, line0, on * (1f - done)); ring(-state.led * 0.55f, inner, small, soft1, line1, 0.75f * on * (1f - done))
            ring(-state.led * 0.8f, green, big, soft0, line0, done); ring(-state.led * 0.8f, green, small, soft1, line1, done)
            gauge(state, ice0, aurora0)
        }
    })
}

private const val BLADES = 11

/** pá curva, larga na ponta (o desenho de uma turbina de cooler) */
private fun blade(c: Offset, r: Float): Path = Path().apply {
    val a = at(c, r * 0.27f, 0f); val b = at(c, r * 0.745f, 34f); val d = at(c, r * 0.745f, 55f); val e = at(c, r * 0.27f, 21f)
    moveTo(a.x, a.y)
    val a1 = at(c, r * 0.42f, 0.5f); val a2 = at(c, r * 0.62f, 13f); cubicTo(a1.x, a1.y, a2.x, a2.y, b.x, b.y)
    val t = at(c, r * 0.772f, 45f); quadraticTo(t.x, t.y, d.x, d.y)
    val d1 = at(c, r * 0.61f, 39f); val d2 = at(c, r * 0.43f, 27f); cubicTo(d1.x, d1.y, d2.x, d2.y, e.x, e.y); close()
}
private fun bladeEdge(c: Offset, r: Float): Path = Path().apply {
    val a = at(c, r * 0.31f, 0.2f); val b = at(c, r * 0.742f, 34f); val a1 = at(c, r * 0.44f, 2f); val a2 = at(c, r * 0.62f, 13.4f)
    moveTo(a.x, a.y); cubicTo(a1.x, a1.y, a2.x, a2.y, b.x, b.y)
}

/** mostrador em volta: abre embaixo (onde fica o tempo) e acende conforme o jogo carrega */
private fun DrawScope.gauge(s: TurbineState, ice0: Color, aurora0: Color) {
    val r = size.minDimension / 2f; val c = center; val n = 54; val t = s.time; if (r < 2f) return
    val ice = lerp(ice0, CryoReady, s.ready); val aurora = lerp(aurora0, Color(0xFFD7FFE6), s.ready)
    val drawn = smooth(t, 0.45f, 1.15f); val lit = s.charge * n; val chase = ((t * 0.42f) % 1f) * (n + 14) - 7
    for (i in 0 until n) {
        val f = i / (n - 1f); if (f > drawn) break
        val deg = 122f + 296f * f; val on = (lit - i).coerceIn(0f, 1f); val near = max(0f, 1f - abs(i - chase) / 6f); val big = i % 9 == 0
        val col = lerp(ice, aurora, f); val r0 = r * (if (big) 0.950f else 0.962f); val r1 = r * (0.997f + 0.014f * near)
        if (on > 0f) drawLine(col.copy(alpha = 0.26f * on), at(c, r0, deg), at(c, r1, deg), r * 0.046f, StrokeCap.Round)
        drawLine(lerp(Color.White.copy(alpha = 0.15f), lerp(col, Color.White, 0.25f + 0.6f * near), on).let { if (on == 0f) it.copy(alpha = 0.15f + 0.35f * near) else it }, at(c, r0, deg), at(c, r1, deg), r * 0.022f, StrokeCap.Round)
    }
}

/** ondas de choque, raios e poeira de gelo soprada pela ventoinha */
private fun DrawScope.frost(s: TurbineState, ice0: Color, aurora0: Color) {
    val r = size.minDimension / 2f; val c = center; val t = s.time; if (r < 2f) return
    val ice = lerp(ice0, CryoReady, s.ready); val on = smooth(t, 0.55f, 1.3f)
    for (i in 0 until (if (s.lite) 14 else 30)) {
        val seed = (i * 0.61803f) % 1f; val sp = 0.16f + (i % 5) * 0.045f + 0.25f * s.rush; val u = (t * sp + seed) % 1f
        val deg = i * 137.5f + u * (70f + 40f * (i % 3)) ; val rad = r * (0.30f + 1.02f * u); val a = sin(u * PI.toFloat()).pow(1.3f) * on
        val p = at(c, rad, deg); val col = if (i % 3 == 0) aurora0 else if (i % 3 == 1) ice else Color.White
        if (i % 4 == 0) { val q = at(c, rad - r * (0.05f + 0.12f * s.rush), deg - 5f); drawLine(col.copy(alpha = 0.45f * a), q, p, r * 0.007f, StrokeCap.Round) }
        else { if (!s.lite) drawCircle(col.copy(alpha = 0.16f * a), r * 0.024f, p); drawCircle(col.copy(alpha = 0.9f * a), r * (0.005f + 0.004f * (i % 3)), p) }
    }
    val w = s.wave; if (w < 1.5f && t >= TurbineState.IGNITE) {
        val first = t < TurbineState.IGNITE + 1.6f || s.ready > 0f && s.ready < 1f; val force = if (first) 1f else 0.5f
        for (k in 0..1) {
            val u = ((w - k * 0.12f) / 1.2f).coerceIn(0f, 1f); if (u <= 0f || u >= 1f) continue
            val e = 1f - (1f - u).pow(3); val col = if (k == 0) lerp(ice, Color.White, 0.4f) else aurora0
            drawCircle(col.copy(alpha = 0.55f * force * (1f - u).pow(1.6f)), r * (0.25f + 1.05f * e), c, style = Stroke(r * 0.05f * (1f - u) + 1f))
        }
        //raios que saem do núcleo quando a onda sai
        if (w < 0.42f) for (b in 0 until 5) {
            val tick = (t * 22f).toInt() + b * 31; val dir = b * 72f + (tick * 47 % 60); val path = Path(); var rad = r * 0.24f
            path.moveTo(at(c, rad, dir).x, at(c, rad, dir).y)
            for (k in 1..6) { rad += r * 0.092f; val z = ((tick * (k * 7 + 3)) % 19 - 9) * (1.3f - k * 0.08f); val p = at(c, rad, dir + z); path.lineTo(p.x, p.y) }
            val a = (1f - w / 0.42f) * force
            drawPath(path, ice.copy(alpha = 0.35f * a), style = Stroke(r * 0.030f, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(path, Color.White.copy(alpha = 0.95f * a), style = Stroke(r * 0.007f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        if (first && w < 0.35f) drawCircle(safeRadialGradient(0f to Color.White.copy(alpha = 0.85f * (1f - w / 0.35f)), 1f to Color.Transparent, center = c, radius = r * 0.95f), r * 0.95f, c, blendMode = BlendMode.Plus)
    }
}

/** o floco de neve do miolo, parado no centro */
private fun DrawScope.flake(ice0: Color) {
    val r = size.minDimension / 2f; val c = center; val th = r * 0.0115f; val ice = lerp(ice0, Color.White, 0.30f)
    for (pass in 0..1) {
        val cc = if (pass == 0) ice.copy(alpha = 0.20f) else lerp(ice, Color.White, 0.55f); val w = if (pass == 0) th * 3.2f else th
        for (i in 0 until 6) {
            val a = i * 60f - 90f
            drawLine(cc, at(c, r * 0.052f, a), at(c, r * 0.250f, a), w, StrokeCap.Round)
            for ((d, l) in listOf(0.112f to 0.046f, 0.164f to 0.060f, 0.214f to 0.034f)) for (sg in intArrayOf(-1, 1)) { val p = at(c, r * d, a); drawLine(cc, p, at(p, r * l, a + sg * 55f), w, StrokeCap.Round) }
        }
        //o miolo do floco: um hexágono
        val hex = Path().apply { for (i in 0 until 6) { val p = at(c, r * 0.052f, i * 60f - 90f); if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }; close() }
        drawPath(hex, cc, style = Stroke(w, join = StrokeJoin.Round))
    }
}
