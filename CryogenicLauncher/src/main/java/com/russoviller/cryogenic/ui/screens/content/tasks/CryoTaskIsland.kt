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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.coroutine.Task
import com.russoviller.cryogenic.coroutine.TaskStage
import com.russoviller.cryogenic.coroutine.TaskSystem
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.cryoGlow
import com.russoviller.cryogenic.ui.screens.game.BootText
import com.russoviller.cryogenic.ui.screens.game.CryoReady
import com.russoviller.cryogenic.utils.file.formatFileSize
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Onde a pessoa deixou as tarefas: 0..1 do espaço livre, então o mesmo canto vale para o painel, para a bolha e para qualquer tela. */
@Stable
internal class IslandSpot(x: Float, y: Float) {
    var x by mutableFloatStateOf(x.coerceIn(0f, 1f)); private set
    var y by mutableFloatStateOf(y.coerceIn(0f, 1f)); private set
    /** espaço que sobra em volta dela, em pixels */
    var room = IntSize.Zero

    fun drag(dx: Float, dy: Float) {
        if (room.width > 0) x = (x + dx / room.width).coerceIn(0f, 1f)
        if (room.height > 0) y = (y + dy / room.height).coerceIn(0f, 1f)
    }
}

/**
 * As tarefas que rodam por trás (downloads, instalações, contas): um painel que flutua por cima do Launcher. Dá para arrastar para
 * qualquer lugar e recolher numa bolha com o andamento, que também vai para onde a pessoa quiser. Acabou tudo, some sozinho.
 */
@Composable
fun CryoTaskIsland(visible: Boolean, modifier: Modifier = Modifier) {
    val tasks by TaskSystem.tasksFlow.collectAsStateWithLifecycle()
    //a que terminou bem ainda aparece um instante, pronta, antes de sair
    val leaving = remember { mutableStateListOf<Task>() }; var before by remember { mutableStateOf(emptyList<Task>()) }
    LaunchedEffect(tasks) {
        leaving.removeAll { it in tasks }
        leaving += before.filter { it !in tasks && it !in leaving && it.stage.value == TaskStage.COMPLETED }
        before = tasks
        if (leaving.isNotEmpty()) { delay(1100); leaving.clear() }
    }
    val shown = tasks + leaving.filter { it !in tasks }
    val spot = remember { IslandSpot(AllSettings.cryoTasksX.getValue() / 1000f, AllSettings.cryoTasksY.getValue() / 1000f) }
    val open = AllSettings.launcherTaskMenuExpanded.state
    TaskIsland(
        tasks = shown, visible = visible, open = open, spot = spot, modifier = modifier,
        onOpen = { AllSettings.launcherTaskMenuExpanded.save(it) },
        onMoved = { AllSettings.cryoTasksX.save((spot.x * 1000).roundToInt()); AllSettings.cryoTasksY.save((spot.y * 1000).roundToInt()) },
        onCancel = { TaskSystem.cancelTask(it.id) }
    )
}

@Composable
internal fun TaskIsland(tasks: List<Task>, visible: Boolean, open: Boolean, spot: IslandSpot, onOpen: (Boolean) -> Unit, onMoved: () -> Unit, onCancel: (Task) -> Unit, modifier: Modifier = Modifier) {
    //some com o que tinha dentro, em vez de encolher vazia
    var last by remember { mutableStateOf(tasks) }; if (tasks.isNotEmpty() && last != tasks) last = tasks
    val pop = spring<Float>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
    AnimatedVisibility(
        visible = visible && tasks.isNotEmpty(), modifier = modifier.fillMaxSize().padding(8.dp).layout { m, c ->
            val p = m.measure(Constraints(maxWidth = c.maxWidth, maxHeight = c.maxHeight)); spot.room = IntSize(c.maxWidth - p.width, c.maxHeight - p.height)
            layout(c.maxWidth, c.maxHeight) { p.place((spot.room.width * spot.x).roundToInt(), (spot.room.height * spot.y).roundToInt()) }
        },
        enter = fadeIn(tween(180)) + scaleIn(pop, initialScale = 0.6f), exit = fadeOut(tween(260)) + scaleOut(tween(260), targetScale = 0.7f)
    ) {
        AnimatedContent(
            open, contentAlignment = Alignment.Center, label = "island",
            transitionSpec = { (fadeIn(tween(200, 60)) + scaleIn(pop, initialScale = 0.72f)) togetherWith (fadeOut(tween(130)) + scaleOut(tween(200), targetScale = 0.72f)) using SizeTransform(clip = false) }
        ) { wide ->
            val hold = Modifier.pointerInput(spot) { detectDragGestures(onDragEnd = onMoved, onDragCancel = onMoved) { change, by -> change.consume(); spot.drag(by.x, by.y) } }
            if (wide) IslandPanel(last, { onOpen(false) }, onCancel, hold) else IslandBubble(last, { onOpen(true) }, hold)
        }
    }
}

