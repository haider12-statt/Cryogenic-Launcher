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

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.coroutine.TaskLogOutput
import com.russoviller.cryogenic.coroutine.TaskStage
import com.russoviller.cryogenic.coroutine.TitledTask
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.TaskLogCard
import com.russoviller.cryogenic.ui.components.cryoSnowflakePath
import com.russoviller.cryogenic.ui.resolveAndroidString
import com.russoviller.cryogenic.ui.screens.game.BootFont
import com.russoviller.cryogenic.ui.screens.game.BootText
import com.russoviller.cryogenic.ui.screens.game.CryoReady
import com.russoviller.cryogenic.utils.file.formatFileSize
import kotlin.math.PI
import kotlin.math.sin

/**
 * Instalar (modpacks, versões, atualizações...): um tanque criogênico que vai enchendo conforme tudo fica pronto. À direita, a etapa de
 * agora com o tubo dela, as que já passaram e a próxima.
 */
@Composable
internal fun CryoTankScreen(title: String, tasks: List<TitledTask>, onCancel: () -> Unit, logOutput: TaskLogOutput? = null) {
    val flow = rememberFlow(tasks); val lite = rememberLite(); val seconds = rememberSeconds(lite)
    val level by animateFloatAsState(flow.overall, tween(900), label = "tank")
    ColdBackdrop(seconds, 0.17f, 0.5f, lite)
    Row(Modifier.fillMaxSize().padding(start = 40.dp, end = 34.dp, top = 24.dp, bottom = 22.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(176.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            CryoTank({ level }, seconds, lite, Modifier.fillMaxSize())
            Column(Modifier.padding(top = 122.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.Bottom) { Big("${(level * 100).toInt()}", 50.sp); Big("%", 22.sp, Modifier.padding(start = 2.dp, bottom = 7.dp)) }
            }
        }
        Spacer(Modifier.width(34.dp))
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(painterResource(R.drawable.ic_cryo_snowflake), null, Modifier.size(12.dp), tint = CryoGlassColors.Ice)
                        BootText("CRYO TANK", 11.sp, CryoGlassColors.Ice, strong = false, spacing = 3.sp)
                    }
                    BootText(title, 30.sp, Color.White, Modifier.padding(end = 12.dp), italic = true, fit = 17.sp, brush = Brush.verticalGradient(listOf(Color.White, lerp(Color.White, CryoGlassColors.Ice, 0.4f), CryoGlassColors.Ice)))
                }
                StepPill(flow)
            }
            BeadRail(tasks, flow, seconds)
            if (logOutput == null) ActiveCard(tasks, flow, seconds, Modifier.fillMaxWidth())
            else Row(Modifier.weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActiveCard(tasks, flow, seconds, Modifier.weight(1f), lines = 4)
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(22.dp)).background(Color(0x99050812)).padding(12.dp)) { TaskLogCard(logOutput, Modifier.fillMaxSize()) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NextUp(tasks, flow, Modifier.weight(1f))
                CancelPill(onCancel)
            }
        }
    }
}

/** número por cima do líquido: a sombra separa ele da onda */
@Composable
private fun Big(text: String, size: TextUnit, modifier: Modifier = Modifier) = Text(
    text, modifier, maxLines = 1, softWrap = false,
    style = TextStyle(fontFamily = BootFont, fontWeight = FontWeight.ExtraBold, fontSize = size, lineHeight = size * 1.12f, color = Color.White, shadow = Shadow(CryoGlassColors.Deep.copy(alpha = 0.95f), Offset(0f, 2f), 16f))
)

/** Onde a fila de etapas está agora. */
internal class FlowNow(val stages: List<TaskStage>, val progress: List<Float>, val done: Int, val running: Int, val overall: Float) {
    /** a etapa na tela: a que está rodando, ou a última pronta enquanto a próxima não começa */
    val shown: Int get() = if (running >= 0) running else (done - 1).coerceAtLeast(0)
    val step: Int get() = (if (running >= 0) running + 1 else done).coerceIn(0, stages.size)
    val finished: Boolean get() = stages.isNotEmpty() && done == stages.size
}

