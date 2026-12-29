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

/* Os programas da GPU da abertura do Liquid Glass (OpenGL ES 3.0). As cores são luz linear, sem teto: só o último passo leva para a tela. */
internal object StarShaders {
    private const val HEAD = """#version 300 es
precision highp float;
precision highp int;
precision highp sampler2D;
precision highp sampler2DArray;
precision highp sampler2DShadow;
"""

    private const val NOISE = """
float h11(float p) { p = fract(p * 0.1031); p *= p + 33.33; p *= p + p; return fract(p); }
float h21(vec2 p) { vec3 q = fract(vec3(p.xyx) * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
vec3 h13(float p) { vec3 q = fract(vec3(p) * vec3(0.1031, 0.1030, 0.0973)); q += dot(q, q.yzx + 33.33); return fract((q.xxy + q.yzz) * q.zyx); }
float vnoise(vec2 p) {
    vec2 i = floor(p); vec2 f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(h21(i), h21(i + vec2(1.0, 0.0)), f.x), mix(h21(i + vec2(0.0, 1.0)), h21(i + vec2(1.0, 1.0)), f.x), f.y);
}
"""

    /** O céu visto de uma direção, e a névoa que apaga o que está longe. */
    private const val SKY = """
uniform sampler2D uSky;
vec3 skyAt(vec3 d) {
    float lon = atan(d.x, -d.z) * 0.15915494 + 0.5;
    float el = asin(clamp(d.y, -1.0, 1.0)) * 0.63661977;
    return textureLod(uSky, vec2(lon, clamp(el, 0.002, 0.998)), 0.0).rgb;
}
"""

    /** A luz da noite: céu, lua, a estrela (com sombra) e as lanternas. */
    private const val LIGHT = """
uniform vec3 uEye;
uniform vec3 uStar;
uniform vec3 uStarLight;
uniform vec4 uLamps[3];
uniform sampler2DShadow uShadow;
uniform mat4 uShadowMatrix;
uniform float uShadowOn;
uniform float uTime;
const vec3 MOON = vec3(-0.5164, 0.5595, -0.6484);
const vec3 MOONLIGHT = vec3(0.105, 0.150, 0.270);
float starShade(vec3 p, vec3 n) {
    if (uShadowOn < 0.5) return 1.0;
    vec4 s = uShadowMatrix * vec4(p + n * 0.035, 1.0);
    vec3 q = s.xyz * 0.5 + 0.5;
    if (q.x < 0.01 || q.y < 0.01 || q.x > 0.99 || q.y > 0.99 || q.z > 1.0) return 1.0;
    float e = 1.0 / float(textureSize(uShadow, 0).x);
    q.z -= 0.0012;
    float a = texture(uShadow, vec3(q.xy + vec2(-0.9, -0.4) * e, q.z)) + texture(uShadow, vec3(q.xy + vec2(0.4, -0.9) * e, q.z))
            + texture(uShadow, vec3(q.xy + vec2(0.9, 0.4) * e, q.z)) + texture(uShadow, vec3(q.xy + vec2(-0.4, 0.9) * e, q.z));
    return a * 0.25;
}
vec3 starFalloff(vec3 p) { vec3 d = uStar - p; return uStarLight / (1.0 + dot(d, d) * 0.00006); }
vec3 night(vec3 p, vec3 n, float ao, float wrap) {
    vec3 sky = mix(vec3(0.010, 0.016, 0.030), vec3(0.034, 0.050, 0.110), n.y * 0.5 + 0.5) * ao;
    vec3 moon = MOONLIGHT * max(dot(n, MOON), 0.0) * (0.35 + 0.65 * ao);
    vec3 l = normalize(uStar - p);
    float k = max((dot(n, l) + wrap) / (1.0 + wrap), 0.0);
    vec3 star = starFalloff(p) * (k * mix(starShade(p, n), 1.0, 0.10) + 0.055 * ao);
    vec3 lamp = vec3(0.0);
    for (int i = 0; i < 3; i++) {
        vec3 v = uLamps[i].xyz - p; float d2 = dot(v, v);
        lamp += vec3(1.0, 0.50, 0.17) * uLamps[i].w * max(dot(n, v) / sqrt(d2 + 0.01) * 0.75 + 0.25, 0.0) / (0.35 + d2);
    }
    return sky + moon + star + lamp * ao;
}
vec3 haze(vec3 c, vec3 p, vec3 far) {
    vec3 v = p - uEye; float d = length(v); float f = 1.0 - exp(-max(d - 26.0, 0.0) * 0.0062);
    vec3 s = normalize(uStar - uEye); float to = max(dot(v / max(d, 0.001), s), 0.0);
    return mix(c, far + uStarLight * vec3(0.42, 0.40, 0.72) * pow(to, 24.0) * 0.026, f);
}
"""

    const val FULL = HEAD + """
out vec2 vUv;
void main() { vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2)); vUv = p; gl_Position = vec4(p * 2.0 - 1.0, 1.0, 1.0); }
"""

    /** Pintado uma vez só: a Via Láctea e as nuvens de gás, numa faixa que dá a volta no céu. */
    const val SKY_BAKE = HEAD + NOISE + """
in vec2 vUv;
out vec4 oColor;
float n3(vec3 p) {
    vec3 i = floor(p); vec3 f = fract(p); f = f * f * (3.0 - 2.0 * f); float z = i.z * 57.31;
    float a = mix(mix(h21(i.xy + z), h21(i.xy + vec2(1.0, 0.0) + z), f.x), mix(h21(i.xy + vec2(0.0, 1.0) + z), h21(i.xy + vec2(1.0, 1.0) + z), f.x), f.y);
    float y = z + 57.31; float b = mix(mix(h21(i.xy + y), h21(i.xy + vec2(1.0, 0.0) + y), f.x), mix(h21(i.xy + vec2(0.0, 1.0) + y), h21(i.xy + vec2(1.0, 1.0) + y), f.x), f.y);
    return mix(a, b, f.z);
}
const mat3 TURN = mat3(0.00, 0.80, 0.60, -0.80, 0.36, -0.48, -0.60, -0.48, 0.64);
float cloud(vec3 p) { float s = 0.0; float a = 0.5; p = TURN * p; for (int i = 0; i < 6; i++) { s += a * n3(p); p = TURN * p * 2.03 + 11.7; a *= 0.5; } return s; }
void main() {
    float lon = (vUv.x - 0.5) * 6.2831853; float el = vUv.y * 1.5707963;
    vec3 d = vec3(sin(lon) * cos(el), sin(el), -cos(lon) * cos(el));
    float low = pow(1.0 - d.y, 5.0);
    vec3 c = mix(vec3(0.0035, 0.0065, 0.0235), vec3(0.0150, 0.0330, 0.0950), low);
    float ahead = max(dot(normalize(vec3(d.x, 0.0, d.z)), normalize(vec3(0.22, 0.0, -1.0))), 0.0);
    c += vec3(0.060, 0.030, 0.130) * pow(1.0 - d.y, 9.0) * pow(ahead, 3.0) + vec3(0.004, 0.030, 0.040) * pow(1.0 - d.y, 16.0);
    vec3 axis = normalize(vec3(0.72, 0.42, 0.55)); float off = dot(d, axis);
    float warp = cloud(d * 2.6 + 4.0) - 0.5; float band = exp(-pow((off + warp * 0.34) / 0.21, 2.0));
    float dust = smoothstep(0.42, 0.66, cloud(d * 5.2 + vec3(warp * 1.6))); float veil = cloud(d * 9.0 + 2.0);
    vec3 milk = mix(vec3(0.060, 0.085, 0.200), vec3(0.190, 0.120, 0.260), smoothstep(-0.12, 0.12, off + warp * 0.2));
    c += milk * band * (0.35 + 1.1 * veil * veil) * (1.0 - 0.80 * dust * exp(-pow((off + warp * 0.3) / 0.10, 2.0)));
    float gas = smoothstep(0.50, 0.80, cloud(d * 3.1 + vec3(9.0, 1.0, 4.0))); float gas2 = smoothstep(0.52, 0.82, cloud(d * 2.4 + vec3(2.0, 7.0, 1.0)));
    c += vec3(0.010, 0.080, 0.115) * gas * (0.4 + veil) + vec3(0.070, 0.022, 0.120) * gas2 * (0.4 + veil);
    oColor = vec4(c, 1.0);
}
"""

