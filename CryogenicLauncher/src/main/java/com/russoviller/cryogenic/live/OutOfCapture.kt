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

package com.russoviller.cryogenic.live

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import com.russoviller.cryogenic.utils.logging.Logger

/**
 * Tira uma janela do Launcher da gravação da tela: a pessoa continua vendo, a live não grava. O Android (12 em diante) só faz isto
 * para as janelas dele e não tem um jeito oficial para os apps, então pode não funcionar em algum aparelho. Nele a janela
 * simplesmente sai na gravação também.
 */
internal object OutOfCapture {
    private val ready by lazy { Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && runCatching { System.loadLibrary("cryo_capture") }.onFailure { Logger.warning("OutOfCapture", "No library", it) }.isSuccess }

    /** [root] é a raiz da janela, que já precisa ter uma superfície. */
    fun hides(root: Any?): Boolean = root != null && ready && runCatching { hide(root) }.getOrDefault(false)

    @JvmStatic private external fun hide(root: Any): Boolean
}

/** A raiz de uma janela que não sai na gravação. Cada superfície nova da janela (ela sumiu e voltou) precisa ser avisada de novo. */
@SuppressLint("ViewConstructor")
internal class UnrecordedFrame(context: Context) : FrameLayout(context), ViewTreeObserver.OnPreDrawListener {
    private var tries = 0

    override fun onAttachedToWindow() { super.onAttachedToWindow(); tries = 0; viewTreeObserver.addOnPreDrawListener(this) }
    override fun onDetachedFromWindow() { viewTreeObserver.removeOnPreDrawListener(this); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); if (visibility == VISIBLE) tries = 0 }

    //antes do primeiro desenho: nem o primeiro quadro escapa para a live
    override fun onPreDraw(): Boolean {
        if (tries < TRIES) tries = if (OutOfCapture.hides(rootView?.parent)) TRIES else tries + 1
        return true
    }

    private companion object { const val TRIES = 4 }
}