@Composable
internal fun rememberFlow(tasks: List<TitledTask>): FlowNow {
    val stages = tasks.map { t -> key(t.task.id) { t.task.stage.collectAsStateWithLifecycle().value } }
    val progress = tasks.map { t -> key(t.task.id) { t.task.progress.collectAsStateWithLifecycle().value } }
    val done = stages.count { it == TaskStage.COMPLETED }; val running = stages.indexOfFirst { it == TaskStage.RUNNING }
    val part = if (running >= 0) progress[running].coerceIn(0f, 1f) else 0f
    return FlowNow(stages, progress, done, running, if (tasks.isEmpty()) 0f else ((done + part) / tasks.size).coerceIn(0f, 1f))
}

@Composable
internal fun StepPill(flow: FlowNow, modifier: Modifier = Modifier) {
    val ice = CryoGlassColors.Ice
    Box(modifier.clip(CircleShape).background(Brush.horizontalGradient(listOf(ice, CryoGlassColors.Aurora))).padding(horizontal = 14.dp, vertical = 5.dp)) {
        BootText(stringResource(R.string.cryo_task_step, flow.step, flow.stages.size), 12.sp, CryoGlassColors.Deep, spacing = 1.sp)
    }
}

/** as etapas como contas num fio: prontas acesas, a de agora com o anel do andamento, as outras com o número */
@Composable
private fun BeadRail(tasks: List<TitledTask>, flow: FlowNow, seconds: FloatState) {
    val scroll = rememberScrollState(); val cell = 74.dp; val px = with(LocalDensity.current) { cell.toPx() }
    LaunchedEffect(flow.shown, scroll.maxValue) { scroll.animateScrollTo(((flow.shown - 3) * px).toInt().coerceIn(0, scroll.maxValue)) }
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
        tasks.forEachIndexed { i, task ->
            val stage = flow.stages[i]; val done = stage == TaskStage.COMPLETED; val now = stage == TaskStage.RUNNING
            if (i > 0) {
                val lit by animateFloatAsState(if (flow.done >= i) 1f else 0f, tween(600), label = "thread")
                Canvas(Modifier.width(cell - 36.dp).height(30.dp)) {
                    val y = size.height / 2f; val th = 3.dp.toPx(); val pad = 5.dp.toPx(); val w = size.width - pad * 2
                    drawLine(Color.White.copy(alpha = 0.13f), Offset(pad, y), Offset(pad + w, y), th, StrokeCap.Round)
                    if (lit > 0f) drawLine(Brush.horizontalGradient(listOf(ice, aurora)), Offset(pad, y), Offset(pad + w * lit, y), th, StrokeCap.Round)
                }
            }
            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                val p = flow.progress[i]
                Canvas(Modifier.fillMaxSize()) {
                    val c = center; val r = 14.dp.toPx(); val sw = 2.6.dp.toPx()
                    when {
                        done -> { drawCircle(ice.copy(alpha = 0.22f), r + 3.5.dp.toPx()); drawCircle(Brush.linearGradient(listOf(Color.White, ice, aurora), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r)), r) }
                        now -> {
                            val t = seconds.floatValue; val beat = 0.5f + 0.5f * sin(t * 4f)
                            drawCircle(ice.copy(alpha = 0.10f + 0.12f * beat), r + 4.dp.toPx()); drawCircle(Color(0xFF060A16), r); drawCircle(ice.copy(alpha = 0.22f), r, style = Stroke(sw))
                            val from = if (p >= 0f) -90f else (t * 300f) % 360f; val sweep = if (p >= 0f) 360f * p.coerceIn(0.02f, 1f) else 95f
                            drawArc(Brush.linearGradient(listOf(ice, Color.White, aurora), Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r)), from, sweep, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(sw, cap = StrokeCap.Round))
                        }
                        else -> { drawCircle(Color(0x73050812), r); drawCircle(Color.White.copy(alpha = 0.20f), r, style = Stroke(1.2.dp.toPx())) }
                    }
                }
                when {
                    done -> Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp), tint = CryoGlassColors.Deep)
                    now -> Icon(painterResource(task.runningIcon ?: R.drawable.ic_download), null, Modifier.size(14.dp), tint = Color.White)
                    else -> BootText("${i + 1}", 12.sp, Color.White.copy(alpha = 0.55f))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveCard(tasks: List<TitledTask>, flow: FlowNow, seconds: FloatState, modifier: Modifier, lines: Int = 2) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val shape = RoundedCornerShape(24.dp)
    Box(
        modifier.clip(shape).background(Brush.linearGradient(listOf(ice.copy(alpha = 0.17f), CryoGlassColors.Navy.copy(alpha = 0.42f), aurora.copy(alpha = 0.10f)))).drawWithCache {
            val sw = 1.4.dp.toPx(); val r = CornerRadius(24.dp.toPx() - sw / 2f); val rim = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.75f), ice.copy(alpha = 0.30f), aurora.copy(alpha = 0.65f)), Offset.Zero, Offset(size.width, size.height))
            onDrawWithContent { drawContent(); drawRoundRect(rim, Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), r, style = Stroke(sw)) }
        }.padding(horizontal = 18.dp, vertical = 15.dp)
    ) {
        //troca de etapa: uma sai e a outra entra no mesmo lugar
        Crossfade(tasks.getOrNull(flow.shown), animationSpec = tween(260), label = "step") { item ->
            if (item == null) { Spacer(Modifier.fillMaxWidth().height(104.dp)); return@Crossfade }
            val task = item.task; val progress by task.progress.collectAsStateWithLifecycle(); val message by task.message.collectAsStateWithLifecycle(); val rate by task.rateBytesPerSec.collectAsStateWithLifecycle()
            val stage by task.stage.collectAsStateWithLifecycle(); val p = if (stage == TaskStage.COMPLETED) 1f else progress
            val words = rememberTaskWords(message); val left = rememberRemaining(p); val title = resolveAndroidString(item.title).text
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color.White, ice, aurora))), contentAlignment = Alignment.Center) {
                        Icon(painterResource(if (stage == TaskStage.COMPLETED) R.drawable.ic_check else item.runningIcon ?: R.drawable.ic_download), null, Modifier.size(21.dp), tint = CryoGlassColors.Deep)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(title, style = TextStyle(fontFamily = BootFont, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, lineHeight = 20.sp, color = Color.White), maxLines = lines, overflow = TextOverflow.Ellipsis)
                        val line = words?.let { w -> listOfNotNull(w.label.takeIf { it.isNotBlank() && it != title }, w.file).joinToString("  ·  ") }.orEmpty()
                        if (line.isNotEmpty()) RollingText(line, 12.sp, CryoGlassColors.Frost.copy(alpha = 0.86f))
                    }
                    if (p >= 0f) Row(verticalAlignment = Alignment.Bottom) { BootText("${(p * 100).toInt()}", 27.sp, Color.White); BootText("%", 14.sp, ice, Modifier.padding(start = 1.dp, bottom = 3.dp)) }
                }
                IceTube(p, seconds, Modifier.fillMaxWidth(), 15.dp)
                if (rate != null || words?.amount != null || left != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    rate?.let { Fact(R.drawable.ic_cmenu_speed, "${formatFileSize(it)}/s") }
                    words?.amount?.let { Fact(R.drawable.ic_download, it) }
                    left?.let { Fact(R.drawable.ic_schedule_outlined, stringResource(R.string.cryo_task_left, it)) }
                }
            }
        }
    }
}

