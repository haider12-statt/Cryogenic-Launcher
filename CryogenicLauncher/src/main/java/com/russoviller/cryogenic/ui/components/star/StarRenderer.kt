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

import android.opengl.GLES30
import java.nio.Buffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** O que a cena precisa saber de fora: as texturas, a skin, a capa e as cores do tema. */
internal class StarInput(val tiles: Array<IntArray>, val skin: IntArray, val slim: Boolean, val cape: Picture?, val tintA: FloatArray, val tintB: FloatArray, val world: StarWorld = StarWorld())

/**
 * Desenha a abertura do Liquid Glass com OpenGL ES 3.0. Cada quadro: a sombra da estrela, o reflexo (o mundo visto por baixo da
 * água), o mundo, a água por cima dele, as luzes e, no fim, o acabamento de cinema. Tudo roda na thread do OpenGL.
 */
internal class StarRenderer(private val input: StarInput, private val lite: Boolean) {
    private val programs = ArrayList<Program>()

    /** Um programa da GPU; os lugares dos valores são procurados uma vez só. */
    private inner class Program(vertex: String, fragment: String) {
        val id: Int; private val places = HashMap<String, Int>()
        init {
            fun compile(kind: Int, text: String): Int {
                val s = GLES30.glCreateShader(kind); GLES30.glShaderSource(s, text); GLES30.glCompileShader(s); val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
                if (ok[0] == 0) { val log = GLES30.glGetShaderInfoLog(s); GLES30.glDeleteShader(s); throw IllegalStateException("shader: $log") }
                return s
            }
            val v = compile(GLES30.GL_VERTEX_SHADER, vertex); val f = compile(GLES30.GL_FRAGMENT_SHADER, fragment); id = GLES30.glCreateProgram()
            GLES30.glAttachShader(id, v); GLES30.glAttachShader(id, f); GLES30.glLinkProgram(id); val ok = IntArray(1); GLES30.glGetProgramiv(id, GLES30.GL_LINK_STATUS, ok, 0)
            if (ok[0] == 0) throw IllegalStateException("program: " + GLES30.glGetProgramInfoLog(id))
            GLES30.glDeleteShader(v); GLES30.glDeleteShader(f); GLES30.glUseProgram(id)
            for ((name, unit) in UNITS) at(name).let { if (it >= 0) GLES30.glUniform1i(it, unit) }
            programs += this
        }
        fun at(name: String) = places.getOrPut(name) { GLES30.glGetUniformLocation(id, name) }
        fun use(): Program { GLES30.glUseProgram(id); return this }
        fun set(name: String, a: Float) = apply { at(name).let { if (it >= 0) GLES30.glUniform1f(it, a) } }
        fun set(name: String, a: Int) = apply { at(name).let { if (it >= 0) GLES30.glUniform1i(it, a) } }
        fun set(name: String, a: Float, b: Float) = apply { at(name).let { if (it >= 0) GLES30.glUniform2f(it, a, b) } }
        fun set(name: String, a: Float, b: Float, c: Float) = apply { at(name).let { if (it >= 0) GLES30.glUniform3f(it, a, b, c) } }
        fun set(name: String, v: Vec) = set(name, v.x, v.y, v.z)
        fun set(name: String, a: Float, b: Float, c: Float, d: Float) = apply { at(name).let { if (it >= 0) GLES30.glUniform4f(it, a, b, c, d) } }
        fun matrix(name: String, m: FloatArray) = apply { at(name).let { if (it >= 0) GLES30.glUniformMatrix4fv(it, 1, false, m, 0) } }
        fun list3(name: String, v: FloatArray) = apply { at("$name[0]").let { if (it >= 0) GLES30.glUniform3fv(it, v.size / 3, v, 0) } }
        fun list4(name: String, v: FloatArray) = apply { at("$name[0]").let { if (it >= 0) GLES30.glUniform4fv(it, v.size / 4, v, 0) } }
    }

