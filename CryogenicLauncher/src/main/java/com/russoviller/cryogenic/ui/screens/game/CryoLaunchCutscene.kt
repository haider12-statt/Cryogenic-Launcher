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

import android.graphics.Matrix
import android.graphics.SweepGradient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.game.renderer.Renderers
import com.russoviller.cryogenic.game.version.installed.Version
import com.russoviller.cryogenic.game.version.installed.hasVulkanBackend
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.safeRadialGradient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val VISIBLE_SECONDS = 120
private val Warm = Color(0xFFFFB454)

/** Fonte da tela de abertura (Oxanium, licença OFL). O que ela não tem (chinês, árabe...) sai na fonte do sistema. */
internal val BootFont = FontFamily(Font(R.font.oxanium_semibold, FontWeight.SemiBold), Font(R.font.oxanium_extrabold, FontWeight.ExtraBold))

internal class BootCell(val label: String, val value: String, val icon: Int)
/** [fill] = quanto do mostrador acende; [hot] = passou do ponto (laranja) */
internal class BootDial(val label: String, val value: String, val unit: String, val fill: Float, val hot: Boolean)
internal class BootStep(val label: String, val icon: Int, val stage: BootStage)

/**
 * Se a instância vai rodar pela API Vulkan nativa do Minecraft (26.2+), devolve o texto
 * "Vulkan API x.y.z" com a versão exata do driver do aparelho; senão, null.
 * Mesma regra do GameHandler: "Vulkan" forçado na configuração, ou "padrão" com o jogo
 * já configurado em Vulkan no options.txt.
 */
private suspend fun describeNativeVulkan(version: Version): String? {
    if (!version.hasVulkanBackend()) return null
    val api = version.getGraphicsApi()
    val usesVulkan = when (api) {
        com.russoviller.cryogenic.game.version.installed.GraphicsApi.VULKAN -> true
        com.russoviller.cryogenic.game.version.installed.GraphicsApi.OPENGL -> false
        else -> {
            val options = java.io.File(version.getGameDir(), "options.txt")
            options.takeIf { it.isFile }?.useLines { lines ->
                lines.firstOrNull { it.startsWith("preferredGraphicsBackend:") }
            }?.contains("vulkan", ignoreCase = true) == true
        }
    }
    if (!usesVulkan) return null

    val record = com.russoviller.cryogenic.viewmodel.loadVulkanCheckRecord()
    val apiVersion = record?.apiVersion
        ?: runCatching {
            //Sem registro: nível de Vulkan que o sistema declara (sem o número de patch exato)
            val pm = com.russoviller.cryogenic.context.GlobalContext.packageManager
            pm.systemAvailableFeatures.firstOrNull { it.name == android.content.pm.PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
                ?.version?.let { v -> "${v ushr 22}.${(v ushr 12) and 0x3FF}.${v and 0xFFF}" }
        }.getOrNull()
    val driver = record?.takeIf { it.useTurnip }?.driverName?.let { " · $it" }.orEmpty()
    return if (apiVersion != null) "Vulkan API $apiVersion$driver" else "Vulkan API$driver"
}

@Composable
fun CryoLaunchCutscene(
    version: Version,
    gameRendering: Boolean,
    visible: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val close by rememberUpdatedState(onClose)
    var elapsed by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (elapsed < VISIBLE_SECONDS) { delay(1000L); elapsed++ }
        close()
    }

    val lite = remember { com.russoviller.cryogenic.utils.platform.modestDevice(context) }
    val info = remember(version) { version.getVersionInfo() }
    val loader = info?.primaryLoader
    val rendererName = remember(version) {
        val id = version.getRenderer()
        runCatching { Renderers.getRenderers().firstOrNull { it.getUniqueIdentifier() == id }?.getRendererName() }.getOrNull() ?: id
    }
    //Versões 26.2+ rodando pela API Vulkan nativa do jogo: não usam renderizador do Launcher
    var nativeApi by remember(version) { mutableStateOf<String?>(null) }
    var extra by remember(version) { mutableStateOf<BootExtra?>(null) }
    var live by remember { mutableStateOf<BootLive?>(null) }
    LaunchedEffect(version) { nativeApi = withContext(Dispatchers.IO) { runCatching { describeNativeVulkan(version) }.getOrNull() } }
    LaunchedEffect(version) { extra = withContext(Dispatchers.IO) { runCatching { readBootExtra(context, version, loader != null) }.getOrNull() } }
    LaunchedEffect(visible) {
        while (visible) { live = withContext(Dispatchers.IO) { runCatching { readBootLive(context) }.getOrNull() }; delay(2000L) }
    }

    val ram = version.getRamAllocation()
    val total = extra?.totalRamMb ?: 0
    fun gb(mb: Int) = String.format(Locale.US, "%.1f", mb / 1024f)
    val dials = listOfNotNull(
        BootDial(stringResource(R.string.cryo_cutscene_memory), gb(ram), if (total > 0) "/ ${gb(total)} GB" else "GB", if (total > 0) ram / total.toFloat() else 0f, total > 0 && ram > total * 0.7f),
        live?.let { BootDial(stringResource(R.string.cryo_cutscene_free_ram), gb(it.freeRamMb), "GB", if (total > 0) it.freeRamMb / total.toFloat() else 0f, it.freeRamMb < 1024) },
        live?.batteryC?.let { BootDial(stringResource(R.string.cryo_cutscene_temperature), String.format(Locale.US, "%.0f", it), "°C", (it - 15f) / 35f, it >= 43f) }
    )
    val cells = listOfNotNull(
        nativeApi?.let { BootCell(stringResource(R.string.cryo_cutscene_native_api), it, R.drawable.ic_gpu) } ?: BootCell(stringResource(R.string.cryo_cutscene_renderer), rendererName, R.drawable.ic_gpu),
        version.getJavaRuntime().takeIf { it.isNotBlank() }?.let { BootCell(stringResource(R.string.cryo_cutscene_java), it, R.drawable.ic_java) },
        extra?.let { BootCell(stringResource(R.string.cryo_cutscene_device), it.device, R.drawable.ic_cryo_phone) },
        extra?.let { BootCell("Android", it.android, R.drawable.ic_setting_launcher) },
        BootCell(stringResource(R.string.cryo_cutscene_resolution), "${AllSettings.resolutionRatio.state}%", R.drawable.ic_video_settings),
        extra?.mods?.let { BootCell(stringResource(R.string.cryo_cutscene_mods), it.toString(), R.drawable.ic_extension_outlined) }
    )
    val steps = listOfNotNull(
        BootStep(stringResource(R.string.cryo_cutscene_java), R.drawable.ic_java, BootStage.JAVA),
        loader?.let { BootStep(it.loader.displayName, R.drawable.ic_setting_launcher, BootStage.LOADER) },
        loader?.let { BootStep(stringResource(R.string.cryo_cutscene_mods), R.drawable.ic_extension_outlined, BootStage.MODS) },
        BootStep(if (nativeApi != null) "Vulkan" else rendererName, R.drawable.ic_gpu, BootStage.RENDERER),
        BootStep(stringResource(R.string.cryo_cutscene_minecraft), R.drawable.ic_sports_esports_filled, BootStage.MINECRAFT)
    )
    val stage by rememberBootStage()

    AnimatedVisibility(
        modifier = modifier,
        visible = visible,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(420)) + scaleOut(targetScale = 1.14f, animationSpec = tween(420))
    ) {
        CryoBootScreen(
            name = version.getVersionName(),
            minecraft = "MC ${info?.minecraftVersion ?: "?"}",
            loader = loader?.let { "${it.loader.displayName} ${it.version}".trim() } ?: "Vanilla",
            steps = steps, stage = stage, dials = dials, cells = cells, ready = gameRendering, elapsed = elapsed, onClose = onClose, lite = lite
        )
    }
}

