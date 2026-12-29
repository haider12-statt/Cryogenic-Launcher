/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * Modified by RussoViller for Cryogenic Launcher (unofficial modified version), 2026.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.russoviller.cryogenic.game.version.mod.reader

import com.russoviller.cryogenic.game.addons.modloader.ModLoader
import com.russoviller.cryogenic.game.version.mod.LocalMod
import com.russoviller.cryogenic.game.version.mod.ModMetadataReader
import com.russoviller.cryogenic.utils.file.UnpackZipException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.zip.ZipFile
import org.apache.commons.io.FileUtils
import java.io.File
import java.util.zip.ZipFile as JDKZipFile

object OptiFineModReader : ModMetadataReader {
    override suspend fun fromLocal(modFile: File): LocalMod = withContext(Dispatchers.IO) {
        try {
            JDKZipFile(modFile).use { zip ->
                if (zip.checkOptiFine()) {
                    LocalMod(
                        modFile = modFile,
                        fileSize = FileUtils.sizeOf(modFile),
                        id = "optifine",
                        loader = ModLoader.OPTIFINE,
                        name = "OptiFine",
                        description = null,
                        version = zip.tryGetOptiFineVersion(),
                        authors = listOf("sp614x"),
                        icon = null,
                        checkRemote = false,
                    )
                } else throw UnpackZipException("File $modFile is not a OptiFine mod.")
            }
        } catch (e: Exception) {
            if (e !is UnpackZipException) return@withContext readWithApacheZip(modFile)
            else throw e
        }
    }

    private fun readWithApacheZip(modFile: File): LocalMod {
        val zip = ZipFile.Builder()
            .setFile(modFile)
            .get()

        if (zip.checkOptiFine()) {
            return LocalMod(
                modFile = modFile,
                fileSize = FileUtils.sizeOf(modFile),
                id = "optifine",
                loader = ModLoader.OPTIFINE,
                name = "OptiFine",
                description = null,
                version = zip.tryGetOptiFineVersion(),
                authors = listOf("sp614x"),
                icon = null,
                checkRemote = false,
            )
        } else throw UnpackZipException("File $modFile is not a OptiFine mod.")
    }
}
