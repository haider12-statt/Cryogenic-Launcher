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

package com.russoviller.cryogenic.game.chunks

import java.io.ByteArrayOutputStream

/**
 * Leitor do formato "LZ4Block" (lz4-java, usado pelo Minecraft com region-file-compression=lz4).
 * Cada bloco: "LZ4Block" + token + tamanho comprimido + tamanho original + checksum (LE),
 * seguido dos dados (crus ou LZ4). Termina num bloco de tamanho 0.
 */
internal object Lz4Block {
    private val MAGIC = "LZ4Block".toByteArray(Charsets.US_ASCII)
    private const val HEADER = 21

    fun decode(data: ByteArray): ByteArray? {
        val out = ByteArrayOutputStream(data.size * 3)
        var pos = 0
        while (pos + HEADER <= data.size) {
            for (i in MAGIC.indices) if (data[pos + i] != MAGIC[i]) return null
            val method = data[pos + 8].toInt() and 0xF0
            val compressed = le(data, pos + 9)
            val original = le(data, pos + 13)
            pos += HEADER
            if (original == 0) break
            if (compressed < 0 || original < 0 || pos + compressed > data.size || original > 64 * 1024 * 1024) return null
            when (method) {
                0x10 -> out.write(data, pos, compressed)
                0x20 -> {
                    val block = ByteArray(original)
                    if (decompress(data, pos, compressed, block) != original) return null
                    out.write(block)
                }
                else -> return null
            }
            pos += compressed
        }
        return out.toByteArray()
    }

    private fun le(b: ByteArray, i: Int): Int =
        (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8) or
            ((b[i + 2].toInt() and 0xFF) shl 16) or ((b[i + 3].toInt() and 0xFF) shl 24)

    /** Descompressão de um bloco LZ4 cru. Devolve quantos bytes escreveu (-1 se inválido). */
    fun decompress(src: ByteArray, start: Int, length: Int, dst: ByteArray): Int {
        var s = start
        val end = start + length
        var d = 0
        while (s < end) {
            val token = src[s++].toInt() and 0xFF
            var lit = token ushr 4
            if (lit == 15) {
                var b: Int
                do {
                    if (s >= end) return -1
                    b = src[s++].toInt() and 0xFF
                    lit += b
                } while (b == 255)
            }
            if (s + lit > end || d + lit > dst.size) return -1
            System.arraycopy(src, s, dst, d, lit)
            s += lit
            d += lit
            if (s >= end) break //último trecho só tem literais
            if (s + 2 > end) return -1
            val offset = (src[s].toInt() and 0xFF) or ((src[s + 1].toInt() and 0xFF) shl 8)
            s += 2
            if (offset == 0 || offset > d) return -1
            var match = token and 0x0F
            if (match == 15) {
                var b: Int
                do {
                    if (s >= end) return -1
                    b = src[s++].toInt() and 0xFF
                    match += b
                } while (b == 255)
            }
            match += 4
            if (d + match > dst.size) return -1
            var from = d - offset
            //cópia byte a byte (as regiões podem se sobrepor)
            repeat(match) { dst[d++] = dst[from++] }
        }
        return d
    }
}
