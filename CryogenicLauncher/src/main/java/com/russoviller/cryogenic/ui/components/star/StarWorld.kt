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

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.IntBuffer
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Pedaço do mundo com a caixa em volta dele: fora do quadro, não é desenhado. */
internal class Chunk(val first: Int, val count: Int, val lo: Vec, val hi: Vec)

/**
 * O mundo da abertura: uma enseada em blocos, à noite. Areia rasa onde o personagem pisa, uma ponta de terra com uma cerejeira de um
 * lado, um píer com lanternas do outro, o mar aberto no meio e montanhas ao longe. As faces escondidas nunca viram malha.
 */
internal class StarWorld {
    val vertices: ByteBuffer
    val indices: IntBuffer
    val chunks = ArrayList<Chunk>()
    /** as lanternas: lugar e, no fim, a força */
    val lamps = ArrayList<Vec>()

    /** Os blocos postos à mão (árvores, píer, plantas), numa tabela de números puros: o mundo inteiro é montado em um piscar. */
    private class Blocks {
        private val mask = (1 shl 16) - 1; private val keys = LongArray(mask + 1) { -1L }; private val kinds = ByteArray(mask + 1); private val used = ByteArray(1 shl 16); var count = 0; private set
        private fun flag(x: Int, z: Int) = ((x * 131) xor (z * 7919)) and 0xFFFF
        private fun slot(k: Long): Int { var h = ((k * -7046029254386353131L) ushr 47).toInt() and mask; while (keys[h] != -1L && keys[h] != k) h = (h + 1) and mask; return h }
        operator fun get(x: Int, y: Int, z: Int): Int { if (used[flag(x, z)].toInt() == 0) return NONE; val s = slot(key(x, y, z)); return if (keys[s] == -1L) NONE else kinds[s].toInt() }
        operator fun set(x: Int, y: Int, z: Int, b: Int) { val s = slot(key(x, y, z)); if (keys[s] == -1L) { keys[s] = key(x, y, z); count++ }; kinds[s] = b.toByte(); used[flag(x, z)] = 1 }
        fun each(body: (Int, Int, Int, Int) -> Unit) { for (i in keys.indices) { val k = keys[i]; if (k != -1L) body((k shr 32).toInt() - 1024, ((k shr 16) and 0xFFFF).toInt() - 64, (k and 0xFFFF).toInt() - 1024, kinds[i].toInt()) } }
    }
    private val blocks = Blocks()
    private fun get(x: Int, y: Int, z: Int): Int {
        val b = blocks[x, y, z]; if (b != NONE) return b
        val h = ground(x, z)
        return if (y > h) AIR else if (y < h - 3) STONE else column(x, y, z, h)
    }
    private fun put(x: Int, y: Int, z: Int, b: Int) { blocks[x, y, z] = b }

    private val placed = HashMap<Int, ArrayList<IntArray>>()
    private val parts = HashMap<Int, ArrayList<Part>>()
    private val heights = IntArray(WIDE * DEEP) { UNKNOWN }
    private fun ground(x: Int, z: Int): Int {
        val a = x + WIDE / 2; val b = z + 260; if (a < 0 || a >= WIDE || b < 0 || b >= DEEP) return floor(shape(x + 0.5f, z + 0.5f)).toInt()
        val i = b * WIDE + a; if (heights[i] == UNKNOWN) heights[i] = floor(shape(x + 0.5f, z + 0.5f)).toInt(); return heights[i]
    }

