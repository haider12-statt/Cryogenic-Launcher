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

import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.findNearestAncestor
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutDirection
import androidx.compose.ui.node.requireView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.setting.enums.CryoTransitionStyle
import com.russoviller.cryogenic.utils.animation.SwapClock
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

/*
 * O vidro do Liquid Glass num desenho só. O fundo refratado, o tom do tema, a película, os brilhos e os dois aros de dentro eram até
 * oito camadas transparentes do tamanho do painel, uma por cima da outra, mais um desfoque para cada painel. Agora a GPU passa uma
 * vez por ponto da tela, e o desfoque do fundo é um só para todos (ver CryoBackdrop).
 *
 * Com o fundo parado o vidro lê a imagem dele direto. Ao rolar a página ou trocar de tela, só esse desenho é refeito, com a posição
 * nova: o conteúdo do painel não é gravado de novo.
 */

/** As cores e a força de cada luz de um vidro. As transparências são de 0 a 1. */
@Immutable
internal data class GlassLook(
    /** o tom do tema, de cima para baixo */
    val top: Color,
    val bottom: Color,
    /** película: branca em cima, branca no meio, da cor do gelo embaixo */
    val frostTop: Float,
    val frostMiddle: Float,
    val frostBottom: Float,
    /** faixa clara de cima (começo e meio dela) e faixa da cor do gelo embaixo */
    val sheenTop: Float,
    val sheenMiddle: Float,
    val sheenBottom: Float,
    /** luz batendo no canto de cima à esquerda */
    val corner: Float,
    /** os dois aros de dentro */
    val ring: Float,
    val innerRing: Float,
    val ice: Color,
    /** o aro da borda, por cima do conteúdo */
    val rim: Brush,
    /** o fundo do Launcher aparece refratado por trás (Android 13+) */
    val refracts: Boolean
)

/** O vidro de [look] atrás do conteúdo e o aro por cima dele. Usar depois do clip da mesma [shape]. */
internal fun Modifier.glassPane(look: GlassLook, shape: Shape): Modifier = this then GlassPaneElement(look, shape)

private data class GlassPaneElement(val look: GlassLook, val shape: Shape) : ModifierNodeElement<GlassPaneNode>() {
    override fun create() = GlassPaneNode(look, shape)
    override fun update(node: GlassPaneNode) = node.change(look, shape)
}

/** Sombra macia embaixo do vidro (ele "flutua" sobre o fundo). Usar antes do clip. */
internal fun Modifier.glassShadow(corner: Dp): Modifier = this then GlassShadowElement(corner)

private data class GlassShadowElement(val corner: Dp) : ModifierNodeElement<GlassShadowNode>() {
    override fun create() = GlassShadowNode(corner)
    override fun update(node: GlassShadowNode) { node.corner = corner; node.invalidateDraw() }
}

private class GlassShadowNode(var corner: Dp) : Modifier.Node(), DrawModifierNode {
    override fun ContentDrawScope.draw() {
        val r = corner.toPx().coerceAtMost(size.minDimension / 2f)
        for (i in 1..4) {
            val grow = i * 1.6.dp.toPx()
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.11f / i),
                topLeft = Offset(-grow, -grow + 3.dp.toPx()),
                size = Size(size.width + grow * 2, size.height + grow * 2),
                cornerRadius = CornerRadius(r + grow),
                style = Stroke(2.2.dp.toPx())
            )
        }
        drawContent()
    }
}

private object GlassPaneKey

/** Espessura do aro da borda. */
private val RimWidth = 1.8.dp