    /** O céu inteiro atrás de tudo, com a lua quadrada do Minecraft. uFlip = -1 para o que a água reflete. */
    const val SKY_DRAW = HEAD + NOISE + SKY + """
in vec2 vUv;
out vec4 oColor;
uniform vec3 uFront; uniform vec3 uSide; uniform vec3 uTop;
uniform float uFlip; uniform vec3 uStarDir; uniform vec3 uStarLight;
const vec3 MOON = vec3(-0.5164, 0.5595, -0.6484);
void main() {
    vec2 q = vUv * 2.0 - 1.0; vec3 d = normalize(uFront + uSide * q.x + uTop * q.y); d.y *= uFlip;
    vec3 c = skyAt(vec3(d.x, max(d.y, 0.0), d.z));
    vec3 mx = normalize(cross(vec3(0.0, 1.0, 0.0), MOON)); vec3 my = cross(MOON, mx); float f = dot(d, MOON);
    if (f > 0.0) {
        vec2 m = vec2(dot(d, mx), dot(d, my)) / f / 0.060; float edge = max(abs(m.x), abs(m.y));
        vec2 px = floor((m * 0.5 + 0.5) * 8.0); float crater = step(0.74, h21(px + 3.0)) * 0.34 + step(0.55, h21(px * 1.7 + 9.0)) * 0.14;
        float face = 1.0 - smoothstep(0.985, 1.015, edge);
        c = mix(c, vec3(0.92, 0.98, 1.12) * 1.5 * (1.0 - crater), face);
        c += vec3(0.16, 0.22, 0.42) * (0.36 / (1.0 + 7.0 * dot(m, m))) * (1.0 - face) + vec3(0.02, 0.03, 0.06) * exp(-length(m) * 0.16);
    }
    float to = max(dot(d, uStarDir), 0.0);
    c += uStarLight * (vec3(0.30, 0.34, 0.75) * pow(to, 40.0) * 0.030 + vec3(0.34, 0.20, 0.62) * pow(to, 7.0) * 0.0065);
    oColor = vec4(c, 1.0);
}
"""

    const val STARS_VERT = HEAD + """
layout(location = 0) in vec4 aDir;
layout(location = 1) in vec4 aLook;
uniform mat4 uMatrix; uniform float uTime; uniform float uScale; uniform float uFlip;
out vec3 vColor; out float vBig;
void main() {
    vec4 p = uMatrix * vec4(aDir.xyz, 0.0); gl_Position = vec4(p.xy, p.w * 0.99999, p.w);
    float tw = 0.72 + 0.28 * sin(uTime * (1.5 + aLook.w * 4.0) + aLook.w * 60.0); vBig = aLook.z;
    vColor = mix(vec3(0.62, 0.78, 1.0), vec3(1.0, 0.86, 0.72), aLook.y) * aDir.w * tw * smoothstep(-0.01, 0.10, aDir.y);
    gl_PointSize = (1.6 + aLook.z * 7.0) * uScale;
}
"""
    const val STARS_FRAG = HEAD + """
in vec3 vColor; in float vBig;
out vec4 oColor;
void main() {
    vec2 p = abs(gl_PointCoord * 2.0 - 1.0); float d = dot(p, p);
    float dotted = exp(-d * mix(2.2, 26.0, clamp(vBig * 1.6, 0.0, 1.0))); float cross4 = vBig * (exp(-p.x * 22.0) * exp(-p.y * 3.4) + exp(-p.y * 22.0) * exp(-p.x * 3.4)) * 0.6;
    oColor = vec4(vColor * (dotted + cross4) * (1.0 - smoothstep(0.72, 1.0, max(p.x, p.y))), 0.0);
}
"""

    /** A aurora: cortinas compridas, com os raios correndo por elas. */
    const val AURORA_VERT = HEAD + """
uniform mat4 uMatrix; uniform float uTime; uniform float uIndex;
out vec2 vUv;
void main() {
    float u = float(gl_VertexID >> 1) / 119.0; float v = float(gl_VertexID & 1); float i = uIndex;
    float a = mix(-1.25, 1.05, u) + i * 0.16; float far = 560.0 + i * 90.0 + 70.0 * sin(u * 9.0 + i * 2.1 + uTime * 0.10) + 34.0 * sin(u * 23.0 - uTime * 0.17 + i);
    vec3 p = vec3(sin(a) * far, 105.0 + i * 38.0 + 26.0 * sin(u * 7.0 + uTime * 0.13 + i * 1.7) + v * (205.0 + 50.0 * sin(u * 5.0 + i * 3.0)), -cos(a) * far);
    vUv = vec2(u, v); vec4 q = uMatrix * vec4(p, 1.0); gl_Position = vec4(q.xy, q.w * 0.99995, q.w);
}
"""
    const val AURORA_FRAG = HEAD + NOISE + """
in vec2 vUv;
out vec4 oColor;
uniform float uTime; uniform float uIndex; uniform float uPower;
void main() {
    float u = vUv.x * 46.0 + uIndex * 13.0; float v = vUv.y;
    float rays = vnoise(vec2(u * 1.9 + sin(uTime * 0.3), uTime * 0.35)) * 0.6 + vnoise(vec2(u * 5.7, uTime * 0.6 + 4.0)) * 0.4;
    float fold = smoothstep(0.24, 0.78, vnoise(vec2(u * 0.26 - uTime * 0.05, 3.0 + uIndex)));
    float body = smoothstep(0.0, 0.07, v) * exp(-v * (3.0 - 1.3 * rays)) * (1.0 - smoothstep(0.75, 1.0, v));
    vec3 c = mix(vec3(0.04, 0.95, 0.72), vec3(0.22, 0.36, 1.0), smoothstep(0.02, 0.34, v)); c = mix(c, vec3(0.62, 0.18, 0.95), smoothstep(0.24, 0.75, v));
    float ends = smoothstep(0.0, 0.12, vUv.x) * smoothstep(1.0, 0.88, vUv.x);
    oColor = vec4(c * body * fold * (0.25 + rays * rays * 1.5) * ends * uPower * 0.26, 0.0);
}
"""

    const val CLOUD_VERT = HEAD + """
layout(location = 0) in vec4 aPos;
uniform mat4 uMatrix; uniform float uTime;
out vec3 vPos; flat out int vSide;
void main() { vPos = aPos.xyz + vec3(uTime * 0.6, 0.0, 0.0); vSide = int(aPos.w + 0.5); gl_Position = uMatrix * vec4(vPos, 1.0); }
"""
    /** Nuvens de bloco: a lua por cima e a estrela acendendo elas por dentro quando passa. */
    const val CLOUD_FRAG = HEAD + SKY + """
in vec3 vPos; flat in int vSide;
out vec4 oColor;
uniform vec3 uEye; uniform vec3 uStar; uniform vec3 uStarLight;
void main() {
    vec3 n = vSide == 0 ? vec3(1.0, 0.0, 0.0) : vSide == 1 ? vec3(-1.0, 0.0, 0.0) : vSide == 2 ? vec3(0.0, 1.0, 0.0) : vSide == 3 ? vec3(0.0, -1.0, 0.0) : vSide == 4 ? vec3(0.0, 0.0, 1.0) : vec3(0.0, 0.0, -1.0);
    float up = n.y * 0.5 + 0.5; vec3 c = mix(vec3(0.018, 0.028, 0.066), vec3(0.085, 0.120, 0.235), up);
    c += vec3(0.05, 0.07, 0.13) * max(dot(n, vec3(-0.5164, 0.5595, -0.6484)), 0.0);
    vec3 s = uStar - vPos; float d2 = dot(s, s); float face = max(dot(n, s) / sqrt(d2 + 1.0), 0.0);
    c += uStarLight * vec3(0.80, 0.78, 1.0) * (0.30 + 0.70 * face) / (1.0 + d2 * 0.0011) * 0.42;
    vec3 v = vPos - uEye; float d = length(v); vec3 dir = v / d; float f = 1.0 - exp(-d * 0.0040);
    oColor = vec4(mix(c, skyAt(vec3(dir.x, max(dir.y, 0.03), dir.z)), clamp(f, 0.0, 0.97)), 1.0);
}
"""

