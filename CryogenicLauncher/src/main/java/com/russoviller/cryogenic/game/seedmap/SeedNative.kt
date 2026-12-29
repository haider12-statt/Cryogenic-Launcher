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

package com.russoviller.cryogenic.game.seedmap

/**
 * Ponte para a biblioteca nativa "cryoseed" (cubiomes): biomas e estruturas a partir da seed.
 * Um handle guarda o gerador de uma versão + seed + dimensão e NÃO pode ser usado por duas
 * threads ao mesmo tempo.
 */
object SeedNative {
    /** false quando a biblioteca não carregou (ex.: testes no PC). */
    val available: Boolean = runCatching {
        //testes no PC carregam uma cópia compilada para o computador
        val hostPath = System.getProperty("cryoseed.path")
        if (hostPath != null) System.load(hostPath) else System.loadLibrary("cryoseed")
    }.isSuccess

    @JvmStatic external fun create(mc: Int, seed: Long, dim: Int, large: Boolean): Long
    @JvmStatic external fun free(handle: Long)
    @JvmStatic external fun biomes(handle: Long, scale: Int, x: Int, z: Int, w: Int, h: Int, y: Int): IntArray?
    @JvmStatic external fun structureDim(type: Int, mc: Int): Int
    /** Trios (x, z, variante): bastião 0..3 (unidades, estábulo, tesouro, ponte); cidade do End 1 = com navio. */
    @JvmStatic external fun structures(handle: Long, type: Int, x0: Int, z0: Int, x1: Int, z1: Int, max: Int): IntArray?
    /** Chunks de slime (1 = slime) de um retângulo de chunks, linha a linha. */
    @JvmStatic external fun slimeChunks(seed: Long, cx: Int, cz: Int, w: Int, h: Int): ByteArray?
    @JvmStatic external fun strongholds(handle: Long, count: Int): IntArray?
    @JvmStatic external fun biomeIds(mc: Int, dim: Int): IntArray?
    @JvmStatic external fun biomeName(mc: Int, id: Int): String?
    @JvmStatic external fun biomeColors(): ByteArray?
    @JvmStatic external fun newestVersion(): Int
}