/** A tela em si, só com o que ela mostra (dá para desenhar fora do jogo). */
@Composable
internal fun CryoBootScreen(
    name: String, minecraft: String, loader: String, steps: List<BootStep>, stage: Int, dials: List<BootDial>, cells: List<BootCell>,
    ready: Boolean, elapsed: Int, onClose: () -> Unit, lite: Boolean = false
) {
    //etapa atual e quanto dela já passou: cada uma se aproxima do fim sem nunca chegar, porque o jogo não diz quanto falta
    val done = if (ready) steps.size else steps.indexOfLast { it.stage.ordinal <= stage }.coerceAtLeast(0)
    val goalDone by rememberUpdatedState(done); val count by rememberUpdatedState(steps.size); val isReady by rememberUpdatedState(ready)
    val since = remember { mutableFloatStateOf(0f) }
    lateinit var turbine: TurbineState
    turbine = rememberTurbine({ if (isReady) 1f else (goalDone + 0.8f * (1f - exp(-(turbine.time - since.floatValue) / 9f))) / count.coerceAtLeast(1) }, ready, lite)
    LaunchedEffect(done) { since.floatValue = turbine.time }
    val ice0 = CryoGlassColors.Ice; val aurora0 = CryoGlassColors.Aurora; val deep = CryoGlassColors.Deep
    val tone by animateFloatAsState(if (ready) 1f else 0f, tween(500), label = "tone")
    //verde só no que conta o andamento (etapas, relógio e aviso); o resto fica nas cores do tema
    val go = lerp(ice0, CryoReady, tone); val goSoft = lerp(aurora0, Color(0xFFD7FFE6), tone)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        //mesma composição em qualquer tela: o que muda é o tamanho
        val base = LocalDensity.current; val k = min(maxHeight / 404.dp, maxWidth / 880.dp).coerceIn(0.6f, 1.6f)
        CompositionLocalProvider(LocalDensity provides Density(base.density * k, min(base.fontScale, 1.05f))) {
            Backdrop(turbine, ice0, aurora0, deep)
            BoxWithConstraints(Modifier.align(Alignment.Center).fillMaxWidth()) {
                val wheel: Dp = min(330.dp.value, maxWidth.value * 0.37f).dp
                Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 30.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(wheel), contentAlignment = Alignment.Center) {
                        CryoTurbine(turbine, Modifier.fillMaxSize())
                        Clock(Modifier.align(Alignment.BottomCenter).offset(y = 5.dp), elapsed, turbine, go)
                    }
                    Spacer(Modifier.width(24.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Heading(name, minecraft, loader, turbine, ice0, aurora0)
                        StageTrack(steps, done, ready, turbine, go, goSoft)
                        DataPanel(dials, cells, turbine, ice0, aurora0, deep)
                        Footer(ready, turbine, go, elapsed)
                    }
                }
            }
            CloseRing(Modifier.align(Alignment.TopEnd).padding(14.dp), elapsed, go, onClose)
        }
    }
}