@Composable
private fun NextUp(tasks: List<TitledTask>, flow: FlowNow, modifier: Modifier) {
    val next = tasks.getOrNull(if (flow.running >= 0) flow.running + 1 else flow.done)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (next != null) {
            BootText(stringResource(R.string.cryo_task_next), 11.sp, CryoGlassColors.Ice, spacing = 1.sp)
            RollingText(resolveAndroidString(next.title).text, 13.sp, Color.White.copy(alpha = 0.80f), Modifier.weight(1f, fill = false))
        } else if (flow.finished) BootText(stringResource(R.string.cryo_task_done), 13.sp, CryoReady)
    }
}

/** O tanque: vidro, marcas de nível, o floco gravado que acende conforme o líquido sobe, ondas, bolhas e o vapor em cima. */
@Composable
internal fun CryoTank(level: () -> Float, seconds: FloatState, lite: Boolean, modifier: Modifier = Modifier) {
    val ice = CryoGlassColors.Ice; val soft = CryoGlassColors.IceSoft; val aurora = CryoGlassColors.Aurora; val deep = CryoGlassColors.Deep; val navy = CryoGlassColors.Navy
    Spacer(modifier.drawWithCache {
        val pad = 8.dp.toPx(); val box = Rect(pad, pad, size.width - pad, size.height - pad); val round = CornerRadius(56.dp.toPx())
        val wall = 7.dp.toPx(); val inner = Rect(box.left + wall, box.top + wall, box.right - wall, box.bottom - wall); val inRound = CornerRadius(round.x - wall)
        val glass = Path().apply { addRoundRect(RoundRect(inner, inRound)) }
        val shell = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.92f), ice.copy(alpha = 0.55f), lerp(navy, ice, 0.30f), aurora.copy(alpha = 0.90f)), Offset(box.left, box.top), Offset(box.right, box.bottom))
        val empty = Brush.verticalGradient(listOf(lerp(navy, Color.Black, 0.35f), lerp(deep, Color.Black, 0.50f)), inner.top, inner.bottom)
        val sides = Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.42f), 0.22f to Color.Transparent, 0.78f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.42f), startX = inner.left, endX = inner.right)
        val flake = cryoSnowflakePath(50.dp.toPx()); val mid = Offset(inner.center.x, inner.top + inner.height * 0.33f); val etched = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val back = Path(); val front = Path(); val crest = Path(); val points = if (lite) 14 else 26
        onDrawBehind {
            val t = seconds.floatValue; val v = level().coerceIn(0f, 1f); val h = inner.height; val top = inner.bottom - h * (0.05f + 0.95f * v)
            val swell = 5.dp.toPx() * (if (v > 0.97f) (1f - v) / 0.03f else 1f).coerceIn(0f, 1f)
            fun wave(x: Float, k: Float) = sin(x * 7.4f + t * 2.0f * k) * swell + sin(x * 13.1f - t * 1.5f * k + 1.3f) * swell * 0.42f
            fun fill(p: Path, k: Float, lift: Float) {
                p.rewind(); p.moveTo(inner.left, inner.bottom)
                for (i in 0..points) { val u = i / points.toFloat(); p.lineTo(inner.left + inner.width * u, top - lift + wave(u, k)) }
                p.lineTo(inner.right, inner.bottom); p.close()
            }
            //luz do tanque no ambiente
            for (q in 1..3) drawRoundRect(ice.copy(alpha = 0.055f), Offset(box.left - pad * q / 3f, box.top - pad * q / 3f), Size(box.width + pad * q / 1.5f, box.height + pad * q / 1.5f), CornerRadius(round.x + pad * q / 3f))
            clipPath(glass) {
                drawRect(empty, inner.topLeft, inner.size)
                translate(mid.x, mid.y) { rotate(t * 2.4f, Offset.Zero) { drawPath(flake, Color.White.copy(alpha = 0.10f), style = etched) } }
                //neve e vapor em cima do líquido
                for (i in 0 until (if (lite) 5 else 12)) { val u = ((t * (0.07f + 0.03f * (i % 3))) + i * 0.618f) % 1f; val y = top - 6.dp.toPx() - u * 70.dp.toPx(); if (y > inner.top) drawCircle(Color.White.copy(alpha = 0.45f * (1f - u) * sin((u * PI).toFloat()).coerceAtLeast(0f)), (1f + (i % 3) * 0.6f).dp.toPx(), Offset(inner.left + inner.width * ((i * 0.377f) % 1f) + sin(t + i) * 5.dp.toPx(), y)) }
                fill(back, -0.8f, 4.dp.toPx()); fill(front, 1f, 0f)
                drawPath(back, Brush.verticalGradient(listOf(aurora.copy(alpha = 0.60f), soft.copy(alpha = 0.35f)), top, inner.bottom))
                drawPath(front, Brush.verticalGradient(0f to ice, 0.35f to lerp(ice, soft, 0.75f), 1f to lerp(soft, deep, 0.55f), startY = top, endY = inner.bottom))
                clipPath(front) {
                    translate(mid.x, mid.y) { rotate(t * 2.4f, Offset.Zero) { drawPath(flake, Color.White.copy(alpha = 0.70f), style = etched) } }
                    for (i in 0 until (if (lite) 6 else 15)) {
                        val u = ((t * (0.10f + 0.05f * (i % 4))) + i * 0.713f) % 1f; val y = inner.bottom - u * (inner.bottom - top); val r = (1.4f + (i % 4) * 0.9f).dp.toPx()
                        val x = inner.left + inner.width * (0.12f + 0.76f * ((i * 0.4142f) % 1f)) + sin(t * 1.8f + i * 2f) * 4.dp.toPx(); val a = sin((u * PI).toFloat()).coerceAtLeast(0f)
                        drawCircle(Color.White.copy(alpha = 0.16f * a), r, Offset(x, y)); drawCircle(Color.White.copy(alpha = 0.50f * a), r, Offset(x, y), style = Stroke(0.9.dp.toPx()))
                    }
                }
                crest.rewind(); for (i in 0..points) { val u = i / points.toFloat(); val x = inner.left + inner.width * u; val y = top + wave(u, 1f); if (i == 0) crest.moveTo(x, y) else crest.lineTo(x, y) }
                drawPath(crest, Color.White.copy(alpha = 0.28f), style = Stroke(6.dp.toPx())); drawPath(crest, Color.White.copy(alpha = 0.92f), style = Stroke(1.6.dp.toPx()))
                //marcas de nível, acesas até onde o líquido chegou
                for (i in 1..11) { val y = inner.bottom - h * (0.05f + 0.95f * i / 12f); val long = i % 3 == 0; val lw = (if (long) 13 else 8).dp.toPx(); val on = y >= top; drawLine(Color.White.copy(alpha = if (on) 0.85f else 0.26f), Offset(inner.right - 9.dp.toPx() - lw, y), Offset(inner.right - 9.dp.toPx(), y), 2.dp.toPx(), StrokeCap.Round) }
                drawRect(sides, inner.topLeft, inner.size)
                //reflexo do vidro
                drawRoundRect(Color.White.copy(alpha = 0.26f), Offset(inner.left + 11.dp.toPx(), inner.top + h * 0.15f), Size(6.dp.toPx(), h * 0.36f), CornerRadius(3.dp.toPx()))
                drawRoundRect(Color.White.copy(alpha = 0.18f), Offset(inner.left + 11.dp.toPx(), inner.top + h * 0.54f), Size(6.dp.toPx(), h * 0.07f), CornerRadius(3.dp.toPx()))
            }
            drawRoundRect(lerp(deep, navy, 0.5f), Offset(box.left + wall / 2f, box.top + wall / 2f), Size(box.width - wall, box.height - wall), CornerRadius(round.x - wall / 2f), style = Stroke(wall))
            val sw = 1.8.dp.toPx()
            drawRoundRect(shell, Offset(box.left + sw / 2f, box.top + sw / 2f), Size(box.width - sw, box.height - sw), CornerRadius(round.x - sw / 2f), style = Stroke(sw))
            drawRoundRect(shell, inner.topLeft, inner.size, inRound, alpha = 0.55f, style = Stroke(1.dp.toPx()))
        }
    })
}
