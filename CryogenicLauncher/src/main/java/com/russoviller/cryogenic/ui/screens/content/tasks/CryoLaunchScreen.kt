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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.coroutine.TaskStage
import com.russoviller.cryogenic.coroutine.TitledTask
import com.russoviller.cryogenic.game.version.installed.Version
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.safeRadialGradient
import com.russoviller.cryogenic.ui.resolveAndroidString
import com.russoviller.cryogenic.ui.screens.content.elements.VersionIconImage
import com.russoviller.cryogenic.ui.screens.game.BootFont
import com.russoviller.cryogenic.ui.screens.game.BootText
import com.russoviller.cryogenic.ui.screens.game.CryoReady
import com.russoviller.cryogenic.ui.screens.game.smooth
import com.russoviller.cryogenic.utils.file.formatFileSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Abrir o jogo: a tela que vem antes da CRYO ENGINE. */
@Composable
fun CryoLaunchWindow(version: Version?, tasks: List<TitledTask>, onCancel: () -> Unit) = TaskWindow {
    val info = remember(version) { version?.getVersionInfo() }; val loader = info?.primaryLoader
    CryoLaunchScreen(
        name = version?.getVersionName().orEmpty(), minecraft = info?.minecraftVersion?.let { "MC $it" }, loader = if (version == null) null else loader?.loader?.displayName ?: "Vanilla",
        tasks = tasks, onCancel = onCancel
    ) { VersionIconImage(version, Modifier.fillMaxSize(), fill = true) }
}

/**
 * O ícone da versão no centro de uma coroa de cristais que cresce em volta dele conforme o jogo fica pronto para abrir. As etapas ficam
 * dos dois lados, ligadas à coroa por fios de energia.
 */
@Composable
internal fun CryoLaunchScreen(name: String, minecraft: String?, loader: String?, tasks: List<TitledTask>, onCancel: () -> Unit, icon: @Composable () -> Unit) {
    val flow = rememberFlow(tasks); val lite = rememberLite(); val seconds = rememberSeconds(lite)
    val level by animateFloatAsState(flow.overall, tween(700), label = "crown"); val ready by animateFloatAsState(if (flow.finished) 1f else 0f, tween(450), label = "ready")
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora
    ColdBackdrop(seconds, 0.5f, 0.44f, lite, 0.95f)
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.align(Alignment.TopStart).padding(start = 40.dp, top = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            BootText("CRYO LAUNCH", 25.sp, Color.White, italic = true, spacing = 1.sp, brush = Brush.verticalGradient(listOf(Color.White, lerp(Color.White, ice, 0.4f), ice)))
            if (tasks.isNotEmpty()) StepPill(flow)
        }
        CancelPill(onCancel, Modifier.align(Alignment.TopEnd).padding(end = 34.dp, top = 20.dp))

        Row(Modifier.align(Alignment.Center).offset(y = (-6).dp).fillMaxWidth().padding(horizontal = 36.dp), verticalAlignment = Alignment.CenterVertically) {
            val half = (tasks.size + 1) / 2
            StepWing(tasks.take(half), 0, flow, seconds, true, Modifier.weight(1f))
            Box(Modifier.size(250.dp, 290.dp), contentAlignment = Alignment.Center) {
                CryoCrown({ level }, { ready }, flow, seconds, lite, Modifier.requiredSize(290.dp))
                Box(Modifier.size(98.dp).clip(CircleShape).background(Color(0xFF070B18))) { icon() }
                //o andamento, encaixado na borda de baixo do anel
                Row(
                    Modifier.offset(y = 84.dp).clip(CircleShape).drawWithCache {
                        val line = Brush.horizontalGradient(listOf(lerp(ice, CryoReady, ready), Color.White, lerp(aurora, CryoReady, ready))); val sw = 1.8.dp.toPx()
                        onDrawBehind { drawRect(Color(0xF2060912)); drawRoundRect(line, Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), CornerRadius(size.height / 2f), style = Stroke(sw)) }
                    }.padding(horizontal = 15.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically
                ) { BootText("${(level * 100).toInt()}%", 20.sp, Color.White) }
            }
            StepWing(tasks.drop(half), half, flow, seconds, false, Modifier.weight(1f))
        }

        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 21.dp, start = 60.dp, end = 60.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BootText(name, 21.sp, Color.White, Modifier.weight(1f, fill = false), fit = 14.sp)
            minecraft?.let { Tag(it, true) }; loader?.let { Tag(it, false) }
        }
    }
}

