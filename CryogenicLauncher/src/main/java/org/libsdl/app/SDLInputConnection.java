/*
 * This file is part of SDL3 android-project java code.
 * Licensed under the zlib license: https://www.libsdl.org/license.php
 */

package org.libsdl.app;

import androidx.annotation.Keep;

import android.content.Context;
import android.os.SystemClock;
import android.text.Editable;
import android.text.Selection;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputMethodManager;

import com.russoviller.cryogenic.ui.control.input.TypedText;

/*
 * O jogo não conta ao teclado o que há no campo, então aqui fica uma cópia do que foi digitado nesta ligação (mEditable) e do que já
 * foi mandado ao jogo (mCommittedText). As duas têm que andar juntas: quando algo apagava no jogo sem apagar na cópia, o teclado
 * trocava a palavra errada na letra seguinte e ela aparecia repetida.
 */
@Keep
class SDLInputConnection extends BaseInputConnection
{
    /** Uma ligação nova que começa logo depois da anterior ainda pode receber a palavra que estava sendo montada nela. */
    private static final long SAME_WORD_MS = 3000;
    private static String sLastTyped = "";
    private static long sLastTypedAt;

    private final View mView;
    private final Editable mEditable = Editable.Factory.getInstance().newEditable("");
    protected String mCommittedText = "";
    private int mBatch;
    private boolean mErasedHere;

    SDLInputConnection(View targetView, boolean fullEditor) {
        super(targetView, fullEditor);
        mView = targetView;
        Selection.setSelection(mEditable, 0);
    }

    @Override
    public Editable getEditable() {
        return mEditable;
    }