/** o corpo escuro: dá para ler por cima de qualquer tela e de qualquer wallpaper */
private fun Modifier.islandBody(radius: androidx.compose.ui.unit.Dp): Modifier = drawWithCache {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val r = CornerRadius(radius.toPx()); val sw = 1.5.dp.toPx()
    val fill = Brush.linearGradient(listOf(lerp(CryoGlassColors.Navy, ice, 0.10f).copy(alpha = 0.97f), CryoGlassColors.Deep.copy(alpha = 0.98f)), Offset.Zero, Offset(size.width * 0.4f, size.height))
    val rim = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.90f), ice.copy(alpha = 0.55f), ice.copy(alpha = 0.25f), aurora.copy(alpha = 0.85f)), Offset.Zero, Offset(size.width, size.height))
    onDrawWithContent { drawRoundRect(fill, cornerRadius = r); drawContent(); drawRoundRect(rim, Offset(sw / 2f, sw / 2f), Size(size.width - sw, size.height - sw), CornerRadius(r.x - sw / 2f), style = Stroke(sw)) }
}

@Composable
private fun IslandPanel(tasks: List<Task>, onMinimize: () -> Unit, onCancel: (Task) -> Unit, hold: Modifier) {
    val seconds = rememberSeconds(rememberLite()); val ice = CryoGlassColors.Ice; val scroll = rememberScrollState(); val long = tasks.size > 3
    Column(
        Modifier.width(306.dp).cryoGlow(26.dp, selected = true, strength = 0.55f).clip(RoundedCornerShape(26.dp)).islandBody(26.dp)
            //até três tarefas o painel inteiro serve de alça; com mais, a lista rola e a alça é o topo
            .then(if (long) Modifier.pointerInput(Unit) { detectDragGestures { change, _ -> change.consume() } } else hold).padding(bottom = 10.dp)
    ) {
        Box(Modifier.fillMaxWidth().then(if (long) hold else Modifier).padding(top = 6.dp)) {
            Box(Modifier.align(Alignment.TopCenter).size(34.dp, 4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.34f)))
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Spinner(seconds, Modifier.size(20.dp))
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    BootText(stringResource(R.string.cryo_tasks_title), 16.sp, Color.White, Modifier.weight(1f, fill = false), fit = 11.sp)
                    Box(Modifier.clip(CircleShape).background(Brush.horizontalGradient(listOf(ice, CryoGlassColors.Aurora))).padding(horizontal = 8.dp, vertical = 2.dp)) { BootText("${tasks.size}", 11.sp, CryoGlassColors.Deep) }
                }
                Box(Modifier.size(32.dp).clip(CircleShape).background(ice.copy(alpha = 0.16f)).clickable(onClick = onMinimize), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_cryo_minimize), stringResource(R.string.generic_collapse), Modifier.size(17.dp), tint = Color.White)
                }
            }
        }
        Column(Modifier.heightIn(max = 232.dp).then(if (long) Modifier.verticalScroll(scroll) else Modifier).padding(horizontal = 10.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            for (task in tasks) key(task.id) { TaskLine(task, seconds) { onCancel(task) } }
        }
    }
}

@Composable
private fun TaskLine(task: Task, seconds: FloatState, onCancel: () -> Unit) {
    val progress by task.progress.collectAsStateWithLifecycle(); val message by task.message.collectAsStateWithLifecycle(); val rate by task.rateBytesPerSec.collectAsStateWithLifecycle(); val stage by task.stage.collectAsStateWithLifecycle()
    val done = stage == TaskStage.COMPLETED; val p = if (done) 1f else progress; val words = rememberTaskWords(message); val left = rememberRemaining(p); val ice = CryoGlassColors.Ice
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ice.copy(alpha = 0.10f)).padding(start = 11.dp, end = 8.dp, top = 9.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TaskRing(p, done, seconds, Modifier.size(42.dp), 11.5f)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                val label = words?.label ?: stringResource(R.string.cryo_tasks_title)
                if (words?.file != null) { BootText(if (done) stringResource(R.string.cryo_task_done) else label, 11.sp, if (done) CryoReady else ice, strong = false); RollingText(words.file, 13.5.sp, Color.White) }
                else { RollingText(label, 13.5.sp, Color.White); if (done) BootText(stringResource(R.string.cryo_task_done), 11.sp, CryoReady, strong = false) }
            }
            if (!done) Box(Modifier.size(30.dp).clip(CircleShape).background(CancelRed.copy(alpha = 0.16f)).clickable(onClick = onCancel), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.generic_cancel), Modifier.size(15.dp), tint = CancelRed)
            }
        }
        IceTube(p, seconds, Modifier.fillMaxWidth().padding(end = 3.dp), 8.dp)
        val facts = listOfNotNull(words?.amount, rate?.takeIf { !done }?.let { "${formatFileSize(it)}/s" }, left?.takeIf { !done }?.let { stringResource(R.string.cryo_task_left, it) })
        if (facts.isNotEmpty()) RollingText(facts.joinToString("   ·   "), 11.sp, CryoGlassColors.Frost.copy(alpha = 0.88f))
    }
}