    const val WORLD_VERT = HEAD + """
layout(location = 0) in vec3 aPos;
layout(location = 1) in uvec4 aTile;
layout(location = 2) in vec4 aShade;
uniform mat4 uMatrix; uniform float uClock; uniform float uWind;
out vec3 vPos; out vec2 vUv; out float vAo; flat out int vTile; flat out int vSide;
void main() {
    vec3 p = aPos; float b = aShade.y * (0.6 + uWind);
    p.x += b * 0.16 * sin(uClock * 1.7 + p.x * 0.7 + p.z * 0.9); p.z += b * 0.12 * sin(uClock * 1.4 + p.z * 0.8 + p.y);
    vPos = p; vUv = vec2(aTile.yz) / 16.0; vAo = aShade.x; vTile = int(aTile.x); vSide = int(aTile.w); gl_Position = uMatrix * vec4(p, 1.0);
}
"""
    private const val NORMALS = """
vec3 sideOf(int s) { return s == 0 ? vec3(1.0, 0.0, 0.0) : s == 1 ? vec3(-1.0, 0.0, 0.0) : s == 2 ? vec3(0.0, 1.0, 0.0) : s == 3 ? vec3(0.0, -1.0, 0.0) : s == 4 ? vec3(0.0, 0.0, 1.0) : vec3(0.0, 0.0, -1.0); }
"""
    /** uFlip = -1: desenhando o reflexo, então o que está dentro da água não entra. */
    const val WORLD_FRAG = HEAD + NOISE + SKY + LIGHT + NORMALS + """
in vec3 vPos; in vec2 vUv; in float vAo; flat in int vTile; flat in int vSide;
out vec4 oColor;
uniform sampler2DArray uTiles; uniform float uFlip; uniform sampler2D uWaves;
void main() {
    if (uFlip < 0.0 && vPos.y < -0.02) discard;
    vec4 t = texture(uTiles, vec3(vUv, float(vTile)));
    if (t.a < 0.42) discard;
    vec3 n = sideOf(vSide); vec3 a = t.rgb * t.rgb; bool leaf = vTile == 8 || vTile == 11 || vTile == 14 || vTile == 15;
    if (vTile == 13) {
        //o vidro brilha sozinho; o ferro só pega a luz dele e a da noite
        float glow = smoothstep(0.10, 0.42, t.r - t.b); vec3 iron = a * (night(vPos, n, 1.0, 0.2) * 0.75 + vec3(0.42, 0.23, 0.09));
        oColor = vec4(mix(iron, a * vec3(5.6, 3.3, 1.5) * (0.45 + 1.6 * dot(a, vec3(0.5))), glow), 1.0); return;
    }
    float wet = vTile == 3 || vTile == 4 ? 1.0 - smoothstep(0.05, 0.85, vPos.y) : 0.0;
    a *= 1.0 - 0.42 * wet;
    vec3 lit = night(vPos, n, vAo * vAo, leaf ? 0.55 : 0.0);
    if (leaf) { vec3 l = normalize(uStar - vPos); lit += starFalloff(vPos) * 0.12 * max(dot(normalize(vPos - uEye), l), 0.0); }
    vec3 c = a * lit;
    if (vPos.y < 0.0) {
        //a luz da estrela dançando no fundo raso
        vec2 w = vPos.xz * 0.24; float k = min(texture(uWaves, w + uTime * 0.021).a, texture(uWaves, w * 1.31 - uTime * 0.017 + 0.4).a);
        c += a * starFalloff(vPos) * smoothstep(0.44, 0.60, k) * max(n.y, 0.0) * 0.55 * exp(vPos.y * 0.55);
    }
    vec3 v = normalize(vPos - uEye);
    if (wet > 0.0) { vec3 h = normalize(normalize(uStar - vPos) - v); c += starFalloff(vPos) * wet * pow(max(dot(n, h), 0.0), 60.0) * 0.55 * starShade(vPos, n); }
    oColor = vec4(haze(c, vPos, skyAt(normalize(vec3(v.x, 0.03, v.z)))), 1.0);
}
"""

    const val SHADOW_VERT = HEAD + """
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec4 aA;
layout(location = 2) in vec4 aB;
uniform mat4 uMatrix; uniform float uPlayer;
out vec2 vUv; flat out int vTile;
void main() { vUv = uPlayer > 0.5 ? aB.xy : aA.yz / 16.0; vTile = uPlayer > 0.5 ? -1 : int(aA.x + 0.5); gl_Position = uMatrix * vec4(aPos, 1.0); }
"""
    const val SHADOW_FRAG = HEAD + """
in vec2 vUv; flat in int vTile;
uniform sampler2DArray uTiles; uniform sampler2D uSkin;
void main() { float a = vTile < 0 ? texture(uSkin, vUv).a : texture(uTiles, vec3(vUv, float(vTile))).a; if (a < 0.42) discard; }
"""

    const val PLAYER_VERT = HEAD + """
layout(location = 0) in vec3 aPos;
layout(location = 1) in vec3 aNormal;
layout(location = 2) in vec3 aLook;
uniform mat4 uMatrix;
out vec3 vPos; out vec3 vNormal; out vec2 vUv; out float vCape;
void main() { vPos = aPos; vNormal = aNormal; vUv = aLook.xy; vCape = aLook.z; gl_Position = uMatrix * vec4(aPos, 1.0); }
"""
    /** O personagem, com o contorno de luz que separa ele da noite. */
    const val PLAYER_FRAG = HEAD + SKY + LIGHT + """
in vec3 vPos; in vec3 vNormal; in vec2 vUv; in float vCape;
out vec4 oColor;
uniform sampler2D uSkin; uniform sampler2D uCape; uniform float uFlip;
void main() {
    if (uFlip < 0.0 && vPos.y < -0.02) discard;
    vec4 t = vCape > 0.5 ? texture(uCape, vUv) : texture(uSkin, vUv);
    if (t.a < 0.42) discard;
    vec3 v = normalize(vPos - uEye); vec3 n = normalize(vNormal); if (!gl_FrontFacing) n = -n;
    vec3 a = t.rgb * t.rgb; vec3 l = normalize(uStar - vPos);
    vec3 fall = starFalloff(vPos); float shade = starShade(vPos, n);
    float low = smoothstep(-0.3, 0.9, vPos.y);
    vec3 c = a * night(vPos, n, 0.45 + 0.55 * low, 0.22) * 1.10;
    //a luz da água e do céu entra por baixo
    c += a * vec3(0.012, 0.030, 0.050) * max(-n.y * 0.5 + 0.5, 0.0) + a * fall * 0.060 * max(-n.y, 0.0);
    float rim = pow(1.0 - abs(dot(n, v)), 2.6); float back = pow(max(dot(v, l), 0.0), 1.5);
    c += (vec3(0.42, 0.55, 1.0) * 0.016 + fall * vec3(0.72, 0.70, 1.0) * (0.14 * shade * max(dot(n, l) + 0.35, 0.0) + 0.20 * back)) * rim * (0.35 + a);
    c += fall * back * max(dot(n, l) + 0.25, 0.0) * 0.16 * (0.25 + a);
    vec3 h = normalize(l - v); c += fall * pow(max(dot(n, h), 0.0), 26.0) * 0.050 * shade;
    float wet = 1.0 - smoothstep(0.0, 0.10, vPos.y); c *= 1.0 - 0.38 * wet;
    oColor = vec4(c, 1.0);
}
"""

    const val COPY = HEAD + """
in vec2 vUv; out vec4 oColor; uniform sampler2D uImage; uniform sampler2D uDepth;
void main() { oColor = texture(uImage, vUv); gl_FragDepth = texture(uDepth, vUv).r; }
"""