@Composable
private fun Tag(text: String, filled: Boolean) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora
    Box(Modifier.clip(CircleShape).drawWithCache {
        val fill = Brush.horizontalGradient(listOf(ice, aurora)); val sw = 1.2.dp.toPx()
        onDrawBehind { if (filled) drawRect(fill) else { drawRect(ice.copy(alpha = 0.10f)); drawRoundRect(fill, Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), CornerRadius(size.height / 2f), alpha = 0.8f, style = Stroke(sw)) } }
    }.padding(horizontal = 12.dp, vertical = 4.dp)) { BootText(text, 12.sp, if (filled) CryoGlassColors.Deep else Color.White) }
}

/** as etapas de um lado da coroa; o fio de cada uma sai do cartão e chega no anel */
@Composable
private fun StepWing(tasks: List<TitledTask>, first: Int, flow: FlowNow, seconds: FloatState, left: Boolean, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(22.dp)) {
        tasks.forEachIndexed { k, item -> StepNode(item, first + k, flow.stages.getOrElse(first + k) { TaskStage.PREPARING }, seconds, left) }
    }
}

@Composable
private fun StepNode(item: TitledTask, index: Int, stage: TaskStage, seconds: FloatState, left: Boolean) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val now = stage == TaskStage.RUNNING; val done = stage == TaskStage.COMPLETED
    val progress by item.task.progress.collectAsStateWithLifecycle(); val message by item.task.message.collectAsStateWithLifecycle(); val rate by item.task.rateBytesPerSec.collectAsStateWithLifecycle()
    val dim by animateFloatAsState(if (now) 1f else if (done) 0.86f else 0.46f, tween(350), label = "dim"); val lit by animateFloatAsState(if (done || now) 1f else 0f, tween(500), label = "lit")
    val title = resolveAndroidString(item.title).text; val words = rememberTaskWords(message); val shape = RoundedCornerShape(22.dp)
    val card: @Composable (Modifier) -> Unit = { m ->
        Box(
            m.alpha(dim).clip(shape).background(if (now) Brush.linearGradient(listOf(ice.copy(alpha = 0.22f), CryoGlassColors.Navy.copy(alpha = 0.55f))) else Brush.linearGradient(listOf(Color(0x66070B18), Color(0x66070B18)))).drawWithCache {
                val sw = (if (now) 1.5.dp else 1.dp).toPx(); val rim = Brush.linearGradient(if (now) listOf(Color.White.copy(alpha = 0.85f), ice, aurora) else listOf(ice.copy(alpha = 0.40f), ice.copy(alpha = 0.18f)), Offset.Zero, Offset(size.width, size.height))
                onDrawWithContent { drawContent(); drawRoundRect(rim, Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), CornerRadius(22.dp.toPx() - sw / 2f), style = Stroke(sw)) }
            }.padding(horizontal = 14.dp, vertical = 11.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(if (done || now) Brush.linearGradient(listOf(Color.White, ice, aurora)) else Brush.linearGradient(listOf(Color(0xFF0A0F20), Color(0xFF0A0F20)))), contentAlignment = Alignment.Center) {
                        when {
                            done -> Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp), tint = CryoGlassColors.Deep)
                            now -> Icon(painterResource(item.runningIcon ?: R.drawable.ic_download), null, Modifier.size(17.dp), tint = CryoGlassColors.Deep)
                            else -> BootText("${index + 1}", 14.sp, Color.White)
                        }
                    }
                    Text(title, Modifier.weight(1f), style = TextStyle(fontFamily = BootFont, fontWeight = if (now) FontWeight.ExtraBold else FontWeight.SemiBold, fontSize = 13.5.sp, lineHeight = 16.sp, color = Color.White, textAlign = TextAlign.Start), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (now) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IceTube(progress, seconds, Modifier.weight(1f), 9.dp)
                        if (progress >= 0f) BootText("${(progress * 100).toInt()}%", 14.sp, ice)
                    }
                    val line = listOfNotNull(words?.label?.takeIf { it.isNotBlank() && it != title }, words?.file, words?.amount, rate?.let { "${formatFileSize(it)}/s" }).joinToString("  ·  ")
                    if (line.isNotEmpty()) RollingText(line, 11.sp, CryoGlassColors.Frost.copy(alpha = 0.86f))
                }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (left) card(Modifier.weight(1f))
        Canvas(Modifier.padding(horizontal = 4.dp).size(30.dp, 10.dp)) {
            val y = size.height / 2f; val th = 2.4.dp.toPx(); val t = seconds.floatValue; val a = if (left) 0f else size.width; val b = size.width - a
            drawLine(Color.White.copy(alpha = 0.13f), Offset(a, y), Offset(b, y), th, StrokeCap.Round)
            if (lit > 0f) drawLine(Brush.horizontalGradient(if (left) listOf(ice, aurora) else listOf(aurora, ice)), Offset(a, y), Offset(a + (b - a) * lit, y), th, StrokeCap.Round)
            if (now) for (q in 0..1) { val u = (t * 1.1f + q * 0.5f) % 1f; drawCircle(Color.White.copy(alpha = sin(u * PI.toFloat())), th * 0.95f, Offset(a + (b - a) * u, y)) }
        }
        if (!left) card(Modifier.weight(1f))
    }
}

