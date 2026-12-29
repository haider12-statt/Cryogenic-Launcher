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

package com.russoviller.cryogenic.ui.screens.content.tasks

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.ui.AndroidStringText
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.safeRadialGradient
import com.russoviller.cryogenic.ui.resolveAndroidString
import com.russoviller.cryogenic.ui.screens.game.BootFont
import com.russoviller.cryogenic.ui.screens.game.BootText
import com.russoviller.cryogenic.utils.platform.modestDevice
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/*
 * O que as telas de tarefas do Cryogenic têm em comum: a janela em tela cheia, o relógio dos desenhos, o tubo de progresso e a
 * leitura do que cada tarefa está dizendo. As telas em si: CryoTankScreen (instalar), CryoLaunchScreen (abrir o jogo) e
 * CryoTaskIsland (as tarefas que ficam rodando por trás).
 */

internal val CancelRed = Color(0xFFFF7A95)

/** Segundos desde que a tela abriu, a no máximo 60 quadros por segundo (30 nos aparelhos simples). Só quem desenha deve ler. */
@Composable
internal fun rememberSeconds(lite: Boolean = false): FloatState {
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(lite) {
        val pace = (if (lite) 1f / 30f else 1f / 60f) - 0.003f
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now -> val dt = (now - last) / 1e9f; if (dt >= pace) { last = now; seconds.floatValue += dt.coerceAtMost(0.05f) } }
    }
    return seconds
}

@Composable
internal fun rememberLite(): Boolean { val context = LocalContext.current; return remember { modestDevice(context) } }

// ------------------------------------------------------------------ o que a tarefa diz

/** A mensagem de uma tarefa separada: o que ela faz, em qual arquivo e quanto já foi. */
internal data class TaskWords(val label: String, val file: String? = null, val amount: String? = null)

private val FILE = Regex("\\.(jar|zip|mrpack|disabled|tar|xz|gz|png|jpg|json|cryo|litemod|apk|so|litematic|schem|nbt|mcpack|txt)$", RegexOption.IGNORE_CASE)
private val AMOUNT = Regex("[(（]([^()（）]*\\d[^()（）]*/[^()（）]*\\d[^()（）]*)[)）]")

/** [args] = os pedaços que entraram na frase (o nome do arquivo pode ter espaços, e só assim dá para saber onde ele começa). */
internal fun taskWords(text: String, args: List<String> = emptyList()): TaskWords {
    var rest = text.replace('\n', ' ')
    val amount = AMOUNT.find(rest)?.let { rest = rest.removeRange(it.range); it.groupValues[1].replace(Regex("\\s*/\\s*"), " / ").trim() }
    val file = args.filter { FILE.containsMatchIn(it.trim()) && it in rest }.maxByOrNull { it.length } ?: rest.trim().substringAfterLast(' ').takeIf { FILE.containsMatchIn(it) }
    if (file != null) rest = rest.replace(file, " ")
    val label = rest.replace(Regex("\\s+"), " ").trim().trim(':', '-', '·', '：', ',', '|').trim()
    return if (label.isEmpty() && file != null) TaskWords(file.trim(), null, amount) else TaskWords(label, file?.trim(), amount)
}

@Composable
internal fun rememberTaskWords(message: AndroidStringText?): TaskWords? {
    if (message == null) return null
    val text = resolveAndroidString(message).text
    return remember(text) { taskWords(text, (message as? AndroidStringText.StringRes)?.args?.filterIsInstance<String>().orEmpty()) }
}

/** Quanto falta, pela velocidade com que o andamento sobe. Nada nos primeiros segundos: o palpite ainda seria ruim. */
internal class RemainingMeter {
    private var firstAt = 0L; private var lastAt = 0L; private var last = -1f; private var speed = 0f
    /** milissegundos que faltam, ou null */
    var left: Long? = null
        private set

    fun update(now: Long, progress: Float) {
        if (progress < 0f || progress < last - 0.02f || last < 0f) { firstAt = now; lastAt = now; last = progress; speed = 0f; left = null; return }
        val dt = now - lastAt; if (dt < 500L) return
        val v = (progress - last) / dt; last = progress; lastAt = now
        speed = if (speed == 0f) v else speed + (v - speed) * 0.22f
        left = if (now - firstAt < 2_500L || speed <= 1e-9f || progress >= 0.999f) null else ((1f - progress) / speed).toLong().takeIf { it < 6L * 3_600_000L }
    }
}

