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
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.SystemClock
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutDirection
import androidx.compose.ui.node.requireView
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.utils.animation.SwapClock
import com.russoviller.cryogenic.utils.logging.Logger
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil

/*
 * Liquid Glass de verdade (Android 13+): o fundo do launcher é gravado, desfocado uma vez só, e cada painel de vidro lê esse
 * resultado num shader AGSL na GPU (ver CryoGlassPane.kt), que entorta o fundo perto das bordas (lente), separa um pouco as cores
 * (dispersão) e acende a borda onde a "luz" bate. No Android 12 ou menos fica o vidro só translúcido.
 */

/** Só para testes: adapta o texto dos shaders ao compilador do ambiente de teste. */
internal var agslSource: (String) -> String = { it }

/** Fundo do launcher gravado para os vidros refratarem. */
object CryoBackdrop {
    /** Shaders AGSL (RuntimeShader) existem a partir do Android 13. */
    val supported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** O fundo é guardado já desfocado e na metade do tamanho: depois do desfoque a diferença não aparece, e é um quarto dos pontos. */
    internal const val SCALE = 0.5f
    /** O que se mexe é refeito trinta vezes por segundo: um terço, e já desfocado, dá na mesma e pesa menos da metade. */
    internal const val STREAM_SCALE = 1f / 3f

    /** O desfoque leve (dp) atrás do vidro: limpo, mas sem o fundo competir com o texto. */
    internal val Frost = 3.dp

    var layer by mutableStateOf<GraphicsLayer?>(null)
        private set

    /** O mesmo fundo numa imagem, enquanto ele está parado: cada vidro só lê dela, sem camada nem desfoque próprios. */
    internal var still by mutableStateOf<BitmapShader?>(null)
        private set

    /** O fundo está se mexendo (vídeo, GIF) e os vidros leem dele por uma imagem só, [stream]. */
    internal var streaming by mutableStateOf(false)
        private set

    /** Essa imagem. Ela troca o tempo todo: em vez de redesenhar os vidros, cada troca chama quem está na [followers]. */
    internal var stream: BitmapShader? = null
        private set
    private val followers = ArrayList<Follower>()

    internal interface Follower {
        /** [stream] trocou: grava só o vidro de novo, no quadro que já está sendo feito */
        fun follow()
    }

    internal fun join(follower: Follower) { if (follower !in followers) followers.add(follower) }
    internal fun leave(follower: Follower) { followers.remove(follower) }

    /** algum vidro está lendo de [stream], ou ainda vai passar a ler */
    internal val watched: Boolean get() = !streaming || followers.isNotEmpty()

    /** Canto superior esquerdo do fundo na tela. */
    var origin by mutableStateOf(Offset.Zero)
        private set

    /** Fontes gravando ao mesmo tempo (ex.: launcher atrás + editor de HUD em tela cheia): a mais nova manda. */
    private class Source(val owner: Owner, var layer: GraphicsLayer, var origin: Offset, var still: BitmapShader? = null, var stream: BitmapShader? = null)
    private val sources = ArrayList<Source>()

    internal interface Owner {
        /** solta as imagens do fundo que se mexe; elas voltam no próximo desenho dele */
        fun letGo()
    }

    /** Os vidros leem (ou vão ler) do fundo de [owner]? */
    internal fun leads(owner: Owner): Boolean = sources.none { it.owner === owner } || sources.last().owner === owner

    /** O fundo foi desenhado de novo: a imagem parada dele não vale mais. [stream] = a de agora, se ele se mexe sem parar. */
    internal fun publish(owner: Owner, layer: GraphicsLayer, origin: Offset, stream: BitmapShader? = null) {
        val entry = sources.firstOrNull { it.owner === owner }?.also { it.layer = layer; it.origin = origin; it.still = null; it.stream = stream }
            ?: Source(owner, layer, origin, stream = stream).also { sources.add(it) }
        //só a fonte mais nova aparece nos vidros; as de baixo só ficam guardadas
        if (sources.last() === entry) apply(entry)
    }

    /** O fundo parou, e esta é a imagem dele. */
    internal fun rest(owner: Owner, still: BitmapShader) {
        val entry = sources.firstOrNull { it.owner === owner } ?: return
        entry.still = still
        entry.stream = null
        if (sources.last() === entry) apply(entry)
    }

    /** Chegou uma imagem mais nova do fundo que se mexe. */
    internal fun flow(owner: Owner, stream: BitmapShader) {
        val entry = sources.firstOrNull { it.owner === owner } ?: return
        entry.stream = stream
        if (sources.last() === entry) apply(entry)
    }

