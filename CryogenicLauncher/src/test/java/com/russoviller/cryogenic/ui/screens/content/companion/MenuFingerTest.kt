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

package com.russoviller.cryogenic.ui.screens.content.companion

import com.russoviller.cryogenic.assistant.HerMenu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** O dedo dela no menu: é ele que leva a lista até a linha pedida, e o toque cai em cima dela. */
class MenuFingerTest {
    private class Menu(size: Int, target: Int) : HerMenu(size, target)
    /** uma lista de mentira em (x, y) da sala, balançando no ar */
    private class Page(val menu: Menu) : MenuFinger.Page {
        val row = 48f; val stride = 55f; val x = 196f; var y = 51f; var scroll = 0f; private var from = 0f; private var by = 0f; private var t = -1f; private var time = 1f; var dragged = 0f; var pressed = 0f
        override val width = 219f; override val height = 3 * row + 14f
        override fun toStage(p: FloatArray): Boolean { p[0] += x; p[1] += y; return true }
        override fun toList(p: FloatArray): Boolean { p[0] -= x; p[1] -= y; return true }
        override val left: Float get() = (menu.stops.getOrNull(menu.step - 1) ?: return 0f) * stride - scroll
        override fun spot(out: FloatArray): Boolean { out[0] = 0f; out[1] = width; out[2] = menu.target * stride - scroll + row / 2; return true }
        override fun hold() { t = -1f }
        override fun drag(by: Float) { scroll += by; dragged += abs(by) }
        override fun glide(seconds: Float) { from = scroll; by = left; t = 0f; time = seconds }
        override fun press(x: Float, y: Float, amount: Float) { pressed = amount }
        fun step(dt: Float) { if (t >= 0f) { t += dt; val u = min(1f, t / time); scroll = from + by * (1f - (1f - u).pow(3)); if (u >= 1f) t = -1f } }
    }
    private val seconds = mapOf("vm_open" to 1.85f, "vm_find" to 0.8f, "vm_back" to 0.8f, "vm_tap" to 1f, "vm_look" to 4f, "vm_off" to 1.1f, "vm_bye_in" to 1.3f, "vm_bye" to 2f, "vm_bye_off" to 1.1f)

    @Test fun herFingerTakesTheListToTheRightRowAndTapsIt() {
        for (fps in listOf(30, 60, 120)) for (size in listOf(1, 2, 3, 4, 9, 14, 60)) for (target in listOf(0, 1, 2, size / 2, size - 1).filter { it < size }.toSet()) {
            val what = "$target de $size a $fps"; val menu = Menu(size, target); val page = Page(menu); val f = MenuFinger(); val e = CompanionErrand(); val dt = 1f / fps
            var t = 0f; var found = -1f; var tapped = false; var closed = -1f; var still = 0f; val last = FloatArray(2); var seen = false
            e.onMenu = { c -> when (c) {
                "menu" -> f.page = page
                "swipe" -> menu.step++
                "found" -> found = t
                "pick" -> { tapped = true }
            } }
            e.openMenu(0f, menu.ways)
            while (e.stage != CompanionErrand.Stage.BACK && t < 40f) {
                e.step(dt, 1.2f) { seconds[it] ?: 1f }; page.y = 51f + 4f * sin(t * 1.37f); page.step(dt)
                val before = tapped
                f.step(dt, e, 172f, 104f, 89f)
                //a mão nunca dá um pulo
                if (seen && f.weight > 0.02f) assertTrue("$what pulou em $t", hypot(f.at[0] - last[0], f.at[1] - last[1]) < 1_700f * dt)
                seen = f.weight > 0.02f; last[0] = f.at[0]; last[1] = f.at[1]
                assertTrue(what, f.weight in 0f..1f && f.lift > -0.02f)
                if (f.touching) { still += dt; f.follow(f.at[0], f.at[1]); assertTrue("$what encostou fora do menu", f.at[1] - page.y in -2f..page.height + 2f && f.at[0] >= page.x) }
                //quando o toque vale, a ponta do dedo está em cima da linha pedida
                if (before && closed < 0f) { closed = t; assertEquals(what, target * page.stride - page.scroll + page.row / 2, f.at[1] - page.y, 8f); assertTrue(what, f.lift < 0.004f) }
                if (found >= 0f && t - found > 0.8f && e.stage == CompanionErrand.Stage.LOOK && !tapped) e.pick(bye = false, withKiss = false)
                if (closed >= 0f && t - closed > 1f) { f.page = null; e.finish() }
                t += dt
            }
            assertTrue("$what não terminou", t < 40f); assertEquals(what, menu.stops.size, menu.step)
            assertEquals(what, (menu.stops.lastOrNull() ?: 0) * page.stride, page.scroll, 0.5f)
            //quem começa cada passada é o dedo, não a lista sozinha
            if (menu.stops.isNotEmpty()) assertTrue("$what arrastou ${page.dragged}", page.dragged > menu.stops.size * 14f && still > menu.stops.size * 0.2f)
            assertEquals(what, 0f, page.pressed, 0f); f.step(dt, e, 172f, 104f, 89f); assertEquals(what, 0f, f.weight, 0f)
        }
    }

    @Test fun withoutAMenuTheAnimationKeepsTheArm() {
        val f = MenuFinger(); val e = CompanionErrand(); e.openMenu(0f, IntArray(0)); repeat(300) { e.step(1f / 60f, 1.2f) { n -> seconds[n] ?: 1f }; f.step(1f / 60f, e, 172f, 104f, 89f); assertEquals(0f, f.weight, 0f) }
    }
}
