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

package com.russoviller.cryogenic.ui.screens.content.chunks

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.russoviller.cryogenic.path.PathManager
import java.io.File

/** Coordenada salva no ChunkBase (estrutura ou bioma). [dim]: id da dimensão (0, -1, 1). */
data class SavedPoint(
    val name: String = "",
    val x: Int = 0,
    val z: Int = 0,
    val dim: Int = 0,
    val color: Int = 0xFFFFFFFF.toInt(),
    val time: Long = 0L
)

/**
 * Coordenadas salvas do ChunkBase, separadas por mundo (pasta do mundo).
 * Um arquivo JSON só: { "<pasta do mundo>": [ pontos ] }.
 */
object ChunkBaseSaved {
    private val gson = Gson()
    private val file: File get() = File(PathManager.DIR_FILES_PRIVATE, "chunkbase_saved.json")

    @Synchronized
    private fun readAll(): MutableMap<String, List<SavedPoint>> = runCatching {
        if (!file.isFile) return mutableMapOf()
        val root = JsonParser.parseString(file.readText()).asJsonObject
        val out = LinkedHashMap<String, List<SavedPoint>>()
        for ((key, value) in root.entrySet()) {
            out[key] = gson.fromJson(value, Array<SavedPoint>::class.java)?.toList().orEmpty()
        }
        out
    }.getOrDefault(mutableMapOf())

    @Synchronized
    private fun writeAll(all: Map<String, List<SavedPoint>>) {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            val root = com.google.gson.JsonObject()
            for ((key, list) in all) if (list.isNotEmpty()) root.add(key, gson.toJsonTree(list.toTypedArray()))
            tmp.writeText(gson.toJson(root))
            if (!tmp.renameTo(file)) {
                file.writeText(gson.toJson(root))
                tmp.delete()
            }
        }
    }

    fun load(world: File): List<SavedPoint> = readAll()[world.absolutePath].orEmpty()

    /** Salva (ignora se já existe o mesmo ponto na mesma dimensão). Devolve a lista nova. */
    fun add(world: File, point: SavedPoint): List<SavedPoint> {
        val all = readAll()
        val list = all[world.absolutePath].orEmpty()
        if (list.any { it.x == point.x && it.z == point.z && it.dim == point.dim && it.name == point.name }) return list
        val updated = list + point
        all[world.absolutePath] = updated
        writeAll(all)
        return updated
    }

    fun remove(world: File, point: SavedPoint): List<SavedPoint> {
        val all = readAll()
        val updated = all[world.absolutePath].orEmpty().filterNot { it == point }
        all[world.absolutePath] = updated
        writeAll(all)
        return updated
    }
}