    /** O Launcher saiu da tela: a memória dessas imagens fica livre para o jogo. */
    fun trim() {
        for (source in sources) { source.owner.letGo(); source.stream = null }
        apply(sources.lastOrNull())
    }

    internal fun withdraw(owner: Owner) {
        val wasTop = sources.lastOrNull()?.owner === owner
        sources.removeAll { it.owner === owner }
        if (wasTop) apply(sources.lastOrNull())   //ao fechar uma tela por cima, a lente volta para o fundo que estava por baixo
    }

    //sem se inscrever no que lê: isto roda dentro do desenho do fundo, e a foto pronta faria o fundo se desenhar de novo, tirar outra
    //foto, e assim sem parar
    private fun apply(source: Source?) = Snapshot.withoutReadObservation {
        if (layer !== source?.layer) layer = source?.layer
        if (still !== source?.still) still = source?.still
        if (source != null && origin != source.origin) origin = source.origin
        val image = source?.stream
        if (image !== stream) {
            val known = stream != null && image != null
            stream = image
            if (known) for (i in followers.indices) followers[i].follow() else streaming = image != null
        }
    }

    /** Vidro líquido real ativo agora (Liquid Glass ligado, Android 13+ e fundo gravado). */
    val active: Boolean get() = supported && CryoLiquid.on && layer != null
}

/**
 * No fundo do launcher (imagem, vídeo ou wallpaper animado): grava o que é desenhado para os vidros. [moving] = vídeo, que muda
 * sem avisar e nunca vira uma imagem parada.
 */
fun Modifier.cryoBackdropSource(enabled: Boolean = true, moving: Boolean = false): Modifier =
    //a camada em volta separa o fundo da neve e do resto: antes cada floco fazia o fundo ser gravado de novo, e todos os vidros com ele
    if (!CryoBackdrop.supported || !enabled) this else this.graphicsLayer().then(BackdropSourceElement(moving))

private data class BackdropSourceElement(val moving: Boolean) : ModifierNodeElement<BackdropSourceNode>() {
    override fun create() = BackdropSourceNode(moving)
    override fun update(node: BackdropSourceNode) {
        if (node.moving == moving) return
        node.moving = moving
        node.restart()
        node.invalidateDraw()
    }
}

