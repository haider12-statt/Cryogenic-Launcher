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
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/* Contas da abertura do Liquid Glass. Matrizes em colunas, como o OpenGL. */

internal class Vec(@JvmField val x: Float, @JvmField val y: Float, @JvmField val z: Float) {
    operator fun plus(o: Vec) = Vec(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec) = Vec(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = Vec(x * k, y * k, z * k)
    fun dot(o: Vec) = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec) = Vec(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun len() = sqrt(dot(this))
    fun norm(): Vec { val l = len(); return if (l < 1e-6f) Vec(0f, 1f, 0f) else this * (1f / l) }
}

internal fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
internal fun mix(a: Vec, b: Vec, k: Float) = a + (b - a) * k
internal fun step01(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
/** Entrada e saída bem macias (derivada segunda zero nas pontas). */
internal fun ease5(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * t * (t * (t * 6f - 15f) + 10f) }

/** Curva que passa por todos os pontos, sem quinas: hermite com as inclinações tiradas dos vizinhos e do tempo entre eles. */
internal class Track(private val times: FloatArray, private val values: FloatArray) {
    private val slopes = FloatArray(times.size).also { m ->
        for (i in 1 until times.size - 1) {
            val a = (values[i] - values[i - 1]) / (times[i] - times[i - 1]); val b = (values[i + 1] - values[i]) / (times[i + 1] - times[i])
            //sem passar do ponto quando os dois lados vão para direções opostas
            m[i] = if (a * b <= 0f) 0f else 2f * a * b / (a + b)
        }
    }
    fun at(t: Float): Float {
        if (t <= times[0]) return values[0]
        if (t >= times.last()) return values.last()
        var i = 0
        while (t > times[i + 1]) i++
        val h = times[i + 1] - times[i]; val u = (t - times[i]) / h; val u2 = u * u; val u3 = u2 * u
        return (2 * u3 - 3 * u2 + 1) * values[i] + (u3 - 2 * u2 + u) * h * slopes[i] + (-2 * u3 + 3 * u2) * values[i + 1] + (u3 - u2) * h * slopes[i + 1]
    }
}

/** Uma [Track] para cada eixo: pares de tempo e ponto. */
internal class Path3(vararg keys: Pair<Float, Vec>) {
    private val t = FloatArray(keys.size) { keys[it].first }
    private val x = Track(t, FloatArray(keys.size) { keys[it].second.x }); private val y = Track(t, FloatArray(keys.size) { keys[it].second.y }); private val z = Track(t, FloatArray(keys.size) { keys[it].second.z })
    fun at(s: Float) = Vec(x.at(s), y.at(s), z.at(s))
}

internal fun keys(vararg p: Pair<Float, Float>) = Track(FloatArray(p.size) { p[it].first }, FloatArray(p.size) { p[it].second })

/** Mola amortecida que não explode com quadros demorados. [damp] 1 = chega sem passar do ponto; menos que isso balança. */
internal class Spring(var x: Float = 0f, private val pace: Float, private val damp: Float = 1f) {
    var v = 0f
    fun to(target: Float, dt: Float): Float {
        val f = 1f + 2f * dt * damp * pace; val k = dt * pace * pace; val inv = 1f / (f + dt * k)
        val nx = (f * x + dt * v + dt * k * target) * inv
        v = (v + k * (target - x)) * inv; x = nx
        return x
    }
}

// ------------------------------------------------------------------ matrizes

internal fun multiply(a: FloatArray, b: FloatArray, out: FloatArray = FloatArray(16)): FloatArray {
    for (c in 0..3) for (r in 0..3) out[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3]
    return out
}

internal fun perspective(fovY: Float, aspect: Float, near: Float, far: Float): FloatArray {
    val f = 1f / tan(fovY * 0.0087266463f)
    return floatArrayOf(f / aspect, 0f, 0f, 0f, 0f, f, 0f, 0f, 0f, 0f, (far + near) / (near - far), -1f, 0f, 0f, 2f * far * near / (near - far), 0f)
}

internal fun orthographic(half: Float, near: Float, far: Float) =
    floatArrayOf(1f / half, 0f, 0f, 0f, 0f, 1f / half, 0f, 0f, 0f, 0f, -2f / (far - near), 0f, 0f, 0f, -(far + near) / (far - near), 1f)

/** Câmera em [eye] olhando para [at]; [roll] inclina o quadro (radianos). */
internal class View(val eye: Vec, at: Vec, val fov: Float, roll: Float = 0f, val aspect: Float, val near: Float = 0.08f, val far: Float = 900f) {
    val front = (at - eye).norm()
    val right: Vec
    val up: Vec
    init {
        val r = front.cross(if (abs(front.y) > 0.999f) Vec(0f, 0f, -1f) else Vec(0f, 1f, 0f)).norm(); val u = r.cross(front); val c = cos(roll); val s = sin(roll)
        right = r * c + u * s; up = u * c - r * s
    }
    val view = floatArrayOf(right.x, up.x, -front.x, 0f, right.y, up.y, -front.y, 0f, right.z, up.z, -front.z, 0f, -right.dot(eye), -up.dot(eye), front.dot(eye), 1f)
    val proj = perspective(fov, aspect, near, far)
    val matrix = multiply(proj, view)

    /** O mesmo quadro visto por baixo da água (y vira -y): é o que a superfície reflete. */
    val mirrored: FloatArray get() = multiply(matrix, floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f))

    /** x e y de 0 a 1 (y para cima) e a distância à frente da câmera. */
    fun project(p: Vec): Vec {
        val m = matrix; val w = m[3] * p.x + m[7] * p.y + m[11] * p.z + m[15]; val k = 1f / (if (abs(w) < 1e-5f) 1e-5f else w)
        return Vec((m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12]) * k * 0.5f + 0.5f, (m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13]) * k * 0.5f + 0.5f, w)
    }
}

internal fun lookFrom(eye: Vec, at: Vec): FloatArray = View(eye, at, 45f, 0f, 1f).view

// ------------------------------------------------------------------ ruído

internal fun hash(x: Int, y: Int, seed: Int = 0): Float {
    var h = x * 374761393 + y * 668265263 + seed * 1274126177
    h = (h xor (h ushr 13)) * 1274126177
    return ((h xor (h ushr 16)) and 0xFFFFFF) / 16777215f
}

/** Ruído liso de 0 a 1. [wrap] > 0 repete a cada tantos passos. */
internal fun noise(x: Float, y: Float, seed: Int = 0, wrap: Int = 0): Float {
    val ix = floor(x).toInt(); val iy = floor(y).toInt(); val fx = x - ix; val fy = y - iy
    val u = fx * fx * fx * (fx * (fx * 6f - 15f) + 10f); val v = fy * fy * fy * (fy * (fy * 6f - 15f) + 10f)
    fun h(a: Int, b: Int) = if (wrap > 0) hash(Math.floorMod(a, wrap), Math.floorMod(b, wrap), seed) else hash(a, b, seed)
    return mix(mix(h(ix, iy), h(ix + 1, iy), u), mix(h(ix, iy + 1), h(ix + 1, iy + 1), u), v)
}

internal fun fbm(x: Float, y: Float, octaves: Int, seed: Int = 0, wrap: Int = 0): Float {
    var sum = 0f; var amp = 0.5f; var f = 1f; var w = wrap
    for (i in 0 until octaves) { sum += amp * noise(x * f, y * f, seed + i * 17, w); amp *= 0.5f; f *= 2f; w *= 2 }
    return sum / (1f - 2f * amp * 0.5f).coerceAtLeast(0.5f)
}
