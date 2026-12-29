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

package com.russoviller.cryogenic.ui.screens.splash

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.components.AbstractUnpackTask
import com.russoviller.cryogenic.components.InstallableItem
import com.russoviller.cryogenic.legal.AvailableAgreement
import com.russoviller.cryogenic.ui.components.CryoTheme
import com.russoviller.cryogenic.ui.preview.ShadowMMKV
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Desenha a entrada do Launcher (abertura, etapas e instalação; quadros em cryo.previewDir) e confere o caminho até o fim. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w927dp-h428dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class WelcomePreviewRender {
    @get:Rule
    val rule = createComposeRule()

    private class Fake : AbstractUnpackTask() { override fun checkState() = InstallableItem.State.NOT_STARTED; override suspend fun run() {} }

    @Test
    fun entrance() {
        val dir = File(System.getProperty("cryo.previewDir") ?: "/tmp").apply { mkdirs() }
        rule.mainClock.autoAdvance = false
        System.getProperty("cryo.bootColors")?.split(',')?.map { Color(it.toLong(16)) }?.let { (i, a, d, n) -> CryoTheme.spec = CryoTheme.spec.copy(ice = i, aurora = a, deep = d, navy = n) }
        val (w, h) = (System.getProperty("cryo.bootSize") ?: "927x428").split('x').map { it.toInt().dp }
        val items = listOf(
            "authlib-injector" to "Modifica a authlib em tempo de execução para habilitar logins externos", "caciocavallo" to "Backend GUI portátil para OpenJDK", "caciocavallo 17" to "Backend GUI portátil para OpenJDK",
            "Internal-17" to "Ambiente Java 17 (necessário para Minecraft 1.17+)", "Internal-21" to "Ambiente Java 21 (necessário para Minecraft 1.20.5+)", "Internal-25" to "Ambiente Java 25 (necessário para Minecraft 26.1+)",
            "Internal-8" to "Ambiente Java 8 (necessário para Minecraft 1.16 e versões anteriores)", "JNA" to "Permite que o Minecraft chame diretamente funções de baixo nível do OS", "Launcher Components" to "Componentes essenciais do launcher",
            "LWJGL 3.3.3" to "Biblioteca de jogos Java leve", "LWJGL 3.4.1" to "Biblioteca de jogos Java leve"
        ).map { InstallableItem(it.first, it.second, Fake()) }
        var setup by mutableStateOf(false); var installed = 0; var finished = 0; val terms = MutableStateFlow<AvailableAgreement?>(null)
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val stage = rememberEntrance()
                CompositionLocalProvider(LocalEntrance provides stage) {
                    Box(Modifier.size(w, h)) {
                        EntranceStage(stage, Modifier.fillMaxSize())
                        if (!setup) WelcomeExperience(isVisible = true, canStart = true, hasTerms = false, onFinished = { finished++; setup = true }, modifier = Modifier.fillMaxSize()) {}
                        else SetupExperience(items) { installed++; items.forEach { it.updateState(InstallableItem.State.RUNNING) } }
                    }
                }
            }
        }
        var now = 0L
        fun shot(name: String) { rule.waitForIdle(); val b = rule.onRoot().captureToImage().asAndroidBitmap(); File(dir, "in_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        fun at(ms: Long, name: String) { while (now < ms) { rule.mainClock.advanceTimeBy(16); now += 16 }; shot(name) }
        fun wait(ms: Long, name: String? = null) { val end = now + ms; while (now < end) { rule.mainClock.advanceTimeBy(16); now += 16 }; name?.let { shot(it) } }
        for (t in listOf(150L, 500L, 900L, 1400L, 1900L, 2010L, 2120L, 2300L, 2560L, 2760L, 3000L, 3500L, 4800L)) at(t, "a%04d".format(t))
        rule.onNodeWithText("PRÓXIMO").performClick(); wait(200, "b1"); wait(1400, "b2"); wait(1500, "b3")
        rule.onNodeWithText("PRÓXIMO").performClick(); wait(2200, "c1")
        rule.onNodeWithText("COMEÇAR").performClick(); wait(420, "d1"); wait(500, "d2"); assertEquals(1, finished)
        wait(1500, "e0")
        rule.onNodeWithText("INSTALAR").performClick(); rule.waitForIdle(); assertEquals(1, installed)
        fun java(v: Int) = items.first { it.name == "Internal-$v" }
        items.filter { !it.name.startsWith("Internal") && !it.name.startsWith("LWJGL") }.forEach { it.updateState(InstallableItem.State.FINISHED) }
        items.filter { it.name.startsWith("LWJGL") }.forEach { it.task.updateProgress(0.5f) }
        java(8).task.updateProgress(0.62f); java(17).task.updateProgress(0.35f); java(21).task.updateProgress(0.24f); java(25).task.updateProgress(0.12f); wait(1200, "e1")
        items.filter { it.name.startsWith("LWJGL") }.forEach { it.updateState(InstallableItem.State.FINISHED) }; java(8).updateState(InstallableItem.State.FINISHED)
        java(17).task.updateProgress(0.83f); java(21).task.updateProgress(0.71f); java(25).task.updateProgress(0.55f); wait(1500, "e2")
        items.forEach { it.updateState(InstallableItem.State.FINISHED) }; wait(650, "e3")
        assertTrue(rule.onRoot().fetchSemanticsNode().children.isNotEmpty())
    }

    /** Com termos de uso: só dá para começar depois de aceitar. */
    @Test
    fun terms() {
        val dir = File(System.getProperty("cryo.previewDir") ?: "/tmp").apply { mkdirs() }; rule.mainClock.autoAdvance = false; var finished = 0
        val doc = { t: String -> AvailableAgreement.DocumentFile.Data(t, "legal/data.json") }
        val terms = MutableStateFlow<AvailableAgreement?>(AvailableAgreement("1", listOf(AvailableAgreement.DocumentFile("global", listOf(doc("Termos de Uso"), doc("Política de Privacidade"))))))
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val stage = rememberEntrance(); var ok by androidx.compose.runtime.remember { mutableStateOf(false) }
                CompositionLocalProvider(LocalEntrance provides stage) {
                    Box(Modifier.fillMaxSize()) {
                        EntranceStage(stage, Modifier.fillMaxSize())
                        WelcomeExperience(isVisible = true, canStart = ok, hasTerms = true, onFinished = { finished++ }, modifier = Modifier.fillMaxSize(), startAt = 4.0f, startPage = 2) { WelcomeTerms(terms, ok, { ok = it }, {}, it) }
                    }
                }
            }
        }
        repeat(170) { rule.mainClock.advanceTimeBy(16); Thread.sleep(2) }
        rule.onNodeWithText("COMEÇAR").performClick(); rule.mainClock.advanceTimeBy(1200); assertEquals(0, finished)
        rule.onNodeWithText("Li e concordo com os documentos acima.").performClick(); rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
        val b = rule.onRoot().captureToImage().asAndroidBitmap(); File(dir, "in_terms.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        rule.onNodeWithText("COMEÇAR").performClick(); rule.mainClock.advanceTimeBy(1200); rule.waitForIdle(); assertEquals(1, finished)
    }
}