private class GlassPaneNode(private var look: GlassLook, private var shape: Shape) : Modifier.Node(), DrawModifierNode,
    GlobalPositionAwareModifierNode, CompositionLocalConsumerModifierNode, TraversableNode, CryoBackdrop.Follower {
    //só os que refratam o fundo se procuram
    override val traverseKey: Any get() = if (look.refracts) GlassPaneKey else this

    /** Vidro dentro de outro vidro: o de fora já refrata o fundo, o de dentro não repete o efeito. */
    private var nested = false

    /**
     * Vidro numa janela separada (Dialog/Popup): o fundo gravado é o wallpaper puro, sem as telas por cima, então a lente mostrava um
     * pedaço ampliado e nítido do wallpaper (parecia uma imagem dentro da janela). Nessas janelas o vidro fica só translúcido sobre o
     * que está atrás.
     */
    private var otherWindow = false

    private var pane: GlassPane? = null
    private var sheet: Sheet? = null
    /** de onde o vidro está lendo o fundo no desenho de agora */
    private var source = Source.NONE
    private var origin = Offset.Unspecified
    private var pending = Offset.Unspecified
    private var settling: Job? = null

    private enum class Source { NONE, STILL, STREAM, LIVE }

    override fun onAttach() {
        nested = look.refracts && findNearestAncestor() != null
        otherWindow = runCatching {
            val view = requireView()
            var context: android.content.Context? = view.context
            while (context is android.content.ContextWrapper && context !is android.app.Activity) context = context.baseContext
            val decor = (context as? android.app.Activity)?.window?.decorView
            decor != null && view.rootView !== decor
        }.getOrDefault(false)
    }

    fun change(look: GlassLook, shape: Shape) {
        val other = look.refracts != this.look.refracts
        this.look = look
        this.shape = shape
        if (other) nested = look.refracts && findNearestAncestor() != null
        pane = null
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        if (size.width < 1f || size.height < 1f) {
            drawContent()
            return
        }
        val now = pane?.takeIf { it.fits(size, this, layoutDirection) } ?: GlassPane(look, shape, size, this, layoutDirection).also { pane = it }
        val canvas = drawContext.canvas
        source = when {
            //a leitura do fundo aqui faz o vidro se redesenhar quando ele para, volta a andar ou some
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !now.round || !canvas.nativeCanvas.isHardwareAccelerated -> Source.NONE
            !look.refracts || nested || otherWindow || !origin.isSpecified || !CryoLiquid.on || CryoBackdrop.layer == null || currentValueOf(LocalCryoLensOff) -> Source.NONE
            CryoBackdrop.still != null -> Source.STILL
            CryoBackdrop.streaming -> Source.STREAM
            else -> Source.LIVE
        }
        if (source == Source.STREAM) CryoBackdrop.join(this@GlassPaneNode) else CryoBackdrop.leave(this@GlassPaneNode)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && source != Source.NONE) {
            val own = sheet ?: Sheet().also { sheet = it }
            record(own, now)
            own.draw(canvas)
        } else {
            sheet = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && now.round && canvas.nativeCanvas.isHardwareAccelerated && !CryoTheme.inGame) {
                canvas.nativeCanvas.drawRect(0f, 0f, now.width, now.height, GlassProgram.plain(now.values))
            } else with(now) { paintInParts() }
        }
        drawContent()
        translate(now.rimWidth / 2f, now.rimWidth / 2f) { drawOutline(now.rim, look.rim, style = Stroke(now.rimWidth)) }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun record(own: Sheet, pane: GlassPane) {
        val shift = origin - CryoBackdrop.origin
        val image = if (source == Source.STREAM) CryoBackdrop.stream else CryoBackdrop.still
        if (source != Source.LIVE && image != null) {
            pane.aim(shift, if (source == Source.STREAM) CryoBackdrop.STREAM_SCALE else CryoBackdrop.SCALE)
            own.effect(null)
            own.record(requireDensity(), requireLayoutDirection(), pane.width.toInt(), pane.height.toInt()) {
                drawContext.canvas.nativeCanvas.drawRect(0f, 0f, pane.width, pane.height, GlassProgram.over(image, pane.values))
            }
        } else {
            val behind = CryoBackdrop.layer ?: return
            own.effect(pane.effect())
            own.record(requireDensity(), requireLayoutDirection(), pane.width.toInt(), pane.height.toInt()) {
                translate(-shift.x, -shift.y) { scale(1f / CryoBackdrop.SCALE, Offset.Zero) { drawLayer(behind) } }
            }
        }
    }

    override fun follow() {
        val own = sheet ?: return
        val now = pane ?: return
        if (source == Source.STREAM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) record(own, now)
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val position = coordinates.positionOnScreen()
        if (!position.isSpecified || position == origin) return
        pending = position
        //fundo que se mexe (vídeo, GIF): cada passo do vidro refaz a lente numa camada. Durante a troca de página ela só acompanha
        //passos grandes, e acerta a posição exata quando a página termina de entrar
        if (source == Source.LIVE && origin.isSpecified && SwapClock.isSwapping()) {
            val step = LENS_STEP_DP * requireDensity().density
            if (lensFrozenDuringSwap() || (abs(position.x - origin.x) < step && abs(position.y - origin.y) < step)) {
                settle()
                return
            }
        }
        move(position)
    }

    private fun move(position: Offset) {
        val first = !origin.isSpecified
        origin = position
        val own = sheet
        val now = pane
        if (first || own == null || now == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || source == Source.NONE) {
            if (first) invalidateDraw()
            return
        }
        record(own, now)
        requireView().redrawSoon()
    }

    private fun settle() {
        if (settling?.isActive == true || !isAttached) return
        settling = coroutineScope.launch {
            while (true) {
                val wait = SwapClock.settleAtMillis() - System.nanoTime() / 1_000_000
                if (wait <= 0) break
                delay(wait + 16)
            }
            if (pending != origin) move(pending)
        }
    }

    override fun onDetach() {
        CryoBackdrop.leave(this)
        sheet = null
        pane = null
        source = Source.NONE
        origin = Offset.Unspecified
        settling = null
    }
}

