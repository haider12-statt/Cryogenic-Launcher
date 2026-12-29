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

package com.russoviller.cryogenic.streamer

import com.russoviller.cryogenic.live.LiveClient
import com.russoviller.cryogenic.live.LiveConfig
import com.russoviller.cryogenic.live.LiveConfigStore
import com.russoviller.cryogenic.live.LiveOrientation
import com.russoviller.cryogenic.live.LiveStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** O que só quem assistia via não pode aparecer na tela do celular quando a live acaba. */
class StreamAfterLiveTest {
    private fun format(tall: Boolean) {
        //o formato guardado, sem precisar do arquivo dele
        LiveConfigStore::class.java.getDeclaredMethod("setConfig", LiveConfig::class.java).apply { isAccessible = true }
            .invoke(LiveConfigStore, LiveConfig(orientation = if (tall) LiveOrientation.PORTRAIT else LiveOrientation.LANDSCAPE))
    }

    private fun live(status: LiveStatus, tall: Boolean) = LiveClient.applyTestState(status, 0L, privacy = false, micOn = false, messages = emptyList(), tall = tall)

    @After
    fun reset() { StreamExtrasStore.editing = null; live(LiveStatus.IDLE, false); format(false) }

    @Test
    fun portrait() {
        format(true)
        //durante a live e depois dela (acabada ou caída): nem imagem nem texto, mesmo com "Celular e live" marcado no 16:9
        for (status in listOf(LiveStatus.LIVE, LiveStatus.IDLE, LiveStatus.ERROR)) {
            live(status, tall = status == LiveStatus.LIVE)
            for (liveOnly in listOf(true, false)) assertEquals("$status $liveOnly", false, StreamLiveOnly.onGameScreen(liveOnly))
            assertEquals("$status", false, StreamLiveOnly.onGameScreen(StreamOverlay(), canFloat = true))
        }
        //o link "Celular e live" do 9:16 continua na tela, qualquer que seja a escolha dele no 16:9
        for (liveOnly in listOf(true, false)) assertEquals(true, StreamLiveOnly.onGameScreen(StreamOverlay(tallPhone = true, liveOnly = liveOnly), canFloat = true))
    }

    @Test
    fun landscape() {
        format(false)
        for (status in listOf(LiveStatus.LIVE, LiveStatus.IDLE, LiveStatus.ERROR)) {
            live(status, tall = false)
            assertEquals("$status", true, StreamLiveOnly.onGameScreen(false)); assertEquals("$status", false, StreamLiveOnly.onGameScreen(true))
            assertEquals("$status", true, StreamLiveOnly.onGameScreen(StreamOverlay(), canFloat = true))
            //a escolha do 9:16 não vale aqui
            assertEquals("$status", false, StreamLiveOnly.onGameScreen(StreamOverlay(liveOnly = true, tallPhone = true), canFloat = true))
        }
    }

    @Test
    fun placingShowsEverything() {
        format(true); StreamExtrasStore.editing = StreamEditMode.IMAGES
        assertEquals(true, StreamLiveOnly.onGameScreen(true)); assertEquals(true, StreamLiveOnly.onGameScreen(StreamOverlay(), canFloat = false))
    }
}
