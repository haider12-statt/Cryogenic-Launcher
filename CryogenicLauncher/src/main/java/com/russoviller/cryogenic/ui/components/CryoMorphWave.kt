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

package com.russoviller.cryogenic.ui.components

import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.setting.enums.CryoLiquidWave

/** Um dos pontos de onde a onda redonda sai. */
internal class WaveSpot(val center: Offset, val radius: Float, val phase: Float = 0f)

/**
 * A onda que liga e desliga o Liquid Glass, num passo só da GPU (Android 13+): a foto da interface antiga de um lado, a interface
 * nova do outro e os aros de vidro na frente. Antes eram um recorte e quatro traços com mais de cem pontos cada, montados de novo no
 * processador a cada quadro, e era isso que engasgava.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class MorphWave(photo: ImageBitmap) {
    private val shader = RuntimeShader(agslSource(WAVE_SHADER)).apply {
        setInputShader("content", BitmapShader(photo.asAndroidBitmap(), Shader.TileMode.CLAMP, Shader.TileMode.CLAMP))
    }
    private val paint = Paint().apply { shader = this@MorphWave.shader }
    private val spots = FloatArray(12)

    /** [photo] = onde este desenho está na foto; [window] = onde ele está na janela do Launcher; [phase] = o balanço da onda. */
    private fun DrawScope.start(photo: Offset, phase: Float, wobble: Float, fade: Float) {
        shader.setFloatUniform("photo", photo.x, photo.y)
        shader.setFloatUniform("wave", phase, wobble, fade, 64.dp.toPx())
        shader.setFloatUniform("dp", 1.dp.toPx())
        fun put(name: String, c: Color) = shader.setFloatUniform(name, c.red, c.green, c.blue)
        put("ice", CryoGlassColors.Ice)
        put("aurora", CryoGlassColors.Aurora)
    }

    private fun DrawScope.finish() = drawContext.canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)

    /** Ondas redondas que se juntam; com um ponto só, mais duas linhas finas seguem por dentro. */
    fun DrawScope.round(circles: List<WaveSpot>, photo: Offset, phase: Float, wobble: Float, fade: Float) {
        start(photo, phase, wobble, fade)
        spots.fill(0f)
        circles.forEachIndexed { i, spot -> spots[i * 4] = spot.center.x; spots[i * 4 + 1] = spot.center.y; spots[i * 4 + 2] = spot.radius; spots[i * 4 + 3] = spot.phase }
        shader.setFloatUniform("spot", spots)
        shader.setFloatUniform("side", 0f, 0f, 0f, 0f)
        shader.setFloatUniform("line", 0f, if (circles.size == 1) 1f else 0f)
        finish()
    }

    /** Uma frente reta e ondulada atravessando a tela ([full] = a janela inteira). */
    fun DrawScope.straight(style: CryoLiquidWave, front: Float, full: Size, window: Offset, photo: Offset, phase: Float, wobble: Float, fade: Float) {
        start(photo, phase, wobble, fade)
        when (style) {
            CryoLiquidWave.BOTTOM_UP -> shader.setFloatUniform("side", 0f, -1f, full.height - window.y, full.width)
            CryoLiquidWave.LEFT_RIGHT -> shader.setFloatUniform("side", 1f, 0f, window.x, full.height)
            else -> shader.setFloatUniform("side", 0f, 1f, window.y, full.width)
        }
        //o balanço ao longo da frente também começa na janela
        spots.fill(0f)
        spots[0] = if (style == CryoLiquidWave.LEFT_RIGHT) window.y else window.x
        shader.setFloatUniform("spot", spots)
        shader.setFloatUniform("line", front, 1f)
        finish()
    }
}

/**
 * s é a distância até a frente da onda: negativa onde a interface nova já aparece. wave = fase, balanço, quanto a luz ainda tem e a
 * largura da faixa de gelo; spot = centro, raio e fase de cada onda redonda; side = direção da frente reta, onde ela começa e a
 * largura da tela (zero = ondas redondas); line = lugar da frente reta e se tem as linhas de dentro.
 */
internal const val WAVE_SHADER = """
uniform shader content;
uniform float2 photo;
uniform float4 wave;
uniform float dp;
uniform float3 ice;
uniform float3 aurora;
uniform float4 spot[3];
uniform float4 side;
uniform float2 line;

float turn(float a, float phase) {
    return 0.055 * sin(5.0 * a + phase) + 0.035 * sin(8.0 * a - phase * 1.7) + 0.022 * sin(13.0 * a + phase * 0.6);
}

float sway(float x, float phase) {
    return 0.55 * sin(3.0 * x + phase) + 0.3 * sin(7.0 * x - phase * 1.7) + 0.15 * sin(13.0 * x + phase * 0.6);
}

half4 over(half4 under, half4 top) {
    return top + under * (1.0 - top.a);
}

float stroke(float d, float wide) {
    return clamp(wide * 0.5 + 0.5 - abs(d), 0.0, 1.0);
}

half4 main(float2 p) {
    float s = 100000.0;
    float inner = 100000.0;
    float trail = 100000.0;
    float light = 1.0;
    float shown = 1.0;
    if (side.w <= 0.0) {
        shown = 0.0;
        for (int i = 0; i < 3; i++) {
            float4 o = spot[i];
            if (o.z > 0.5) {
                shown = 1.0;
                float2 v = p - o.xy;
                float r = length(v);
                float a = r > 0.001 ? atan(v.y, v.x) : 0.0;
                s = min(s, r - max(o.z * (1.0 + turn(a, wave.x + o.w) * wave.y), 0.0));
                float glow = r < o.z ? r / o.z : max(1.0 - (r - o.z) / wave.w, 0.0);
                light = light * (1.0 - 0.26 * glow);
                if (line.y > 0.5) {
                    inner = r - max(o.z - 9.0 * dp, 0.0) * (1.0 + turn(a, wave.x + 0.8) * wave.y);
                    trail = r - o.z * 0.72 * (1.0 + turn(a, -wave.x) * wave.y * 0.8);
                }
            }
        }
    } else {
        float f = dot(p, side.xy) + side.z;
        float a = (dot(p, abs(side.yx)) + spot[0].x) / side.w * 6.2832;
        s = f - line.x - wave.y * sway(a, wave.x);
        light = 1.0 - 0.26 * clamp(1.0 - (f - line.x) / wave.w, 0.0, 1.0);
        inner = f - line.x + 9.0 * dp - wave.y * sway(a, wave.x + 0.8);
        trail = f - line.x * 0.72 - wave.y * 0.8 * sway(a, -wave.x);
        shown = line.x > -wave.y ? 1.0 : 0.0;
    }
    float old = clamp(s + 0.5, 0.0, 1.0);
    half4 col = half4(0.0);
    if (old > 0.0) {
        col = content.eval(p + photo) * half(old);
        col = over(col, half4(half((1.0 - light) * old)));
    }
    if (shown > 0.0) {
        col = over(col, half4(half3(ice), 1.0) * half((0.22 * wave.z + 0.06) * stroke(s, 26.0 * dp)));
        col = over(col, half4(half((0.75 * wave.z + 0.1) * stroke(s, 3.0 * dp))));
        col = over(col, half4(half3(aurora), 1.0) * half(0.35 * wave.z * stroke(inner, 2.0 * dp)));
        col = over(col, half4(half(0.22 * wave.z * stroke(trail, 1.5 * dp))));
    }
    return col;
}
"""
