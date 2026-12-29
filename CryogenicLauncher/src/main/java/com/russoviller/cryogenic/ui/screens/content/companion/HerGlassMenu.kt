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

package com.russoviller.cryogenic.ui.screens.content.companion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.russoviller.cryogenic.assistant.HerMenu
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/*
 * Os menus que ela abre na sala: vidros que flutuam do lado dela, iguais ao botão que ela traz. Quando é ela quem mexe, eles são desenhados
 * atrás dela e o dedo passa por cima ([MenuFinger]).
 */

private val Gap = 7.dp
private val Pad = 10.dp
private val Head = 30.dp
/** folga em cima e embaixo da lista, onde as linhas somem aos poucos */
private val Fade = 5.dp
internal val HerRadius = 26.dp
/** a altura do ombro dela na sala: a linha do meio fica nela */
private const val SHOULDER = 0.335f

/** Quanto da sala os menus dela ocupam, da beirada da conversa até ela. */
internal fun herScreenWidth(stage: Dp): Dp = (stage * 0.57f).coerceIn(minOf(200.dp, stage * 0.72f), 380.dp)

/** Onde ela fica (0 a 1, da esquerda para a direita da sala) com um menu aberto: no que ela mexe ([hers]), a mão cai em cima dele; no da pessoa, ela dá licença. */
internal fun besideHerScreen(stage: Dp, height: Dp, hers: Boolean): Float = ((stage - herScreenWidth(stage) - height * (if (hers) HAND else CLEAR)) / stage).coerceIn(0.12f, 0.5f)
/** da beirada do menu até o meio do corpo dela, em partes da altura da sala */
private const val HAND = 0.055f
private const val CLEAR = 0.165f

/** Flutua no ar: sobe e desce bem de leve, virado um pouquinho para ela, e afunda quando o dedo dela aperta ([taps]). */
@Composable
internal fun Modifier.floating(taps: Int = 0): Modifier {
    val drift = rememberInfiniteTransition(label = "float").animateFloat(0f, 2f * PI.toFloat(), infiniteRepeatable(tween(4_600, easing = LinearEasing)), label = "drift")
    val push = remember { Animatable(0f) }
    LaunchedEffect(taps) { if (taps > 0) { push.animateTo(1f, tween(70)); push.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 260f)) } }
    return graphicsLayer {
        val a = drift.value; val p = push.value
        translationY = sin(a) * 4.dp.toPx(); rotationZ = sin(a * 2f + 0.8f) * 0.25f; rotationY = -6f - 1.5f * p; cameraDistance = 16f * density
        scaleX = 1f - 0.022f * p; scaleY = scaleX; transformOrigin = TransformOrigin(0.5f, 0.4f)
    }
}

/**
 * O vidro do botão que ela traz: dá para ver através, com um aro claro, uma luz em volta, o brilho no alto e um reflexo embaixo.
 * [shade] = quanto ele escurece o fundo, para dar para ler em cima de qualquer wallpaper; [halo] = a luz em volta; [lit] = aceso (0 a 1).
 */
internal fun Modifier.herGlass(radius: Dp, shade: Float, halo: Float, rim: Dp, lit: () -> Float = { 0f }): Modifier = drawWithCache {
    val r = minOf(radius.toPx(), size.minDimension / 2f); val line = rim.toPx(); val ice = CryoGlassColors.Ice; val soft = CryoGlassColors.IceSoft; val aurora = CryoGlassColors.Aurora
    val fill = Brush.verticalGradient(listOf(CryoGlassColors.Navy.copy(alpha = shade * 0.88f), CryoGlassColors.Deep.copy(alpha = shade)))
    val on = Brush.verticalGradient(listOf(soft.copy(alpha = 0.62f), aurora.copy(alpha = 0.30f)))
    val shine = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.34f), 0.45f to Color.White.copy(alpha = 0.08f), 1f to Color.Transparent, startY = 0f, endY = minOf(size.height * 0.5f, r * 1.6f))
    val low = minOf(size.height * 0.42f, r * 1.4f); val pool = Brush.verticalGradient(listOf(Color.Transparent, ice.copy(alpha = 0.20f)), startY = size.height - low, endY = size.height)
    val edge = Brush.linearGradient(0f to Color.White, 0.30f to soft, 0.55f to ice.copy(alpha = 0.85f), 0.80f to soft, 1f to Color.White, start = Offset.Zero, end = Offset(size.width, size.height))
    //a luz em volta: faixas cada vez mais largas, uma em cima da outra, só do lado de fora
    val outside = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r))) }
    val glow = if (halo > 0f) List(10) { val d = 17.dp.toPx() * ((it + 1) / 10f).let { u -> u * u * 0.6f + u * 0.4f }; Stroke(d * 2f) } else emptyList(); val light = soft.copy(alpha = 0.050f * halo)
    val gap = line * 1.9f
    onDrawWithContent {
        if (glow.isNotEmpty()) clipPath(outside, ClipOp.Difference) { for (g in glow) drawRoundRect(light, cornerRadius = CornerRadius(r), style = g) }
        val k = lit().coerceIn(0f, 1f)
        drawRoundRect(fill, cornerRadius = CornerRadius(r))
        if (k > 0f) drawRoundRect(on, cornerRadius = CornerRadius(r), alpha = k)
        drawRoundRect(shine, cornerRadius = CornerRadius(r)); drawRoundRect(pool, cornerRadius = CornerRadius(r))
        drawContent()
        val w = line * (1f + 0.6f * k)
        drawRoundRect(edge, Offset(w / 2f, w / 2f), Size(size.width - w, size.height - w), CornerRadius(r - w / 2f), style = Stroke(w), alpha = 0.78f + 0.22f * k)
        drawRoundRect(Color.White.copy(alpha = 0.13f), Offset(gap, gap), Size(size.width - 2 * gap, size.height - 2 * gap), CornerRadius((r - gap).coerceAtLeast(0f)), Stroke(line * 0.5f))
    }
}