    const val WATER_VERT = HEAD + """
layout(location = 0) in vec2 aPos;
uniform mat4 uMatrix; uniform vec3 uCenter;
out vec3 vPos;
void main() { vPos = vec3(aPos.x + uCenter.x, 0.0, aPos.y + uCenter.z); gl_Position = uMatrix * vec4(vPos, 1.0); }
"""
    /**
     * A água: ondas de várias escalas, as ondinhas dos passos e o anel do impacto dobram o reflexo do céu e do mundo; de perto dá para
     * ver o fundo de blocos, que some no azul conforme afunda. A textura da água do Minecraft fica por cima, bem de leve.
     */
    const val WATER_FRAG = HEAD + NOISE + SKY + LIGHT + """
in vec3 vPos;
out vec4 oColor;
uniform sampler2D uWaves; uniform sampler2D uMirror; uniform sampler2D uScene; uniform sampler2D uDepth; uniform sampler2DArray uTiles;
uniform vec4 uRipples[10]; uniform vec4 uImpact; uniform vec2 uLens; uniform vec2 uPixel; uniform float uFoam; uniform vec4 uSubject;
float far(float d) { return uLens.x * uLens.y / (uLens.y - d * (uLens.y - uLens.x)); }
void main() {
    vec2 uv = gl_FragCoord.xy * uPixel; vec3 view = vPos - uEye; float dist = length(view); vec3 v = view / dist;
    float raw = texture(uDepth, uv).r; float here = gl_FragCoord.z;
    if (raw < here) discard;
    vec2 p = vPos.xz; float t = uTime;
    //ondas: as grandes mandam ao longe, as pequenas de perto
    vec2 s = (texture(uWaves, p * 0.0121 + vec2(0.0043, 0.0061) * t).xy * 2.0 - 1.0) * 1.05 + (texture(uWaves, p * 0.0370 - vec2(0.0100, 0.0070) * t).xy * 2.0 - 1.0) * 0.80;
    s += (texture(uWaves, p * 0.113 + vec2(-0.021, 0.026) * t).xy * 2.0 - 1.0) * 0.62 + (texture(uWaves, p * 0.331 + vec2(0.047, 0.031) * t).xy * 2.0 - 1.0) * 0.40 * exp(-dist * 0.035);
    float calm = 0.050 + 0.050 * smoothstep(6.0, 60.0, dist);
    s *= calm; float foam = 0.0;
    for (int i = 0; i < 10; i++) {
        vec4 r = uRipples[i]; if (r.w <= 0.0) continue;
        vec2 d = p - r.xy; float l = length(d) + 0.0001; float age = r.z; float front = 0.16 + age * 0.78; float x = l - front;
        float env = exp(-x * x * (x > 0.0 ? 90.0 : 9.0)) * r.w * exp(-age * 1.05) / (1.0 + l * 1.3);
        s += d / l * sin(x * 26.0) * env * 0.60;
    }
    if (uImpact.z > 0.0) {
        vec2 d = p - uImpact.xy; float l = length(d) + 0.001; float front = uImpact.z * 118.0; float x = (l - front) / 9.0; float w = exp(-x * x) * uImpact.w;
        s += d / l * (sin(x * 3.2) * w * 0.75 + sin((l - front) * 0.55) * exp(-abs(l - front) * 0.030) * step(l, front) * 0.20 * uImpact.w); foam += smoothstep(0.35, 1.0, w) * 0.9;
    }
    vec3 n = normalize(vec3(-s.x, 1.0, -s.y));
    float facing = max(dot(n, -v), 0.02); float fresnel = 0.022 + 0.978 * pow(1.0 - facing, 5.0); fresnel = min(fresnel * (1.0 - 0.18 * smoothstep(20.0, 200.0, dist)), 1.0);
    //reflexo, esticado para baixo como numa superfície mexida
    vec2 bend = vec2(s.x, s.y * 0.55 + abs(s.y) * 0.30) * (0.55 + 0.75 * smoothstep(1.0, 40.0, dist));
    vec3 mirror = vec3(0.0); float jitter = h21(gl_FragCoord.xy + fract(t) * 61.0) - 0.5; float reach = 0.004 + 0.030 * smoothstep(3.0, 70.0, dist);
    for (int i = 0; i < 5; i++) { float k = (float(i) - 2.0 + jitter) * 0.5; mirror += min(textureLod(uMirror, clamp(uv + bend + vec2(k * s.x * 0.25, k * reach), 0.002, 0.998), 0.0).rgb, vec3(9.0)); }
    mirror *= 0.2;
    //o que está dentro da água, visto torto por ela
    float thick = far(raw) - far(here); vec2 at = uv + s * 0.42 * clamp(thick * 0.8, 0.0, 1.0) / (1.0 + dist * 0.10);
    float raw2 = texture(uDepth, at).r; if (raw2 < here) { at = uv; raw2 = raw; }
    float depth = (far(raw2) - far(here)) * dist / max(far(here), 0.001); vec3 under = texture(uScene, at).rgb;
    vec3 gone = exp(-depth * vec3(0.95, 0.32, 0.20)); vec3 fall = starFalloff(vPos);
    vec3 body = vec3(0.0016, 0.0105, 0.0190) + fall * vec3(0.0040, 0.0210, 0.0330) + vec3(0.07, 0.032, 0.012) * uFoam * 0.0;
    vec3 c = mix(under * gone + body * (1.0 - gone.b), mirror, fresnel);
    //a trilha de luz da estrela e da lua: muitos brilhinhos de onda
    vec2 fine = s * 1.9 + (texture(uWaves, p * 0.61 + vec2(0.06, -0.05) * t).xy * 2.0 - 1.0) * 0.10 * exp(-dist * 0.012); vec3 g = normalize(vec3(-fine.x, 1.0, -fine.y));
    vec3 l = normalize(uStar - vPos); vec3 h = normalize(l - v); float shine = pow(max(dot(g, h), 0.0), mix(900.0, 260.0, smoothstep(4.0, 90.0, dist)));
    c += fall * shine * 5.5 * smoothstep(-0.02, 0.10, l.y); vec3 hm = normalize(MOON - v); c += MOONLIGHT * pow(max(dot(g, hm), 0.0), 420.0) * 7.0;
    for (int i = 0; i < 3; i++) { vec3 q = uLamps[i].xyz - vPos; float d2 = dot(q, q); c += vec3(1.0, 0.50, 0.17) * uLamps[i].w * pow(max(dot(g, normalize(normalize(q) - v)), 0.0), 220.0) * 2.4 / (1.0 + d2 * 0.05); }
    //luz passando por dentro da crista
    float crest = clamp(texture(uWaves, p * 0.0370 - vec2(0.0100, 0.0070) * t).z * 1.6 - 0.62, 0.0, 1.0); c += fall * vec3(0.008, 0.050, 0.062) * crest * pow(max(dot(v, l), 0.0), 3.0);
    //o desenho da água do Minecraft, só de perto
    vec4 mc = texture(uTiles, vec3(fract(p + s * 0.6), 16.0 + floor(mod(t * 9.0, 8.0)))); float near = exp(-dist * 0.16);
    c *= 1.0 + (mc.r - 0.62) * 0.55 * near * (1.0 - fresnel);
    //espuma na beira dos blocos e em volta das pernas
    float edge = 1.0 - smoothstep(0.0, 0.16 + 0.10 * vnoise(p * 3.0 + t * 0.4), depth); float grain = smoothstep(0.35, 0.75, vnoise(p * 9.0 + s * 8.0 - t * 0.3));
    vec2 q0 = p - uSubject.xy; vec2 q1 = p - uSubject.zw; float legs = min(length(q0), length(q1)); float ring = exp(-pow((legs - 0.155 - 0.010 * sin(t * 3.0 + p.x * 20.0)) * 34.0, 2.0));
    foam += edge * grain * 0.55 + ring * 0.60;
    vec3 fl = night(vPos, vec3(0.0, 1.0, 0.0), 1.0, 0.4); c = mix(c, vec3(0.80, 0.90, 1.0) * (fl + fall * 0.10), clamp(foam, 0.0, 1.0) * 0.62);
    vec3 sky = skyAt(normalize(vec3(v.x, 0.015, v.z))); oColor = vec4(mix(c, sky, 1.0 - exp(-max(dist - 90.0, 0.0) * 0.0042)), 1.0);
}
"""

    // ---------------------------------------------------------------- a estrela

