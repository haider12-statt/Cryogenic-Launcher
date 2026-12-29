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

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.coroutine.Task
import com.russoviller.cryogenic.coroutine.TaskStage
import com.russoviller.cryogenic.coroutine.TitledTask
import com.russoviller.cryogenic.ui.androidText
import com.russoviller.cryogenic.ui.components.CryoTheme
import com.russoviller.cryogenic.ui.preview.ShadowMMKV
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** As telas de tarefas do Cryogenic: instalar, abrir o jogo e o que flutua por cima do Launcher. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w907dp-h419dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class CryoTasksPreview {
    @get:Rule val rule = createComposeRule()
    private fun settle(ms: Long) = repeat((ms / 32).toInt()) { rule.mainClock.advanceTimeBy(32L); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
    private fun save(name: String) {
        val dir = System.getProperty("cryo.previewDir") ?: return
        File(dir).mkdirs(); File(dir, "tasks_$name.png").outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun show(content: @Composable () -> Unit) {
        val wall = System.getProperty("cryo.wall")?.let { BitmapFactory.decodeFile(it) }?.asImageBitmap()
        rule.mainClock.autoAdvance = false
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { Box(Modifier.fillMaxSize().background(Color(0xFFE9DCC8))) { if (wall != null) Image(wall, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop); content() } } }
    }
    private fun task(stage: TaskStage = TaskStage.PREPARING, progress: Float = -1f, text: String? = null, rate: Long? = null) = Task.runTask(task = {}).apply { updateStage(stage); updateProgress(progress); text?.let { updateMessage(androidText(it)) }; rate?.let { updateSpeed(it) } }
    private fun step(title: String, icon: Int?, task: Task) = TitledTask(androidText(title), icon, task)
    private fun warm() { CryoTheme.spec = CryoTheme.spec.copy(ice = Color(0xFFFFC27A), iceSoft = Color(0xFFF07A2E), aurora = Color(0xFFFFE3A8), frost = Color(0xFFFFEFD9), deep = Color(0xFF1E1206), navy = Color(0xFF452A10)) }

    private fun cool() { CryoTheme.spec = CryoTheme.spec.copy(ice = Color(0xFFB5B3FE), iceSoft = Color(0xFF7C7AE6), aurora = Color(0xFFDEADFF), frost = Color(0xFFE9E8FF), deep = Color(0xFF050516), navy = Color(0xFF12123E)) }

    private fun modpack(p: Float) = listOf(
        step("Limpar arquivos de cache", R.drawable.ic_auto_delete_outlined, task(TaskStage.COMPLETED, 1f)),
        step("Baixar arquivo principal ZALITH OPTIMIZED - 26.4.1 • v1", null, task(TaskStage.RUNNING, p, rate = 4_812_000)),
        step("Analisar Modpack", R.drawable.ic_build_outlined, task()), step("Inserir nome da versão", R.drawable.ic_edit_outlined, task()),
        step("Baixar arquivos do Modpack", null, task()), step("Obter carregadores de mods", R.drawable.ic_build_outlined, task())
    )

    @Test fun installingAModpack() {
        warm(); val steps = modpack(0.42f); show { TaskStage { CryoTankScreen("Instalando o Modpack", steps, {}) } }; settle(1500); save("tank_1")
        repeat(90) { steps[1].task.updateProgress(0.42f + it * 0.003f); settle(64) }; save("tank_2")
        steps[1].task.updateStage(TaskStage.COMPLETED); steps[2].task.updateStage(TaskStage.RUNNING); steps[2].task.updateMessage(androidText("Lendo mods/sodium-fabric-0.8.1+mc26.4.1.jar (112/284)")); settle(1600); save("tank_3")
        for (i in 2..4) steps[i].task.updateStage(TaskStage.COMPLETED); steps[5].task.updateStage(TaskStage.RUNNING); steps[5].task.updateProgress(0.6f); settle(1800); save("tank_4")
    }

    @Test fun startingTheGame() {
        cool()
        val steps = listOf(step("Fazendo login como RussoViller", R.drawable.ic_login, task(TaskStage.COMPLETED, 1f)), step("Verificando mods", R.drawable.ic_extension_outlined, task(TaskStage.COMPLETED, 1f)),
            step("Verificando a integridade do jogo", R.drawable.ic_assignment_filled, task(TaskStage.RUNNING, 0.31f, "Verificando assets/objects/3f/3fae21.ogg (1.204/3.871)")), step("Iniciar o jogo", R.drawable.ic_rocket_launch_filled, task()))
        show { TaskStage { CryoLaunchScreen("1.21.11 PVP", "MC 1.21.11", "Fabric", steps, {}) { Image(painterResource(R.drawable.img_minecraft), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } } }
        settle(150); save("launch_0"); settle(1700); save("launch_1"); steps[2].task.updateProgress(0.9f); settle(900); save("launch_2")
        steps[2].task.updateStage(TaskStage.COMPLETED); steps[3].task.updateStage(TaskStage.RUNNING); settle(900); save("launch_3"); steps[3].task.updateStage(TaskStage.COMPLETED); settle(900); save("launch_4")
    }

    @Test fun withTheInstallerLog() {
        cool(); val log = com.russoviller.cryogenic.coroutine.TaskLogOutput(kotlinx.coroutines.flow.MutableStateFlow(null), androidText("Log do instalador")).apply { start() }; repeat(30) { log.appendLine("[$it] Patching net/minecraft/client/Minecraft 1/1") }
        val steps = modpack(0.5f); show { TaskStage { CryoTankScreen("Instalando o Forge 1.20.1", steps, {}, log) } }; settle(1500); save("tank_log")
    }

    @Test fun startingWithTwoSteps() {
        val steps = listOf(step("Verificando mods", R.drawable.ic_extension_outlined, task(TaskStage.RUNNING)), step("Iniciar o jogo", R.drawable.ic_rocket_launch_filled, task()))
        show { TaskStage { CryoLaunchScreen("26.3 RUSSO SURVIVAL TÉCNICO COM UM NOME BEM COMPRIDO", "MC 26.3", "Fabric", steps, {}) { } } }; settle(1200); save("launch_two")
    }

    @Test fun tasksFloatAndFollowTheFinger() {
        warm(); val one = task(TaskStage.RUNNING, 0.05f, "Baixando e instalando recursos Flashback-0.50.0-for-MC26.3.jar (11,24 MB/191,74 MB)", 491_000)
        val two = task(TaskStage.RUNNING, -1f, "Baixando e instalando recursos Sodium Extra 1.2.jar"); var list by mutableStateOf(listOf(one)); var open by mutableStateOf(true); var saved = 0; val spot = IslandSpot(0.30f, 1f); val cancelled = ArrayList<Task>()
        show { TaskIsland(list, true, open, spot, { open = it }, { saved++ }, { cancelled += it }) }; settle(700); save("island_1")
        list = listOf(one, two); settle(600); save("island_2")
        //arrasta o painel até o canto de cima, à direita
        fun drag(from: Offset, to: Offset) = rule.onRoot().performTouchInput { down(from); repeat(12) { moveTo(from + (to - from) * ((it + 1) / 12f)) }; up() }
        rule.onRoot().performTouchInput { val s = Offset(width * 0.42f, height * 0.62f); down(s); repeat(20) { moveBy(Offset(width * 0.04f, -height * 0.06f)) }; up() }; settle(300); save("island_3")
        assertEquals(1f, spot.x, 0.001f); assertEquals(0f, spot.y, 0.001f); assertEquals(1, saved)
        //recolhe, arrasta a bolha para o canto de baixo, à esquerda, e abre de novo com um toque
        rule.onNodeWithContentDescription("Colapso").performTouchInput { click() }; settle(900); assertTrue(!open); save("island_4")
        rule.onRoot().performTouchInput { val s = Offset(width - 80f, 80f); down(s); repeat(20) { moveBy(Offset(-width * 0.06f, height * 0.06f)) }; up() }; settle(300); save("island_5")
        assertEquals(0f, spot.x, 0.001f); assertEquals(1f, spot.y, 0.001f); assertTrue(!open); assertEquals(2, saved)
        rule.onRoot().performTouchInput { click(Offset(80f, height - 80f)) }; settle(900); assertTrue(open); save("island_6")
        one.updateProgress(1f); one.updateStage(TaskStage.COMPLETED); settle(500); save("island_7"); list = emptyList(); settle(900); save("island_8"); assertTrue(cancelled.isEmpty())
    }
}
