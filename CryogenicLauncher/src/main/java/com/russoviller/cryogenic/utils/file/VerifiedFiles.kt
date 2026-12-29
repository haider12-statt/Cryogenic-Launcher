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

package com.russoviller.cryogenic.utils.file

import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.utils.logging.Logger
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.ConcurrentHashMap

/**
 * Arquivos que já foram conferidos inteiros e não mudaram desde então (mesmo tamanho e mesma data).
 *
 * Abrir o jogo lia de novo cada biblioteca e cada um dos milhares de recursos só para confirmar o SHA-1, toda vez: centenas de MB
 * lidos e calculados antes de o Java começar, o que num celular fraco leva muitos segundos. Agora quem já passou é reconhecido na
 * hora. Tudo volta a ser conferido por inteiro depois de o jogo fechar com erro ([forget]) e uma vez por semana.
 */
class VerifiedFiles(private val store: () -> File) {
    private class Mark(val size: Long, val time: Long, val hash: String)

    private val marks = ConcurrentHashMap<String, Mark>()
    @Volatile private var since = 0L
    @Volatile private var changed = false

    /** Lê do disco: o jogo roda em outro processo e pode ter mandado esquecer. */
    fun load(now: Long = System.currentTimeMillis()) {
        marks.clear(); since = now; changed = false
        val file = store()
        if (!file.isFile) return
        runCatching {
            DataInputStream(file.inputStream().buffered(1 shl 16)).use { i ->
                if (i.readInt() != FORMAT) return
                val born = i.readLong(); if (now - born !in 0..WEEK_MS) return
                val read = HashMap<String, Mark>()
                repeat(i.readInt()) { read[i.readUTF()] = Mark(i.readLong(), i.readLong(), i.readUTF()) }
                marks.putAll(read); since = born
            }
        }.onFailure { Logger.warning(TAG, "Verified list unreadable, checking everything again", it); marks.clear(); since = now }
    }

    fun save() {
        if (!changed) return
        changed = false
        runCatching {
            val file = store(); file.parentFile?.mkdirs(); val temp = File(file.path + ".tmp"); val all = marks.entries.toList()
            DataOutputStream(temp.outputStream().buffered(1 shl 16)).use { o ->
                o.writeInt(FORMAT); o.writeLong(since); o.writeInt(all.size)
                for ((path, m) in all) { o.writeUTF(path); o.writeLong(m.size); o.writeLong(m.time); o.writeUTF(m.hash) }
            }
            if (!temp.renameTo(file)) { file.delete(); temp.renameTo(file) }
        }.onFailure { Logger.warning(TAG, "Failed to save the verified list", it) }
    }

    /** Já conferido com este [hash], e continua igual? */
    fun known(file: File, hash: String): Boolean {
        val m = marks[file.path] ?: return false
        if (!m.hash.equals(hash, ignoreCase = true)) return false
        val a = read(file) ?: return false
        return a.isRegularFile && a.size() == m.size && a.lastModifiedTime().toMillis() == m.time
    }

    fun remember(file: File, hash: String) {
        val a = read(file) ?: return
        marks[file.path] = Mark(a.size(), a.lastModifiedTime().toMillis(), hash); changed = true
    }

    /** Na próxima vez, tudo é conferido de novo. */
    fun forget() { marks.clear(); changed = false; runCatching { store().delete() } }

    private fun read(file: File): BasicFileAttributes? = runCatching { Files.readAttributes(file.toPath(), BasicFileAttributes::class.java) }.getOrNull()

    companion object {
        private const val TAG = "VerifiedFiles"
        private const val FORMAT = 1
        private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

        /** bibliotecas, recursos e o jar do jogo */
        val game = VerifiedFiles { File(PathManager.DIR_CACHE, "verified_game_files") }
        /** agentes e jars do Launcher que o Java carrega ao abrir */
        val components = VerifiedFiles { File(PathManager.DIR_CACHE, "verified_components") }
        /** qual mod é cada arquivo da pasta mods */
        val mods = VerifiedFiles { File(PathManager.DIR_CACHE, "known_mods") }

        /** O jogo fechou com erro: pode ser um arquivo estragado, então nada é dado como certo. */
        fun forgetAll() { game.forget(); components.forget(); mods.forget() }
    }

    /** O que foi anotado para este arquivo, se ele continua igual. */
    fun noteOf(file: File): String? = marks[file.path]?.hash?.takeIf { known(file, it) }
}