/** aparece saindo da turbina, um depois do outro */
private fun Modifier.boot(state: TurbineState, order: Int): Modifier = graphicsLayer {
    val a = TurbineState.IGNITE - 0.05f + order * 0.075f; val u = overshoot(state.time, a, a + 0.50f, 1.25f)
    alpha = smooth(state.time, a, a + 0.26f); translationX = (1f - u) * -110.dp.toPx(); rotationY = (1f - u) * 42f; cameraDistance = 12f
    val k = 0.90f + 0.10f * u; scaleX = k; scaleY = k; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
}

@Composable
internal fun BootText(
    text: String, size: TextUnit, color: Color, modifier: Modifier = Modifier, strong: Boolean = true, spacing: TextUnit = 0.sp, italic: Boolean = false,
    align: TextAlign = TextAlign.Start, fit: TextUnit = TextUnit.Unspecified, brush: Brush? = null
) {
    var style = TextStyle(
        fontFamily = BootFont, fontWeight = if (strong) FontWeight.ExtraBold else FontWeight.SemiBold, fontSize = size, letterSpacing = spacing, textAlign = align,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal, lineHeight = size * 1.12f
    )
    style = if (brush != null) style.copy(brush = brush) else style.copy(color = color)
    Text(
        text, modifier, style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
        autoSize = if (fit != TextUnit.Unspecified) TextAutoSize.StepBased(minFontSize = fit, maxFontSize = size, stepSize = 0.25.sp) else null
    )
}

/** fundo: escurece o jogo por trás, luz fria vindo da turbina e o vento dela atravessando a tela */
@Composable
private fun Backdrop(state: TurbineState, ice: Color, aurora: Color, deep: Color) {
    //o fundo não muda: os três degradês viram uma imagem pequena esticada, em vez de três passadas na tela inteira a cada quadro
    Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = smooth(state.time, 0f, 0.3f) }.drawWithCache {
        val w = size.width; val h = size.height; val c = Offset(w * 0.20f, h * 0.5f)
        val shade = Brush.horizontalGradient(0f to Color(0xF5020409), 0.45f to lerp(deep, Color.Black, 0.55f).copy(alpha = 0.86f), 1f to Color.Black.copy(alpha = 0.62f))
        val cold = safeRadialGradient(0f to ice.copy(alpha = 0.26f), 0.5f to ice.copy(alpha = 0.08f), 1f to Color.Transparent, center = c, radius = h * 1.05f)
        val glow = safeRadialGradient(0f to aurora.copy(alpha = 0.16f), 1f to Color.Transparent, center = Offset(w * 0.96f, h * 1.05f), radius = h * 0.95f)
        val bw = (w / 6f).toInt().coerceAtLeast(1); val bh = (h / 6f).toInt().coerceAtLeast(1); val still = androidx.compose.ui.graphics.ImageBitmap(bw, bh)
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(still), Size(bw.toFloat(), bh.toFloat())) {
            scale(bw / w, bh / h, Offset.Zero) { drawRect(shade, size = Size(w, h)); drawRect(cold, size = Size(w, h)); drawRect(glow, size = Size(w, h)) }
        }
        onDrawBehind { drawImage(still, dstSize = androidx.compose.ui.unit.IntSize(kotlin.math.ceil(w).toInt(), kotlin.math.ceil(h).toInt()), filterQuality = androidx.compose.ui.graphics.FilterQuality.Low) }
    })
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height; val t = state.time; val on = smooth(t, 0.7f, 1.6f); if (h < 2f) return@Canvas
        val from = Offset(w * 0.20f, h * 0.5f)
        //fiapos de vento gelado
        for (i in 0 until (if (state.lite) 8 else 18)) {
            val seed = (i * 0.61803f) % 1f; val u = (t * (0.10f + 0.05f * (i % 4)) * (1f + state.rush) + seed) % 1f; val lane = ((i * 0.37f) % 1f) * 2f - 1f
            val x = from.x + w * 0.92f * u; val y = from.y + lane * h * (0.16f + 0.46f * u); val len = w * (0.03f + 0.05f * (i % 3) / 2f + 0.04f * state.rush)
            val a = sin(u * PI.toFloat()) * on * (0.10f + 0.10f * (i % 3) / 2f); val dy = lane * h * 0.46f / (w * 0.92f) * len
            val col = if (i % 3 == 0) aurora else ice
            for (q in 0..2) { val k = 1f - q * 0.34f; drawLine(col.copy(alpha = a * (0.35f + q * 0.10f)), Offset(x - len * k, y - dy * k), Offset(x, y), 1.4.dp.toPx(), StrokeCap.Round) }
        }
        //neve fina
        for (i in 0 until (if (state.lite) 8 else 22)) {
            val seed = (i * 0.7548f) % 1f; val u = (t * (0.035f + 0.02f * (i % 3)) + seed) % 1f; val x = ((i * 0.5698f) % 1f) * w + sin(t * 0.7f + i) * 12.dp.toPx() + u * w * 0.05f; val a = sin(u * PI.toFloat()) * on
            drawCircle((if (i % 4 == 0) aurora else Color.White).copy(alpha = 0.42f * a), (0.7f + 0.5f * (i % 3)).dp.toPx(), Offset(x, u * h))
        }
        //linha de luz correndo em cima e embaixo
        val th = 2.dp.toPx(); val open = smooth(t, 0f, 0.6f)
        for (side in 0..1) {
            val y = if (side == 0) 0f else h - th; val x = (((t * 0.16f) + side * 0.5f) % 1.4f - 0.2f) * w; val hx = if (side == 0) x else w - x
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, ice.copy(alpha = 0.55f), aurora.copy(alpha = 0.55f), Color.Transparent)), Offset(w * (1f - open) / 2f, y), Size(w * open, th))
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White, Color.Transparent), hx - w * 0.10f, hx + w * 0.10f), Offset(hx - w * 0.10f, y), Size(w * 0.20f, th), alpha = open)
        }
        //clarão da ignição
        val flash = if (t in TurbineState.IGNITE..(TurbineState.IGNITE + 0.35f)) 1f - (t - TurbineState.IGNITE) / 0.35f else 0f
        if (flash > 0f) drawRect(safeRadialGradient(0f to ice.copy(alpha = 0.45f * flash), 1f to Color.Transparent, center = from, radius = w * 0.75f))
    }
}

