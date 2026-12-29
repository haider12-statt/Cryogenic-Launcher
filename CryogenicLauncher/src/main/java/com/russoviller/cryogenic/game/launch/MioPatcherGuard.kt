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

package com.russoviller.cryogenic.game.launch

import com.russoviller.cryogenic.BuildConfig
import com.russoviller.cryogenic.path.PathManager
import java.io.File
import java.io.RandomAccessFile

/**
 * Proteção do MioLibPatcher (-javaagent).
 *
 * Em alguns aparelhos (vistos no Android 11 e 12, também no Zalith Launcher 2) o Java fecha ao
 * abrir o jogo com "ClassNotFoundException: com.mio.libpatcher.MainAgent", mesmo com o jar inteiro.
 * Se a partida anterior morreu assim, as próximas abrem sem o MioLibPatcher (só perde os ajustes de
 * compatibilidade de alguns mods), até o Launcher ser atualizado, quando ele tenta de novo.
 */
object MioPatcherGuard {
    private val marker: File get() = File(PathManager.DIR_FILES_PRIVATE, "mio_patcher_disabled")

    /** Lê o fim do log da partida anterior (antes de ele ser apagado pela nova partida). */
    fun inspectPreviousLog(log: File) {
        runCatching {
            if (!log.isFile || log.length() == 0L) return
            val tail = readTail(log, 96 * 1024)
            if (tail.contains("com.mio.libpatcher.MainAgent") && tail.contains("processing of -javaagent failed")) {
                marker.parentFile?.mkdirs()
                marker.writeText(BuildConfig.VERSION_CODE.toString())
            }
        }
    }

    /** true = abrir sem o MioLibPatcher (falhou antes nesta versão do Launcher). */
    fun isDisabled(): Boolean = runCatching {
        val f = marker
        if (!f.isFile) return false
        val code = f.readText().trim().toIntOrNull()
        if (code != BuildConfig.VERSION_CODE) {
            //Launcher atualizado: tenta de novo
            f.delete()
            false
        } else true
    }.getOrDefault(false)

    private fun readTail(file: File, max: Int): String = RandomAccessFile(file, "r").use { raf ->
        val len = raf.length()
        val start = (len - max).coerceAtLeast(0L)
        val buf = ByteArray((len - start).toInt())
        raf.seek(start)
        raf.readFully(buf)
        String(buf, Charsets.UTF_8)
    }
}