    /** A altura do chão: 0 = um dedo abaixo da água. */
    private fun shape(x: Float, z: Float): Float {
        val rough = fbm(x * 0.075f + 7f, z * 0.075f, 4, 3) - 0.5f; val fine = fbm(x * 0.21f, z * 0.21f + 3f, 3, 9) - 0.5f
        val here = sqrt(x * x + z * z)
        //mar: cai aos poucos a partir da areia
        var h = 0.9f - max(0f, here - 3.4f) * 0.34f + fine * 1.7f; h = max(h, -7f + rough * 3f)
        if (here < 2.6f) h = 0.4f
        //em volta da câmera nada sai da água
        if (here < 9f && z > -3f) h = min(h, 0.8f)
        //a praia atrás da câmera
        h = max(h, (z - 9f) * 0.30f + rough * 3f)
        //a ponta de terra da esquerda
        val px = x + 15.5f + sin(z * 0.16f) * 2.2f; val pz = z + 13f; val spit = 1f - sqrt(px * px / 74f + pz * pz / 210f)
        if (spit > -0.5f) h = max(h, spit * 6.4f + rough * 4.5f + 0.6f)
        //pedras baixas à direita, longe do caminho da luz
        val qx = x - 27f; val qz = z + 26f; val rock = 1f - sqrt(qx * qx / 60f + qz * qz / 90f)
        if (rock > -0.5f) h = max(h, rock * 5.2f + rough * 6f)
        //montanhas ao longe, abertas no meio (é por onde a estrela cai)
        val far = step01(96f, 150f, -z) * (1f - step01(205f, 250f, -z)); if (far > 0f) {
            val gap = step01(24f, 74f, abs(x - 22f)); val ridge = 1f - abs(fbm(x * 0.018f + 3f, z * 0.018f, 4, 21) * 2f - 1f)
            h = max(h, far * gap * (10f + ridge * ridge * 46f + rough * 9f) - 5f)
        }
        return h
    }

    private fun column(x: Int, y: Int, z: Int, h: Int): Int {
        val far = z < -90; val snow = 27 + (hash(x, z, 5) * 5).toInt(); val steep = abs(ground(x + 1, z) - ground(x - 1, z)) + abs(ground(x, z + 1) - ground(x, z - 1))
        val stone = (far && (steep > 3 || h > snow - 8)) || (x > 14 && !far && h > -3 && hash(x / 2, z / 2, 8) > 0.25f)
        return when {
            y == h && far && h > snow -> SNOW
            stone -> STONE
            h <= 1 -> SAND
            y == h -> GRASS
            else -> DIRT
        }
    }

    init {
        cherry(-9, -8, 7, 11); cherry(-17, -15, 6, 12); oak(-14, -4, 5, 13); oak(-20, -22, 6, 14)
        for (i in 0 until 26) { val x = (hash(i, 1, 31) * 230f - 115f).toInt(); val z = -(104 + (hash(i, 2, 31) * 60f).toInt()); if (ground(x, z) in 3..18) oak(x, z, 4 + i % 3, 40 + i) }
        pier(); plants()
        val out = Mesher(); val size = CHUNK; blocks.each { x, y, z, b -> placed.getOrPut((Math.floorDiv(z, size) + 64) * 128 + Math.floorDiv(x, size) + 64) { ArrayList() } += intArrayOf(x, y, z, b) }
        for (cz in -12..1) for (cx in -8..7) out.chunk(cx * size, cz * size, size)
        vertices = out.bytes(); indices = out.indices()
    }

    private fun leaves(cx: Int, cy: Int, cz: Int, r: Float, tall: Float, kind: Int, seed: Int) {
        val n = r.toInt() + 1
        for (y in -n..n) for (x in -n..n) for (z in -n..n) {
            val d = (x * x + z * z) / (r * r) + (y * y) / (tall * tall)
            if (d > 1f - 0.30f * hash(x * 31 + y, z * 17 + y * 3, seed)) continue
            if (blocks[cx + x, cy + y, cz + z] == NONE && ground(cx + x, cz + z) < cy + y) put(cx + x, cy + y, cz + z, kind)
        }
    }