/** "45 s", "6 min", "1 h 12 min" (as mesmas letras em todos os idiomas) */
internal fun shortTime(ms: Long): String {
    val s = (ms + 999) / 1000
    return when { s < 60 -> "$s s"; s < 3600 -> "${(s + 30) / 60} min"; else -> "${s / 3600} h ${(s % 3600) / 60} min" }
}

@Composable
internal fun rememberRemaining(progress: Float): String? {
    val meter = remember { RemainingMeter() }; var shown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(progress) { meter.update(android.os.SystemClock.uptimeMillis(), progress); shown = meter.left?.let(::shortTime) }
    return shown
}

// ------------------------------------------------------------------ a janela

/**
 * A tela inteira, por cima de tudo e sem as barras do sistema. O conteúdo tem sempre a mesma composição: o que muda é o tamanho.
 * [onBack] = o que o botão voltar faz (nada, sem ele).
 */
@Composable
internal fun TaskWindow(onBack: (() -> Unit)? = null, content: @Composable BoxScope.() -> Unit) {
    Dialog(onDismissRequest = { onBack?.invoke() }, properties = DialogProperties(dismissOnBackPress = onBack != null, dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        DisposableEffect(view) {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                window.setDimAmount(0f)
                if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; hide(WindowInsetsCompat.Type.systemBars())
                }
            }
            onDispose { }
        }
        TaskStage(content)
    }
}

/** O palco das telas: dá para desenhar fora de uma janela. */
@Composable
internal fun TaskStage(content: @Composable BoxScope.() -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val base = LocalDensity.current; val k = min(maxHeight / 404.dp, maxWidth / 860.dp).coerceIn(0.55f, 1.6f)
        CompositionLocalProvider(LocalDensity provides Density(base.density * k, min(base.fontScale, 1.05f)), LocalContentColor provides Color.White) { Box(Modifier.fillMaxSize(), content = content) }
    }
}

/** Fundo escuro o bastante para ler em cima de qualquer wallpaper, com a luz fria saindo de ([cx], [cy]) e uma neve fina. */
@Composable
internal fun ColdBackdrop(seconds: FloatState, cx: Float, cy: Float, lite: Boolean, reach: Float = 1f) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val deep = CryoGlassColors.Deep
    //o fundo não muda: vira uma imagem pequena esticada, em vez de três degradês na tela inteira a cada quadro
    Spacer(Modifier.fillMaxSize().drawWithCache {
        val w = size.width; val h = size.height; val c = Offset(w * cx, h * cy)
        val shade = Brush.verticalGradient(listOf(lerp(deep, Color.Black, 0.45f).copy(alpha = 0.94f), lerp(deep, Color.Black, 0.72f).copy(alpha = 0.97f)))
        val cold = safeRadialGradient(0f to ice.copy(alpha = 0.24f), 0.5f to ice.copy(alpha = 0.07f), 1f to Color.Transparent, center = c, radius = h * reach)
        val glow = safeRadialGradient(0f to aurora.copy(alpha = 0.15f), 1f to Color.Transparent, center = Offset(w * 0.98f, h * 1.05f), radius = h * 0.95f)
        val bw = (w / 6f).toInt().coerceAtLeast(1); val bh = (h / 6f).toInt().coerceAtLeast(1); val still = androidx.compose.ui.graphics.ImageBitmap(bw, bh)
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(still), Size(bw.toFloat(), bh.toFloat())) {
            drawContext.transform.scale(bw / w, bh / h, Offset.Zero)
            drawRect(shade, size = Size(w, h)); drawRect(cold, size = Size(w, h)); drawRect(glow, size = Size(w, h))
        }
        onDrawBehind { drawImage(still, dstSize = androidx.compose.ui.unit.IntSize(kotlin.math.ceil(w).toInt(), kotlin.math.ceil(h).toInt()), filterQuality = androidx.compose.ui.graphics.FilterQuality.Low) }
    })
    Canvas(Modifier.fillMaxSize()) {
        val t = seconds.floatValue; val w = size.width; val h = size.height
        for (i in 0 until (if (lite) 10 else 26)) {
            val seed = (i * 0.7548f) % 1f; val u = (t * (0.030f + 0.018f * (i % 3)) + seed) % 1f; val a = sin(u * PI.toFloat())
            val x = ((i * 0.5698f) % 1f) * w + sin(t * 0.6f + i) * 14.dp.toPx() + u * w * 0.04f
            drawCircle((if (i % 4 == 0) aurora else Color.White).copy(alpha = 0.38f * a), (0.7f + 0.5f * (i % 3)).dp.toPx(), Offset(x, u * h))
        }
    }
}

