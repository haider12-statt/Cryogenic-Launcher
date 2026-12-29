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

package com.russoviller.cryogenic.assistant.voice

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * As falas prontas dela (apresentação, reações, cenas) guardadas depois da primeira vez: nas próximas saem na hora, sem gerar de
 * novo no aparelho nem gastar créditos da nuvem. As respostas do chat nunca entram aqui.
 */
internal class VoiceCache(private val dir: File, private val maxBytes: Long = 40L * 1024 * 1024) {
    /** O áudio guardado (null = não tem). [decode] abre o arquivo que veio da nuvem. */
    @Synchronized fun read(key: String, decode: (ByteArray) -> Clip): Clip? {
        val f = File(dir, key)
        if (!f.isFile || f.length() < 16) return null
        return runCatching {
            val b = f.readBytes()
            f.setLastModified(System.currentTimeMillis())
            when (b[0]) {
                SOUND -> {
                    val buf = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN); buf.position(1)
                    val rate = buf.int
                    FloatArray((b.size - 5) / 2) { buf.short / 32767f } to rate
                }
                FILE -> decode(b.copyOfRange(1, b.size))
                else -> null
            }
        }.getOrNull() ?: run { f.delete(); null }
    }

    /** Guarda o arquivo como veio da nuvem (MP3, bem pequeno). */
    fun save(key: String, file: ByteArray) = write(key, byteArrayOf(FILE) + file)

    /** Guarda o som gerado no aparelho, ou o que chegou cru da nuvem. */
    fun save(key: String, clip: Clip) {
        val b = ByteBuffer.allocate(5 + clip.first.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put(SOUND); b.putInt(clip.second)
        for (v in clip.first) b.putShort((v.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
        write(key, b.array())
    }

    @Synchronized private fun write(key: String, bytes: ByteArray) {
        runCatching {
            dir.mkdirs()
            val tmp = File(dir, "$key.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(File(dir, key))) tmp.delete()
            //passou do limite: saem as que ela não usa há mais tempo
            val files = dir.listFiles().orEmpty().sortedBy { it.lastModified() }
            var total = files.sumOf { it.length() }
            for (f in files) { if (total <= maxBytes) break; if (f.name == key) continue; total -= f.length(); f.delete() }
        }
    }

    fun has(key: String): Boolean = File(dir, key).let { it.isFile && it.length() >= 16 }

    @Synchronized fun clear() { dir.deleteRecursively() }

    companion object {
        private const val SOUND: Byte = 1
        private const val FILE: Byte = 2
        fun key(vararg parts: String): String =
            MessageDigest.getInstance("SHA-1").digest(parts.joinToString("\u0000").toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