    /** Onde se desenha: uma imagem de cor e, se pedir, uma de profundidade. */
    private inner class Target(val width: Int, val height: Int, format: Int, depth: Int = NONE) {
        val frame = IntArray(1); val color = IntArray(1); val deep = IntArray(1); private val kept = depth
        init {
            GLES30.glGenFramebuffers(1, frame, 0); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, frame[0])
            if (format != 0) {
                GLES30.glGenTextures(1, color, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, color[0]); GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, 1, format, width, height); smooth(GLES30.GL_TEXTURE_2D)
                GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, color[0], 0)
            }
            if (depth == BUFFER) {
                GLES30.glGenRenderbuffers(1, deep, 0); GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, deep[0]); GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT24, width, height)
                GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, deep[0])
            } else if (depth != NONE) {
                GLES30.glGenTextures(1, deep, 0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, deep[0]); GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, 1, GLES30.GL_DEPTH_COMPONENT24, width, height)
                val how = if (depth == SHADOW) GLES30.GL_LINEAR else GLES30.GL_NEAREST; smooth(GLES30.GL_TEXTURE_2D); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, how); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, how)
                if (depth == SHADOW) { GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL) }
                GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, deep[0], 0)
            }
            if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) { free(); throw IllegalStateException("target ${width}x$height format $format") }
        }
        fun bind(): Target { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, frame[0]); GLES30.glViewport(0, 0, width, height); return this }
        fun free() { GLES30.glDeleteFramebuffers(1, frame, 0); if (color[0] != 0) GLES30.glDeleteTextures(1, color, 0); if (deep[0] != 0) { if (kept == BUFFER) GLES30.glDeleteRenderbuffers(1, deep, 0) else GLES30.glDeleteTextures(1, deep, 0) } }
    }

    private fun smooth(kind: Int, wrap: Int = GLES30.GL_CLAMP_TO_EDGE) {
        GLES30.glTexParameteri(kind, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR); GLES30.glTexParameteri(kind, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(kind, GLES30.GL_TEXTURE_WRAP_S, wrap); GLES30.glTexParameteri(kind, GLES30.GL_TEXTURE_WRAP_T, wrap)
    }

    /** Uma malha: os vértices, a ordem deles e o arranjo. */
    private class Mesh(val array: Int, val count: Int)
    private val buffers = ArrayList<Int>(); private val arrays = ArrayList<Int>(); private val textures = ArrayList<Int>()

    private fun buffer(kind: Int, data: Buffer?, bytes: Int, usage: Int = GLES30.GL_STATIC_DRAW): Int { val b = IntArray(1); GLES30.glGenBuffers(1, b, 0); GLES30.glBindBuffer(kind, b[0]); GLES30.glBufferData(kind, bytes, data, usage); buffers += b[0]; return b[0] }
    private fun array(): Int { val a = IntArray(1); GLES30.glGenVertexArrays(1, a, 0); GLES30.glBindVertexArray(a[0]); arrays += a[0]; return a[0] }
    private fun floats(slot: Int, size: Int, stride: Int, at: Int) { GLES30.glEnableVertexAttribArray(slot); GLES30.glVertexAttribPointer(slot, size, GLES30.GL_FLOAT, false, stride, at) }
    private fun texture(kind: Int): Int { val t = IntArray(1); GLES30.glGenTextures(1, t, 0); GLES30.glBindTexture(kind, t[0]); textures += t[0]; return t[0] }
    private fun direct(bytes: Int): ByteBuffer = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
    private fun pixels(colors: IntArray): ByteBuffer { val b = direct(colors.size * 4); for (c in colors) b.put((c shr 16).toByte()).put((c shr 8).toByte()).put(c.toByte()).put((c ushr 24).toByte()); b.flip(); return b }

    // ---------------------------------------------------------------- preparar

    private val world = input.world
    private var player = StarPlayer(input.slim, input.cape != null)
    private lateinit var worldMesh: Mesh; private lateinit var worldShadow: Mesh; private lateinit var cloudMesh: Mesh; private lateinit var starMesh: Mesh; private lateinit var waterMesh: Mesh; private lateinit var playerMesh: Mesh
    private var nothing = 0; private var playerBuffer = 0; private lateinit var playerData: FloatBuffer
    private lateinit var sky: Program; private lateinit var stars: Program; private lateinit var aurora: Program; private lateinit var cloud: Program; private lateinit var ground: Program; private lateinit var shadow: Program; private lateinit var person: Program; private lateinit var copy: Program; private lateinit var water: Program
    private lateinit var trail: Program; private lateinit var star: Program; private lateinit var dots: Program; private lateinit var rain: Program; private lateinit var petals: Program; private lateinit var pillar: Program
    private lateinit var bright: Program; private lateinit var down: Program; private lateinit var up: Program; private lateinit var rays: Program; private lateinit var grade: Program; private lateinit var finish: Program; private lateinit var drops: Program
    private var skyMap = 0; private var tiles = 0; private var waves = 0; private var skin = 0; private var cape = 0
    private var hdr = GLES30.GL_RGBA16F
    private lateinit var shade: Target; private var scene: Target? = null; private var lit: Target? = null; private var mirror: Target? = null; private var beams: Target? = null; private var graded: Target? = null; private var glow = emptyList<Target>()
    private var outWidth = 0; private var outHeight = 0

    /** Compila e carrega tudo. Demora: é feito com a tela ainda escurecendo. */
    fun prepare() {
        nothing = array()
        val deep = GLES30.glGetString(GLES30.GL_EXTENSIONS).orEmpty(); val version = GLES30.glGetString(GLES30.GL_VERSION).orEmpty()
        if ("color_buffer_float" !in deep && "color_buffer_half_float" !in deep && !version.contains("3.2")) hdr = GLES30.GL_RGBA8
        shade = try { Target(if (lite) 512 else 1024, if (lite) 512 else 1024, 0, SHADOW) } catch (e: IllegalStateException) { throw e }
        textures(); paintSky(); meshes()
        val full = StarShaders.FULL
        sky = Program(full, StarShaders.SKY_DRAW); stars = Program(StarShaders.STARS_VERT, StarShaders.STARS_FRAG); aurora = Program(StarShaders.AURORA_VERT, StarShaders.AURORA_FRAG); cloud = Program(StarShaders.CLOUD_VERT, StarShaders.CLOUD_FRAG)
        ground = Program(StarShaders.WORLD_VERT, StarShaders.WORLD_FRAG); shadow = Program(StarShaders.SHADOW_VERT, StarShaders.SHADOW_FRAG); person = Program(StarShaders.PLAYER_VERT, StarShaders.PLAYER_FRAG); copy = Program(full, StarShaders.COPY); water = Program(StarShaders.WATER_VERT, StarShaders.WATER_FRAG)
        trail = Program(StarShaders.TRAIL_VERT, StarShaders.TRAIL_FRAG); star = Program(StarShaders.SPRITE_VERT, StarShaders.STAR_FRAG); dots = Program(StarShaders.DOTS_VERT, StarShaders.DOTS_FRAG); rain = Program(StarShaders.RAIN_VERT, StarShaders.RAIN_FRAG); petals = Program(StarShaders.PETAL_VERT, StarShaders.PETAL_FRAG); pillar = Program(StarShaders.SPRITE_VERT, StarShaders.PILLAR_FRAG)
        bright = Program(full, StarShaders.BRIGHT); down = Program(full, StarShaders.DOWN); up = Program(full, StarShaders.UP); rays = Program(full, StarShaders.RAYS); grade = Program(full, StarShaders.GRADE); finish = Program(full, StarShaders.FINISH); drops = Program(StarShaders.DROP_VERT, StarShaders.DROP_FRAG)
    }

    private fun textures() {
        tiles = texture(GLES30.GL_TEXTURE_2D_ARRAY); GLES30.glTexStorage3D(GLES30.GL_TEXTURE_2D_ARRAY, 5, GLES30.GL_RGBA8, 16, 16, input.tiles.size)
        input.tiles.forEachIndexed { i, t -> GLES30.glTexSubImage3D(GLES30.GL_TEXTURE_2D_ARRAY, 0, 0, 0, i, 16, 16, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels(t)) }
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D_ARRAY); smooth(GLES30.GL_TEXTURE_2D_ARRAY)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST_MIPMAP_LINEAR); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D_ARRAY, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST)
        fun picture(p: Picture): Int { val t = texture(GLES30.GL_TEXTURE_2D); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, p.width, p.height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixels(p.colors)); smooth(GLES30.GL_TEXTURE_2D); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST); return t }
        skin = picture(Picture(64, 64, input.skin)); cape = input.cape?.let { picture(it) } ?: skin
        //as ondas: inclinação em x e y, altura, e uma rede de luz para o fundo da água; repete sem emenda
        val n = 256; val high = FloatArray(n * n)
        for (y in 0 until n) for (x in 0 until n) { val u = x / n.toFloat(); val v = y / n.toFloat(); var s = 0f; var a = 0.5f; var f = 5; for (o in 0..4) { val k = noise(u * f + o * 3.1f, v * f + o * 1.7f, 40 + o, f); s += a * (0.62f * k + 0.38f * (1f - abs(k * 2f - 1f)).let { it * it }); a *= 0.50f; f *= 2 }; high[y * n + x] = s }
        val data = direct(n * n * 4)
        for (y in 0 until n) for (x in 0 until n) {
            fun h(a: Int, b: Int) = high[((y + b) and 255) * n + ((x + a) and 255)]
            val dx = (h(1, 0) - h(-1, 0)) * 13f; val dy = (h(0, 1) - h(0, -1)) * 13f; val u = x / n.toFloat() * 12f; val v = y / n.toFloat() * 12f; var one = 9f; var two = 9f
            for (j in -1..1) for (i in -1..1) { val cx = kotlin.math.floor(u).toInt() + i; val cy = kotlin.math.floor(v).toInt() + j; val px = cx + 0.15f + 0.7f * hash(Math.floorMod(cx, 12), Math.floorMod(cy, 12), 61) - u; val py = cy + 0.15f + 0.7f * hash(Math.floorMod(cx, 12), Math.floorMod(cy, 12), 62) - v; val d = px * px + py * py; if (d < one) { two = one; one = d } else if (d < two) two = d }
            val web = (1f - (sqrt(two) - sqrt(one)) * 1.7f).coerceIn(0f, 1f)
            fun put(k: Float) { data.put(((k * 0.5f + 0.5f).coerceIn(0f, 1f) * 255f).toInt().toByte()) }
            put(dx); put(dy); data.put((h(0, 0).coerceIn(0f, 1f) * 255f).toInt().toByte()); data.put((web * 255f).toInt().toByte())
        }
        data.flip(); waves = texture(GLES30.GL_TEXTURE_2D); GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, n, n, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, data); smooth(GLES30.GL_TEXTURE_2D, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR); GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
    }

    private fun paintSky() {
        val t = try { Target(1536, 512, hdr) } catch (_: IllegalStateException) { hdr = GLES30.GL_RGBA8; Target(1536, 512, hdr) }
        t.bind(); GLES30.glDisable(GLES30.GL_DEPTH_TEST); val paint = Program(StarShaders.FULL, StarShaders.SKY_BAKE); paint.use(); GLES30.glBindVertexArray(nothing); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        skyMap = t.color[0]; textures += skyMap; GLES30.glDeleteFramebuffers(1, t.frame, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, skyMap); GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
    }

    private fun meshes() {
        val count = world.indices.remaining(); val v = buffer0(world.vertices); val stride = StarWorld.STRIDE
        fun arrange(whole: Boolean): Int { val a = array(); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, v); floats(0, 3, stride, 0); GLES30.glEnableVertexAttribArray(1); if (whole) GLES30.glVertexAttribIPointer(1, 4, GLES30.GL_UNSIGNED_BYTE, stride, 12) else GLES30.glVertexAttribPointer(1, 4, GLES30.GL_UNSIGNED_BYTE, false, stride, 12); GLES30.glEnableVertexAttribArray(2); GLES30.glVertexAttribPointer(2, 4, GLES30.GL_UNSIGNED_BYTE, true, stride, 16); return a }
        val order = arrange(true).let { a -> val e = buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, world.indices, count * 4); worldMesh = Mesh(a, count); e }
        worldShadow = Mesh(arrange(false).also { GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, order) }, count)
        clouds(); firmament()
        val plane = direct(32).asFloatBuffer(); for (p in floatArrayOf(-900f, -900f, 900f, -900f, -900f, 900f, 900f, 900f)) plane.put(p); plane.flip()
        waterMesh = Mesh(array(), 4); buffer(GLES30.GL_ARRAY_BUFFER, plane, 32); floats(0, 2, 8, 0)
        val quads = direct(player.indexCount * 2).asShortBuffer(); player.indices(quads); quads.flip(); playerData = direct(player.vertexFloats * 4).asFloatBuffer()
        playerMesh = Mesh(array(), player.indexCount); playerBuffer = buffer(GLES30.GL_ARRAY_BUFFER, null, player.vertexFloats * 4, GLES30.GL_DYNAMIC_DRAW); floats(0, 3, 36, 0); floats(1, 3, 36, 12); floats(2, 3, 36, 24); buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, quads, player.indexCount * 2)
        GLES30.glBindVertexArray(0)
    }
    private fun buffer0(data: ByteBuffer): Int { GLES30.glBindVertexArray(0); return buffer(GLES30.GL_ARRAY_BUFFER, data, data.remaining()) }

    /** Nuvens chatas de blocos de 12 x 12 x 4, como as do jogo; as paredes entre duas nuvens não existem. */
    private fun clouds() {
        val out = ArrayList<Float>(); val r = 34; fun full(x: Int, z: Int) = abs(x) < r && abs(z) < r && fbm(x * 0.17f + 50f, z * 0.17f + 9f, 3, 77) > 0.545f && !(abs(x - 2) < 2 && abs(z - 1) < 3)
        for (z in -r..r) for (x in -r..r) if (full(x, z)) {
            val x0 = x * 12f; val x1 = x0 + 12f; val z0 = z * 12f - 60f; val z1 = z0 + 12f; val y0 = 104f; val y1 = 108.5f
            fun quad(side: Float, vararg p: Float) { for (k in intArrayOf(0, 1, 2, 0, 2, 3)) { out += p[k * 3]; out += p[k * 3 + 1]; out += p[k * 3 + 2]; out += side } }
            quad(2f, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0); quad(3f, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1)
            if (!full(x + 1, z)) quad(0f, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0); if (!full(x - 1, z)) quad(1f, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1)
            if (!full(x, z + 1)) quad(4f, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1); if (!full(x, z - 1)) quad(5f, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0)
        }
        val b = direct(out.size * 4).asFloatBuffer(); for (f in out) b.put(f); b.flip(); cloudMesh = Mesh(array(), out.size / 4); buffer(GLES30.GL_ARRAY_BUFFER, b, out.size * 4); floats(0, 4, 16, 0)
    }

    private fun firmament() {
        val n = if (lite) 1500 else 3200; val b = direct(n * 32).asFloatBuffer(); val axis = Vec(0.72f, 0.42f, 0.55f).norm(); var i = 0; var k = 0
        while (i < n) {
            k++; val a = hash(k, 1, 5) * 6.2831853f; val y = hash(k, 2, 5); val h = sqrt(1f - y * y); val d = Vec(cos(a) * h, y, sin(a) * h)
            //mais estrelas perto da Via Láctea
            if (hash(k, 3, 5) > 0.38f + 0.62f * exp(-(d.dot(axis) / 0.30f).let { it * it })) continue
            val big = hash(k, 4, 5).let { it * it }.let { it * it * it * it }; b.put(d.x).put(d.y).put(d.z).put(0.22f + 1.1f * hash(k, 5, 5).let { it * it * it } + 2.6f * big); b.put(0f).put(hash(k, 6, 5).let { it * it }).put(big).put(hash(k, 7, 5)); i++
        }
        b.flip(); starMesh = Mesh(array(), n); buffer(GLES30.GL_ARRAY_BUFFER, b, n * 32); floats(0, 4, 32, 0); floats(1, 4, 32, 16)
    }

    /** O tamanho da tela e o quanto dela é desenhado por dentro ([scale]); pode mudar no meio. */
    fun resize(width: Int, height: Int, scale: Float) {
        release(false); outWidth = width; outHeight = height; val w = (width * scale).toInt().coerceAtLeast(64) and -2; val h = (height * scale).toInt().coerceAtLeast(64) and -2
        scene = Target(w, h, hdr, TEXTURE); lit = Target(w, h, hdr, BUFFER); mirror = Target(w / 2, h / 2, hdr, BUFFER); beams = Target(w / 4, h / 4, hdr); graded = Target(w, h, GLES30.GL_RGBA8)
        val list = ArrayList<Target>(); var a = w / 2; var b = h / 2; while (list.size < 6 && min(a, b) > 6) { list += Target(a, b, hdr); a /= 2; b /= 2 }; glow = list
    }

    // ---------------------------------------------------------------- desenhar

    /**
     * Desenha alguns instantes fora da tela antes de a cena começar: a GPU termina de montar cada programa aqui, e não no meio do
     * filme. Devolve quanto tempo (em ms) o quadro mais pesado levou de verdade.
     */
    fun rehearse(): Float {
        val aside = Target(outWidth, outHeight, GLES30.GL_RGBA8); val dot = direct(4); var worst = 0f
        fun time(t: Float): Float { val start = System.nanoTime(); draw(t, aside.frame[0]); GLES30.glReadPixels(0, 0, 1, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, dot); dot.clear(); return (System.nanoTime() - start) / 1_000_000f }
        for (t in floatArrayOf(StarStory.BIRTH - 0.3f, StarStory.BIRTH + 0.2f, StarStory.FALL + 0.6f, 9.4f, StarStory.BOOM + 0.3f, StarStory.REVEAL + 0.4f)) time(t)
        time(9.6f); for (t in floatArrayOf(9.62f, 9.64f, 9.66f)) worst = max(worst, time(t))
        aside.free(); player = StarPlayer(input.slim, input.cape != null); return worst
    }

    private fun bind(unit: Int, texture: Int, kind: Int = GLES30.GL_TEXTURE_2D) { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit); GLES30.glBindTexture(kind, texture) }
    private fun screen() { GLES30.glBindVertexArray(nothing); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3) }
    private val path = FloatArray(48 * 3); private val rings = FloatArray(40); private val lamps = FloatArray(12)

    /** Tudo o que muda de um quadro para o outro e vários programas usam. */
    private inner class Moment(val t: Float, aspect: Float) {
        val land = StarStory.onLand(t); val view = StarStory.view(t, aspect); val at = StarStory.star(t); val before = t < StarStory.BOOM; val after = t - StarStory.BOOM
        val far = (at - view.eye).len(); val size = StarStory.size(t)
        val radius = if (!land) 0.42f * size.coerceAtLeast(0.001f) else far * mix(0.0092f, 0.0135f, step01(StarStory.LAND, StarStory.BOOM, t))
        val power = (if (t < StarStory.GLINT) 0f else if (!land) step01(StarStory.GLINT, StarStory.GLINT + 0.4f, t) * (0.6f + 0.4f * step01(StarStory.GLINT, StarStory.BIRTH, t)) else 1f) * (if (before) 1f else exp(-after * 9f))
        /** de onde vem a luz: a estrela e, depois do impacto, a coluna */
        val source = if (before) at else StarStory.IMPACT + Vec(0f, 9f + 40f * step01(0f, 0.6f, after), 0f)
        val light = (Vec(0.62f, 0.70f, 1.0f) * (if (land) mix(1.9f, 4.4f, step01(8.2f, StarStory.BOOM, t)) else 1.4f) * StarStory.glow(t)) * (if (land) 1f else size.coerceAtMost(1.4f))
        val wind = 0.25f + 1.6f * step01(9.2f, StarStory.BOOM, t) + 4f * step01(StarStory.BOOM + 0.2f, StarStory.BOOM + 0.7f, t)
        val shadowed = land && t > StarStory.LAND
    }

    private fun Program.light(m: Moment, shadowMatrix: FloatArray) = apply {
        set("uEye", m.view.eye); set("uStar", m.source); set("uStarLight", m.light); matrix("uShadowMatrix", shadowMatrix); set("uShadowOn", if (m.shadowed) 1f else 0f); set("uTime", m.t); list4("uLamps", lamps)
    }

    private fun inside(m: FloatArray, c: Chunk): Boolean {
        //fora de um dos lados do quadro com os 8 cantos = não aparece
        var left = 0; var right = 0; var low = 0; var high = 0; var back = 0
        for (i in 0..7) {
            val x = if (i and 1 == 0) c.lo.x else c.hi.x; val y = if (i and 2 == 0) c.lo.y else c.hi.y; val z = if (i and 4 == 0) c.lo.z else c.hi.z
            val px = m[0] * x + m[4] * y + m[8] * z + m[12]; val py = m[1] * x + m[5] * y + m[9] * z + m[13]; val w = m[3] * x + m[7] * y + m[11] * z + m[15]
            if (px < -w) left++; if (px > w) right++; if (py < -w) low++; if (py > w) high++; if (w < 0.05f) back++
        }
        return left < 8 && right < 8 && low < 8 && high < 8 && back < 8
    }

    private fun drawWorld(p: Program, mesh: Mesh, matrix: FloatArray, near: Vec? = null) {
        p.matrix("uMatrix", matrix); GLES30.glBindVertexArray(mesh.array); var first = -1; var count = 0
        fun flush() { if (count > 0) GLES30.glDrawElements(GLES30.GL_TRIANGLES, count, GLES30.GL_UNSIGNED_INT, first * 4); count = 0 }
        for (c in world.chunks) {
            val seen = if (near != null) c.lo.x < near.x + 9f && c.hi.x > near.x - 9f && c.lo.z < near.z + 9f && c.hi.z > near.z - 9f else inside(matrix, c)
            if (seen) { if (count == 0) first = c.first; count = c.first + c.count - first } else flush()
        }
        flush()
    }

    private fun drawSky(m: Moment, flip: Float, scale: Float) {
        val v = m.view; val tall = kotlin.math.tan(v.fov * 0.0087266463f)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glDepthMask(false)
        sky.use().set("uFront", v.front).set("uSide", v.right * (tall * v.aspect)).set("uTop", v.up * tall).set("uFlip", flip).set("uStarDir", (m.source - v.eye).norm()).set("uStarLight", m.light * (if (m.land) 2.4f else 1f)); screen()
        val matrix = if (flip < 0f) v.mirrored else v.matrix
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
        stars.use().matrix("uMatrix", matrix).set("uTime", m.t).set("uScale", scale); GLES30.glBindVertexArray(starMesh.array); GLES30.glDrawArrays(GLES30.GL_POINTS, 0, starMesh.count)
        aurora.use().matrix("uMatrix", matrix).set("uTime", m.t).set("uPower", if (m.land) 1f else 0.38f); GLES30.glBindVertexArray(nothing); for (i in 0..2) { aurora.set("uIndex", i.toFloat()); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 240) }
        GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDepthMask(true)
    }

    private fun drawSolid(m: Moment, matrix: FloatArray, flip: Float, shadowMatrix: FloatArray) {
        ground.use().light(m, shadowMatrix).set("uClock", m.t).set("uWind", m.wind).set("uFlip", flip); drawWorld(ground, worldMesh, matrix)
        if (m.land) { person.use().light(m, shadowMatrix).matrix("uMatrix", matrix).set("uFlip", flip); GLES30.glBindVertexArray(playerMesh.array); GLES30.glDrawElements(GLES30.GL_TRIANGLES, playerMesh.count, GLES30.GL_UNSIGNED_SHORT, 0) }
        cloud.use().matrix("uMatrix", matrix).set("uTime", m.t).set("uEye", m.view.eye).set("uStar", m.source).set("uStarLight", m.light); GLES30.glBindVertexArray(cloudMesh.array); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, cloudMesh.count)
    }

    /** O rastro, os riscos do céu, a estrela, as partículas e a coluna: só somam luz. */
    private fun drawLights(m: Moment, matrix: FloatArray, whole: Boolean) {
        val v = m.view; val t = m.t
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE); GLES30.glDepthMask(false); GLES30.glBindVertexArray(nothing)
        fun Program.common() = use().matrix("uMatrix", matrix).set("uEye", v.eye).set("uSide", v.right).set("uTop", v.up).set("uTime", t)
        val shower = if (m.land) 0.30f + 0.70f * step01(6.4f, 8.4f, t) else step01(StarStory.FALL - 0.5f, StarStory.FALL + 0.5f, t) * 1.2f
        if (shower > 0f) {
            val dir = Vec(0.52f, -0.78f, -0.34f).norm(); rain.common().set("uAmount", shower * 1.5f).set("uDir", dir).set("uThick", 0.00115f)
            if (m.land) rain.set("uBox", 620f, 250f, 240f).set("uCenter", Vec(20f, 150f, -330f)) else rain.set("uBox", 90f, 70f, 90f).set("uCenter", v.eye + v.front * 46f)
            GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, if (lite) 46 else 90)
        }
        if (t > StarStory.FALL && t < StarStory.BOOM + 0.7f) {
            val long = if (m.land) 1.35f else 0.62f; for (i in 0 until 48) { val k = i / 47f; val p = StarStory.star(max(min(t, StarStory.BOOM) - long * (0.25f * k + 0.75f * k * k), StarStory.FALL - 0.02f)); path[i * 3] = p.x; path[i * 3 + 1] = p.y; path[i * 3 + 2] = p.z }
            val fade = step01(StarStory.FALL, StarStory.FALL + 0.4f, t) * (if (m.before) 1f else exp(-m.after * 5f))
            trail.common().list3("uPath", path).set("uWide", m.radius * (if (m.land) 3.6f else 4.2f)).set("uPower", 1.35f * fade); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 96)
            if (whole) { dots.common().list3("uPath", path).set("uKind", 2).set("uSize", m.radius * 2.2f).set("uAmount", fade); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, if (lite) 90 else 200) }
        }
        if (m.power > 0.001f) {
            val ring = t - StarStory.BIRTH; star.common().set("uCenter", m.at).set("uSize", m.radius * 26f, m.radius * 26f).set("uPower", m.power * (if (m.land) 1f else 0.55f + 0.45f * step01(StarStory.BIRTH, StarStory.BIRTH + 0.1f, t))).set("uSpikes", if (m.land) 1f else 0.35f + 0.65f * step01(StarStory.BIRTH - 0.05f, StarStory.BIRTH + 0.15f, t))
                .set("uRing", if (ring in 0f..1.1f) 1.5f + 21f * (1f - exp(-ring * 2.6f)) else 0f, if (ring in 0f..1.1f) 1.5f * (1f - ring / 1.1f).let { it * it } else 0f)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }
        if (whole && !m.land) {
            val gather = step01(StarStory.GLINT + 0.1f, StarStory.GLINT + 0.6f, t) * (1f - step01(StarStory.BIRTH - 0.06f, StarStory.BIRTH + 0.05f, t))
            if (gather > 0f) { dots.common().set("uKind", 0).set("uCenter", m.at).set("uAge", (t - StarStory.GLINT) * (1f + 0.8f * step01(StarStory.GLINT, StarStory.BIRTH, t))).set("uAmount", gather); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, if (lite) 90 else 190) }
            if (t > StarStory.BIRTH && t < StarStory.BIRTH + 2f) { dots.common().set("uKind", 1).set("uCenter", StarStory.star(min(t, StarStory.FALL))).set("uAge", t - StarStory.BIRTH).set("uAmount", 1f); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, if (lite) 80 else 170) }
        }
        if (whole && m.land) { dots.common().set("uKind", 3).set("uCenter", 0f, 0f, 0f).set("uAmount", 1f); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, 80) }
        if (m.after > 0f) {
            val p = m.after; val wide = 5f + 46f * (1f - exp(-p * 3.4f)); val tall = 420f * (1f - exp(-p * 7f)); val flat = Vec(v.right.x, 0f, v.right.z).norm()
            pillar.use().matrix("uMatrix", matrix).set("uSide", flat).set("uTop", 0f, 1f, 0f).set("uCenter", StarStory.IMPACT).set("uSize", wide * 2.2f, tall).set("uTime", t).set("uPower", 1.5f * step01(0f, 0.12f, p)); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
            if (whole) { dots.common().set("uKind", 4).set("uCenter", StarStory.IMPACT).set("uAge", p).set("uAmount", 1f); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, if (lite) 80 else 180) }
        }
        GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDepthMask(true)
    }

    /** Desenha o instante [t] no quadro de saída [output] (0 = a tela). [tone] = quanto a abertura inteira aparece no fim. */
    fun draw(t: Float, output: Int = 0) {
        val scene = scene ?: return; val lit = lit ?: return; val mirror = mirror ?: return; val beams = beams ?: return; val graded = graded ?: return
        GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glFrontFace(GLES30.GL_CCW)
        val open = t < StarStory.REVEAL; val m = Moment(t, scene.width / scene.height.toFloat())
        if (open) {
            player.advance(t)
            if (m.land) { playerData.clear(); player.write(playerData); playerData.flip(); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, playerBuffer); GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, player.vertexFloats * 4, playerData) }
            world.lamps.take(3).forEachIndexed { i, p -> lamps[i * 4] = p.x; lamps[i * 4 + 1] = p.y; lamps[i * 4 + 2] = p.z; lamps[i * 4 + 3] = 1.7f + 0.16f * sin(t * 7f + i * 2f) + 0.08f * sin(t * 17f + i) }
            bind(0, skyMap); bind(1, shade.deep[0]); bind(2, tiles, GLES30.GL_TEXTURE_2D_ARRAY); bind(3, waves); bind(7, skin); bind(8, cape)
            val toStar = (m.source - player.middle).norm(); val shadowMatrix = multiply(orthographic(5.5f, 1f, 44f), lookFrom(player.middle + toStar * 22f, player.middle))
            if (m.shadowed) {
                bind(1, 0); shade.bind(); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LESS); GLES30.glDepthMask(true); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
                GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(1.6f, 3f); shadow.use().set("uPlayer", 0f); drawWorld(shadow, worldShadow, shadowMatrix, player.middle)
                shadow.set("uPlayer", 1f).matrix("uMatrix", shadowMatrix); GLES30.glBindVertexArray(playerMesh.array); GLES30.glDrawElements(GLES30.GL_TRIANGLES, playerMesh.count, GLES30.GL_UNSIGNED_SHORT, 0); GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL); bind(1, shade.deep[0])
            }
            val near = scene.height / 720f
            GLES30.glEnable(GLES30.GL_DEPTH_TEST); mirror.bind(); GLES30.glDepthMask(true); GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            GLES30.glDepthFunc(GLES30.GL_LESS); GLES30.glFrontFace(GLES30.GL_CW); val under = m.view.mirrored; if (m.land) drawSolid(m, under, -1f, shadowMatrix); drawSky(m, -1f, near * 0.75f); drawLights(m, under, false); GLES30.glFrontFace(GLES30.GL_CCW)
            scene.bind(); GLES30.glDepthMask(true); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glDepthFunc(GLES30.GL_LESS); drawSolid(m, m.view.matrix, 1f, shadowMatrix)
            if (m.land) { petals.use().light(m, shadowMatrix).matrix("uMatrix", m.view.matrix).set("uWind", m.wind); GLES30.glBindVertexArray(nothing); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, if (lite) 60 else 130) }
            drawSky(m, 1f, near)
            //a cor e a profundidade da cena passam juntas para a imagem onde a água e as luzes entram
            lit.bind(); GLES30.glDepthFunc(GLES30.GL_ALWAYS); GLES30.glDepthMask(true); bind(9, scene.color[0]); bind(6, scene.deep[0]); copy.use(); screen(); GLES30.glDisable(GLES30.GL_DEPTH_TEST)
            bind(4, mirror.color[0]); bind(5, scene.color[0]); bind(6, scene.deep[0]); rings.fill(0f); player.ripples.takeLast(9).forEachIndexed { i, r -> rings[i * 4] = r.x; rings[i * 4 + 1] = r.z; rings[i * 4 + 2] = t - r.at; rings[i * 4 + 3] = if (t > r.at && m.land) r.power else 0f }
            //as pernas paradas também mexem na água, bem de leve
            val slow = 1.6f; val phase = (t % slow); rings[36] = 0f; rings[37] = 0f; rings[38] = phase; rings[39] = if (m.land) 0.30f else 0f
            val stand = player.stance()
            water.use().light(m, shadowMatrix).matrix("uMatrix", m.view.matrix).set("uCenter", m.view.eye.x, 0f, m.view.eye.z).set("uLens", m.view.near, m.view.far).set("uPixel", 1f / lit.width, 1f / lit.height).list4("uRipples", rings).set("uSubject", if (m.land) stand[0] else 999f, stand[1], if (m.land) stand[2] else 999f, stand[3])
                .set("uImpact", StarStory.IMPACT.x, StarStory.IMPACT.z, m.after.coerceAtLeast(0f), 1f)
            GLES30.glBindVertexArray(waterMesh.array); GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
            GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LESS); drawLights(m, m.view.matrix, true); GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        } else GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        val from = m.view.project(if (m.before) m.at else StarStory.IMPACT); val ahead = from.z > 0f; val fx = if (ahead) from.x else 0.5f; val fy = if (ahead) from.y else 1.2f; val visible = if (ahead) (1f - step01(0.35f, 0.9f, max(abs(fx - 0.5f), abs(fy - 0.5f)))) else 0f
        if (open) {
            bind(9, lit.color[0]); glow[0].bind(); bright.use().set("uPixel", 0.75f / glow[0].width, 0.75f / glow[0].height); screen()
            for (i in 1 until glow.size) { bind(9, glow[i - 1].color[0]); glow[i].bind(); down.use().set("uPixel", 1f / glow[i - 1].width, 1f / glow[i - 1].height); screen() }
            bind(9, glow[1].color[0]); beams.bind(); rays.use().set("uFrom", fx, fy).set("uTime", t); screen()
            GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE); for (i in glow.size - 1 downTo 1) { bind(9, glow[i].color[0]); glow[i - 1].bind(); up.use().set("uPixel", 1f / glow[i].width, 1f / glow[i].height).set("uGain", 0.86f); screen() }; GLES30.glDisable(GLES30.GL_BLEND)
        }
        bind(9, lit.color[0]); bind(10, glow[0].color[0]); bind(11, beams.color[0]); bind(12, glow[min(2, glow.size - 1)].color[0]); graded.bind(); val burst = step01(StarStory.BOOM, StarStory.BOOM + 0.6f, t); val dive = step01(StarStory.FALL + 0.3f, StarStory.LAND, t) * (if (m.land) 0f else 1f); val lightUp = if (t < StarStory.BIRTH) 0f else exp(-(t - StarStory.BIRTH) / 0.35f)
        grade.use().set("uFrom", fx, fy).set("uAmount", 0.18f + 1.2f * burst + 0.6f * lightUp + 0.5f * dive, 0.9f * burst + 0.45f * dive + 0.35f * lightUp, if (m.land) 0.105f else 0.070f, ((if (m.land) 0.17f else 0.09f) + 0.5f * burst) * (0.25f + 0.75f * visible)).set("uAspect", scene.width / scene.height.toFloat()).set("uTime", t).set("uFlash", if (open) StarStory.flash(t) else 1f)
            .set("uExposure", 1.25f * step01(StarStory.OPEN - 0.05f, StarStory.OPEN + 0.9f, t)).set("uFlare", visible * (if (t < StarStory.BIRTH) 0.15f else 1f)); screen()
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, output); GLES30.glViewport(0, 0, outWidth, outHeight); bind(9, graded.color[0])
        val impact = impact(outWidth / outHeight.toFloat()); val aspect = outWidth / outHeight.toFloat(); val reach = reach(impact, aspect); val open2 = StarStory.reveal(t); val a = input.tintA; val b = input.tintB
        finish.use().set("uPixel", 1f / graded.width, 1f / graded.height).set("uTime", t).set("uBars", StarStory.bars(t)).set("uAspect", aspect).set("uFrom", impact.x, impact.y).set("uReveal", open2).set("uReach", reach).set("uTintA", a[0], a[1], a[2]).set("uTintB", b[0], b[1], b[2]).set("uFade", 1f - step01(0.90f, 1f, open2)); screen()
        if (!open) {
            GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA); drops.use().set("uAge", t - StarStory.REVEAL).set("uFrom", impact.x, impact.y).set("uAspect", aspect).set("uReach", reach).set("uTintA", a[0], a[1], a[2]).set("uTintB", b[0], b[1], b[2])
            GLES30.glBindVertexArray(nothing); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, 44); GLES30.glDisable(GLES30.GL_BLEND)
        }
        GLES30.glBindVertexArray(0)
    }

    /** Solta as imagens do tamanho da tela ou, com [all], tudo. */
    fun release(all: Boolean) {
        for (x in listOf(scene, lit, mirror, beams, graded) + glow) x?.free(); scene = null; lit = null; mirror = null; beams = null; graded = null; glow = emptyList()
        if (!all) return
        if (::shade.isInitialized) shade.free(); for (p in programs) GLES30.glDeleteProgram(p.id); programs.clear()
        for (b in buffers) GLES30.glDeleteBuffers(1, intArrayOf(b), 0); for (a in arrays) GLES30.glDeleteVertexArrays(1, intArrayOf(a), 0); for (x in textures) GLES30.glDeleteTextures(1, intArrayOf(x), 0); buffers.clear(); arrays.clear(); textures.clear()
    }

    companion object {
        private const val NONE = 0; private const val BUFFER = 1; private const val TEXTURE = 2; private const val SHADOW = 3
        private val UNITS = listOf("uSky" to 0, "uShadow" to 1, "uTiles" to 2, "uWaves" to 3, "uMirror" to 4, "uScene" to 5, "uDepth" to 6, "uSkin" to 7, "uCape" to 8, "uImage" to 9, "uBloom" to 10, "uRays" to 11, "uSoft" to 12)

        /** Onde a luz nasce no quadro na hora em que o vidro abre (0 a 1, y para cima). */
        fun impact(aspect: Float): Vec { val p = StarStory.view(StarStory.WHITE, aspect).project(StarStory.IMPACT); return Vec(p.x.coerceIn(0.1f, 0.9f), p.y.coerceIn(0.1f, 0.9f), 0f) }
        /** Da luz até o canto mais longe, com folga para a borda ondulada. */
        fun reach(from: Vec, aspect: Float): Float { val x = max(from.x, 1f - from.x) * aspect; val y = max(from.y, 1f - from.y); return sqrt(x * x + y * y) * 1.16f }
    }
}