private class BackdropSourceNode(var moving: Boolean) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode,
    CompositionLocalConsumerModifierNode, CryoBackdrop.Owner {
    private var context: GraphicsContext? = null
    private var full: GraphicsLayer? = null
    private var soft: GraphicsLayer? = null
    /** guarda o resultado do desfoque: ele é feito uma vez, por mais vidros que leiam */
    private var shared: GraphicsLayer? = null
    /** o fundo desfocado que vira imagem quando ele se mexe */
    private var thin: GraphicsLayer? = null
    private var blur = 0f
    private var origin = Offset.Zero
    private var drawnAt = 0L
    private var resting: Job? = null

    /** se mexe sem parar: um vídeo, ou um GIF (quando começou, e se já dá para ter certeza) */
    private var since = 0L
    private var alive = false
    private var mirror: BackdropMirror? = null
    private var mirroredAt = 0L
    private var failures = 0

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val position = coordinates.positionOnScreen()
        if (position.isSpecified && position != origin) {
            origin = position
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        //leitura do estado aqui: ligar/desligar o Liquid Glass redesenha este nó
        if (!CryoLiquid.on) {
            CryoBackdrop.withdraw(this@BackdropSourceNode)
            letGo()
            drawContent()
            return
        }
        val graphics = context ?: currentValueOf(LocalGraphicsContext).also { context = it }
        val content = full ?: graphics.createGraphicsLayer().also { full = it }
        val blurred = soft ?: graphics.createGraphicsLayer().also { soft = it }
        val result = shared ?: graphics.createGraphicsLayer().also { it.compositingStrategy = CompositingStrategy.Offscreen; shared = it }
        content.record { this@draw.drawContent() }
        drawLayer(content)
        val half = shrunk(CryoBackdrop.SCALE)
        val frost = CryoBackdrop.Frost.toPx()
        if (frost != blur) {
            blur = frost
            blurred.renderEffect = blurAt(CryoBackdrop.SCALE)
            thin?.renderEffect = blurAt(CryoBackdrop.STREAM_SCALE)
        }
        blurred.record(half) { scale(CryoBackdrop.SCALE, Offset.Zero) { drawLayer(content) } }
        result.record(half) { drawLayer(blurred) }
        val now = SystemClock.uptimeMillis()
        if (now - drawnAt > PAUSE_MS) since = now
        if (moving || now - since > ALIVE_MS) alive = true
        CryoBackdrop.publish(this@BackdropSourceNode, result, origin, if (alive) flow(graphics, content, now) else null)
        drawnAt = now
        rest()
    }

    /** A imagem que os vidros leem agora, e já pede a próxima. null = ainda não tem nenhuma, ou este aparelho não faz. */
    private fun DrawScope.flow(graphics: GraphicsContext, content: GraphicsLayer, now: Long): BitmapShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || failures >= TRIES || !CryoBackdrop.leads(this@BackdropSourceNode)) return null
        return runCatching {
            val small = shrunk(CryoBackdrop.STREAM_SCALE)
            if (mirror?.let { it.width != small.width || it.height != small.height } == true) letGo()
            val own = mirror ?: BackdropMirror(small.width, small.height).also { mirror = it }
            val blurred = thin ?: graphics.createGraphicsLayer().also { it.renderEffect = blurAt(CryoBackdrop.STREAM_SCALE); thin = it }
            blurred.record(small) { scale(CryoBackdrop.STREAM_SCALE, Offset.Zero) { drawLayer(content) } }
            val image = own.latest()
            if (image != null) failures = 0
            if (now - mirroredAt >= STEP_MS && CryoBackdrop.watched) {
                own.ask(this, layoutDirection, blurred)
                mirroredAt = now
            }
            image
        }.onFailure {
            failures++
            letGo()
            Logger.warning("CryoBackdrop", "Each glass reads the moving wallpaper by itself", it)
        }.getOrNull()
    }

    /** Outro wallpaper: o jeito de ler dele se decide de novo. */
    fun restart() {
        alive = false
        since = 0L
        letGo()
    }

    override fun letGo() {
        val own = mirror ?: return
        mirror = null
        mirroredAt = 0L
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { own.close() }
    }

    private fun DrawScope.shrunk(by: Float) = IntSize(ceil(size.width * by).toInt().coerceAtLeast(1), ceil(size.height * by).toInt().coerceAtLeast(1))

    /** O desfoque que dá, com o fundo encolhido [by] vezes, o mesmo que [blur] no tamanho inteiro (o Android soma meio ponto na conta). */
    private fun blurAt(by: Float): BlurEffect {
        val radius = (((0.57735f * blur + 0.5f) * by - 0.5f) / 0.57735f).coerceAtLeast(0.1f)
        return BlurEffect(radius, radius, TileMode.Clamp)
    }

    /** Espera o fundo ficar quieto e a página terminar de entrar, e tira a foto dele para os vidros. */
    private fun rest() {
        if (resting?.isActive == true || !isAttached || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        resting = coroutineScope.launch {
            while (true) {
                val left = drawnAt + REST_MS - SystemClock.uptimeMillis()
                if (left > 0) delay(left)
                else if (SwapClock.isSwapping() || CryoInterface2.morphing || CryoInterface2.playing) delay(60)
                else if (!alive) break
                else {
                    catchUp()
                    if (moving) return@launch
                    //um GIF que parou na troca de página volta logo; se não voltou, era outra coisa mexendo no fundo
                    val last = drawnAt
                    delay(ALIVE_MS)
                    if (last == drawnAt) alive = false
                }
            }
            val result = shared?.takeIf { CryoLiquid.on } ?: return@launch
            runCatching {
                val image = result.toImageBitmap().asAndroidBitmap()
                CryoBackdrop.rest(this@BackdropSourceNode, BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { filterMode = BitmapShader.FILTER_MODE_LINEAR })
                letGo()
            }.onFailure { Logger.warning("CryoBackdrop", "The wallpaper stays live behind the glass", it) }
        }
    }

    /** O vídeo parou: os vidros ficam com o último quadro dele, e não com um de antes. */
    private suspend fun catchUp() {
        val last = thin ?: return
        if (!CryoLiquid.on || requireView().windowVisibility != View.VISIBLE || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        repeat(2) {
            val own = mirror ?: return
            runCatching { own.latest()?.let { CryoBackdrop.flow(this, it) }; own.ask(requireDensity(), requireLayoutDirection(), last) }
            delay(60)
        }
        mirror?.let { own -> runCatching { own.latest()?.let { CryoBackdrop.flow(this, it) } } }
        requireView().redrawSoon()
    }

    override fun onDetach() {
        CryoBackdrop.withdraw(this)
        restart()
        listOf(full, soft, shared, thin).forEach { layer -> layer?.let { context?.releaseGraphicsLayer(it) } }
        full = null; soft = null; shared = null; thin = null
        blur = 0f
        context = null
        resting = null
        drawnAt = 0L
    }

    private companion object {
        const val REST_MS = 160L
        /** mais que isso sem desenhar já é uma parada; e desenhando sem parar por esse tempo, é um GIF, e não só uma transição */
        const val PAUSE_MS = 300L
        const val ALIVE_MS = 2_500L
        /** atrás do vidro, 30 quadros por segundo bastam, mesmo com um vídeo de 60 */
        const val STEP_MS = 28L
        const val TRIES = 3
    }
}

/**
 * true: os vidros abaixo deste ponto deixam de refratar o wallpaper e mostram o que está realmente
 * atrás deles (ex.: a barra lateral sendo arrastada por cima da página).
 */
val LocalCryoLensOff = androidx.compose.runtime.compositionLocalOf { false }

/**
 * Efeito da lente do Liquid Glass para quem grava o próprio fundo (ex.: troca rápida de versão,
 * que refrata a tela inicial em vez do wallpaper puro).
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun cryoLensEffect(w: Int, h: Int, radius: Float, edge: Float, frost: Float): androidx.compose.ui.graphics.RenderEffect =
    LensEffects.get(w, h, radius, edge, frost)

/**
 * Efeitos da lente reaproveitados: o shader AGSL era compilado de novo para cada painel que
 * aparecia (dezenas por página), no mesmo quadro da troca. Agora ele é compilado uma vez e o
 * efeito pronto é reaproveitado entre painéis do mesmo tamanho.
 */
private object LensEffects {
    private var shader: Any? = null
    private val cache = object : LinkedHashMap<Long, androidx.compose.ui.graphics.RenderEffect>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, androidx.compose.ui.graphics.RenderEffect>?) = size > 48
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun get(w: Int, h: Int, radius: Float, edge: Float, frost: Float): androidx.compose.ui.graphics.RenderEffect {
        val key = (w.toLong() shl 40) xor (h.toLong() shl 20) xor (radius.toInt().toLong() shl 8) xor edge.toInt().toLong()
        cache[key]?.let { return it }
        val runtime = (shader as? RuntimeShader) ?: RuntimeShader(agslSource(LENS_SHADER)).also { shader = it }
        //o efeito guarda uma cópia dos valores: o mesmo shader serve para todos os tamanhos
        runtime.setFloatUniform("size", w.toFloat(), h.toFloat())
        runtime.setFloatUniform("radius", radius)
        runtime.setFloatUniform("edge", edge)
        runtime.setFloatUniform("strength", edge * 0.7f)
        runtime.setFloatUniform("dispersion", 0.12f)
        val lensEffect = RenderEffect.createRuntimeShaderEffect(runtime, "content")
        //desfoque leve antes da lente: vidro limpo, mas sem o fundo competir com o texto
        val blur = RenderEffect.createBlurEffect(frost, frost, Shader.TileMode.CLAMP)
        return RenderEffect.createChainEffect(lensEffect, blur).asComposeRenderEffect().also { cache[key] = it }
    }
}

