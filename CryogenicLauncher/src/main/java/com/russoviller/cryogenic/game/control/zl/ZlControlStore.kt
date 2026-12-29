package com.russoviller.cryogenic.game.control.zl

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

object ZlControlStore {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    fun loadOrCreate(file: File): ZlControlLayout {
        file.parentFile?.mkdirs()
        if (!file.isFile) {
            val defaults = ZlControlLayout.survival()
            save(file, defaults)
            return defaults
        }
        return runCatching {
            json.decodeFromString<ZlControlLayout>(file.readText()).also { it.validate() }
        }.getOrElse {
            ZlControlLayout.survival().also { save(file, it) }
        }
    }

    fun save(file: File, layout: ZlControlLayout) {
        layout.validate()
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(json.encodeToString(layout))
        // Validate the exact bytes before replacing the previous profile.
        json.decodeFromString<ZlControlLayout>(temp.readText()).validate()
        if (!temp.renameTo(file)) {
            temp.copyTo(file, overwrite = true)
            temp.delete()
        }
    }
}