/** Passo mínimo (dp) para a lente acompanhar um vidro em movimento durante a troca de página, com o fundo se mexendo. */
private const val LENS_STEP_DP = 12f

/** Estilos que escalam ou giram os itens mexem a posição em todo quadro: a lente fica parada na entrada e acerta no fim. */
private fun lensFrozenDuringSwap(): Boolean = runCatching {
    when (AllSettings.cryoTransitionStyle.getValue()) {
        CryoTransitionStyle.JELLY, CryoTransitionStyle.ZOOM, CryoTransitionStyle.FLIP, CryoTransitionStyle.BOUNCE -> true
        else -> false
    }
}.getOrDefault(false)

/** As medidas de um vidro num tamanho, prontas para desenhar. */
private class GlassPane(look: GlassLook, private val shape: Shape, private val size: Size, density: Density, private val direction: LayoutDirection) {
    private val scale = density.density
    val width: Float = kotlin.math.ceil(size.width)
    val height: Float = kotlin.math.ceil(size.height)
    val rimWidth: Float = with(density) { RimWidth.toPx() }

    private val outline = shape.createOutline(size, direction, density)
    val rim: Outline = shape.createOutline(Size(size.width - rimWidth, size.height - rimWidth), direction, density)

    /** Cantos redondos e iguais: o desenho num passo só cobre estes, que são quase todos. */
    val round: Boolean
    private val radius: Float

    private val inset = rimWidth + with(density) { 1.dp.toPx() }
    private val innerInset = rimWidth + with(density) { 3.dp.toPx() }
    private val ringWidth = with(density) { 1.2.dp.toPx() }
    private val innerRingWidth = with(density) { 1.6.dp.toPx() }
    private val ring = if (look.ring > 0f && size.minDimension > inset * 4) look.ring else 0f
    private val innerRing = if (look.innerRing > 0f && size.minDimension > innerInset * 4) look.innerRing else 0f
    private val band = min(size.height * 0.6f, with(density) { 44.dp.toPx() }).coerceAtLeast(1f)
    private val cornerEnd = with(density) { Offset(min(size.width * 0.55f, 260.dp.toPx()), min(size.height * 0.9f, 200.dp.toPx())) }