    /** Conta ao teclado onde ficou o cursor e a palavra em montagem; sem isso ele perde a conta do que já escreveu. */
    private void report() {
        if (mBatch > 0) return;
        InputMethodManager imm = (InputMethodManager) mView.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm == null) return;
        imm.updateSelection(mView, Selection.getSelectionStart(mEditable), Selection.getSelectionEnd(mEditable),
                getComposingSpanStart(mEditable), getComposingSpanEnd(mEditable));
    }

    @Override
    public boolean beginBatchEdit() {
        mBatch++;
        return true;
    }

    @Override
    public boolean endBatchEdit() {
        if (mBatch > 0) mBatch--;
        report();
        return mBatch > 0;
    }

    @Override
    public boolean setSelection(int start, int end) {
        boolean done = super.setSelection(start, end);
        report();
        return done;
    }

    @Override
    public boolean finishComposingText() {
        boolean done = super.finishComposingText();
        report();
        return done;
    }

    @Override
    public ExtractedText getExtractedText(ExtractedTextRequest request, int flags) {
        ExtractedText out = new ExtractedText();
        out.text = mEditable.toString();
        out.partialStartOffset = -1;
        out.partialEndOffset = -1;
        out.selectionStart = Math.max(0, Selection.getSelectionStart(mEditable));
        out.selectionEnd = Math.max(0, Selection.getSelectionEnd(mEditable));
        return out;
    }

    /** O campo do jogo já não é o mesmo (enviou, trocou de linha): o que foi digitado não vale mais para o teclado. */
    static void forgetLastTyped() {
        sLastTyped = "";
    }

    /** O teclado está escrevendo de novo o que já está no jogo? Então é para trocar, e não para somar. */
    private void rejoin(CharSequence text, boolean composing) {
        if (text == null || getComposingSpanStart(mEditable) != getComposingSpanEnd(mEditable)) return;
        int cursor = Selection.getSelectionStart(mEditable);
        if (cursor != Selection.getSelectionEnd(mEditable)) return;
        if (mEditable.length() == 0 && composing && SystemClock.uptimeMillis() - sLastTypedAt < SAME_WORD_MS) {
            int again = TypedText.repeated(sLastTyped, text, true);
            if (again == 0) return;
            mEditable.append(sLastTyped.substring(sLastTyped.length() - again));
            mCommittedText = mEditable.toString();
            Selection.setSelection(mEditable, again);
            super.setComposingRegion(0, again);
            return;
        }
        int again = cursor <= 0 ? 0 : TypedText.repeated(mEditable.subSequence(0, cursor), text, composing);
        if (again > 0) super.setComposingRegion(cursor - again, cursor);
    }

    @Override
    public boolean sendKeyEvent(KeyEvent event) {
        /*
         * This used to handle the keycodes from soft keyboard (and IME-translated input from hardkeyboard)
         * However, as of Ice Cream Sandwich and later, almost all soft keyboard doesn't generate key presses
         * and so we need to generate them ourselves in commitText.  To avoid duplicates on the handful of keys
         * that still do, we empty this out.
         */

        /*
         * Return DOES still generate a key event, however.  So rather than using it as the 'click a button' key
         * as we do with physical keyboards, let's just use it to hide the keyboard.
         */

//        if (event.getKeyCode() == KeyEvent.KEYCODE_ENTER) {
//            if (SDLActivity.onNativeSoftReturnKey()) {
//                return true;
//            }
//        }
//
//        return super.sendKeyEvent(event);
        //输入法合成的文本事件不代表游戏按键，Ctrl 组合键仍需保留按键转发
        if ((event.getFlags() & KeyEvent.FLAG_SOFT_KEYBOARD) != 0 && SDLActivity.isTextInputEvent(event)) {
            return true;
        }
        boolean down = KeyEvent.ACTION_DOWN == event.getAction();
        if (event.getKeyCode() == KeyEvent.KEYCODE_DEL && !event.isCtrlPressed()) {
            //apagar por tecla também apaga na cópia
            if (down) {
                mErasedHere = eraseOne();
                if (mErasedHere) return true;
            } else if (mErasedHere) {
                mErasedHere = false;
                return true;
            }
        }
        if (down) {
            SDLActivity.onNativeKeyDown(event.getKeyCode());
        } else {
            SDLActivity.onNativeKeyUp(event.getKeyCode());
            if (event.getKeyCode() == KeyEvent.KEYCODE_ENTER) {
                //enviou ou pulou de linha: palavra nova
                forgetLastTyped();
                SdlImeController.forgetTyped();
            }
        }
        return true;
    }

    private boolean eraseOne() {
        int start = Selection.getSelectionStart(mEditable), end = Selection.getSelectionEnd(mEditable);
        if (end <= 0) return false;
        if (start == end) start = Character.offsetByCodePoints(mEditable, end, -1);
        mEditable.delete(Math.min(start, end), Math.max(start, end));
        updateText();
        report();
        return true;
    }

    @Override
    public boolean commitText(CharSequence text, int newCursorPosition) {
        rejoin(text, false);
        if (!super.commitText(text, newCursorPosition)) {
            return false;
        }
        updateText();
        return true;
    }

    @Override
    public boolean setComposingText(CharSequence text, int newCursorPosition) {
        rejoin(text, true);
        if (!super.setComposingText(text, newCursorPosition)) {
            return false;
        }
        updateText();
        return true;
    }

    @Override
    public boolean deleteSurroundingText(int beforeLength, int afterLength) {
        int cursor = Math.min(Selection.getSelectionStart(mEditable), Selection.getSelectionEnd(mEditable));
        int composing = getComposingSpanStart(mEditable);
        if (composing >= 0) cursor = Math.min(cursor, composing);
        if (!super.deleteSurroundingText(beforeLength, afterLength)) {
            return false;
        }
        updateText();
        //o que passa do que foi digitado aqui já estava no campo antes de o teclado abrir
        eraseOlder(beforeLength - Math.max(0, cursor));
        report();
        return true;
    }

    @Override
    public boolean deleteSurroundingTextInCodePoints(int beforeLength, int afterLength) {
        int cursor = Math.max(0, Math.min(Selection.getSelectionStart(mEditable), Selection.getSelectionEnd(mEditable)));
        int here = Character.codePointCount(mEditable, 0, cursor);
        if (!super.deleteSurroundingTextInCodePoints(Math.min(beforeLength, here), afterLength)) {
            return false;
        }
        updateText();
        eraseOlder(beforeLength - here);
        report();
        return true;
    }

    private void eraseOlder(int count) {
        //com texto digitado depois do cursor não dá para apagar o que vem antes dele
        if (mEditable.length() > 0) return;
        while (count-- > 0) {
            nativeGenerateScancodeForUnichar('\b');
        }
    }

    protected void updateText() {
        final Editable content = getEditable();
        if (content == null) {
            return;
        }

        String text = content.toString();
        int compareLength = Math.min(text.length(), mCommittedText.length());
        int matchLength, offset;

        /* Backspace over characters that are no longer in the string */
        for (matchLength = 0; matchLength < compareLength; ) {
            int codePoint = mCommittedText.codePointAt(matchLength);
            if (codePoint != text.codePointAt(matchLength)) {
                break;
            }
            matchLength += Character.charCount(codePoint);
        }
        /* FIXME: This doesn't handle graphemes, like '🌬️' */
        for (offset = matchLength; offset < mCommittedText.length(); ) {
            int codePoint = mCommittedText.codePointAt(offset);
            nativeGenerateScancodeForUnichar('\b');
            offset += Character.charCount(codePoint);
        }

        if (matchLength < text.length()) {
            String pendingText = text.subSequence(matchLength, text.length()).toString();
            if (!SDLActivity.dispatchingKeyEvent()) {
                //不为输入法提交的文本合成扫描码按键事件：文本经 nativeCommitText
                //以 SDL_EVENT_TEXT_INPUT 进入游戏，合成按键只会误触游戏绑定
                for (offset = 0; offset < pendingText.length(); ) {
                    int codePoint = pendingText.codePointAt(offset);
                    if (codePoint == '\n') {
                        if (SDLActivity.onNativeSoftReturnKey()) {
                            return;
                        }
                    }
                    offset += Character.charCount(codePoint);
                }
            }
            SDLInputConnection.nativeCommitText(pendingText, 0);
        }
        mCommittedText = text;
        sLastTyped = text;
        sLastTypedAt = SystemClock.uptimeMillis();
    }

    public static native void nativeCommitText(String text, int newCursorPosition);

    public static native void nativeGenerateScancodeForUnichar(char c);
}