/** Uma linha do menu: um vidro comprido, com o ícone, o nome e, embaixo, a nota (ou o botão). */
@Composable
internal fun GlassRow(
    name: String, height: Dp, modifier: Modifier = Modifier, lit: Boolean = false, dim: Boolean = false, onClick: (() -> Unit)? = null,
    icon: @Composable BoxScope.() -> Unit, under: @Composable BoxScope.() -> Unit
) {
    val on = animateFloatAsState(if (lit) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 380f), label = "lit"); val veil = animateFloatAsState(if (dim) 0.42f else 1f, tween(260), label = "dim")
    val big = height > 64.dp; val slim = height < 44.dp; val side = height - (if (slim) 10.dp else 13.dp)
    Row(
        modifier = modifier.fillMaxWidth().height(height)
            .graphicsLayer { alpha = veil.value; compositingStrategy = CompositingStrategy.ModulateAlpha; val s = 0.975f + 0.025f * on.value; scaleX = s; scaleY = s }
            .herGlass(height / 2, shade = 0.54f, halo = 0f, rim = 1.2.dp) { on.value }
            .then(if (onClick != null) Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick) else Modifier)
            .padding(start = if (slim) 6.dp else 8.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (big) 12.dp else 8.dp)
    ) {
        Box(Modifier.size(side).clip(RoundedCornerShape(side * 0.34f)).background(Color.Black.copy(alpha = 0.26f)), contentAlignment = Alignment.Center, content = icon)
        val style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall
        Column(Modifier.weight(1f)) {
            //nome comprido: a letra diminui um pouco antes de cortar o número da versão
            Text(
                text = name, style = style, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp)
            )
            if (!slim) Box(contentAlignment = Alignment.CenterStart, content = under)
        }
        if (slim) Box(contentAlignment = Alignment.CenterEnd, content = under)
    }
}

/** O texto pequeno embaixo do nome. */
@Composable
internal fun GlassNote(text: String, lit: Boolean, modifier: Modifier = Modifier) = Text(
    modifier = modifier, text = text, style = MaterialTheme.typography.labelMedium, color = if (lit) CryoGlassColors.Aurora else CryoGlassColors.Ice, maxLines = 1, overflow = TextOverflow.Ellipsis
)

/** O título e, do lado, quantos tem. */
@Composable
internal fun GlassTitle(text: String, count: Int?, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().height(Head).padding(start = 6.dp, end = 4.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(
        modifier = Modifier.weight(1f), text = text, maxLines = 1, overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black, brush = Brush.horizontalGradient(listOf(Color.White, CryoGlassColors.Ice)))
    )
    if (count != null) Text(
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(CryoGlassColors.IceSoft, CryoGlassColors.Aurora))).padding(horizontal = 9.dp, vertical = 1.dp),
        text = count.toString(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black, color = CryoGlassColors.Deep
    )
}

/**
 * Um menu em que é ela quem mexe: três linhas à vista, a do meio na altura do ombro dela. A lista anda empurrada pela ponta do dedo ([finger]);
 * sem ela em cena, anda sozinha, com uma luz no lugar do dedo. [stage] = a sala; [button] = o botão que apareceu na linha escolhida.
 */
