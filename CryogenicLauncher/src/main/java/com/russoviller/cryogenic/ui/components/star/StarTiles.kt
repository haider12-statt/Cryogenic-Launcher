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

package com.russoviller.cryogenic.ui.components.star

import kotlin.math.abs
import kotlin.math.sin

/** Uma imagem de fora: largura, altura e as cores (ARGB). */
internal class Picture(val width: Int, val height: Int, val colors: IntArray)

/**
 * As texturas dos blocos, de 16 x 16. Vêm do Minecraft que a pessoa tem instalado; o que faltar (ou se não houver nenhum) é pintado
 * aqui, em pixel art própria. Nenhuma textura do jogo vai junto com o Launcher.
 */
internal object StarTiles {
    const val WATER_FRAMES = 8
    const val LAYERS = StarWorld.T_WATER + WATER_FRAMES

    /** [read] abre uma textura do jogo pelo nome (sem pasta nem .png), ou null. */
    fun build(read: (String) -> Picture?): Array<IntArray> {
        val out = Array(LAYERS) { painted(it) }
        fun tile(name: String, frame: Int = 0): IntArray? = runCatching {
            val p = read(name) ?: return null; val k = p.width / 16; if (k < 1 || p.height < p.width * (frame + 1)) return null
            IntArray(256) { p.colors[((it / 16) * k + frame * p.width) * p.width + (it % 16) * k] }
        }.getOrNull()
        fun use(layer: Int, name: String, tint: Int = 0xFFFFFF) { tile(name)?.let { out[layer] = tinted(it, tint) } }
        use(StarWorld.T_GRASS_TOP, "grass_block_top", GRASS); use(StarWorld.T_DIRT, "dirt"); use(StarWorld.T_SAND, "sand"); use(StarWorld.T_STONE, "stone"); use(StarWorld.T_SNOW, "snow"); use(StarWorld.T_OAK_LOG, "oak_log"); use(StarWorld.T_OAK_TOP, "oak_log_top")
        use(StarWorld.T_OAK_LEAVES, "oak_leaves", FOLIAGE); use(StarWorld.T_CHERRY_LOG, "cherry_log"); use(StarWorld.T_CHERRY_TOP, "cherry_log_top"); use(StarWorld.T_CHERRY_LEAVES, "cherry_leaves"); use(StarWorld.T_PLANKS, "oak_planks"); use(StarWorld.T_TALL_GRASS, "short_grass", GRASS); use(StarWorld.T_FLOWER, "allium"); use(StarWorld.T_LANTERN, "lantern")
        tile("grass_block_side")?.let { side -> val over = tile("grass_block_side_overlay"); out[StarWorld.T_GRASS_SIDE] = IntArray(256) { i -> val o = over?.get(i) ?: 0; if ((o ushr 24) > 100) tint(o, GRASS) else side[i] } }
        for (f in 0 until WATER_FRAMES) tile("water_still", f * 2)?.let { w -> out[StarWorld.T_WATER + f] = IntArray(256) { i -> val v = (w[i] shr 8) and 0xFF; (0xFF shl 24) or (v shl 16) or (v shl 8) or v } }
        return out
    }

    private const val GRASS = 0x79C05A
    private const val FOLIAGE = 0x59AE30

    private fun tint(c: Int, t: Int): Int {
        fun m(s: Int) = ((c shr s) and 0xFF) * ((t shr s) and 0xFF) / 255
        return (c and (0xFF shl 24)) or (m(16) shl 16) or (m(8) shl 8) or m(0)
    }
    private fun tinted(c: IntArray, t: Int) = if (t == 0xFFFFFF) c else IntArray(c.size) { tint(c[it], t) }

    private fun shade(c: Int, k: Float): Int {
        fun m(s: Int) = (((c shr s) and 0xFF) * k).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (m(16) shl 16) or (m(8) shl 8) or m(0)
    }

