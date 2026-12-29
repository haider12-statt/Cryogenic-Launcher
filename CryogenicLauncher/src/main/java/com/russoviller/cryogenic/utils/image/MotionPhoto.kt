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

package com.russoviller.cryogenic.utils.image

import java.io.File
import java.io.RandomAccessFile

private val MP4_BRANDS = setOf("isom", "iso2", "iso4", "iso5", "iso6", "mp41", "mp42", "avc1", "qt  ", "M4V ", "3gp4", "3gp5", "hvc1", "heic", "msnv", "dash")

fun File.extractMotionPhotoVideo(): Boolean {
    if (!exists() || length() < 1024) return false
    //só JPEG pode ter um vídeo dentro: um vídeo grande nem chega a ser lido para a memória
    if (inputStream().use { it.read() != 0xFF || it.read() != 0xD8 }) return false
    val bytes = readBytes()
    var index = 8
    while (index < bytes.size - 12) {
        if (bytes[index] == 'f'.code.toByte() &&
            bytes[index + 1] == 't'.code.toByte() &&
            bytes[index + 2] == 'y'.code.toByte() &&
            bytes[index + 3] == 'p'.code.toByte()
        ) {
            val start = index - 4
            val boxSize = ((bytes[start].toInt() and 0xFF) shl 24) or
                ((bytes[start + 1].toInt() and 0xFF) shl 16) or
                ((bytes[start + 2].toInt() and 0xFF) shl 8) or
                (bytes[start + 3].toInt() and 0xFF)
            val brand = String(bytes, index + 4, 4, Charsets.ISO_8859_1)
            if (boxSize in 8..256 && brand in MP4_BRANDS && bytes.size - start > 4096) {
                val video = File(parentFile, "$name.motion")
                RandomAccessFile(video, "rw").use { out ->
                    out.setLength(0)
                    out.write(bytes, start, bytes.size - start)
                }
                if (!delete() || !video.renameTo(this)) {
                    video.copyTo(this, overwrite = true)
                    video.delete()
                }
                return true
            }
        }
        index++
    }
    return false
}