@Composable
internal fun HerMenuPanel(
    menu: HerMenu, title: String, finger: MenuFinger?, stage: () -> LayoutCoordinates?, key: (Int) -> Any, button: () -> LayoutCoordinates? = { null },
    row: @Composable (index: Int, modifier: Modifier, height: Dp) -> Unit
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val shown = menu.size.coerceIn(1, HerMenu.VISIBLE); val slot = if (menu.size >= HerMenu.VISIBLE) 1 else menu.target.coerceIn(0, shown - 1)
    val height = (maxHeight * 0.124f).coerceIn(44.dp, 92.dp)
    val top = (maxHeight * SHOULDER - Pad - Head - Fade - (height + Gap) * slot - height / 2).coerceAtLeast(6.dp)
    val list = rememberLazyListState(); val scope = rememberCoroutineScope()
    val stride = with(LocalDensity.current) { (height + Gap).toPx() }
    val page = remember(menu, stride) { ListPage(menu, list, stride, scope, stage, button) }
    if (finger != null) DisposableEffect(page, finger) { finger.page = page; onDispose { if (finger.page === page) finger.page = null } }
    LaunchedEffect(menu.step) { if (menu.step > 0 && !menu.led) list.animateScrollBy(page.left, tween(600, easing = glide)) }
    //uma passada que se perdeu não pode deixar a linha errada na frente do dedo
    LaunchedEffect(menu.aims) { if (menu.aims > 0 && menu.led && abs(page.left) > 1f) { page.hold(); list.animateScrollBy(page.left, tween(180, easing = glide)) } }
    Column(Modifier.padding(top = top).fillMaxWidth().floating(menu.taps).herGlass(HerRadius, shade = 0.48f, halo = 1f, rim = 2.dp).padding(horizontal = Pad).padding(top = Pad, bottom = Pad - Fade)) {
        GlassTitle(title, menu.size)
        Box(Modifier.fillMaxWidth().height(height * shown + Gap * (shown - 1) + Fade * 2).onPlaced { page.frame = it }) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().fadingEdges(Fade), state = list, userScrollEnabled = false, verticalArrangement = Arrangement.spacedBy(Gap),
                //a última linha também chega na altura do ombro: sobra um lugar vazio embaixo dela
                contentPadding = PaddingValues(top = Fade, bottom = if (menu.stops.isEmpty()) Fade else Fade + height + Gap)
            ) { items(menu.size, key = key) { row(it, Modifier, height) } }
            Canvas(Modifier.fillMaxSize()) { page.draw(this) }
            if (!menu.led) LoneFinger(menu) { FloatArray(3).takeIf(page::spot)?.let { Offset((it[0] + it[1]) / 2f, it[2]) } }
        }
    }
    LaunchedEffect(menu.taps) { if (menu.taps > 0 && menu.led) page.ripple() }
}

/** As linhas somem aos poucos na beirada de cima e de baixo. */
private fun Modifier.fadingEdges(edge: Dp): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
    val k = (edge.toPx() / size.height).coerceIn(0f, 0.5f); val mask = Brush.verticalGradient(0f to Color.Transparent, k to Color.Black, 1f - k to Color.Black, 1f to Color.Transparent)
    onDrawWithContent { drawContent(); drawRect(mask, blendMode = BlendMode.DstIn) }
}

private val glide = CubicBezierEasing(0.16f, 0.72f, 0.30f, 1f)
/** solta na velocidade do dedo e vai parando */
private val coast = Easing { val k = 1f - it; 1f - k * k * k }

/** A lista do menu, do jeito que o dedo dela enxerga. Tudo na thread da tela. */
private class ListPage(
    private val menu: HerMenu, private val list: LazyListState, private val stride: Float, private val scope: CoroutineScope,
    private val stage: () -> LayoutCoordinates?, private val button: () -> LayoutCoordinates?
) : MenuFinger.Page {
    var frame: LayoutCoordinates? = null
    private val placed: LayoutCoordinates? get() = frame?.takeIf { it.isAttached }
    override val width: Float get() = placed?.size?.width?.toFloat() ?: 0f
    override val height: Float get() = placed?.size?.height?.toFloat() ?: 0f
    override fun toStage(p: FloatArray): Boolean = move(p, placed, stage()?.takeIf { it.isAttached })
    override fun toList(p: FloatArray): Boolean = move(p, stage()?.takeIf { it.isAttached }, placed)
    private fun move(p: FloatArray, from: LayoutCoordinates?, to: LayoutCoordinates?): Boolean {
        if (from == null || to == null) return false
        val o = to.localPositionOf(from, Offset(p[0], p[1])); if (o.x.isNaN() || o.y.isNaN()) return false
        p[0] = o.x; p[1] = o.y; return true
    }
    override val left: Float get() { val to = menu.stops.getOrNull(menu.step - 1) ?: return 0f; return (to - list.firstVisibleItemIndex) * stride - list.firstVisibleItemScrollOffset }
    override fun spot(out: FloatArray): Boolean {
        val here = placed ?: return false; val b = button()?.takeIf { it.isAttached }
        if (b != null) { val r = here.localBoundingBoxOf(b); out[0] = r.left; out[1] = r.right; out[2] = r.center.y; return r.width > 0f }
        val info = list.layoutInfo; val it = info.visibleItemsInfo.firstOrNull { it.index == menu.target } ?: return false
        out[0] = 0f; out[1] = here.size.width.toFloat(); out[2] = it.offset - info.viewportStartOffset + it.size * 0.5f; return true
    }
    private var gliding: Job? = null
    override fun hold() { gliding?.cancel(); gliding = null }
    override fun drag(by: Float) { list.dispatchRawDelta(by) }
    override fun glide(seconds: Float) { hold(); gliding = scope.launch { list.animateScrollBy(left, tween((seconds * 1000).toInt(), easing = coast)) } }

    //a luz embaixo do dedo, e a onda do toque
    private var at by mutableStateOf(Offset.Zero)
    private var glow by mutableFloatStateOf(0f)
    private var hit = Offset.Zero
    private val ring = Animatable(2f)
    override fun press(x: Float, y: Float, amount: Float) { at = Offset(x, y); glow = amount }
    suspend fun ripple() {
        val o = FloatArray(3); hit = if (glow > 0f) at else if (spot(o)) Offset((o[0] + o[1]) / 2f, o[2]) else return
        ring.snapTo(0f); ring.animateTo(1f, tween(550, easing = LinearEasing))
    }
    fun draw(s: DrawScope) = with(s) {
        if (glow > 0.01f) { val r = 24.dp.toPx(); drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.55f * glow), CryoGlassColors.Ice.copy(alpha = 0.26f * glow), Color.Transparent), at, r), r, at) }
        touchRing(hit, ring.value)
    }
}