/**
 * Lente: SDF de retângulo arredondado. Perto da borda o fundo é puxado para dentro seguindo a
 * normal (perfil de lente circular), com as cores separadas de leve; a borda virada para a luz
 * (em cima à esquerda) ganha um brilho, e a de baixo um reflexo mais fraco.
 */
internal const val LENS_SHADER = """
uniform shader content;
uniform float2 size;
uniform float radius;
uniform float edge;
uniform float strength;
uniform float dispersion;

half4 main(float2 p) {
    float2 c = size * 0.5;
    float2 rel = p - c;
    float2 q = abs(rel) - (c - float2(radius));
    float outside = length(max(q, float2(0.0)));
    float d = outside + min(max(q.x, q.y), 0.0) - radius;
    float inside = -d;
    float t = clamp(1.0 - inside / edge, 0.0, 1.0);

    float2 s = float2(rel.x >= 0.0 ? 1.0 : -1.0, rel.y >= 0.0 ? 1.0 : -1.0);
    float2 n;
    if (q.x > 0.0 && q.y > 0.0) {
        n = normalize(q) * s;
    } else if (q.x > q.y) {
        n = float2(s.x, 0.0);
    } else {
        n = float2(0.0, s.y);
    }

    float bend = 1.0 - sqrt(max(1.0 - t * t, 0.0));
    float2 off = -n * strength * bend;

    half4 g = content.eval(p + off);
    half4 r = content.eval(p + off * (1.0 + dispersion));
    half4 b = content.eval(p + off * (1.0 - dispersion));
    half4 col = half4(r.r, g.g, b.b, g.a);

    float rim = smoothstep(0.55, 1.0, t);
    float lit = clamp(dot(n, normalize(float2(-0.6, -1.0))), 0.0, 1.0);
    float back = clamp(dot(n, normalize(float2(0.6, 1.0))), 0.0, 1.0);
    half glow = half(rim * (lit * lit * 0.42 + back * back * 0.16));
    col.rgb = col.rgb + half3(glow) * col.a + half3(glow * 0.35);
    col.a = max(col.a, glow);
    // fora do retângulo arredondado não desenha nada (borda suavizada em 1 px): sem isso os cantos
    // mostravam um quadrado reto e bem transparente (fundo refratado + brilho da borda)
    half cover = half(clamp(0.5 - d, 0.0, 1.0));
    return col * cover;
}
"""