private const val CRYSTALS = 40
private const val RAD = PI.toFloat() / 180f

/** A coroa: um anel dividido nas etapas e, em volta, os cristais que nascem um a um até fechar a volta. */
@Composable
internal fun CryoCrown(level: () -> Float, ready: () -> Float, flow: FlowNow, seconds: FloatState, lite: Boolean, modifier: Modifier = Modifier) {
    val ice0 = CryoGlassColors.Ice; val aurora0 = CryoGlassColors.Aurora; val soft = CryoGlassColors.IceSoft; val deep = CryoGlassColors.Deep
    Spacer(modifier.drawWithCache {
        val c = Offset(size.width / 2f, size.height / 2f); val u = size.minDimension / 290f; val ring = 74f * u; val thick = 7.5f * u; val from = 88f * u
        //um cristal apontando para cima, com um lado na luz e o outro na sombra: três tamanhos
        class Crystal(val lit: Path, val shade: Path, val tall: Float)
        fun crystal(tall: Float, wide: Float) = Crystal(
            Path().apply { moveTo(0f, 0f); lineTo(-wide, -tall * 0.34f); lineTo(-wide * 0.18f, -tall); lineTo(wide * 0.14f, -tall * 0.30f); close() },
            Path().apply { moveTo(0f, 0f); lineTo(wide * 0.14f, -tall * 0.30f); lineTo(-wide * 0.18f, -tall); lineTo(wide * 0.92f, -tall * 0.40f); close() }, tall
        )
        val shapes = listOf(crystal(46f * u, 6.4f * u), crystal(29f * u, 5.2f * u), crystal(37f * u, 5.8f * u), crystal(24f * u, 4.8f * u))
        val halo = safeRadialGradient(0f to ice0.copy(alpha = 0.34f), 0.62f to ice0.copy(alpha = 0.13f), 1f to Color.Transparent, center = c, radius = 140f * u)
        val track = Stroke(thick, cap = StrokeCap.Round); val glow = Stroke(thick * 2.4f, cap = StrokeCap.Round); val box = Offset(c.x - ring, c.y - ring); val boxSize = Size(ring * 2, ring * 2)
        onDrawBehind {
            val t = seconds.floatValue; val v = level(); val g = ready(); val ice = lerp(ice0, CryoReady, g); val aurora = lerp(aurora0, Color(0xFFD7FFE6), g)
            val born = smooth(t, 0.05f, 0.7f); val beat = 0.5f + 0.5f * sin(t * 2.4f)
            drawCircle(halo, 140f * u, c, alpha = (0.55f + 0.25f * beat + 0.20f * v) * born)
            //pó de gelo puxado para o centro
            for (i in 0 until (if (lite) 8 else 22)) {
                val q = ((t * (0.16f + 0.05f * (i % 4))) + i * 0.618f) % 1f; val r = (145f - 58f * q) * u; val a = (i * 137.5f + t * 14f + q * 46f) * RAD
                drawCircle((if (i % 3 == 0) aurora else Color.White).copy(alpha = 0.65f * sin(q * PI.toFloat())), (0.8f + (i % 3) * 0.45f) * u, Offset(c.x + cos(a) * r, c.y + sin(a) * r))
            }
            //cristais: o que ainda não nasceu é só um toco apagado
            for (i in 0 until CRYSTALS) {
                val s = shapes[(i * 7) % 4]; val grow = (v * CRYSTALS - i).coerceIn(0f, 1f); val k = 1f - (1f - grow) * (1f - grow); val turn = (i + 0.5f) * 360f / CRYSTALS; val shine = 0.5f + 0.5f * sin(t * 1.7f - i * 0.55f)
                withTransform({ rotate(turn, c); translate(c.x, c.y - from); scale(born, born * (0.16f + 0.84f * k), Offset.Zero) }) {
                    if (k < 0.02f) { drawPath(s.lit, Color.White.copy(alpha = 0.20f)); drawPath(s.shade, Color.White.copy(alpha = 0.11f)) }
                    else { drawPath(s.lit, lerp(lerp(ice, Color.White, 0.40f), Color.White, 0.55f * shine)); drawPath(s.shade, lerp(lerp(soft, aurora, i / CRYSTALS.toFloat()), deep, 0.22f)) }
                }
            }
            //anel dividido nas etapas
            drawCircle(Color(0xD9060912), ring + thick * 0.95f, c); drawCircle(ice.copy(alpha = 0.30f), ring + thick * 0.95f, c, style = Stroke(1.1f * u))
            val n = flow.stages.size
            if (n > 0) {
                val gap = if (n == 1) 0f else 13f; val part = 360f / n; val sweep = part - gap; val shade = Brush.linearGradient(listOf(Color.White, ice, aurora), Offset(c.x - ring, c.y - ring), Offset(c.x + ring, c.y + ring))
                for (i in 0 until n) {
                    val a = -90f + part * i + gap / 2f; drawArc(Color.White.copy(alpha = 0.12f), a, sweep, false, box, boxSize, style = track)
                    val p = flow.progress[i]
                    when (flow.stages[i]) {
                        TaskStage.COMPLETED -> { drawArc(ice.copy(alpha = 0.20f), a, sweep, false, box, boxSize, style = glow); drawArc(shade, a, sweep, false, box, boxSize, style = track) }
                        TaskStage.RUNNING -> {
                            val w: Float; val s: Float
                            if (p >= 0f) { w = (sweep * p).coerceAtLeast(0.5f); s = a } else { w = sweep * 0.32f; s = a + (sweep - w) * (0.5f - 0.5f * cos(t * 2.6f)) }
                            drawArc(ice.copy(alpha = 0.16f + 0.14f * beat), s, w, false, box, boxSize, style = glow); drawArc(shade, s, w, false, box, boxSize, style = track)
                            val e = (s + w) * RAD; drawCircle(Color.White, thick * 0.34f, Offset(c.x + cos(e) * ring, c.y + sin(e) * ring))
                        }
                        else -> {}
                    }
                }
            } else drawArc(ice, (t * 260f) % 360f, 80f, false, box, boxSize, style = track)
            //mira fina girando entre o anel e o ícone
            rotate(t * 16f, c) { for (i in 0 until 3) drawArc(aurora.copy(alpha = 0.75f), i * 120f, 46f, false, Offset(c.x - 58f * u, c.y - 58f * u), Size(116f * u, 116f * u), style = Stroke(1.6f * u, cap = StrokeCap.Round)) }
        }
    })
}