/** T+ no vão de baixo do mostrador */
@Composable
private fun Clock(modifier: Modifier, elapsed: Int, state: TurbineState, ice: Color) {
    Row(
        modifier.graphicsLayer { alpha = smooth(state.time, 0.9f, 1.3f); val k = 0.7f + 0.3f * overshoot(state.time, 0.9f, 1.4f); scaleX = k; scaleY = k }.clip(CircleShape).drawWithCache {
            val line = Brush.horizontalGradient(listOf(ice, ice.copy(alpha = 0.3f), ice)); val sw = 1.6.dp.toPx()
            onDrawBehind { drawRect(Color(0xF0060912)); drawRoundRect(line, Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), CornerRadius(size.height / 2f), style = Stroke(sw)) }
        }.padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BootText("T+", 11.sp, ice, spacing = 1.sp)
        BootText("%02d:%02d".format(Locale.US, elapsed / 60, elapsed % 60), 18.sp, Color.White, spacing = 1.sp)
    }
}

@Composable
private fun Heading(name: String, minecraft: String, loader: String, state: TurbineState, ice: Color, aurora: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.boot(state, 0), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Canvas(Modifier.size(22.dp, 11.dp)) {
                val n = 5; val bw = size.width / (n * 2 - 1)
                for (i in 0 until n) { val v = 0.30f + 0.70f * abs(sin(state.time * (3.1f + i * 0.83f) + i * 1.7f)); val bh = size.height * v; drawRoundRect(lerp(ice, aurora, i / 4f), Offset(i * bw * 2f, size.height - bh), Size(bw, bh), CornerRadius(bw / 2f)) }
            }
            BootText("SYS // BOOT SEQUENCE", 10.sp, ice, strong = false, spacing = 3.sp)
        }
        Box(Modifier.boot(state, 1)) {
            BootText("CRYO ENGINE", 37.sp, aurora, Modifier.graphicsLayer {
                val g = 1f - smooth(state.time, 1.5f, 1.9f); val beat = exp(-state.wave * 5f); translationX = (1.2f + 9f * g * sin(state.time * 71f) + 3f * beat).dp.toPx(); translationY = 1.2.dp.toPx(); alpha = 0.55f
            }.padding(end = 10.dp), italic = true, spacing = 1.sp)
            BootText("CRYO ENGINE", 37.sp, Color.White, Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                //um brilho atravessa o nome a cada onda da turbina
                val x = (state.wave / 0.9f) * size.width * 1.5f - size.width * 0.25f; val w = size.width * 0.16f
                if (state.wave < 0.95f) drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White, Color.Transparent), Offset(x - w, 0f), Offset(x + w, size.height * 0.6f)), blendMode = BlendMode.SrcAtop)
            }.padding(end = 10.dp), italic = true, spacing = 1.sp, brush = Brush.verticalGradient(listOf(Color.White, lerp(Color.White, ice, 0.35f), ice)))
        }
        Row(Modifier.boot(state, 2), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(4.dp, 18.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(ice, aurora))))
            BootText(name, 16.sp, Color.White, Modifier.weight(1f, fill = false), fit = 11.sp)
            Chip(minecraft, true, ice, aurora); Chip(loader, false, ice, aurora)
        }
    }
}

