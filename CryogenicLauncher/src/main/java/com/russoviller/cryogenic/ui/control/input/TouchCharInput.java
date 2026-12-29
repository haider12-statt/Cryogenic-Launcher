package com.russoviller.cryogenic.ui.control.input;

import static android.content.Context.INPUT_METHOD_SERVICE;

import android.content.Context;
import android.util.AttributeSet;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.russoviller.cryogenic.game.sdl.SdlBridge;

import org.libsdl.app.SDLActivity;

/**
 * [From PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher/blob/v3_openjdk/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/customcontrols/keyboard/TouchCharInput.java)
 * This class is intended for sending characters used in chat via the virtual keyboard
 */
public class TouchCharInput extends androidx.appcompat.widget.AppCompatEditText {
    public static final String TEXT_FILLER = "                              ";
    public TouchCharInput(@NonNull Context context) {
        this(context, null);
    }
    public TouchCharInput(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, androidx.appcompat.R.attr.editTextStyle);
    }
    public TouchCharInput(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setup();
    }


    private static TouchCharInput sActiveInput;
    private boolean mIsDoingInternalChanges = false;
    /** O texto que o jogo já recebeu. */
    private String mSent = TEXT_FILLER;
    private InputListener mListener;

    public void enableKeyboard() {
        // 仅当游戏运行在 SDL 渲染路径（MC 26.3+）时由 SDL 输入框接管；
        // 仅手柄子系统初始化 SDL 时（如 MC 26.2 挂 Controlify）游戏输入仍走 GLFW 桥，
        // 委托给 SDL 通道只会被拒绝，须回落到启动器侧输入
        if (SdlBridge.getSdlEnabled() && SdlBridge.isSdlRenderActive()) {
            SDLActivity.enableSDLEditKeyboard();
            return;
        }
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(INPUT_METHOD_SERVICE);
        enable();
        sActiveInput = this;
        SdlBridge.requestComposeFocus();
        imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT);
        clear();
    }

    public static void disableActiveInput() {
        if (sActiveInput != null) {
            sActiveInput.disableKeyboard();
        }
    }

    /**
     * 当前是否存在活跃的输入栏编辑器
     */
    public static boolean isActive() {
        return sActiveInput != null;
    }

    public void disableKeyboard() {
        // 与 enableKeyboard 同条件分流：非 SDL 渲染路径时输入走的是启动器侧编辑器，
        // 此时把关闭动作委托给 SDL 通道只会落空
        if (SdlBridge.getSdlEnabled() && SdlBridge.isSdlRenderActive()) {
            SDLActivity.disableSDLEditKeyboard();
            if (sActiveInput == this) {
                sActiveInput = null;
            }
            return;
        }
        InputMethodManager imm = (InputMethodManager) getContext().getSystemService(INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(getWindowToken(), 0);
        clearFocus();
        setVisibility(GONE);
        setEnabled(false);
        if (sActiveInput == this) {
            sActiveInput = null;
        }
        SdlBridge.requestComposeFocus();
    }

    /**
     * Clear the EditText from any leftover inputs
     * It does not affect the in-game input
     */
    public void clear() {
        mIsDoingInternalChanges = true;
        setText(TEXT_FILLER);
        setSelection(TEXT_FILLER.length());
        mSent = TEXT_FILLER;
        mIsDoingInternalChanges = false;
    }

    /** Regain ability to exist, take focus and have some text being input */
    private void enable(){
        setEnabled(true);
        setFocusable(true);
        setVisibility(VISIBLE);
        requestFocus();
    }

    public void setListener(InputListener listener){
        mListener = listener;
    }

    @Override
    public boolean onKeyPreIme(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
            disableKeyboard();
        }
        return super.onKeyPreIme(keyCode, event);
    }

//    @Override
//    public void onWindowFocusChanged(boolean hasWindowFocus) {
//        super.onWindowFocusChanged(hasWindowFocus);
//        if (!hasWindowFocus) {
//            disableKeyboard();
//        }
//    }

    /** This function deals with anything that has to be executed when the constructor is called */
    private void setup() {
        setOnEditorActionListener((textView, i, keyEvent) -> {
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(getWindowToken(), 0);
            if (mListener != null) {
                mListener.onEnter();
            }
            clear();
            return false;
        });
        clear();
        disableKeyboard();
    }

    /** O jogo foi tocado (outro campo, outra linha da placa): o teclado começa uma palavra nova. */
    public static void forgetTyped() {
        if (sActiveInput != null && !TEXT_FILLER.equals(sActiveInput.mSent)) sActiveInput.clear();
    }

    @Override
    public InputConnection onCreateInputConnection(@NonNull EditorInfo outAttrs) {
        InputConnection connection = super.onCreateInputConnection(outAttrs);
        return connection == null ? null : new RepeatGuard(connection);
    }

    /**
     * Manda ao jogo só o que mudou. Antes, a cada letra a palavra inteira era apagada e escrita de novo: bastava o jogo recusar uma
     * letra (linha de placa cheia) ou perder uma tecla para sobrar pedaço da palavra repetido.
     */
    @Override
    protected void onTextChanged(CharSequence text, int start, int lengthBefore, int lengthAfter) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter);
        //o construtor do EditText chama isto antes de os campos daqui existirem
        if (mIsDoingInternalChanges || mSent == null)
            return;
        TypedText.Change change = TypedText.change(mSent, text);
        mSent = text.toString();
        if (mListener != null) {
            for (int i = 0; i < change.erase; ++i) {
                mListener.onBackspace();
            }
            for (int i = 0; i < change.write.length(); ++i) {
                mListener.onSend(change.write.charAt(i));
            }
        }

        // Reset the keyboard state
        if (text.length() < 1)
            clear();
    }
}
