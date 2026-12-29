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

package org.libsdl.app

import android.app.Activity
import android.app.Application
import android.view.KeyEvent
import android.view.View
import com.russoviller.cryogenic.ui.control.input.InputListener
import com.russoviller.cryogenic.ui.control.input.TouchCharInput
import com.russoviller.cryogenic.ui.control.input.TypedText
import com.russoviller.cryogenic.ui.preview.ShadowMMKV
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/** o que o jogo tem escrito no campo */
private val game = StringBuilder()
private fun erase() { if (game.isNotEmpty()) game.setLength(game.offsetByCodePoints(game.length, -1)) }

@Implements(className = "org.libsdl.app.SDLInputConnection", isInAndroidSdk = false)
class ShadowSdlTyping {
    companion object {
        @JvmStatic @Implementation fun nativeCommitText(text: String, cursor: Int) { game.append(text) }
        @JvmStatic @Implementation fun nativeGenerateScancodeForUnichar(c: Char) { if (c == '\b') erase() }
    }
}

@Implements(className = "org.libsdl.app.SDLActivity", isInAndroidSdk = false)
class ShadowSdlActivity {
    companion object {
        @JvmStatic @Implementation fun onNativeKeyDown(code: Int) { if (code == KeyEvent.KEYCODE_DEL) erase() }
        @JvmStatic @Implementation fun onNativeKeyUp(code: Int) {}
        @JvmStatic @Implementation fun onNativeSoftReturnKey() = false
    }
}

/** O teclado do celular escrevendo no jogo: o que aparece no campo tem que ser o que foi digitado, sem repetir. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, shadows = [ShadowMMKV::class, ShadowSdlTyping::class, ShadowSdlActivity::class], instrumentedPackages = ["com.tencent.mmkv", "org.libsdl.app"])
class SdlTypingTest {
    private val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val view = View(activity)
    private fun connect() = SDLInputConnection(view, true)
    private fun key(c: SDLInputConnection, code: Int) { c.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code)); c.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code)) }
    private fun SDLInputConnection.word(w: String) { for (i in 1..w.length) setComposingText(w.substring(0, i), 1) }

    @Before
    fun clean() { game.setLength(0); SDLInputConnection.forgetLastTyped() }

    @Test
    fun suggestionThenAnotherWord() {
        val c = connect(); c.word("Ultimo")
        c.beginBatchEdit(); c.commitText("Último ", 1); c.endBatchEdit(); assertEquals("Último ", game.toString())
        //o teclado tira o espaço que ele mesmo pôs, põe o do usuário e segue
        c.deleteSurroundingText(1, 0); c.commitText(" ", 1); assertEquals("Último ", game.toString()); assertEquals("Último ", c.getTextBeforeCursor(50, 0).toString())
        c.word("mapa"); assertEquals("Último mapa", game.toString())
        //voltou e corrigiu a palavra já terminada
        c.finishComposingText(); c.setComposingRegion(7, 11); c.commitText("Mapa", 1); assertEquals("Último Mapa", game.toString())
        //apagar palavra e apagar por tecla
        c.deleteSurroundingText(4, 0); assertEquals("Último ", game.toString()); key(c, KeyEvent.KEYCODE_DEL); assertEquals("Último", game.toString())
        c.word("x"); assertEquals("Últimox", game.toString())
    }

    @Test
    fun theLinkRestartsInTheMiddleOfAWord() {
        var c = connect(); c.word("Últim"); assertEquals("Últim", game.toString())
        //ligação nova (o jogo mexeu no campo), e o teclado continua a palavra dele
        c = connect(); c.setComposingText("Último", 1); assertEquals("Último", game.toString())
        c.setComposingText("Últimos", 1); assertEquals("Últimos", game.toString()); c.commitText("Últimos ", 1); assertEquals("Últimos ", game.toString())
        c = connect(); c.setComposingText("Últimos d", 1); assertEquals("Últimos d", game.toString())
        //um teclado que recomeça direito escreve só o que é novo
        c = connect(); c.word("ia"); assertEquals("Últimos dia", game.toString())
        //tempo depois, a mesma palavra é uma palavra nova
        ShadowSystemClock.advanceBy(Duration.ofSeconds(10)); c = connect(); c.setComposingText("dias", 1); assertEquals("Últimos diadias", game.toString())
    }

    @Test
    fun textFromBeforeTheKeyboardCanBeErased() {
        game.append("placa"); val c = connect(); c.deleteSurroundingText(2, 0); assertEquals("pla", game.toString())
        c.word("no"); c.finishComposingText(); assertEquals("plano", game.toString()); c.deleteSurroundingText(3, 0); assertEquals("pl", game.toString())
        c.deleteSurroundingTextInCodePoints(1, 0); assertEquals("p", game.toString()); key(c, KeyEvent.KEYCODE_DEL); assertEquals("", game.toString())
        c.commitText("a😀b", 1); c.deleteSurroundingText(1, 0); assertEquals("a😀", game.toString()); key(c, KeyEvent.KEYCODE_DEL); assertEquals("a", game.toString())
    }

    @Test
    fun theOldPathSendsOnlyWhatChanged() {
        val view = TouchCharInput(activity); activity.setContentView(view); var erased = 0; var sent = 0
        view.inputType = android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or android.text.InputType.TYPE_TEXT_VARIATION_FILTER or android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
        view.setListener(object : InputListener { override fun onSend(char: Char) { game.append(char); sent++ }; override fun onBackspace() { erase(); erased++ }; override fun onEnter() {} })
        view.enableKeyboard()
        fun link() = view.onCreateInputConnection(android.view.inputmethod.EditorInfo())!!
        var c = link(); for (i in 1..6) c.setComposingText("Ultimo".substring(0, i), 1)
        assertEquals("Ultimo", game.toString()); assertEquals(6, sent); assertEquals(0, erased)
        c.commitText("Último ", 1); assertEquals("Último ", game.toString())
        c = link(); c.setComposingText("Último e", 1); assertEquals("Último e", game.toString())
        c.finishComposingText(); c.deleteSurroundingText(1, 0); assertEquals("Último ", game.toString())
        //tocou em outra linha: o que vier depois é novo, e o que já estava lá fica
        TouchCharInput.forgetTyped(); c = link(); c.setComposingText("oi", 1); assertEquals("Último oi", game.toString())
        repeat(3) { c.finishComposingText(); c.deleteSurroundingText(1, 0) }; assertEquals("Último", game.toString())
        view.disableKeyboard()
    }

    @Test
    fun whatCountsAsRepeated() {
        assertEquals(6, TypedText.repeated("a Último", "Últimos", true)); assertEquals(7, TypedText.repeated("Último ", "Último e", true)); assertEquals(6, TypedText.repeated("Último", "Último", true))
        assertEquals(0, TypedText.repeated("Último", "Último", false)); assertEquals(0, TypedText.repeated("ha", "ha", true)); assertEquals(0, TypedText.repeated("a", "ab", true)); assertEquals(0, TypedText.repeated("", "Último", true))
        TypedText.change("Ultimo 😀", "Ultimo 😁").let { assertEquals(1, it.erase); assertEquals("😁", it.write) }
    }
}