@Composable
private fun Chip(text: String, filled: Boolean, ice: Color, aurora: Color) {
    Box(Modifier.clip(CircleShape).drawWithCache {
        val fill = Brush.horizontalGradient(listOf(ice, aurora)); val sw = 1.dp.toPx()
        onDrawBehind {
            if (filled) drawRect(fill) else {
                drawRect(ice.copy(alpha = 0.10f)); drawRoundRect(fill, Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), CornerRadius(size.height / 2f), alpha = 0.75f, style = Stroke(sw))
            }
        }
    }.padding(horizontal = 11.dp, vertical = 3.5.dp)) { BootText(text, 11.sp, if (filled) CryoGlassColors.Deep else Color.White) }
}

/** etapas de verdade da abertura (lidas do log do jogo), com a energia correndo de uma para a outra */
@Composable
private fun StageTrack(steps: List<BootStep>, done: Int, ready: Boolean, state: TurbineState, ice: Color, aurora: Color) {
    val shown by animateFloatAsState(done.toFloat(), tween(650), label = "stage")
    Box(Modifier.fillMaxWidth().padding(top = 3.dp).boot(state, 3)) {
        Canvas(Modifier.fillMaxWidth().height(26.dp)) {
            val n = steps.size; if (n < 2) return@Canvas
            val cell = size.width / n; val y = size.height / 2f; val r = 13.dp.toPx(); val th = 3.dp.toPx(); val t = state.time
            for (i in 0 until n - 1) {
                val x0 = cell * (i + 0.5f) + r + 5.dp.toPx(); val x1 = cell * (i + 1.5f) - r - 5.dp.toPx(); if (x1 <= x0) continue
                drawLine(Color.White.copy(alpha = 0.12f), Offset(x0, y), Offset(x1, y), th, StrokeCap.Round)
                val f = (shown - i).coerceIn(0f, 1f); val a = lerp(ice, aurora, i / (n - 1f)); val b = lerp(ice, aurora, (i + 1f) / (n - 1f))
                if (f > 0f) { val e = x0 + (x1 - x0) * f; drawLine(a.copy(alpha = 0.25f), Offset(x0, y), Offset(e, y), th * 3f, StrokeCap.Round); drawLine(Brush.horizontalGradient(listOf(a, b), x0, x1), Offset(x0, y), Offset(e, y), th, StrokeCap.Round) }
                //pulso: nas que já passaram e na que está indo
                if (!ready && i <= done) for (q in 0..1) { val u = (t * 0.75f - i * 0.22f + q * 0.5f).let { it - kotlin.math.floor(it) }; val x = x0 + (x1 - x0) * u; val al = sin(u * PI.toFloat()) * (if (i == done) 0.95f else 0.6f); drawCircle(Color.White.copy(alpha = 0.28f * al), th * 1.7f, Offset(x, y)); drawCircle(Color.White.copy(alpha = al), th * 0.62f, Offset(x, y)) }
            }
            for (i in 0 until n) {
                val c = Offset(cell * (i + 0.5f), y); val on = (shown - i + 1f).coerceIn(0f, 1f); val now = !ready && i == done; val col = lerp(ice, aurora, i / (n - 1f))
                if (on > 0f) { val p = if (now) 0.5f + 0.5f * sin(t * 4f) else 0f; drawCircle(safeRadialGradient(0f to col.copy(alpha = (0.45f + 0.25f * p) * on), 1f to Color.Transparent, center = c, radius = r * (1.7f + 0.25f * p)), r * (1.7f + 0.25f * p), c) }
                drawCircle(Color(0xFF070B15), r, c)
                if (on > 0f && !now) drawCircle(Brush.linearGradient(listOf(lerp(col, Color.White, 0.25f), col), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r)), r, c, alpha = on)
                else drawCircle(Color.White.copy(alpha = 0.16f), r - 0.7.dp.toPx(), c, style = Stroke(1.4.dp.toPx()))
                if (now) for (q in 0..1) drawArc(if (q == 0) Color.White else col, t * 300f + q * 180f, 100f, false, Offset(c.x - r + 1.dp.toPx(), c.y - r + 1.dp.toPx()), Size((r - 1.dp.toPx()) * 2f, (r - 1.dp.toPx()) * 2f), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            steps.forEachIndexed { i, s ->
                val now = !ready && i == done; val on = i <= done || ready
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) { Icon(painterResource(if (on && !now) R.drawable.ic_check else s.icon), null, Modifier.size(14.dp), tint = if (on && !now) CryoGlassColors.Deep else if (now) Color.White else Color.White.copy(alpha = 0.45f)) }
                    BootText(s.label, 9.5.sp, if (on) Color.White else Color.White.copy(alpha = 0.45f), Modifier.padding(horizontal = 3.dp), strong = now, align = TextAlign.Center, fit = 6.5.sp)
                }
            }
        }
    }
}