    init {
        val corner = when (outline) {
            is Outline.Rectangle -> 0f
            is Outline.Rounded -> outline.roundRect.run { topLeftCornerRadius.x.takeIf { r -> listOf(topLeftCornerRadius, topRightCornerRadius, bottomLeftCornerRadius, bottomRightCornerRadius).all { abs(it.x - r) < 0.5f && abs(it.y - r) < 0.5f } } }
            is Outline.Generic -> null
        }
        round = corner != null
        radius = (corner ?: 0f).coerceAtMost(size.minDimension / 2f)
    }

    fun fits(size: Size, density: Density, direction: LayoutDirection) = this.size == size && scale == density.density && this.direction == direction

    /** Os números do desenho (a lista k do [GLASS_SHADER]). */
    val values: FloatArray = FloatArray(40).also { k ->
        val edge = min(with(density) { 24.dp.toPx() }, size.minDimension * 0.34f).coerceAtLeast(2f)
        fun put(at: Int, a: Float, b: Float, c: Float, d: Float) { k[at * 4] = a; k[at * 4 + 1] = b; k[at * 4 + 2] = c; k[at * 4 + 3] = d }
        fun put(at: Int, c: Color) = put(at, c.red * c.alpha, c.green * c.alpha, c.blue * c.alpha, c.alpha)
        val far = cornerEnd.getDistanceSquared().coerceAtLeast(1f)
        put(0, size.width, size.height, radius, edge)
        put(1, edge * 0.7f, 0.12f, 1f / band, 1f)
        put(2, 0f, 0f, cornerEnd.x / far, cornerEnd.y / far)
        put(3, look.top)
        put(4, look.bottom)
        put(5, look.frostTop, look.frostMiddle, look.frostBottom, look.corner)
        put(6, look.sheenTop, look.sheenMiddle, look.sheenBottom, if (ring > 0f || innerRing > 0f) innerInset + innerRingWidth + 1f else 0f)
        put(7, look.ice.red, look.ice.green, look.ice.blue, 0f)
        put(8, inset, radius.coerceAtMost(size.minDimension / 2f - inset), ringWidth / 2f, ring)
        put(9, innerInset, radius.coerceAtMost(size.minDimension / 2f - innerInset), innerRingWidth / 2f, innerRing)
    }

    /** Aponta o vidro para o lugar do fundo que está atrás dele. */
    fun aim(shift: Offset, scale: Float) { values[7] = scale; values[8] = shift.x; values[9] = shift.y }

    private var effect: RenderEffect? = null

    /** O mesmo desenho por cima de uma camada (fundo que se mexe): nela o fundo já está no lugar. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun effect(): RenderEffect = effect ?: run { aim(Offset.Zero, 1f); GlassProgram.effect(values).also { effect = it } }

    /** O tom, a película e as duas faixas só mudam de cima para baixo: viram um degradê só. */
    private val column: Brush by lazy(LazyThreadSafetyMode.NONE) {
        val h = size.height
        val stops = (0..4).map { it * band / 4f } + (0..4).map { h - it * band / 4f } + listOf(h / 2f)
        Brush.verticalGradient(*stops.map { (it / h).coerceIn(0f, 1f) }.distinct().sorted().map { it to look.column(it, h, band) }.toTypedArray())
    }
    private val light: Brush = Brush.linearGradient(listOf(Color.White.copy(alpha = look.corner), Color.Transparent), start = Offset.Zero, end = cornerEnd)
    private val rings: List<Triple<Outline, Float, Pair<Float, Float>>> = listOf(Triple(inset, ringWidth, ring), Triple(innerInset, innerRingWidth, innerRing))
        .filter { it.third > 0f }.map { (at, wide, alpha) -> Triple(shape.createOutline(Size(size.width - at * 2, size.height - at * 2), direction, density), at, wide to alpha) }

    /** Sem os programas da GPU (Android 12 ou menos, dentro do jogo, cantos diferentes): poucas camadas, com o mesmo resultado. */
    fun DrawScope.paintInParts() {
        drawOutline(outline, column)
        drawOutline(outline, light)
        for ((ring, at, line) in rings) translate(at, at) { drawOutline(ring, Color.White.copy(alpha = line.second), style = Stroke(line.first)) }
    }
}