/** O anel de uma tarefa, com a porcentagem dentro. */
@Composable
private fun TaskRing(progress: Float, done: Boolean, seconds: FloatState, modifier: Modifier, text: Float) {
    val ice = CryoGlassColors.Ice; val aurora = CryoGlassColors.Aurora; val level by animateFloatAsState(progress.coerceIn(0f, 1f), tween(450), label = "ring"); val ok by animateFloatAsState(if (done) 1f else 0f, tween(300), label = "ok")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = size.minDimension * 0.085f; val r = size.minDimension / 2f - sw; val box = Offset(center.x - r, center.y - r); val s = Size(r * 2, r * 2); val t = seconds.floatValue
            val shade = Brush.linearGradient(listOf(Color.White, lerp(ice, CryoReady, ok), lerp(aurora, CryoReady, ok)), box, Offset(box.x + r * 2, box.y + r * 2))
            drawCircle(Color(0x99050812), r); drawCircle(ice.copy(alpha = 0.20f), r, style = Stroke(sw))
            val from = if (progress >= 0f) -90f else (t * 280f) % 360f; val sweep = if (progress >= 0f) 360f * level else 90f
            if (sweep > 0.5f) { drawArc(lerp(ice, CryoReady, ok).copy(alpha = 0.22f), from, sweep, false, box, s, style = Stroke(sw * 2.3f, cap = StrokeCap.Round)); drawArc(shade, from, sweep, false, box, s, style = Stroke(sw, cap = StrokeCap.Round)) }
        }
        when {
            done -> Icon(painterResource(R.drawable.ic_check), null, Modifier.fillMaxSize(0.46f), tint = CryoReady)
            progress >= 0f -> BootText("${(progress * 100).toInt()}%", text.sp, Color.White)
            else -> Icon(painterResource(R.drawable.ic_cryo_snowflake), null, Modifier.fillMaxSize(0.42f), tint = ice)
        }
    }
}

@Composable
private fun Spinner(seconds: FloatState, modifier: Modifier) =
    Icon(painterResource(R.drawable.ic_cryo_snowflake), null, modifier.graphicsLayer { rotationZ = seconds.floatValue * 50f }, tint = CryoGlassColors.Ice)

@Composable
private fun IslandBubble(tasks: List<Task>, onOpen: () -> Unit, hold: Modifier) {
    val seconds = rememberSeconds(rememberLite()); val ice = CryoGlassColors.Ice
    val all = tasks.map { t -> key(t.id) { val p by t.progress.collectAsStateWithLifecycle(); val s by t.stage.collectAsStateWithLifecycle(); if (s == TaskStage.COMPLETED) 1f else p } }
    val known = all.filter { it >= 0f }; val mean = if (known.isEmpty()) -1f else known.average().toFloat(); val done = all.isNotEmpty() && all.all { it >= 1f } && tasks.all { it.stage.value == TaskStage.COMPLETED }
    Box(hold) {
        Box(Modifier.padding(4.dp).size(62.dp).cryoGlow(31.dp, selected = true, strength = 0.7f).clip(CircleShape).islandBody(31.dp).clickable(onClick = onOpen), contentAlignment = Alignment.Center) {
            TaskRing(mean, done, seconds, Modifier.size(54.dp), 14.5f)
        }
        if (tasks.size > 1) Box(Modifier.align(Alignment.TopEnd).size(21.dp).clip(CircleShape).background(Brush.linearGradient(listOf(ice, CryoGlassColors.Aurora))), contentAlignment = Alignment.Center) { BootText("${tasks.size}", 11.sp, CryoGlassColors.Deep) }
    }
}