/** vidro escuro */
internal fun Modifier.glass(radius: Dp, ice: Color, aurora: Color, deep: Color): Modifier = drawWithCache {
    val w = size.width; val h = size.height; val cr = CornerRadius(radius.toPx())
    val glass = Brush.linearGradient(listOf(lerp(deep, ice, 0.13f).copy(alpha = 0.80f), deep.copy(alpha = 0.70f), lerp(deep, aurora, 0.10f).copy(alpha = 0.78f)), Offset.Zero, Offset(w, h))
    val top = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.09f), Color.Transparent), 0f, h * 0.45f)
    onDrawBehind { drawRoundRect(glass, cornerRadius = cr); drawRoundRect(top, cornerRadius = cr) }
}

/** a luz correndo pela borda; a energia entra pelo lado da turbina a cada onda dela */
private fun Modifier.energyEdge(state: TurbineState, radius: Dp, ice: Color, aurora: Color): Modifier = graphicsLayer { clip = false }.drawWithCache {
    val rr = radius.toPx(); val w = size.width; val h = size.height; val m = Matrix(); val sw = 1.4.dp.toPx()
    val clear = Color.Transparent.toArgb()
    val run = SweepGradient(w / 2f, h / 2f, intArrayOf(clear, ice.copy(alpha = 0.6f).toArgb(), Color.White.toArgb(), clear, clear, aurora.copy(alpha = 0.6f).toArgb(), Color.White.toArgb(), clear, clear), floatArrayOf(0f, 0.13f, 0.17f, 0.185f, 0.5f, 0.63f, 0.67f, 0.685f, 1f)); val runBrush = ShaderBrush(run)
    val edge = Brush.linearGradient(listOf(ice.copy(alpha = 0.55f), Color.White.copy(alpha = 0.10f), aurora.copy(alpha = 0.55f)), Offset.Zero, Offset(w, h)); val cr = CornerRadius(rr)
    onDrawBehind {
        val t = state.time; val hit = exp(-max(0f, state.wave - 0.25f) * 3.5f) * (if (state.wave > 0.25f) 1f else 0f)
        //cabo de energia vindo da turbina
        val y = h * 0.5f; val x0 = -26.dp.toPx(); val lw = 3.dp.toPx()
        drawLine(Brush.horizontalGradient(listOf(Color.Transparent, ice.copy(alpha = 0.7f)), x0, 0f), Offset(x0, y), Offset(-3.dp.toPx(), y), lw, StrokeCap.Round)
        val u = (state.wave / 0.30f); if (u < 1f) drawCircle(Color.White, lw * 1.1f, Offset(x0 * (1f - u), y))
        if (hit > 0.02f) drawRoundRect(ice.copy(alpha = 0.20f * hit), Offset(-3.dp.toPx(), -3.dp.toPx()), Size(w + 6.dp.toPx(), h + 6.dp.toPx()), CornerRadius(rr + 3.dp.toPx()), style = Stroke(6.dp.toPx()))
        drawRoundRect(edge, Offset(sw / 2f, sw / 2f), Size(w - sw, h - sw), cr, style = Stroke(sw))
        m.setRotate((t * 62f) % 360f, w / 2f, h / 2f); run.setLocalMatrix(m)
        drawRoundRect(runBrush, Offset(sw / 2f, sw / 2f), Size(w - sw, h - sw), cr, alpha = (0.75f + 0.25f * hit), style = Stroke(sw * 1.5f))
    }
}

@Composable
private fun DataPanel(dials: List<BootDial>, cells: List<BootCell>, state: TurbineState, ice: Color, aurora: Color, deep: Color) {
    Box(Modifier.fillMaxWidth().padding(top = 3.dp).boot(state, 4)) {
        Spacer(Modifier.matchParentSize().glass(24.dp, ice, aurora, deep))
        PanelRow(dials, cells, state, ice, aurora)
        Spacer(Modifier.matchParentSize().energyEdge(state, 24.dp, ice, aurora))
    }
}