    /** O rastro: uma fita virada para a câmera por onde a estrela passou, feita de fios de cor que se juntam nela. */
    const val TRAIL_VERT = HEAD + """
uniform mat4 uMatrix; uniform vec3 uEye; uniform vec3 uPath[48]; uniform float uWide;
out vec2 vUv; out vec3 vPos;
void main() {
    int i = gl_VertexID >> 1; float side = float(gl_VertexID & 1) * 2.0 - 1.0; float u = float(i) / 47.0;
    vec3 p = uPath[i]; vec3 a = uPath[max(i - 1, 0)] - uPath[min(i + 1, 47)]; vec3 dir = length(a) > 0.0001 ? normalize(a) : vec3(0.0, 1.0, 0.0);
    vec3 s = cross(dir, uEye - p); s = length(s) > 0.0001 ? normalize(s) : vec3(1.0, 0.0, 0.0);
    float w = uWide * (0.30 + 1.25 * sqrt(u)) * (1.0 - 0.35 * u);
    vPos = p + s * side * w; vUv = vec2(u, side); gl_Position = uMatrix * vec4(vPos, 1.0);
}
"""
    const val TRAIL_FRAG = HEAD + NOISE + """
in vec2 vUv; in vec3 vPos;
out vec4 oColor;
uniform float uTime; uniform float uPower; uniform float uFlip;
void main() {
    if (vPos.y < 0.0) discard;
    float u = vUv.x; float v = vUv.y; vec3 c = vec3(0.0); float open = smoothstep(0.0, 0.42, u);
    for (int i = 0; i < 9; i++) {
        float k = float(i); vec3 r = h13(k * 7.31 + 2.0); float o = (r.x * 1.5 - 0.75) * open + 0.10 * sin(u * (4.0 + 5.0 * r.y) - uTime * (1.2 + r.z) + k) * open;
        float w = mix(0.030, 0.125, r.y) * (0.40 + 0.95 * open); float d = (v - o) / w;
        float run = 0.45 + 0.55 * vnoise(vec2(u * (16.0 + 30.0 * r.z) - uTime * (7.0 + 5.0 * r.x), k * 5.0)); float reach = exp(-u * (1.5 + 3.4 * r.z));
        vec3 tint = r.x < 0.34 ? vec3(0.12, 0.62, 1.0) : r.x < 0.62 ? vec3(0.42, 0.16, 1.0) : r.x < 0.84 ? vec3(1.0, 0.26, 0.86) : vec3(0.82, 0.92, 1.0);
        c += tint * exp(-d * d) * run * reach * 0.85;
    }
    c += vec3(1.0, 0.97, 1.0) * exp(-v * v * 90.0 / (0.25 + u * 2.0)) * exp(-u * 6.5) * 5.0;
    c += vec3(0.20, 0.17, 0.85) * exp(-v * v * 5.0) * exp(-u * 2.4) * 0.34;
    oColor = vec4(c * uPower * (1.0 - smoothstep(0.80, 1.0, abs(v))) * (1.0 - smoothstep(0.72, 1.0, u)), 0.0);
}
"""

    /** Um quadrado virado para a câmera. */
    const val SPRITE_VERT = HEAD + """
uniform mat4 uMatrix; uniform vec3 uSide; uniform vec3 uTop; uniform vec3 uCenter; uniform vec2 uSize;
out vec2 vUv; out vec3 vPos;
void main() { vUv = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 2.0 - 1.0; vPos = uCenter + uSide * vUv.x * uSize.x + uTop * vUv.y * uSize.y; gl_Position = uMatrix * vec4(vPos, 1.0); }
"""
    /** A estrela: núcleo branco, coroa viva, as quatro pontas finas da lente e o anel que ela solta ao acender. */
    const val STAR_FRAG = HEAD + NOISE + """
in vec2 vUv; in vec3 vPos;
out vec4 oColor;
uniform float uTime; uniform float uPower; uniform vec2 uRing; uniform float uSpikes;
void main() {
    if (vPos.y < 0.0) discard;
    vec2 q = vUv * 26.0; float d = length(q); float a = atan(q.y, q.x); float t = uTime;
    float window = 1.0 - smoothstep(0.70, 1.0, length(vUv)); float square = 1.0 - smoothstep(0.80, 1.0, max(abs(vUv.x), abs(vUv.y)));
    vec3 c = vec3(1.0, 0.98, 1.0) * 16.0 * exp(-d * d * 1.5) + vec3(0.62, 0.74, 1.0) * 1.9 / (0.30 + d * d) * window + vec3(0.40, 0.22, 1.0) * 0.55 / (1.0 + d * d * 0.16) * window * window;
    //coroa: fios de luz que correm para fora
    float r1 = vnoise(vec2(a * 9.0 + 3.0, d * 0.35 - t * 2.2)); float r2 = vnoise(vec2(a * 25.0 - t * 0.4, d * 0.20 - t * 3.1)); float hair = pow(r1 * 0.55 + r2 * 0.60, 5.0);
    c += mix(vec3(0.72, 0.86, 1.0), vec3(0.70, 0.36, 1.0), clamp(d / 8.0, 0.0, 1.0)) * hair * exp(-d * 0.40) * 9.0;
    //pontas: a de cima e de baixo maior, a dos lados comprida e fina, e as diagonais
    float flick = 1.0 + 0.07 * sin(t * 17.0) + 0.05 * sin(t * 29.0 + 1.0); vec2 e = abs(q); vec2 g = abs(vec2(q.x + q.y, q.x - q.y)) * 0.70710678;
    float up = exp(-e.x * (7.0 + e.y * 0.55)) * exp(-e.y * 0.200) * 6.5; float wide = exp(-e.y * (8.5 + e.x * 0.40)) * exp(-e.x * 0.150) * 5.0; float cross2 = (exp(-g.x * 11.0) * exp(-g.y * 0.46) + exp(-g.y * 11.0) * exp(-g.x * 0.46)) * 1.7;
    c += (vec3(0.86, 0.88, 1.0) * up + vec3(0.62, 0.60, 1.0) * wide + vec3(0.70, 0.86, 1.0) * cross2) * flick * uSpikes * square;
    //bordas das pontas com as cores separadas
    c += (vec3(0.05, 0.55, 1.0) * exp(-abs(e.x - 0.20 - e.y * 0.012) * 14.0) + vec3(1.0, 0.14, 0.60) * exp(-abs(e.x - 0.34 - e.y * 0.016) * 14.0)) * exp(-e.y * 0.26) * smoothstep(0.6, 3.0, e.y) * 0.9 * uSpikes * square;
    if (uRing.y > 0.0) { vec3 rr = vec3(uRing.x * 0.985, uRing.x, uRing.x * 1.018); vec3 x = (vec3(d) - rr) / (0.10 + uRing.x * 0.022); c += exp(-x * x) * vec3(0.85, 0.95, 1.25) * uRing.y * window * (0.6 + 0.4 * vnoise(vec2(a * 14.0, t))); }
    oColor = vec4(c * uPower, 0.0);
}
"""