    private fun cherry(x: Int, z: Int, tall: Int, seed: Int) {
        val base = ground(x, z) + 1
        for (y in 0 until tall) put(x + (if (y > 3) 1 else 0), base + y, z, CHERRY_LOG)
        for (k in 0..2) { put(x + 2 + k, base + tall - 1 + k / 2, z, CHERRY_LOG); put(x - k, base + tall - 3 + (k + 1) / 2, z + k, CHERRY_LOG) }
        leaves(x + 1, base + tall + 1, z, 4.6f, 2.7f, CHERRY_LEAVES, seed); leaves(x + 5, base + tall, z + 1, 3.2f, 2.0f, CHERRY_LEAVES, seed + 1); leaves(x - 3, base + tall - 1, z + 2, 3.1f, 1.9f, CHERRY_LEAVES, seed + 2)
        //os cachos que caem das pontas
        for (i in 0 until 26) { val a = (hash(i, 3, seed) * 10f - 4f).toInt() + x; val b = (hash(i, 4, seed) * 8f - 4f).toInt() + z; for (y in base + tall + 1 downTo base + 1) if (blocks[a, y, b] == CHERRY_LEAVES) { if (blocks[a, y - 1, b] == NONE) for (k in 1..1 + i % 2) put(a, y - k, b, CHERRY_LEAVES); break } }
    }

    private fun oak(x: Int, z: Int, tall: Int, seed: Int) { val base = ground(x, z) + 1; for (y in 0 until tall) put(x, base + y, z, OAK_LOG); leaves(x, base + tall, z, 2.7f, 2.5f, OAK_LEAVES, seed) }

    /** Uma peça menor que um bloco: do canto [lo] ao canto [hi], com a textura dos lados e a das pontas. */
    private class Part(val lo: Vec, val hi: Vec, val tile: Int, val end: Int, val hidden: Int)
    private fun part(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, tile: Int, end: Int = tile, hidden: Int = 0) {
        parts.getOrPut((Math.floorDiv(floor(z0).toInt(), CHUNK) + 64) * 128 + Math.floorDiv(floor(x0).toInt(), CHUNK) + 64) { ArrayList() } += Part(Vec(x0, y0, z0), Vec(x1, y1, z1), tile, end, hidden)
    }

