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

package com.russoviller.cryogenic.utils

import android.content.Context

/**
 * Mensagens rápidas (Toast) do Launcher: desligadas. O RussoViller pediu para não aparecer mais
 * nenhuma mensagem desse tipo; todas as chamadas passam por aqui e não mostram nada.
 */
object CryoToast {
    class Silent {
        fun show() {}
        fun cancel() {}
        fun setGravity(gravity: Int, xOffset: Int, yOffset: Int) {}
        fun setText(text: CharSequence?) {}
        fun setText(resId: Int) {}
        fun setDuration(duration: Int) {}
    }

    private val silent = Silent()

    @JvmStatic
    fun makeText(context: Context?, text: CharSequence?, duration: Int): Silent = silent

    @JvmStatic
    fun makeText(context: Context?, resId: Int, duration: Int): Silent = silent
}