// ------------------------------------------------------------------ onda da cutscene

/**
 * Onda de choque da cutscene sobre a interface (Android 13+): um anel que se expande a partir do
 * centro e entorta a interface por onde passa, com as cores separadas.
 */
@androidx.compose.runtime.Composable
fun Modifier.cryoShockwave(
    radiusFraction: () -> Float,
    amplitude: () -> Float,
    /** centro da onda na janela (null = centro da tela) */
    centerInWindow: () -> Offset? = { null },
    /** quanto a borda ondula (a abertura da cena não é um círculo perfeito) */
    wobble: () -> Float = { 0f },
    time: () -> Float = { 0f }
): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    val shader = androidx.compose.runtime.remember { RuntimeShader(agslSource(SHOCKWAVE_SHADER)) }
    val origin = androidx.compose.runtime.remember { floatArrayOf(0f, 0f) }
    return this
        .then(Modifier.onGloballyPositioned { c ->
            val p = c.positionInWindow()
            origin[0] = p.x
            origin[1] = p.y
        })
        .graphicsLayer {
        val a = amplitude()
        if (a <= 0.01f || size.minDimension <= 0f) {
            renderEffect = null
            return@graphicsLayer
        }
        val c = centerInWindow()
        if (c != null) shader.setFloatUniform("uCenter", c.x - origin[0], c.y - origin[1])
        else shader.setFloatUniform("uCenter", size.width / 2f, size.height / 2f)
        shader.setFloatUniform("uRadius", size.maxDimension * radiusFraction())
        shader.setFloatUniform("uWidth", 46.dp.toPx())
        shader.setFloatUniform("uAmp", a * 14.dp.toPx())
        shader.setFloatUniform("uWobble", wobble())
        shader.setFloatUniform("uTime", time())
        renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }
}

internal const val SHOCKWAVE_SHADER = """
uniform shader content;
uniform float2 uCenter;
uniform float uRadius;
uniform float uWidth;
uniform float uAmp;
uniform float uWobble;
uniform float uTime;

half4 main(float2 p) {
    float2 d = p - uCenter;
    float dist = length(d);
    float2 n = dist > 0.001 ? d / dist : float2(0.0);
    //a mesma borda ondulada que a cena desenha
    float a = atan(-d.y, d.x);
    float edge = uRadius * (1.0 + uWobble * (0.040 * sin(a * 3.0 + uTime * 1.9) + 0.026 * sin(a * 7.0 - uTime * 2.7) + 0.014 * sin(a * 13.0 + uTime * 3.9)));
    float x = (dist - edge) / uWidth;
    float w = exp(-x * x * 2.5);
    //atrás da frente, a interface ainda balança como água que acabou de ser tocada
    float back = max(-x, 0.0);
    float swell = sin(back * 2.3) * exp(-back * 0.42) * step(x, 0.0) * (1.0 - w);
    float off = (sin(x * 3.14159) * w + swell * 0.62) * uAmp;
    half4 g = content.eval(p - n * off);
    half4 r = content.eval(p - n * off * 1.14);
    half4 b = content.eval(p - n * off * 0.86);
    half4 col = half4(r.r, g.g, b.b, g.a);
    float light = w * 0.18 + max(cos(back * 2.3), 0.0) * exp(-back * 0.60) * step(x, 0.0) * (1.0 - w) * 0.07;
    col.rgb = col.rgb + half3(0.6, 0.85, 1.0) * half(light * min(uAmp / uWidth * 4.0, 1.0)) * col.a;
    return col;
}
"""
