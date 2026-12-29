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

package com.russoviller.layer_controller.utils

import androidx.compose.ui.graphics.ImageBitmap

/**
 * Carregador das imagens (PNG) dos botões, definido pelo launcher.
 * Recebe o nome guardado no botão e devolve a imagem pronta (ou null).
 */
object LayerImages {
    @Volatile
    var loader: ((String) -> ImageBitmap?)? = null

    fun load(name: String?): ImageBitmap? {
        if (name.isNullOrEmpty()) return null
        return runCatching { loader?.invoke(name) }.getOrNull()
    }
}