@Composable
private fun PanelRow(dials: List<BootDial>, cells: List<BootCell>, state: TurbineState, ice: Color, aurora: Color) {
    //os textos compridos (API gráfica e aparelho) ganham a linha inteira; os curtos vão de dois em dois, um maior com um menor
    val rows = remember(cells) {
        val (long, short) = cells.partition { it.value.length > 14 }; val s = short.sortedByDescending { it.value.length }.toMutableList()
        long.map { listOf(it) } + buildList { while (s.isNotEmpty()) { val a = s.removeAt(0); add(if (s.isEmpty()) listOf(a) else listOf(a, s.removeAt(s.size - 1))) } }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp).height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        dials.forEachIndexed { i, d -> Dial(d, Modifier.width(78.dp), state, 1.25f + i * 0.12f, ice, aurora) }
        Spacer(Modifier.padding(horizontal = 6.dp).width(1.5.dp).fillMaxHeight().clip(CircleShape).background(Brush.verticalGradient(listOf(Color.Transparent, ice.copy(alpha = 0.6f), Color.Transparent))))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            var order = 0
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEachIndexed { i, c -> val o = order++; Cell(c, Modifier.weight(if (i == 0 && row.size > 1) 1.22f else 1f), state, 1.30f + o * 0.07f, ice, aurora) }
                }
            }
        }
    }
}

/** mostrador pequeno: segmentos que acendem até o valor */
@Composable
private fun Dial(d: BootDial, modifier: Modifier, state: TurbineState, from: Float, ice: Color, aurora: Color) {
    val fill by animateFloatAsState(d.fill.coerceIn(0f, 1f), tween(900), label = "dial"); val open by remember(from) { derivedStateOf { smooth(state.time, from, from + 0.8f) } }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f; val c = center; val n = 30; if (r < 2f) return@Canvas
                val lit = fill * open * n; val a0 = if (d.hot) Warm else ice; val b0 = if (d.hot) Color(0xFFFF6B5E) else aurora
                drawCircle(safeRadialGradient(0f to a0.copy(alpha = 0.16f), 1f to Color.Transparent, center = c, radius = r * 0.9f), r * 0.9f, c)
                fun p(rad: Float, deg: Float): Offset { val q = deg * PI.toFloat() / 180f; return Offset(c.x + kotlin.math.cos(q) * rad, c.y + sin(q) * rad) }
                for (i in 0 until n) {
                    val f = i / (n - 1f); val deg = 135f + 270f * f; val on = (lit - i).coerceIn(0f, 1f); val col = lerp(a0, b0, f); val head = on > 0f && i + 1 >= lit
                    if (on > 0f) drawLine(col.copy(alpha = 0.28f * on), p(r * 0.80f, deg), p(r * 0.95f, deg), r * 0.16f, StrokeCap.Round)
                    drawLine(if (on > 0f) lerp(col, Color.White, if (head) 0.8f else 0.12f) else Color.White.copy(alpha = 0.13f), p(r * 0.80f, deg), p(r * (if (head) 0.98f else 0.93f), deg), r * 0.072f, StrokeCap.Round)
                }
                val e = p(r * 0.67f, 135f + 270f * (lit / n)); drawArc(Brush.sweepGradient(listOf(a0.copy(alpha = 0.5f), b0.copy(alpha = 0.5f)), c), 135f, 270f * (lit / n), false, Offset(c.x - r * 0.67f, c.y - r * 0.67f), Size(r * 1.34f, r * 1.34f), style = Stroke(r * 0.02f, cap = StrokeCap.Round)); drawCircle(Color.White, r * 0.038f, e)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                BootText(d.value, 21.sp, if (d.hot) Warm else Color.White)
                BootText(d.unit, 8.sp, Color.White.copy(alpha = 0.62f), strong = false)
            }
        }
        BootText(d.label, 9.5.sp, Color.White.copy(alpha = 0.85f), Modifier.fillMaxWidth(), strong = false, align = TextAlign.Center, fit = 6.5.sp)
    }
}

@Composable
private fun Cell(c: BootCell, modifier: Modifier, state: TurbineState, from: Float, ice: Color, aurora: Color) {
    //o valor se "decifra": as letras certas entram da esquerda para a direita
    val shown by remember(c.value, from) {
        derivedStateOf { val k = ((state.time - from) / 0.45f).coerceIn(0f, 1f); if (k >= 1f) c.value else { val n = (c.value.length * k).toInt(); val tick = (state.time * 24f).toInt(); c.value.take(n) + c.value.drop(n).take(3).mapIndexed { i, ch -> if (ch == ' ') ' ' else GLYPHS[(tick * 7 + i * 13) % GLYPHS.length] }.joinToString("") } }
    }
    Row(modifier.graphicsLayer { alpha = smooth(state.time, from - 0.1f, from + 0.2f) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(28.dp).clip(RoundedCornerShape(10.dp)).drawBehind {
            drawRect(Brush.linearGradient(listOf(ice.copy(alpha = 0.34f), aurora.copy(alpha = 0.16f))))
            drawRoundRect(Brush.linearGradient(listOf(ice.copy(alpha = 0.8f), aurora.copy(alpha = 0.25f))), cornerRadius = CornerRadius(10.dp.toPx()), style = Stroke(1.2.dp.toPx()))
        }, contentAlignment = Alignment.Center) { Icon(painterResource(c.icon), null, Modifier.size(16.dp), tint = Color.White) }
        Column(Modifier.weight(1f)) {
            BootText(c.label, 8.5.sp, lerp(ice, Color.White, 0.25f), strong = false, spacing = 0.2.sp, fit = 6.sp)
            BootText(shown, if (c.value.length > 14) 13.sp else 12.sp, Color.White, fit = 8.sp)
        }
    }
}
private const val GLYPHS = "01#/<>*+%A7X3Z9"

