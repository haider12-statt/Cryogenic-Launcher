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

import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipFile as JDKZipFile

/**
 * 检查包内是否包含OptiFine的特征
 */
fun JDKZipFile.checkOptiFine(): Boolean {
    return checkOptiFine { path ->
        getEntry(path)
    }
}

/**
 * 检查包内是否包含OptiFine的特征
 */
fun ZipFile.checkOptiFine(): Boolean {
    return checkOptiFine { path ->
        getEntry(path)
    }
}

private fun checkOptiFine(
    checkEntry: (String) -> Any?,
): Boolean {
    return checkEntry("optifine/Installer.class") != null &&
           // 仅检查了 1.7.2  1.12.2  1.21.11
           checkEntry("optifine/OptiFineTweaker.class") != null
}


/**
 * 尝试获取OptiFine的版本号
 */
fun JDKZipFile.tryGetOptiFineVersion(): String? {
    return tryGetOptiFineVersion(
        getEntry = { path -> getEntry(path) },
        getInputStream = { entry -> getInputStream(entry) }
    )
}

/**
 * 尝试获取OptiFine的版本号
 */
fun ZipFile.tryGetOptiFineVersion(): String? {
    return tryGetOptiFineVersion(
        getEntry = { path -> getEntry(path) },
        getInputStream = { entry -> getInputStream(entry) }
    )
}

private fun <T> tryGetOptiFineVersion(
    getEntry: (String) -> T,
    getInputStream: (T) -> InputStream,
): String? {
    val entryNames = listOf(
        "net/optifine/Config.class",
        "notch/net/optifine/Config.class",
        "Config.class",
        "VersionThread.class"
    )

    val entry = entryNames.firstNotNullOfOrNull { getEntry(it) }
        ?: return null

    val fullVersion = getInputStream(entry).use { inputStream ->
        val bytes = inputStream.readBytes()
        val pattern = "OptiFine_".toByteArray(StandardCharsets.US_ASCII)

        var start = -1
        for (i in 0..bytes.size - pattern.size) {
            var matched = true
            for (j in pattern.indices) {
                if (bytes[i + j] != pattern[j]) {
                    matched = false
                    break
                }
            }
            if (matched) {
                start = i
                break
            }
        }

        if (start == -1) return@use null

        var end = start
        while (end < bytes.size && bytes[end] in 32..122) {
            end++
        }

        String(bytes, start, end - start, StandardCharsets.US_ASCII)
    } ?: return null

    return fullVersion.split("_").drop(2).joinToString(" ")
}