    /**
     * O píer: sai da praia, passa ao lado da câmera e termina num deque largo sobre o mar. Tábuas em cima, vigas embaixo, estacas de
     * tronco até o fundo, cerca dos dois lados e lanternas nas estacas.
     */
    private fun pier() {
        val from = -21; var to = 9; while (to < 22 && (6..8).any { ground(it, to) < 1 }) to++
        fun deck(x: Int, z: Int, open: Int) = part(x.toFloat(), DECK - 0.4375f, z.toFloat(), x + 1f, DECK, z + 1f, T_PLANKS, hidden = 63 and open.inv() and (1 shl UP).inv() and (1 shl DOWN).inv())
        for (z in from..to) for (x in 6..8) deck(x, z, (if (x == 6) 2 else 0) or (if (x == 8) 1 else 0) or (if (z == to) 16 else 0))
        for (z in from - 6 until from) for (x in 4..10) deck(x, z, (if (x == 4) 2 else 0) or (if (x == 10) 1 else 0) or (if (z == from - 6) 32 else 0) or (if (z == from - 1 && x !in 6..8) 16 else 0))
        /** uma estaca com o meio em ([x], [z]), do fundo até um bloco acima das tábuas */
        fun stake(x: Float, z: Float, light: Boolean) {
            val low = max(ground(floor(x).toInt(), floor(z).toInt()), -5); if (low > 2) return
            for (y in low..2) part(x - 0.25f, y.toFloat(), z - 0.25f, x + 0.25f, y + 1f, z + 0.25f, T_OAK_LOG, T_OAK_TOP, (if (y < 2) 1 shl UP else 0) or (1 shl DOWN))
            part(x - 0.3125f, 3f, z - 0.3125f, x + 0.3125f, 3.0625f, z + 0.3125f, T_PLANKS)
            if (light) lantern(x, 3.0625f, z)
        }
        fun beam(x0: Int, x1: Int, z: Float) { for (x in x0 until x1) part(x.toFloat(), DECK - 0.75f, z - 0.125f, x + 1f, DECK - 0.4375f, z + 0.125f, T_OAK_LOG) }
        /** cerca de um ponto a outro, reta em x ou em z: moirões a cada dois blocos e duas travessas */
        fun fence(x0: Float, z0: Float, x1: Float, z1: Float) {
            val along = z0 != z1; val n = kotlin.math.round(if (along) z1 - z0 else x1 - x0).toInt()
            for (i in 0 until n) {
                val x = if (along) x0 else x0 + i; val z = if (along) z0 + i else z0
                if (i % 2 == 1) part(x - 0.125f, DECK, z - 0.125f, x + 0.125f, DECK + 0.9375f, z + 0.125f, T_PLANKS)
                for (y in floatArrayOf(0.375f, 0.75f)) if (along) part(x - 0.0625f, DECK + y, z, x + 0.0625f, DECK + y + 0.1875f, z + 1f, T_PLANKS, hidden = 48) else part(x, DECK + y, z - 0.0625f, x + 1f, DECK + y + 0.1875f, z + 0.0625f, T_PLANKS, hidden = 3)
            }
        }
        //as três primeiras lanternas são as que iluminam a cena: as mais perto do personagem
        for ((i, z) in intArrayOf(-3, -9, -15, 3, 9).withIndex()) { if (z > to) continue; stake(5.75f, z + 0.5f, i % 2 == 1); stake(9.25f, z + 0.5f, i % 2 == 0); beam(6, 9, z + 0.5f) }
        val corner = from - 5.75f; for (x in floatArrayOf(3.75f, 11.25f)) { stake(x, corner, true); stake(x, from - 0.25f, false) }; beam(4, 11, corner + 0.25f); beam(4, 11, from - 0.5f)
        for (x in floatArrayOf(6.125f, 8.875f)) fence(x, from.toFloat(), x, to + 1f)
        for (x in floatArrayOf(4.125f, 10.875f)) fence(x, from - 6f, x, from.toFloat()); fence(4f, from - 5.875f, 11f, from - 5.875f); fence(4f, from - 0.125f, 6f, from - 0.125f); fence(9f, from - 0.125f, 11f, from - 0.125f)
    }

    /** A lanterna do Minecraft: o corpo de vidro, a tampa e, na ponta, a argola. */
    private fun lantern(x: Float, y: Float, z: Float) {
        fun px(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float, look: Int) = part(x + x0 / 16f, y + y0 / 16f, z + z0 / 16f, x + x1 / 16f, y + y1 / 16f, z + z1 / 16f, T_LANTERN, look)
        px(-3f, 0f, -3f, 3f, 7f, 3f, BODY_LOOK); px(-2f, 7f, -2f, 2f, 9f, 2f, CAP_LOOK)
        px(-1.5f, 9f, -0.5f, -0.5f, 11.5f, 0.5f, RING_LOOK); px(0.5f, 9f, -0.5f, 1.5f, 11.5f, 0.5f, RING_LOOK); px(-1.5f, 11.5f, -0.5f, 1.5f, 12.5f, 0.5f, RING_LOOK)
        lamps += Vec(x, y + 0.22f + SINK, z)
    }

    private fun plants() {
        for (x in -28..-4) for (z in -32..4) { val h = ground(x, z); if (h > 1 && blocks[x, h + 1, z] == NONE && column(x, h, z, h) == GRASS) { val k = hash(x, z, 77); if (k > 0.52f) put(x, h + 1, z, if (k > 0.94f) FLOWER else TALL_GRASS) } }
    }

    // ---------------------------------------------------------------- malha