    /** Partículas: a conta de onde cada uma está sai do número dela e do tempo. uKind escolhe o que elas são. */
    const val DOTS_VERT = HEAD + NOISE + """
uniform mat4 uMatrix; uniform vec3 uSide; uniform vec3 uTop; uniform vec3 uEye; uniform int uKind; uniform float uTime; uniform vec3 uCenter; uniform float uAge; uniform float uAmount; uniform vec3 uPath[48]; uniform float uSize;
out vec2 vUv; out vec3 vColor; out float vShape; out vec3 vPos;
void main() {
    float id = float(gl_InstanceID); vec3 r = h13(id * 1.37 + 0.5); vec3 q = h13(id * 2.91 + 40.5); vec2 c = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 2.0 - 1.0;
    vUv = c; vShape = 0.0; vec3 p = uCenter; float size = 0.0; vec3 col = vec3(0.0); vec3 stretch = vec3(0.0); float t = uTime;
    if (uKind == 0) {
        //luz juntando em espiral antes de a estrela acender
        float k = fract(uAge * (0.42 + 0.30 * r.x) + r.y); float far = pow(1.0 - k, 1.7) * (3.0 + 9.0 * q.x) + 0.12; float a = q.y * 6.2832 + (1.0 - k) * (1.0 - k) * 3.4 + k * 2.0; float e = (q.z - 0.5) * 2.2;
        vec3 d0 = vec3(cos(a) * cos(e), sin(e), sin(a) * cos(e)); p += d0 * far; size = (0.014 + 0.030 * r.z) * (0.5 + 0.5 * k); col = mix(vec3(0.30, 0.62, 1.0), vec3(0.86, 0.42, 1.0), r.x) * smoothstep(0.0, 0.25, k) * (1.0 - smoothstep(0.92, 1.0, k)) * 5.0 * uAmount; stretch = -d0 * (0.10 + 0.50 * k) * (1.0 - k * 0.6);
    } else if (uKind == 1) {
        //faíscas que saltam quando ela acende
        float k = uAge / (0.8 + 1.1 * r.x); float a = q.y * 6.2832; float e = asin(q.z * 2.0 - 1.0); vec3 d0 = vec3(cos(a) * cos(e), sin(e), sin(a) * cos(e)); float go = 1.0 - exp(-uAge * (2.6 + 2.0 * r.y));
        p += d0 * go * (1.2 + 6.5 * r.z * r.z); size = 0.020 + 0.034 * q.x; vShape = step(0.72, r.x); size *= 1.0 + 3.0 * vShape;
        col = mix(vec3(0.7, 0.88, 1.0), vec3(0.95, 0.50, 1.0), q.x) * max(1.0 - k, 0.0) * (0.55 + 0.45 * sin(t * (9.0 + 9.0 * r.y) + id)) * 6.0 * step(0.0, uAge); stretch = d0 * exp(-uAge * 5.0) * 0.8 * (1.0 - vShape);
    } else if (uKind == 2) {
        //o que se solta do rastro
        float k = fract(t * (0.55 + 0.5 * r.x) + r.y); float at = 1.0 + k * 40.0; int i = int(at); vec3 a = mix(uPath[i], uPath[i + 1], fract(at)); vec3 d0 = normalize(q - 0.5);
        p = a + d0 * (0.12 + 1.5 * k) * uSize * 1.6 + vec3(0.0, -0.8, 0.0) * k * k * uSize; size = uSize * (0.022 + 0.040 * r.z) * (1.0 - 0.5 * k); vShape = step(0.80, q.x); size *= 1.0 + 3.2 * vShape;
        col = (q.y < 0.4 ? vec3(0.35, 0.75, 1.0) : q.y < 0.75 ? vec3(0.72, 0.40, 1.0) : vec3(1.0, 0.9, 1.0)) * pow(1.0 - k, 1.4) * smoothstep(0.0, 0.06, k) * (0.45 + 0.55 * sin(t * (13.0 + 9.0 * r.z) + id * 3.0)) * 7.0 * uAmount;
    } else if (uKind == 3) {
        //vaga-lumes e poeira em volta dele
        p += vec3((r.x - 0.5) * 11.0 + 0.5 * sin(t * (0.3 + 0.3 * q.x) + id), 0.10 + r.y * 3.4 + 0.18 * sin(t * (0.5 + 0.4 * q.y) + id * 2.0), (r.z - 0.72) * 13.0 + 0.4 * cos(t * 0.35 + id)); size = 0.0055 + 0.010 * q.z * q.z;
        col = (q.x > 0.80 ? vec3(1.0, 0.72, 0.26) : vec3(0.42, 0.72, 1.0)) * (0.25 + 0.75 * pow(0.5 + 0.5 * sin(t * (0.9 + q.y) + id * 1.7), 3.0)) * 2.6 * uAmount;
    } else {
        //a água que sobe onde a estrela cai
        float k = uAge / (1.1 + 0.8 * r.x); float a = q.y * 6.2832; float v0 = 26.0 + 62.0 * r.y * r.y; p += vec3(cos(a), 0.0, sin(a)) * (4.0 + 34.0 * q.x) * uAge * 1.6 + vec3(0.0, v0 * uAge - 30.0 * uAge * uAge, 0.0); size = 0.35 + 0.75 * r.z;
        col = mix(vec3(0.55, 0.80, 1.0), vec3(0.90, 0.60, 1.0), q.z) * max(1.0 - k, 0.0) * 4.0 * step(0.0, uAge); stretch = vec3(0.0, (v0 - 60.0 * uAge) * 0.05, 0.0);
    }
    vec3 w; float l = length(stretch);
    if (l > 0.0001) { vec3 s = cross(stretch / l, normalize(uEye - p)); s = length(s) > 0.001 ? normalize(s) : uSide; w = p + s * c.x * size + stretch * 0.5 * (c.y + 1.0) + stretch / l * size * c.y; } else w = p + (uSide * c.x + uTop * c.y) * size;
    vColor = col; vPos = w; gl_Position = uMatrix * vec4(w, 1.0);
}
"""
    const val DOTS_FRAG = HEAD + """
in vec2 vUv; in vec3 vColor; in float vShape; in vec3 vPos;
out vec4 oColor;
void main() {
    if (vPos.y < 0.0) discard;
    vec2 e = abs(vUv); float d = dot(vUv, vUv); float round = exp(-d * 5.0); float spark = exp(-d * 60.0) * 1.6 + (exp(-e.x * 30.0) * exp(-e.y * 3.6) + exp(-e.y * 30.0) * exp(-e.x * 3.6)) * 0.9;
    oColor = vec4(vColor * mix(round, spark, vShape) * (1.0 - smoothstep(0.8, 1.0, max(e.x, e.y))), 0.0);
}
"""

    /** A chuva de riscos no céu, todos na mesma direção, com as cores levemente separadas. */
    const val RAIN_VERT = HEAD + NOISE + """
uniform mat4 uMatrix; uniform vec3 uEye; uniform float uTime; uniform float uAmount; uniform vec3 uDir; uniform vec3 uBox; uniform vec3 uCenter; uniform float uThick;
out vec2 vUv; out float vPower; out vec3 vPos;
void main() {
    float id = float(gl_InstanceID); vec3 r = h13(id * 3.17 + 7.7); vec3 q = h13(id * 1.91 + 90.1); vec2 c = vec2(float(gl_VertexID & 1) * 2.0 - 1.0, float(gl_VertexID >> 1));
    float pace = 0.32 + 0.42 * q.x; float k = fract(uTime * pace + q.y); float turn = floor(uTime * pace + q.y); vec3 r2 = h13(id * 5.3 + turn * 17.0);
    float len = uBox.y * (0.05 + 0.16 * r.x * r.x); vec3 p = uCenter + (r2 - 0.5) * uBox + uDir * (k - 0.5) * uBox.y * 1.7; vec3 to = normalize(uEye - p); vec3 s = normalize(cross(uDir, to));
    vPos = p - uDir * len * c.y + s * c.x * uThick * (0.5 + 1.2 * q.z) * length(uEye - p); vUv = c; vPower = sin(k * 3.14159) * (0.25 + 1.4 * r.z * r.z) * uAmount; gl_Position = uMatrix * vec4(vPos, 1.0);
}
"""
    const val RAIN_FRAG = HEAD + """
in vec2 vUv; in float vPower; in vec3 vPos;
out vec4 oColor;
void main() {
    if (vPos.y < 0.0) discard;
    float x = vUv.x; float y = vUv.y; vec3 o = vec3(-0.26, 0.0, 0.26); vec3 d = (vec3(x) - o) / 0.26; vec3 c = exp(-d * d) * vec3(0.95, 0.90, 1.35);
    oColor = vec4(c * exp(-y * 3.2) * smoothstep(0.0, 0.02, y) * (1.0 - y) * vPower, 0.0);
}
"""

    /** As pétalas da cerejeira, levadas pela brisa. */
    const val PETAL_VERT = HEAD + NOISE + """
uniform mat4 uMatrix; uniform float uTime; uniform float uWind; uniform float uFlip;
out vec2 vUv; out vec3 vPos; out vec3 vNormal; out float vTint;
void main() {
    float id = float(gl_InstanceID); vec3 r = h13(id * 2.13 + 3.0); vec3 q = h13(id * 4.71 + 8.0); vec2 c = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) - 0.5; float k = fract(uTime * (0.055 + 0.05 * r.x) + r.y);
    vec3 p = vec3(-10.0 + 21.0 * k + (q.x - 0.5) * 9.0, 8.2 - 8.2 * k + 0.5 * sin(uTime * 1.1 + id), -9.0 + (q.y - 0.32) * 17.0 + 4.0 * k); p.x += uWind * 1.5 * k + 0.6 * sin(uTime * 0.7 + id * 2.0); p.z += 0.5 * cos(uTime * 0.9 + id);
    float a = uTime * (1.4 + 2.0 * q.z) + id; float b = uTime * (0.9 + 1.7 * r.z) + id * 1.3; vec3 s = vec3(cos(a), sin(a) * cos(b), sin(a) * sin(b)); vec3 n = normalize(cross(s, vec3(0.0, cos(b), 0.3 + sin(b)))); vec3 u = cross(n, s);
    vPos = p + (s * c.x + u * c.y) * (0.075 + 0.045 * r.z); vUv = c + 0.5; vNormal = n; vTint = r.x; gl_Position = uMatrix * vec4(vPos, 1.0);
}
"""
    const val PETAL_FRAG = HEAD + LIGHT + """
in vec2 vUv; in vec3 vPos; in vec3 vNormal; in float vTint;
out vec4 oColor;
void main() {
    if (vPos.y < 0.02) discard;
    vec2 q = floor(vUv * 4.0); if ((q.x < 0.5 || q.x > 2.5) && (q.y < 0.5 || q.y > 2.5)) discard;
    vec3 a = mix(vec3(0.78, 0.36, 0.52), vec3(0.92, 0.62, 0.74), vTint); vec3 n = normalize(vNormal); if (dot(n, uEye - vPos) < 0.0) n = -n;
    oColor = vec4(a * (night(vPos, n, 1.0, 0.8) + starFalloff(vPos) * 0.22), 1.0);
}
"""