/** A cor da coluna do vidro na altura [at] (0 a 1), com o tom, a película e as faixas somados. */
internal fun GlassLook.column(at: Float, height: Float, band: Float): Color {
    var r = 0f; var g = 0f; var b = 0f; var a = 0f
    fun over(cr: Float, cg: Float, cb: Float, ca: Float) { val k = 1f - ca; r = cr + r * k; g = cg + g * k; b = cb + b * k; a = ca + a * k }
    fun mix(x: Float, y: Float, t: Float) = x + (y - x) * t
    val fill = mix(top.alpha, bottom.alpha, at)
    over(mix(top.red * top.alpha, bottom.red * bottom.alpha, at), mix(top.green * top.alpha, bottom.green * bottom.alpha, at), mix(top.blue * top.alpha, bottom.blue * bottom.alpha, at), fill)
    if (at < 0.5f) mix(frostTop, frostMiddle, at * 2f).let { over(it, it, it, it) }
    else { val t = at * 2f - 1f; over(mix(frostMiddle, ice.red * frostBottom, t), mix(frostMiddle, ice.green * frostBottom, t), mix(frostMiddle, ice.blue * frostBottom, t), mix(frostMiddle, frostBottom, t)) }
    val y = at * height
    val u = (y / band).coerceAtMost(1f)
    (if (u < 0.5f) mix(sheenTop, sheenMiddle, u * 2f) else mix(sheenMiddle, 0f, u * 2f - 1f)).let { over(it, it, it, it) }
    val down = sheenBottom * ((y - height) / band + 1f).coerceIn(0f, 1f)
    over(ice.red * down, ice.green * down, ice.blue * down, down)
    return if (a <= 0f) Color.Transparent else Color((r / a).coerceIn(0f, 1f), (g / a).coerceIn(0f, 1f), (b / a).coerceIn(0f, 1f), a.coerceIn(0f, 1f))
}

/** Os programas do vidro, compilados uma vez só para todos os painéis. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object GlassProgram {
    private fun compile(refracts: Boolean) = RuntimeShader(agslSource(glassShader(refracts)))
    private fun paint(shader: Shader) = Paint().apply { this.shader = shader; isDither = true }

    private val plain by lazy(LazyThreadSafetyMode.NONE) { compile(false) }
    private val plainPaint by lazy(LazyThreadSafetyMode.NONE) { paint(plain) }
    private val over by lazy(LazyThreadSafetyMode.NONE) { compile(true) }
    private val overPaint by lazy(LazyThreadSafetyMode.NONE) { paint(over) }
    private val live by lazy(LazyThreadSafetyMode.NONE) { compile(true) }
    private var behind: BitmapShader? = null

    //cada gravação guarda uma cópia dos valores: o mesmo programa e o mesmo pincel servem para todos

    fun plain(values: FloatArray): Paint {
        plain.setFloatUniform("k", values)
        return plainPaint
    }

    fun over(still: BitmapShader, values: FloatArray): Paint {
        if (behind !== still) { over.setInputShader("content", still); behind = still }
        over.setFloatUniform("k", values)
        return overPaint
    }

    fun effect(values: FloatArray): RenderEffect {
        live.setFloatUniform("k", values)
        return RenderEffect.createRuntimeShaderEffect(live, "content")
    }
}

/**
 * O vidro inteiro. Lente: distância até a borda de um retângulo redondo; perto dela o fundo é puxado para dentro seguindo a normal
 * (perfil de lente circular), com as cores separadas de leve, e a borda virada para a luz (em cima à esquerda) acende. Depois vêm, na
 * ordem, o tom do tema, a película, a luz do canto, as faixas de cima e de baixo e os dois aros.
 *
 * k: 0 = tamanho, canto, borda que entorta; 1 = força, dispersão, 1/faixa, escala do fundo; 2 = lugar no fundo, luz do canto;
 * 3 e 4 = tom de cima e de baixo; 5 = película e luz; 6 = faixas e até onde vão os aros; 7 = cor do gelo; 8 e 9 = aros (recuo,
 * canto, meia espessura, força). As cores chegam já multiplicadas pela transparência.
 */