    /** Por vértice: lugar (3 floats) e 8 bytes: textura, canto, lado, sombra do canto, balanço, luz de lanterna. */
    private inner class Mesher {
        private var data = ByteBuffer.allocateDirect(1 shl 21).order(ByteOrder.nativeOrder()); private var index = IntArray(1 shl 17); private var n = 0; private var count = 0
        private fun room() { if (data.remaining() < STRIDE * 4) { val more = ByteBuffer.allocateDirect(data.capacity() * 2).order(ByteOrder.nativeOrder()); data.flip(); more.put(data); data = more }; if (index.size < n + 6) index = index.copyOf(index.size * 2) }
        fun bytes(): ByteBuffer { data.flip(); return data }
        fun indices(): IntBuffer = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asIntBuffer().apply { put(index, 0, n); flip() }

        private fun vertex(x: Float, y: Float, z: Float, tile: Int, u: Int, v: Int, side: Int, ao: Float, bend: Float) {
            data.putFloat(x).putFloat(y + SINK).putFloat(z).put(tile.toByte()).put(u.toByte()).put(v.toByte()).put(side.toByte()).put((ao * 255f).toInt().toByte()).put((bend * 255f).toInt().toByte()).put(0).put(0); count++
        }
        private fun order(flip: Boolean) { val a = count - 4; for (k in if (flip) FLIPPED else STRAIGHT) index[n++] = a + k }

        fun chunk(x0: Int, z0: Int, size: Int) {
            val first = n; var top = -99f; var low = 99f
            for (z in z0 until z0 + size) for (x in x0 until x0 + size) {
                val h = ground(x, z); val deep = h < -5
                val bottom = min(h, minOf(ground(x + 1, z), ground(x - 1, z), ground(x, z + 1), ground(x, z - 1)) + 1).coerceAtLeast(-8)
                if (!deep) for (y in bottom..h) block(x, y, z, get(x, y, z)).also { top = max(top, y + 1f); low = min(low, y.toFloat()) }
            }
            for (p in placed[(Math.floorDiv(z0, size) + 64) * 128 + Math.floorDiv(x0, size) + 64].orEmpty()) { val x = p[0]; val y = p[1]; val z = p[2]; block(x, y, z, p[3]); top = max(top, y + 1f); low = min(low, y.toFloat()) }
            for (p in parts[(Math.floorDiv(z0, size) + 64) * 128 + Math.floorDiv(x0, size) + 64].orEmpty()) { part(p); top = max(top, p.hi.y); low = min(low, p.lo.y) }
            if (n > first) chunks += Chunk(first, n - first, Vec(x0.toFloat(), low + SINK, z0.toFloat()), Vec(x0 + size.toFloat(), top + SINK, z0 + size.toFloat()))
        }

        private fun hides(b: Int) = b != AIR && b != OAK_LEAVES && b != CHERRY_LEAVES && b != TALL_GRASS && b != FLOWER
        private fun shades(x: Int, y: Int, z: Int) = get(x, y, z).let { it != AIR && it != TALL_GRASS && it != FLOWER }

        private fun block(x: Int, y: Int, z: Int, b: Int) {
            if (b == AIR) return
            if (b == TALL_GRASS || b == FLOWER) { cross(x, y, z, if (b == FLOWER) T_FLOWER else T_TALL_GRASS); return }
            val sway = if (b == OAK_LEAVES || b == CHERRY_LEAVES) 0.35f else 0f
            for (side in 0..5) {
                val dx = DX[side]; val dy = DY[side]; val dz = DZ[side]; val next = get(x + dx, y + dy, z + dz)
                if (hides(next) || (next == b && (b == OAK_LEAVES || b == CHERRY_LEAVES))) continue
                if (side == DOWN && y <= ground(x, z)) continue
                //o lado de trás das montanhas: a câmera nunca passa delas
                if (side == 5 && z < -40) continue
                room(); val tile = TILES[b][if (side == UP) 0 else if (side == DOWN) 2 else 1]; val ao = FloatArray(4)
                for (k in 0..3) {
                    val c = CORNERS[side][k]; val cx = c and 1; val cy = (c shr 1) and 1; val cz = (c shr 2) and 1
                    //a sombra de cada canto: quantos vizinhos encostam nele (é o que dá volume aos blocos)
                    val ox = if (dx != 0) dx else cx * 2 - 1; val oy = if (dy != 0) dy else cy * 2 - 1; val oz = if (dz != 0) dz else cz * 2 - 1
                    val s1: Boolean; val s2: Boolean
                    if (dy != 0) { s1 = shades(x + ox, y + dy, z); s2 = shades(x, y + dy, z + oz) } else if (dx != 0) { s1 = shades(x + dx, y + oy, z); s2 = shades(x + dx, y, z + oz) } else { s1 = shades(x + ox, y, z + dz); s2 = shades(x, y + oy, z + dz) }
                    val s3 = shades(x + ox, y + oy, z + oz)
                    ao[k] = AO[if (s1 && s2) 0 else 3 - (if (s1) 1 else 0) - (if (s2) 1 else 0) - (if (s3) 1 else 0)]
                    vertex(x + cx.toFloat(), y + cy.toFloat(), z + cz.toFloat(), tile, U[k] * 16, V[k] * 16, side, ao[k], sway)
                }
                order(ao[0] + ao[2] < ao[1] + ao[3])
            }
        }

        private fun cross(x: Int, y: Int, z: Int, tile: Int) {
            val a = 0.15f; val b = 0.85f; val ox = (hash(x, z, 91) - 0.5f) * 0.35f; val oz = (hash(x, z, 92) - 0.5f) * 0.35f
            for (d in arrayOf(floatArrayOf(a, a, b, b), floatArrayOf(b, a, a, b))) { room(); for (k in 0..3) { val end = U[k] == 1; val up = V[k] == 0; vertex(x + ox + (if (end) d[2] else d[0]), y + (if (up) 0.95f else 0f), z + oz + (if (end) d[3] else d[1]), tile, U[k] * 16, V[k] * 16, UP, if (up) 1f else 0.55f, if (up) 1f else 0f) }; order(false) }
        }

        /** Uma peça: a textura cai no lugar em que cairia num bloco inteiro; a da lanterna tem o próprio recorte. */
        fun part(p: Part) {
            val base = Vec(floor(p.lo.x), floor(p.lo.y), floor(p.lo.z)); val lamp = p.tile == T_LANTERN
            for (side in 0..5) {
                if (p.hidden and (1 shl side) != 0) continue
                room(); val flat = side == UP || side == DOWN; val tile = if (flat && !lamp) p.end else p.tile; val shade = if (lamp) 1f else if (side == UP) 1f else if (side == DOWN) 0.55f else 0.82f
                for (k in 0..3) {
                    val c = CORNERS[side][k]; val x = if (c and 1 == 1) p.hi.x else p.lo.x; val y = if (c and 2 == 2) p.hi.y else p.lo.y; val z = if (c and 4 == 4) p.hi.z else p.lo.z; var u: Int; var v: Int
                    if (lamp) {
                        val look = LOOKS[p.end]; val r = if (flat) 4 else 0; u = look[r] + U[k] * look[r + 2]; v = look[r + 1] + V[k] * look[r + 3]
                    } else {
                        u = Math.round((if (flat || side >= 4) x - base.x else z - base.z) * 16f); v = Math.round((if (flat) z - base.z else 1f - (y - base.y)) * 16f)
                        //viga deitada: as fibras acompanham o comprimento
                        if (p.tile == T_OAK_LOG && p.hi.y - p.lo.y < 0.4f) { val w = u; u = v; v = w }
                    }
                    vertex(x, y, z, tile, u.coerceIn(0, 16), v.coerceIn(0, 16), side, shade, 0f)
                }
                order(false)
            }
        }
    }

