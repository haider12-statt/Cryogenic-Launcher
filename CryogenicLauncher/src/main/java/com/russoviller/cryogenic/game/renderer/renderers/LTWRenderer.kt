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

package com.russoviller.cryogenic.game.renderer.renderers

import com.russoviller.cryogenic.game.renderer.RendererInterface

/**
 * LTW (Large Thin Wrapper): traduz OpenGL core para OpenGL ES 3.
 * Só funciona com o OpenGL moderno do Minecraft (1.17+).
 * Fonte: https://github.com/alexytomi/LTW (LGPL-3.0), compilado do código-fonte.
 */
object LTWRenderer : RendererInterface {
    override fun getRendererId(): String = "opengles3_ltw"

    override fun getUniqueIdentifier(): String = "e7621314-1452-437d-8b24-9be515d1cc34"

    override fun getRendererName(): String = "LTW"

    override fun getMinMCVersion(): String = "1.17"

    override fun getRendererEnv(): Lazy<Map<String, String>> = lazy {
        mapOf("LIBGL_ES" to "3")
    }

    override fun getDlopenLibrary(): Lazy<List<String>> = lazy { emptyList() }

    override fun getRendererLibrary(): String = "libltw.so"

    //o LTW intercepta a criação do contexto EGL (precisa de contexto OpenGL ES 3)
    override fun getRendererEGL(): String = "libltw.so"
}