    /** A coluna de luz que sobe do mar no impacto. */
    const val PILLAR_FRAG = HEAD + NOISE + """
in vec2 vUv; in vec3 vPos;
out vec4 oColor;
uniform float uTime; uniform float uPower;
void main() {
    if (vPos.y < 0.0) discard;
    float x = vUv.x; float y = vUv.y * 0.5 + 0.5; float run = vnoise(vec2(x * 9.0, y * 5.0 - uTime * 6.0)) * 0.6 + vnoise(vec2(x * 24.0 + 7.0, y * 9.0 - uTime * 11.0)) * 0.4;
    float core = exp(-x * x * 34.0); float veil = exp(-x * x * 7.5); float side = smoothstep(-0.7, 0.7, x + 0.25 * sin(y * 5.0 + uTime));
    vec3 c = vec3(1.0) * core * 7.0 + mix(vec3(0.14, 0.66, 1.0), vec3(0.96, 0.30, 0.95), side) * veil * (0.5 + 1.3 * run) * 2.4 + vec3(0.30, 0.22, 1.0) * exp(-abs(x) * 3.4) * 0.6;
    oColor = vec4(c * uPower * (1.0 - smoothstep(0.35, 1.0, y)) * (1.0 - smoothstep(0.75, 1.0, abs(x))), 0.0);
}
"""

    // ---------------------------------------------------------------- acabamento

    const val BRIGHT = HEAD + """
in vec2 vUv; out vec4 oColor; uniform sampler2D uImage; uniform vec2 uPixel;
vec3 tap(vec2 o) { vec3 c = min(texture(uImage, vUv + o * uPixel).rgb, vec3(48.0)); float l = max(c.r, max(c.g, c.b)); return c * (max(l - 0.62, 0.0) / max(l, 0.0001)) / (1.0 + l * 0.06); }
void main() { oColor = vec4((tap(vec2(-1.0, -1.0)) + tap(vec2(1.0, -1.0)) + tap(vec2(-1.0, 1.0)) + tap(vec2(1.0, 1.0))) * 0.25, 1.0); }
"""
    const val DOWN = HEAD + """
in vec2 vUv; out vec4 oColor; uniform sampler2D uImage; uniform vec2 uPixel;
void main() {
    vec3 c = texture(uImage, vUv).rgb * 4.0; c += texture(uImage, vUv + uPixel * vec2(-1.0, -1.0)).rgb + texture(uImage, vUv + uPixel * vec2(1.0, -1.0)).rgb + texture(uImage, vUv + uPixel * vec2(-1.0, 1.0)).rgb + texture(uImage, vUv + uPixel * vec2(1.0, 1.0)).rgb;
    oColor = vec4(c * 0.125, 1.0);
}
"""
    const val UP = HEAD + """
in vec2 vUv; out vec4 oColor; uniform sampler2D uImage; uniform vec2 uPixel; uniform float uGain;
void main() {
    vec2 h = uPixel * 0.5; vec3 c = texture(uImage, vUv + vec2(-h.x * 2.0, 0.0)).rgb + texture(uImage, vUv + vec2(h.x * 2.0, 0.0)).rgb + texture(uImage, vUv + vec2(0.0, h.y * 2.0)).rgb + texture(uImage, vUv + vec2(0.0, -h.y * 2.0)).rgb;
    c += (texture(uImage, vUv + vec2(-h.x, h.y)).rgb + texture(uImage, vUv + vec2(h.x, h.y)).rgb + texture(uImage, vUv + vec2(-h.x, -h.y)).rgb + texture(uImage, vUv + vec2(h.x, -h.y)).rgb) * 2.0;
    oColor = vec4(c / 12.0 * uGain, 1.0);
}
"""
    /** Raios de luz saindo da estrela, cortados pelo que está na frente dela. */
    const val RAYS = HEAD + NOISE + """
in vec2 vUv; out vec4 oColor; uniform sampler2D uImage; uniform vec2 uFrom; uniform float uTime;
void main() {
    vec2 d = (uFrom - vUv) * 0.88; vec3 c = vec3(0.0); float w = 1.0; float sum = 0.0; float j = h21(gl_FragCoord.xy + uTime);
    for (int i = 0; i < 18; i++) { vec2 p = vUv + d * ((float(i) + j) / 18.0); c += min(texture(uImage, clamp(p, 0.001, 0.999)).rgb, vec3(6.0)) * w; sum += w; w *= 0.93; }
    oColor = vec4(c / sum, 1.0);
}
"""

    /** Junta tudo e leva para as cores da tela: brilho, raios, reflexos da lente, curva de filme e tons. */
    const val GRADE = HEAD + NOISE + """
in vec2 vUv; out vec4 oColor;
uniform sampler2D uImage; uniform sampler2D uBloom; uniform sampler2D uRays; uniform sampler2D uSoft;
uniform vec2 uFrom; uniform vec4 uAmount; uniform float uAspect; uniform float uTime; uniform float uFlash; uniform float uExposure; uniform float uFlare;
vec3 film(vec3 x) { x = max(x, vec3(0.0)); return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0); }
void main() {
    vec2 c = vUv - 0.5; float edge = dot(c, c); vec2 off = c * edge * (0.010 + 0.030 * uAmount.x);
    vec3 col = vec3(texture(uImage, vUv + off).r, texture(uImage, vUv).g, texture(uImage, vUv - off).b);
    if (uAmount.y > 0.001) { vec2 d = (uFrom - vUv) * uAmount.y * 0.12; vec3 s = col; float j = h21(gl_FragCoord.xy + uTime); for (int i = 1; i < 9; i++) s += min(texture(uImage, vUv + d * (float(i) + j) / 8.0).rgb, vec3(12.0)); col = mix(col, s / 9.0, 0.85); }
    vec3 bloom = texture(uBloom, vUv).rgb; col += bloom * uAmount.z + texture(uRays, vUv).rgb * uAmount.w;
    //reflexos dentro da lente: fantasmas do outro lado do quadro e um anel com as cores separadas
    vec2 f = vec2(1.0) - vUv; vec2 g = (vec2(0.5) - f) * 0.44; vec3 ghost = vec3(0.0);
    for (int i = 1; i < 4; i++) { vec2 p = f + g * float(i) * 0.9; float w = pow(max(1.0 - length((p - 0.5) * vec2(1.0, 0.8)) * 1.5, 0.0), 3.0); ghost += min(texture(uSoft, p).rgb, vec3(1.3)) * w * (i == 1 ? vec3(0.25, 0.55, 1.0) : i == 2 ? vec3(0.75, 0.25, 0.95) : vec3(0.20, 0.90, 0.80)); }
    vec2 r = (vUv - uFrom) * vec2(uAspect, 1.0); float rd = length(r); vec3 rr = (vec3(rd) - vec3(0.335, 0.350, 0.366)) / 0.013; vec3 halo = exp(-rr * rr) * (0.45 + 0.55 * vnoise(vec2(atan(r.y, r.x) * 3.0, 1.0)));
    col += (ghost * 0.085 + halo * vec3(0.42, 0.50, 0.95) * 0.055) * uFlare;
    col *= uExposure * (1.0 - 0.62 * smoothstep(0.10, 0.62, edge * (1.0 + 0.25 * (uAspect - 1.7))));
    col = film(col * 1.05); float l = dot(col, vec3(0.2126, 0.7152, 0.0722)); col = mix(vec3(l), col, 1.12);
    col = mix(col, col * vec3(0.93, 0.98, 1.10) + vec3(0.004, 0.005, 0.014) * (1.0 - l) * min(uExposure, 1.0), 0.85);
    col = pow(max(col, vec3(0.0)), vec3(1.0 / 2.2));
    //o clarão não é branco chapado: tem as cores da estrela correndo por dentro
    vec2 w = (vUv - uFrom) * vec2(uAspect, 1.0); float a = atan(w.y, w.x); float n = vnoise(vec2(a * 2.5 + uTime * 0.5, length(w) * 2.2 - uTime * 1.6)) * 0.6 + vnoise(vec2(a * 6.0 - uTime * 0.7, length(w) * 4.0 - uTime * 2.6)) * 0.4;
    vec3 white = mix(vec3(0.80, 0.93, 1.0), vec3(1.0, 0.86, 0.99), smoothstep(0.30, 0.72, n)); white = mix(white, vec3(1.0), exp(-length(w) * 1.5) * 0.9 + 0.10);
    col = mix(col, white, clamp(uFlash, 0.0, 1.0));
    oColor = vec4(col, dot(col, vec3(0.299, 0.587, 0.114)));
}
"""

