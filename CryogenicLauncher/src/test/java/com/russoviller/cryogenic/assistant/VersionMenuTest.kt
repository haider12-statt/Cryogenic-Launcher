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

package com.russoviller.cryogenic.assistant

import android.app.Application
import android.os.Looper
import com.russoviller.cryogenic.game.download.assets.platform.PlatformVersion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy
import java.time.Duration

/** O menu das versões: a mão dela sempre chega na versão pedida, e a cena anda com ou sem o 3D. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class VersionMenuTest {
    @Test fun theListAlwaysStopsOnTheRightVersion() {
        for (size in 1..60) for (target in 0 until size) {
            val stops = HerMenu.route(size, target); val what = "$target de $size: ${stops.toList()}"
            if (size < HerMenu.VISIBLE || size == HerMenu.VISIBLE && target < 2) { assertEquals(what, 0, stops.size); continue }
            val end = stops.last(); assertTrue(what, target in end until end + HerMenu.VISIBLE)
            //a pedida para na altura do ombro dela (a primeira fica em cima); nunca embaixo, onde o braço não chega direito
            assertEquals(what, if (target == 0) 0 else 1, target - end)
            //com mais de três ela sempre procura; cada passada anda, e nenhuma sai da lista
            assertTrue(what, stops.size in 1..4 && stops.all { it in 0..size - HerMenu.VISIBLE + 1 }); assertTrue(what, (listOf(0) + stops.toList()).zipWithNext().all { (a, b) -> a != b })
        }
        assertArrayEquals(intArrayOf(2, 0), HerMenu.route(4, 0)); assertArrayEquals(intArrayOf(1, 2), HerMenu.route(4, 3)); assertEquals(3, HerMenu.route(30, 0).size)
    }

    private fun file(name: String, vararg games: String, loaders: String = "Fabric"): PlatformVersion = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(PlatformVersion::class.java)) { p, m, a ->
        when (m.name) {
            "platformId" -> name; "platformDisplayName" -> name; "platformFileName" -> "$name.zip"; "platformGameVersion" -> games.toList().toTypedArray(); "platformLoaders" -> emptyList<Any>()
            "toString" -> name; "hashCode" -> System.identityHashCode(p); "equals" -> p === a[0]; else -> null
        }
    } as PlatformVersion
    private val files = listOf(file("ZALITH OPTIMIZED - 26.4 • v1.5", "26.4"), file("ZALITH OPTIMIZED - 1.21.1 • v2.0", "1.21.1"), file("ZALITH OPTIMIZED - 26.4 • v1.4", "26.4"), file("ZALITH OPTIMIZED + SHADER - 1.21.1 • v1.9", "1.21.1"),
        file("ZALITH OPTIMIZED - FORGE - 1.20.1 • v1.0", "1.20.1"), file("ZALITH OPTIMIZED - 26.3 • v1.2", "26.3"))

    @Test fun showsEveryModpackFromTheNewestGame() {
        val list = ZalithFinder.read(files)
        val menu = ZalithFinder.menu(list, ZalithFinder.choose(list, AssistantIntent.InstallZalith("1.21.1", false)))
        assertEquals(listOf("26.4", "26.4", "26.3", "1.21.1", "1.21.1", "1.20.1").map { "Zalith Optimized $it" }, menu.rows.map { it.name })
        assertEquals(listOf("Fabric • v1.5", "Fabric • v1.4", "Fabric • v1.2", "Fabric • v2.0", "Fabric • v1.9 • + SHADER", "Forge • v1.0"), menu.rows.map { it.note })
        assertEquals(3, menu.target); assertEquals(6, menu.rows.map { it.id }.toSet().size)
    }

    private class Stage(val log: ArrayList<String>, val able: Boolean = true) : StageActor {
        override val standing = true
        private fun later(vararg cues: Pair<String, Int>) { for ((n, ms) in cues) android.os.Handler(Looper.getMainLooper()).postDelayed({ onCue?.invoke(n) }, ms.toLong()) }
        override fun begin(tone: Tone): Boolean { log += "begin $tone"; later("away" to 300); return able }
        override fun comeBack(withButton: Boolean) { log += "back"; later("ready" to 300) }
        override fun press() { log += "press"; later("tap" to 200) }
        private fun menu(ways: IntArray) { later("menu" to 300); for (i in ways.indices) later("swipe" to 500 + 300 * i); later("found" to 600 + 300 * ways.size) }
        override fun turnMenu(ways: IntArray): Boolean { log += "turn"; menu(ways); return true }
        override fun openMenu(ways: IntArray): Boolean { log += "open"; if (able) menu(ways); return able }
        override fun pick(bye: Boolean, kiss: Boolean) { log += if (bye) "pick bye" else "pick"; onCue?.invoke("aim"); later("pick" to 400); if (bye) later("bye" to 560) }
        override fun settle() { log += "settle" }
        override fun finish() { log += "finish" }
        override fun celebrate() {}
        override fun label(text: String) { log += "label $text" }
        override fun offer() = false
        override fun discordLabel() {}
        override var onCue: ((String) -> Unit)? = null
    }

    /** roda uma cena inteira; devolve o que aconteceu, na ordem */
    private fun play(log: ArrayList<String>, limit: Int = 60_000, block: suspend CoroutineScope.() -> Unit) {
        val job = CoroutineScope(Dispatchers.Main).launch(block = block); var t = 0
        while (!job.isCompleted && t < limit) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)); Thread.sleep(1); t += 20 }
        assertTrue("parou em $log", job.isCompleted)
    }

    @Test fun opensTheGameSecondsAfterTheGoodbye() {
        for (stage in listOf<(ArrayList<String>) -> StageActor?>({ Stage(it) }, { Stage(it, able = false) }, { null })) for (count in listOf(2, 9)) {
            val log = ArrayList<String>(); val actor = stage(log); val rows = List(count) { VersionMenu.Row("v$it", "Versão $it", "", null) }; val menu = VersionMenu(VersionMenu.Kind.MINE, rows, count - 1)
            var open: VersionMenu? = null
            val scene = PlayErrand(Lang.PT, { actor }, { line, begun -> begun(); log += "fala"; kotlinx.coroutines.delay(900) }, {}, tone = Tone.LAZY, show = { open = it; log += if (it == null) "fecha" else "menu" }) { assertEquals(VersionMenu.State.WORKING, menu.state); log += "abre" }
            play(log) { scene.run(this, "Versão ${count - 1}", menu) }
            assertNull(open); assertEquals((actor as? Stage)?.able == true, menu.led); assertEquals(menu.stops.size, menu.step); assertEquals(1, menu.taps)
            //fala abrindo o menu, "achei!", toca e já se despede; só depois o jogo abre
            assertEquals(listOf("fala", "menu", "fala", "fala", "abre", "fecha"), log.filter { it in setOf("fala", "menu", "abre", "fecha") })
            if (actor != null) assertEquals("finish", log.last())
            if ((actor as? Stage)?.able == true) assertTrue("$log", log.indexOf("pick bye") in log.indexOf("menu")..log.indexOf("abre"))
        }
    }

    @Test fun installsFromTheMenu() {
        ZalithFinder::class.java.getDeclaredField("cache").apply { isAccessible = true }.get(null).let { @Suppress("UNCHECKED_CAST") (it as java.util.concurrent.atomic.AtomicReference<Pair<Long, List<PlatformVersion>>?>).set(System.currentTimeMillis() to files) }
        for (actor in listOf(true, false)) {
            val log = ArrayList<String>(); val hands = if (actor) Stage(log) else null; var menu: VersionMenu? = null; var order: InstallOrder? = null; val said = ArrayList<String>(); val states = ArrayList<VersionMenu.State>()
            val e = ZalithErrand(Lang.PT, Tone.NEW, { hands }, { line, begun -> begun(); said += line; menu?.let { states += it.state }; kotlinx.coroutines.delay(1_200) }, {}, { order = it }, { menu = it }, {})
            play(log) { e.run(this, AssistantIntent.InstallZalith("1.21.1", false)) }
            assertEquals("ZALITH OPTIMIZED - 1.21.1 • v2.0", order!!.version.platformDisplayName())
            assertEquals(VersionMenu.State.WORKING, menu!!.state); assertEquals(2, menu!!.taps); assertEquals(3, menu!!.target); assertEquals(menu!!.stops.size, menu!!.step)
            if (actor) assertEquals(listOf("begin NEW", "label Otimização", "back", "press", "turn", "pick", "pick", "settle"), log)
            assertTrue("$said", said.any { "1.21.1" in it }); assertTrue("$said", said.last() in ZalithErrand.goPt); assertEquals(listOf(VersionMenu.State.LOOKING, VersionMenu.State.PICKED), states)
        }
    }
}