    /** A pintura própria de cada textura. */
    private fun painted(layer: Int): IntArray {
        fun grain(x: Int, y: Int, s: Int, soft: Float) = 1f - soft + 2f * soft * (0.6f * hash(x, y, s) + 0.4f * noise(x * 0.45f, y * 0.45f, s, 8))
        return IntArray(256) { i ->
            val x = i % 16; val y = i / 16
            when (layer) {
                StarWorld.T_GRASS_TOP -> shade(0x6FA850, grain(x, y, 1, 0.20f))
                StarWorld.T_GRASS_SIDE -> { val d = 3 + (hash(x, 0, 2) * 3f).toInt(); if (y < d) shade(0x6FA850, grain(x, y, 1, 0.20f)) else shade(0x866043, grain(x, y, 3, 0.20f)) }
                StarWorld.T_DIRT -> shade(0x866043, grain(x, y, 3, 0.20f))
                StarWorld.T_SAND -> shade(0xDBCFA3, grain(x, y, 4, 0.07f))
                StarWorld.T_STONE -> shade(0x7D7D7D, grain(x, y / 2, 5, 0.13f))
                StarWorld.T_SNOW -> shade(0xF4FBFB, grain(x, y, 6, 0.025f))
                StarWorld.T_OAK_LOG -> shade(0x6B5130, grain(x, y / 5, 7, 0.24f))
                StarWorld.T_CHERRY_LOG -> shade(0x3B2430, grain(x, y / 5, 8, 0.24f))
                StarWorld.T_OAK_TOP, StarWorld.T_CHERRY_TOP -> { val r = maxOf(abs(x * 2 - 15), abs(y * 2 - 15)) / 2; shade(if (layer == StarWorld.T_OAK_TOP) 0xB1905A else 0xC08B86, if (r >= 7) 0.55f else if (r % 2 == 0) 0.88f else 1.04f) }
                StarWorld.T_OAK_LEAVES -> if (hash(x, y, 9) < 0.20f) 0 else shade(0x4E8A2C, 0.62f + 0.55f * hash(x, y, 10))
                StarWorld.T_CHERRY_LEAVES -> if (hash(x, y, 11) < 0.12f) 0 else shade(0xEFA9CC, 0.78f + 0.30f * hash(x, y, 12))
                StarWorld.T_PLANKS -> shade(0xA9854F, (if (y % 4 == 3) 0.68f else grain(x / 3, y, 13, 0.10f)) * (if (x == (y / 4 * 7 + 3) % 16) 0.80f else 1f))
                //o mesmo recorte da lanterna do jogo: lados do corpo em (0, 2), tampa em (1, 0), tudo o mais é ferro
                StarWorld.T_LANTERN -> { val glass = x < 6 && y in 3..7; val far = maxOf(abs(x - 2.5f) - 0.5f, abs(y - 5f)); if (glass) shade(if (far < 1f) 0xFFF4BE else if (far < 2f) 0xF6B95C else 0xA85A28, 0.94f + 0.12f * hash(x, y, 14)) else shade(0x464E60, 0.86f + 0.26f * hash(x, y, 14)) }
                StarWorld.T_TALL_GRASS -> { val blade = (0 until 7).any { b -> val at = 1.5f + b * 2.1f + sin(b * 2.4f + (16 - y) * 0.16f) * (16 - y) * 0.16f; abs(x - at) < 0.75f && y > 1 + (hash(b, 3, 15) * 9f).toInt() }; if (blade) shade(0x6FA850, 0.66f + 0.030f * (16 - y)) else 0 }
                StarWorld.T_FLOWER -> { val dx = x - 7.5f; val dy = y - 4f; if (dx * dx + dy * dy < 11f) shade(0xB878ED, 0.75f + 0.4f * hash(x, y, 16)) else if (abs(dx) < 1f && y > 6) shade(0x4E8A2C, 0.9f) else 0 }
                else -> { val f = (layer - StarWorld.T_WATER) * 0.785f; val v = (150 + 34 * sin(x * 0.785f + sin(y * 0.785f + f) * 1.4f + f) + 26 * (noise(x * 0.5f, y * 0.5f + f, 17, 8) - 0.5f) * 2f).toInt().coerceIn(0, 255); (0xFF shl 24) or (v shl 16) or (v shl 8) or v }
            }
        }
    }
}