@Composable
private fun Footer(ready: Boolean, state: TurbineState, ice: Color, elapsed: Int) {
    val tips = listOf(stringResource(R.string.cryo_cutscene_tip1), stringResource(R.string.cryo_cutscene_tip2), stringResource(R.string.cryo_cutscene_tip3))
    val body = MaterialTheme.typography.labelMedium.copy(fontFamily = BootFont, fontWeight = FontWeight.SemiBold, shadow = null)
    Column(Modifier.boot(state, 6), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.clip(CircleShape).drawBehind {
                drawRect(Brush.horizontalGradient(listOf(ice.copy(alpha = 0.30f), ice.copy(alpha = 0.06f))))
                if (!ready) { val x = ((state.time * 0.38f) % 1.4f - 0.2f) * size.width; val w = size.width * 0.16f; drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.20f), Color.Transparent), x - w, x + w), Offset(x - w, 0f), Size(w * 2f, size.height)) }
                drawRoundRect(Brush.horizontalGradient(listOf(ice, ice.copy(alpha = 0.25f))), cornerRadius = CornerRadius(size.height / 2f), style = Stroke(1.6.dp.toPx()))
            }.padding(horizontal = 14.dp, vertical = 6.5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Canvas(Modifier.size(12.dp)) {
                val r = size.minDimension / 2f; val p = if (ready) 1f else 0.5f + 0.5f * sin(state.time * 4.2f)
                drawCircle(ice.copy(alpha = 0.35f * p), r * (0.7f + 0.7f * p)); drawCircle(lerp(ice, Color.White, 0.4f), r * 0.52f)
            }
            Text(stringResource(if (ready) R.string.cryo_cutscene_ready else R.string.game_loading), style = body.copy(fontSize = 11.5.sp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        //altura fixa: uma dica de duas linhas não empurra a tela
        Crossfade((elapsed / 7) % tips.size, Modifier.height(26.dp), label = "tip") { i ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BootText(stringResource(R.string.cryo_cutscene_tip_label), 9.sp, ice, spacing = 1.sp)
                Text(tips[i], style = body.copy(fontSize = 10.sp, lineHeight = 12.sp), color = Color.White.copy(alpha = 0.72f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun CloseRing(modifier: Modifier, elapsed: Int, ice: Color, onClose: () -> Unit) {
    val left by animateFloatAsState(1f - elapsed / VISIBLE_SECONDS.toFloat(), tween(1000, easing = androidx.compose.animation.core.LinearEasing), label = "left")
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BootText("${(VISIBLE_SECONDS - elapsed).coerceAtLeast(0)}s", 13.sp, ice)
        Box(Modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val sw = 2.6.dp.toPx(); val box = Size(size.width - sw * 2, size.height - sw * 2)
                drawCircle(Color.White.copy(alpha = 0.15f), size.minDimension / 2f - sw, style = Stroke(sw))
                drawArc(ice, -90f, 360f * left, false, Offset(sw, sw), box, style = Stroke(sw, cap = StrokeCap.Round))
            }
            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.generic_close), Modifier.size(18.dp), tint = Color.White)
        }
    }
}

private class BootExtra(
    val device: String,
    val android: String,
    val totalRamMb: Int,
    val mods: Int?
)

/** O que muda enquanto o jogo carrega: RAM livre e temperatura da bateria (null = o aparelho não informa). */
private class BootLive(val freeRamMb: Int, val batteryC: Float?)

private fun readBootLive(context: android.content.Context): BootLive {
    val am = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
    val mem = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    return BootLive((mem.availMem / 1048576L).toInt(), com.russoviller.cryogenic.utils.device.deviceTemperature(context))
}

private fun readBootExtra(context: android.content.Context, version: Version, modded: Boolean): BootExtra {
    val am = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager
    val mem = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    val soc = if (android.os.Build.VERSION.SDK_INT >= 31) android.os.Build.SOC_MODEL.takeIf { it.isNotBlank() && it != android.os.Build.UNKNOWN } else null
    val mods = if (modded) {
        java.io.File(version.getGameDir(), "mods").listFiles()?.count { it.isFile && it.name.endsWith(".jar", ignoreCase = true) }
    } else null
    return BootExtra(
        device = listOfNotNull(android.os.Build.MODEL, soc).joinToString(" · "),
        android = "${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})",
        totalRamMb = (mem.totalMem / 1048576L).toInt(),
        mods = mods
    )
}