    companion object {
        const val STRIDE = 20
        private const val CHUNK = 20
        /** o alto das tábuas do píer, em blocos */
        private const val DECK = 2f
        /** recortes da lanterna: canto e tamanho dos lados, canto e tamanho de cima */
        private const val BODY_LOOK = 0; private const val CAP_LOOK = 1; private const val RING_LOOK = 2
        private val LOOKS = arrayOf(intArrayOf(0, 2, 6, 7, 0, 9, 6, 6), intArrayOf(1, 0, 4, 2, 1, 10, 4, 4), intArrayOf(2, 11, 1, 1, 2, 11, 1, 1))
        /** o topo do bloco 0 fica logo abaixo da água (y = 0) */
        const val SINK = -1.22f
        private const val NONE = -1; private const val UNKNOWN = Int.MIN_VALUE; private const val WIDE = 384; private const val DEEP = 320
        private fun key(x: Int, y: Int, z: Int) = ((x + 1024).toLong() shl 32) or ((y + 64).toLong() shl 16) or (z + 1024).toLong()
        private const val AIR = 0; private const val GRASS = 1; private const val DIRT = 2; private const val SAND = 3; private const val STONE = 4; private const val SNOW = 5; private const val OAK_LOG = 6; private const val OAK_LEAVES = 7
        private const val CHERRY_LOG = 8; private const val CHERRY_LEAVES = 9; private const val PLANKS = 10; private const val LANTERN = 11; private const val TALL_GRASS = 12; private const val FLOWER = 13
        const val T_GRASS_TOP = 0; const val T_GRASS_SIDE = 1; const val T_DIRT = 2; const val T_SAND = 3; const val T_STONE = 4; const val T_SNOW = 5; const val T_OAK_LOG = 6; const val T_OAK_TOP = 7; const val T_OAK_LEAVES = 8
        const val T_CHERRY_LOG = 9; const val T_CHERRY_TOP = 10; const val T_CHERRY_LEAVES = 11; const val T_PLANKS = 12; const val T_LANTERN = 13; const val T_TALL_GRASS = 14; const val T_FLOWER = 15; const val T_WATER = 16; const val TILE_COUNT = 17
        private val TILES = arrayOf(
            intArrayOf(0, 0, 0), intArrayOf(T_GRASS_TOP, T_GRASS_SIDE, T_DIRT), intArrayOf(T_DIRT, T_DIRT, T_DIRT), intArrayOf(T_SAND, T_SAND, T_SAND), intArrayOf(T_STONE, T_STONE, T_STONE), intArrayOf(T_SNOW, T_SNOW, T_DIRT),
            intArrayOf(T_OAK_TOP, T_OAK_LOG, T_OAK_TOP), intArrayOf(T_OAK_LEAVES, T_OAK_LEAVES, T_OAK_LEAVES), intArrayOf(T_CHERRY_TOP, T_CHERRY_LOG, T_CHERRY_TOP), intArrayOf(T_CHERRY_LEAVES, T_CHERRY_LEAVES, T_CHERRY_LEAVES), intArrayOf(T_PLANKS, T_PLANKS, T_PLANKS)
        )
        private const val UP = 2; private const val DOWN = 3
        private val DX = intArrayOf(1, -1, 0, 0, 0, 0); private val DY = intArrayOf(0, 0, 1, -1, 0, 0); private val DZ = intArrayOf(0, 0, 0, 0, 1, -1)
        /** cantos de cada lado (bit 0 = x, 1 = y, 2 = z), no sentido anti-horário para quem olha de fora, começando em cima à esquerda */
        private val CORNERS = arrayOf(intArrayOf(7, 5, 1, 3), intArrayOf(2, 0, 4, 6), intArrayOf(2, 6, 7, 3), intArrayOf(4, 0, 1, 5), intArrayOf(6, 4, 5, 7), intArrayOf(3, 1, 0, 2))
        private val U = intArrayOf(0, 0, 1, 1); private val V = intArrayOf(0, 1, 1, 0)
        private val STRAIGHT = intArrayOf(0, 1, 2, 0, 2, 3); private val FLIPPED = intArrayOf(1, 2, 3, 1, 3, 0)
        private val AO = floatArrayOf(0.42f, 0.62f, 0.81f, 1f)
    }
}