    /** Último passo: alisa as bordas dos blocos, põe o grão do filme e as faixas, e abre o vidro para a interface nova. */
    const val FINISH = HEAD + NOISE + """
in vec2 vUv; out vec4 oColor;
uniform sampler2D uImage; uniform vec2 uPixel; uniform float uTime; uniform float uBars; uniform float uAspect; uniform vec2 uFrom; uniform float uReveal; uniform float uReach; uniform vec3 uTintA; uniform vec3 uTintB; uniform float uFade;
float edgeAt(vec2 p, float r) {
    float a = atan(p.y, p.x); float n = 0.040 * sin(a * 3.0 + uTime * 1.9) + 0.026 * sin(a * 7.0 - uTime * 2.7) + 0.014 * sin(a * 13.0 + uTime * 3.9);
    return length(p) - r * (1.0 + n * (1.0 - 0.55 * uReveal));
}
void main() {
    vec4 m = texture(uImage, vUv); float a = texture(uImage, vUv + uPixel * vec2(-1.0, -1.0)).a; float b = texture(uImage, vUv + uPixel * vec2(1.0, -1.0)).a; float c = texture(uImage, vUv + uPixel * vec2(-1.0, 1.0)).a; float d = texture(uImage, vUv + uPixel * vec2(1.0, 1.0)).a;
    float lo = min(m.a, min(min(a, b), min(c, d))); float hi = max(m.a, max(max(a, b), max(c, d))); vec3 col = m.rgb;
    if (hi - lo > max(0.036, hi * 0.11)) {
        vec2 dir = vec2(-((a + b) - (c + d)), (a + c) - (b + d)); float k = max((a + b + c + d) * 0.03125, 0.0078125); float s = 1.0 / (min(abs(dir.x), abs(dir.y)) + k); dir = clamp(dir * s, -8.0, 8.0) * uPixel;
        vec3 x = 0.5 * (texture(uImage, vUv + dir * (1.0 / 3.0 - 0.5)).rgb + texture(uImage, vUv + dir * (2.0 / 3.0 - 0.5)).rgb); vec3 y = x * 0.5 + 0.25 * (texture(uImage, vUv - dir * 0.5).rgb + texture(uImage, vUv + dir * 0.5).rgb); float l = dot(y, vec3(0.299, 0.587, 0.114)); col = l < lo || l > hi ? x : y;
    }
    col += (h21(gl_FragCoord.xy + fract(uTime) * 311.0) - 0.5) * 0.022;
    float bar = smoothstep(uBars - 0.0015, uBars + 0.0015, min(vUv.y, 1.0 - vUv.y)); if (uBars > 0.0) col *= bar;
    float alpha = 1.0;
    if (uReveal > 0.0) {
        vec2 p = (vUv - uFrom) * vec2(uAspect, 1.0); float r = uReveal * uReach; float s = edgeAt(p, r); vec2 e = vec2(0.004, 0.0); vec2 n = vec2(edgeAt(p + e.xy, r) - s, edgeAt(p + e.yx, r) - s) / e.x; float left = 1.0 - uReveal;
        //o que já abriu fica transparente; na beira o vidro acende, mais do lado virado para a luz
        alpha = smoothstep(-0.006, 0.010, s); float lens = exp(-pow((s + 0.018) / 0.020, 2.0)); float lit = 0.35 + 0.65 * max(dot(n, normalize(vec2(-0.5, 0.86))), 0.0) + 0.30 * max(dot(n, normalize(vec2(0.5, -0.86))), 0.0);
        vec3 split = vec3(exp(-pow((s + 0.030) / 0.012, 2.0)), exp(-pow((s + 0.040) / 0.012, 2.0)), exp(-pow((s + 0.050) / 0.012, 2.0))); float echo = exp(-pow((s + 0.150) / 0.010, 2.0)) * 0.35 + exp(-pow((s + 0.270) / 0.014, 2.0)) * 0.18;
        vec3 glass = (mix(uTintA, vec3(1.0), 0.55) * lens * lit * 1.1 + split * 0.42 + mix(uTintB, vec3(1.0), 0.3) * echo) * smoothstep(0.0, 0.25, left); float cover = clamp(max(lens * lit * 0.85, max(max(split.r, split.g), split.b) * 0.34 + echo * 0.5), 0.0, 1.0) * smoothstep(0.0, 0.25, left);
        vec3 pre = col * alpha + glass * (1.0 - alpha); float full = alpha + cover * (1.0 - alpha); oColor = vec4(min(pre, vec3(full)), full) * uFade; return;
    }
    oColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""

    /** Gotas de vidro que a abertura joga para fora. */
    const val DROP_VERT = HEAD + NOISE + """
uniform float uAge; uniform vec2 uFrom; uniform float uAspect; uniform float uReach;
out vec2 vUv; out float vLife; out float vTint;
void main() {
    float id = float(gl_InstanceID); vec3 r = h13(id * 2.7 + 1.0); vec3 q = h13(id * 6.1 + 5.0); vec2 c = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 2.0 - 1.0; float a = (id + r.x) / 44.0 * 6.2832 * 7.0; float born = 0.05 + 0.55 * q.x; float age = uAge - born; float life = clamp(age / (0.9 + 0.8 * r.y), 0.0, 1.0);
    float k0 = clamp(born / 2.05, 0.0, 1.0); float start = (1.0 - pow(1.0 - k0, 3.0)) * uReach; float go = start + (1.0 - exp(-age * 2.1)) * (0.18 + 0.55 * r.z) * uReach; vec2 p = vec2(cos(a), sin(a)) * go; p.y -= 0.22 * age * age * (0.3 + q.y);
    float size = (0.006 + 0.022 * q.z * q.z) * (1.0 - life * life) * step(0.0, age); vec2 s = uFrom * 2.0 - 1.0 + (p + c * size) * 2.0 / vec2(uAspect, 1.0); vUv = c; vLife = 1.0 - life; vTint = r.y; gl_Position = vec4(s, 0.0, 1.0);
}
"""
    const val DROP_FRAG = HEAD + """
in vec2 vUv; in float vLife; in float vTint;
out vec4 oColor; uniform vec3 uTintA; uniform vec3 uTintB;
void main() {
    float d = length(vUv); if (d > 1.0) discard; float z = sqrt(1.0 - d * d); vec3 n = vec3(vUv, z); float rim = pow(1.0 - z, 2.2); float spec = pow(max(dot(n, normalize(vec3(-0.45, 0.65, 0.62))), 0.0), 38.0); float back = pow(max(dot(n, normalize(vec3(0.5, -0.7, 0.45))), 0.0), 7.0);
    vec3 t = mix(uTintA, uTintB, vTint); float a = (0.10 + 0.62 * rim) * vLife; vec3 c = mix(t, vec3(1.0), 0.45) * a + vec3(1.0) * spec * 0.95 * vLife + t * back * 0.35 * vLife; float cover = clamp(a + spec * 0.95 * vLife + back * 0.25 * vLife, 0.0, 1.0) * smoothstep(1.0, 0.94, d);
    oColor = vec4(min(c * smoothstep(1.0, 0.94, d), vec3(cover)), cover);
}
"""
}