// ------------------------------------------------------------------ peças

/**
 * O tubo de gelo: o andamento é um líquido aceso com uma luz correndo por dentro. [progress] negativo = ainda não dá para saber quanto
 * falta, e a luz vai e volta.
 */
@Composable
internal fun IceTube(progress: Float, seconds: FloatState, modifier: Modifier = Modifier, height: Dp = 12.dp) {
    val ice = CryoGlassColors.Ice; val soft = CryoGlassColors.IceSoft; val aurora = CryoGlassColors.Aurora
    val level by androidx.compose.animation.core.animateFloatAsState(progress.coerceIn(0f, 1f), androidx.compose.animation.core.tween(450), label = "tube")
    Spacer(modifier.height(height).drawWithCache {
        val r = size.height / 2f; val round = CornerRadius(r); val line = 1.dp.toPx(); val inset = 2.dp.toPx(); val inner = size.height - inset * 2; val fillRound = CornerRadius(inner / 2f)
        val fill = Brush.horizontalGradient(listOf(soft, ice, aurora), 0f, size.width); val rim = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.34f), ice.copy(alpha = 0.16f)))
        onDrawBehind {
            val t = seconds.floatValue; val w = size.width - inset * 2
            drawRoundRect(Color(0xB3050812), cornerRadius = round)
            if (progress >= 0f) {
                val e = (w * level).coerceAtLeast(if (level > 0.001f) inner else 0f)
                if (e > 0f) {
                    drawRoundRect(fill, Offset(inset, inset), Size(e, inner), fillRound)
                    drawRoundRect(Color.White.copy(alpha = 0.30f), Offset(inset + inner * 0.4f, inset + inner * 0.16f), Size((e - inner * 0.8f).coerceAtLeast(0f), inner * 0.22f), fillRound)
                    //a luz que corre por dentro
                    val x = inset + ((t * 0.55f) % 1.25f - 0.15f) * e; val band = 38.dp.toPx()
                    clipRect(inset + inner * 0.3f, inset, inset + (e - inner * 0.3f).coerceAtLeast(inner * 0.3f), inset + inner) { drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent), x - band, x + band), Offset(x - band, inset), Size(band * 2, inner)) }
                    drawCircle(Color.White, inner * 0.36f, Offset(inset + e - inner / 2f, r))
                }
            } else {
                val part = w * 0.30f; val u = 0.5f - 0.5f * kotlin.math.cos(t * 2.1f)
                drawRoundRect(fill, Offset(inset + (w - part) * u, inset), Size(part, inner), fillRound)
            }
            drawRoundRect(rim, Offset(line / 2f, line / 2f), Size(size.width - line, size.height - line), round, style = Stroke(line))
        }
    })
}

/** Uma informação pequena com ícone (velocidade, quanto já foi, quanto falta). */
@Composable
internal fun Fact(icon: Int, text: String, modifier: Modifier = Modifier, size: TextUnit = 11.5.sp) {
    val ice = CryoGlassColors.Ice
    Row(modifier.clip(CircleShape).background(ice.copy(alpha = 0.13f)).padding(start = 8.dp, end = 11.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(painterResource(icon), null, Modifier.size(13.dp), tint = ice)
        BootText(text, size, Color.White, strong = false)
    }
}

/** Texto comprido em uma linha: anda sozinho quando não cabe. */
@Composable
internal fun RollingText(text: String, size: TextUnit, color: Color, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.SemiBold) {
    Text(text, modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1600), style = TextStyle(fontFamily = BootFont, fontWeight = weight, fontSize = size, color = color), maxLines = 1, softWrap = false)
}

@Composable
internal fun CancelPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.height(38.dp).clip(CircleShape).background(CancelRed.copy(alpha = 0.13f)).border(1.2.dp, CancelRed.copy(alpha = 0.60f), CircleShape).clickable(onClick = onClick).padding(start = 13.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(painterResource(R.drawable.ic_close), null, Modifier.size(17.dp), tint = CancelRed)
        BootText(stringResource(R.string.generic_cancel), 14.sp, Color(0xFFFFC2CE))
    }
}