internal fun glassShader(refracts: Boolean): String = """
${if (refracts) "uniform shader content;" else ""}
uniform float4 k[10];

float edgeOf(float2 q, float r) {
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

half4 over(half4 under, half4 top) {
    return top + under * (1.0 - top.a);
}

half4 main(float2 p) {
    float2 c = k[0].xy * 0.5;
    float2 rel = p - c;
    float2 q = abs(rel) - (c - float2(k[0].z));
    float d = edgeOf(q, k[0].z);
    // fora do retângulo redondo não desenha nada (borda suavizada em 1 px)
    half cover = half(clamp(0.5 - d, 0.0, 1.0));
    if (cover <= 0.0) {
        return half4(0.0);
    }
    half4 col = half4(0.0);
${if (refracts) """
    float t = clamp(1.0 + d / k[0].w, 0.0, 1.0);
    float2 at = (p + k[2].xy) * k[1].w;
    if (t > 0.0) {
        float2 s = float2(rel.x >= 0.0 ? 1.0 : -1.0, rel.y >= 0.0 ? 1.0 : -1.0);
        float2 n;
        if (q.x > 0.0 && q.y > 0.0) {
            n = normalize(q) * s;
        } else if (q.x > q.y) {
            n = float2(s.x, 0.0);
        } else {
            n = float2(0.0, s.y);
        }
        float2 off = -n * (k[1].x * k[1].w * (1.0 - sqrt(max(1.0 - t * t, 0.0))));
        half4 g = content.eval(at + off);
        half4 r = content.eval(at + off * (1.0 + k[1].y));
        half4 b = content.eval(at + off * (1.0 - k[1].y));
        col = half4(r.r, g.g, b.b, g.a);
        float lit = clamp(dot(n, float2(-0.5145, -0.8575)), 0.0, 1.0);
        float back = clamp(dot(n, float2(0.5145, 0.8575)), 0.0, 1.0);
        half glow = half(smoothstep(0.55, 1.0, t) * (lit * lit * 0.42 + back * back * 0.16));
        col.rgb = min(col.rgb + half3(glow * (col.a + 0.35)), half3(1.0));
        col.a = max(col.a, glow);
    } else {
        col = content.eval(at);
    }
""" else ""}
    float y = p.y / k[0].y;
    col = over(col, half4(mix(k[3], k[4], y)));
    half4 ice = half4(half3(k[7].rgb), 1.0);
    if (y < 0.5) {
        col = over(col, half4(half(mix(k[5].x, k[5].y, y * 2.0))));
    } else {
        col = over(col, mix(half4(half(k[5].y)), ice * half(k[5].z), half(y * 2.0 - 1.0)));
    }
    col = over(col, half4(half(k[5].w * (1.0 - clamp(dot(p, k[2].zw), 0.0, 1.0)))));
    float u = min(p.y * k[1].z, 1.0);
    float sheen = u < 0.5 ? mix(k[6].x, k[6].y, u * 2.0) : k[6].y * (2.0 - u * 2.0);
    col = over(col, half4(half(sheen)));
    col = over(col, ice * half(k[6].z * clamp((p.y - k[0].y) * k[1].z + 1.0, 0.0, 1.0)));
    if (d > -k[6].w) {
        float one = edgeOf(abs(rel) - (c - float2(k[8].x + k[8].y)), k[8].y);
        col = over(col, half4(half(k[8].w * clamp(k[8].z + 0.5 - abs(one), 0.0, 1.0))));
        float two = edgeOf(abs(rel) - (c - float2(k[9].x + k[9].y)), k[9].y);
        col = over(col, half4(half(k[9].w * clamp(k[9].z + 0.5 - abs(two), 0.0, 1.0))));
    }
    return col * cover;
}
"""