/** Sem ela em cena, uma luz faz o papel do dedo: sobe em cada passada, vai até [goal] e abre uma onda quando encosta. */
@Composable
private fun LoneFinger(menu: HerMenu, goal: () -> Offset?) {
    val at = remember(menu) { Animatable(Offset(0.46f, 0.80f), Offset.VectorConverter) }; val show = remember(menu) { Animatable(0f) }; val press = remember(menu) { Animatable(0f) }; val ring = remember(menu) { Animatable(2f) }
    var hit by remember(menu) { mutableStateOf(Offset.Zero) }; var box by remember { mutableStateOf<LayoutCoordinates?>(null) }
    fun part(p: Offset): Offset { val s = box?.size ?: return p; return Offset(p.x / s.width.coerceAtLeast(1), p.y / s.height.coerceAtLeast(1)) }
    LaunchedEffect(menu.step) {
        val way = menu.ways.getOrNull(menu.step - 1) ?: return@LaunchedEffect
        val low = Offset(0.46f, 0.80f); val high = Offset(0.52f, 0.22f)
        coroutineScope {
            at.snapTo(if (way > 0) low else high)
            launch { show.animateTo(1f, tween(70)); show.animateTo(0f, tween(330, delayMillis = 170)) }
            at.animateTo(if (way > 0) high else low, tween(270, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(menu.aims) {
        if (menu.aims == 0) return@LaunchedEffect
        val to = goal() ?: return@LaunchedEffect; hit = to
        coroutineScope {
            launch { show.animateTo(1f, tween(140)) }
            launch { press.animateTo(1f, tween(130, delayMillis = 290)); press.animateTo(0f, tween(200)) }
            at.animateTo(part(to), tween((HerMenu.REACH * 900).toInt(), easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(menu.taps) {
        if (menu.taps == 0) return@LaunchedEffect
        coroutineScope { launch { show.animateTo(0f, tween(320, delayMillis = 90)) }; ring.snapTo(0f); ring.animateTo(1f, tween(550, easing = LinearEasing)) }
    }
    Canvas(Modifier.fillMaxSize().onPlaced { box = it }) {
        fingerLight(Offset(at.value.x * size.width, at.value.y * size.height), show.value, abs(press.value))
        touchRing(hit, ring.value)
    }
}

/** A luz do dedo; [press] = apertando (0 a 1). */
private fun DrawScope.fingerLight(at: Offset, show: Float, press: Float) {
    if (show <= 0.01f) return
    val r = 26.dp.toPx() * (1f - 0.22f * press)
    drawCircle(Brush.radialGradient(listOf(CryoGlassColors.Ice.copy(alpha = 0.75f * show), CryoGlassColors.Ice.copy(alpha = 0.20f * show), Color.Transparent), at, r), r, at)
    drawCircle(Color.White.copy(alpha = 0.85f * show), r * 0.20f, at)
}

/** A onda do toque; [w] vai de 0 a 1. */
private fun DrawScope.touchRing(at: Offset, w: Float) {
    if (w in 0f..1f) drawCircle(CryoGlassColors.Aurora.copy(alpha = (1f - w) * 0.9f), 12.dp.toPx() + 48.dp.toPx() * (1f - (1f - w) * (1f - w)), at, style = Stroke(3.dp.toPx() * (1f - 0.6f * w)))
}
