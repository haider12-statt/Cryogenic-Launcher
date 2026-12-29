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

package com.russoviller.cryogenic.ui.control.input

import android.content.Context
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import org.libsdl.app.SDLActivity

/** O que acontece entre o teclado do celular e quem recebe o texto (o jogo ou um campo do Launcher). */
object TypedText {
    /** Para o jogo, que só entende "apaga um" e "escreve isto": o caminho mais curto de um texto ao outro. */
    class Change(@JvmField val erase: Int, @JvmField val write: String)

    @JvmStatic
    fun change(old: CharSequence, new: CharSequence): Change {
        val a = old.toString(); val b = new.toString()
        var same = 0; val most = minOf(a.length, b.length)
        while (same < most) {
            val c = a.codePointAt(same); if (c != b.codePointAt(same)) break
            same += Character.charCount(c)
        }
        return Change(a.codePointCount(same, a.length), b.substring(same))
    }

    /**
     * Quantos caracteres antes do cursor o teclado está escrevendo de novo.
     *
     * Quando a ligação com o campo recomeça no meio de uma palavra, alguns teclados não largam a palavra que estavam montando: na
     * letra seguinte mandam a palavra inteira mais a letra, como se nada tivesse sido escrito, e ela aparece repetida ("Último" vira
     * "ÚltimoÚltimos"). [before] já termina com o que [text] repete: é isso que precisa ser trocado, e não somado.
     */
    @JvmStatic
    fun repeated(before: CharSequence, text: CharSequence, composing: Boolean): Int {
        val n = text.length
        //a mesma palavra mais uma letra
        if (n >= 3 && before.length >= n - 1 && before.endsWith(text.subSequence(0, n - 1))) return n - 1
        //a mesma palavra, igual: só vale para a que ainda está sendo montada (colar duas vezes a mesma coisa é de propósito)
        if (composing && n >= 3 && before.length >= n && before.endsWith(text)) return n
        return 0
    }

    /** Um campo do próprio Launcher está com o teclado (e não o jogo). */
    @JvmStatic
    fun launcherIsTyping(context: Context?): Boolean {
        if (context == null || TouchCharInput.isActive() || SDLActivity.ownsKeyboard()) return false
        return (context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)?.isAcceptingText == true
    }
}

/** Ligação com o teclado que não deixa a palavra repetir (ver [TypedText.repeated]). */
class RepeatGuard(target: InputConnection) : InputConnectionWrapper(target, true) {
    /** há uma palavra em montagem, e o teclado sabe: ele mesmo troca ela inteira */
    private var building = false

    override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean =
        joined(text, true) { super.setComposingText(text, newCursorPosition) }.also { building = !text.isNullOrEmpty() }

    override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean =
        joined(text, false) { super.commitText(text, newCursorPosition) }.also { building = false }

    override fun setComposingRegion(start: Int, end: Int): Boolean = super.setComposingRegion(start, end).also { building = start != end }
    override fun finishComposingText(): Boolean = super.finishComposingText().also { building = false }

    private inline fun joined(text: CharSequence?, composing: Boolean, write: () -> Boolean): Boolean {
        val again = if (building || text == null || text.length < 3 || !getSelectedText(0).isNullOrEmpty()) 0
        else TypedText.repeated(getTextBeforeCursor(text.length, 0) ?: "", text, composing)
        if (again == 0) return write()
        beginBatchEdit()
        try { deleteSurroundingText(again, 0); return write() } finally { endBatchEdit() }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
private val guard = PlatformTextInputInterceptor { request, next ->
    next.startInputMethod(PlatformTextInputMethodRequest { info -> RepeatGuard(request.createInputConnection(info)) })
}

/** Todos os campos de texto dentro de [content] ganham a proteção contra palavra repetida. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun GuardedTyping(content: @Composable () -> Unit) = InterceptPlatformTextInput(guard, content)
