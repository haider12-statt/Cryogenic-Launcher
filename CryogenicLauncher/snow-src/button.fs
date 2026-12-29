// O botão que a Hyoka traz: pílula de cantos redondos. glass = 0: cheio, com o degradê do tema; glass = 1: Liquid Glass.
// A onda do toque nasce onde o dedo encostou, distorce o texto e revela o novo.
#define HALF vec2(0.225, 0.078)
// surgindo: a parte reta do meio e o raio das pontas crescem (open e seed); pronto, os dois valem 1
highp float pill(highp vec2 p) { highp vec2 q = vec2(max(abs(p.x) - (HALF.x - HALF.y) * materialParams.open, 0.0), p.y); return HALF.y * materialParams.seed - length(q); }
// volta pela borda, de 0 a 1 (comprimento de verdade: a luz corre sempre na mesma velocidade)
highp float around(highp vec2 p) {
    const float a = 0.147; const float r = 0.078; const float q = 0.12252; highp float s;
    if (p.x > a) s = r * atan(p.y, p.x - a);
    else if (p.x < -a) s = 2.0 * q + 2.0 * a - r * atan(p.y, -p.x - a);
    else s = p.y > 0.0 ? q + a - p.x : 3.0 * q + 3.0 * a + p.x;
    return s / (4.0 * q + 4.0 * a);
}
float bump(highp float x) { x = min(abs(x), 6.0); return exp(-x * x); }   // com teto: em 16 bits o quadrado estouraria
vec3 ramp(float t) {
    float k = clamp(t, 0.0, 1.0) * 4.0; int i = int(min(floor(k), 3.0)); float f = k - float(i);
    return mix(materialParams.grad[i].rgb, materialParams.grad[i + 1].rgb, f * f * (3.0 - 2.0 * f));
}
void over(inout vec4 d, vec3 c, float a) { d = vec4(c * a, a) + d * (1.0 - a); }
void material(inout MaterialInputs material) {
    prepareMaterial(material);
    highp vec2 p = variable_obj.xy; vec3 n = normalize(variable_nrm.xyz); vec3 e = normalize(variable_eye.xyz); vec3 l = normalize(variable_lit.xyz);
    float glass = materialParams.glass; float glow = materialParams.glow; highp float time = materialParams.time;
    float sd = pill(p); float face = smoothstep(0.60, 0.98, n.z); float up = clamp(p.y / (HALF.y * max(materialParams.seed, 0.05)) * 0.5 + 0.5, 0.0, 1.0);
    float formed = smoothstep(0.50, 0.92, materialParams.open);
    float px = max(fwidth(p.y), 0.0004);

    // ---- a onda do toque ----
    highp float wave = materialParams.wave; highp vec2 tv = p - materialParams.touch; highp float td = length(tv);
    float alive = wave > 0.0 ? 1.0 - smoothstep(0.30, 0.44, wave) : 0.0;
    float ring = bump((td - wave) / 0.016) * alive; float echo = bump((td - wave + 0.050) / 0.014) * alive * 0.45 * step(0.05, wave);
    float seen = wave > 0.0 ? smoothstep(-0.010, 0.010, wave - td) : 0.0;

    // ---- texto e ícone: um tiquinho pra dentro, então andam de leve quando ele vira ----
    highp vec2 q = p - e.xy / max(e.z, 0.35) * mix(0.0015, 0.0060, glass) - tv / max(td, 0.001) * (ring - echo) * 0.012;
    q *= 1.0 + glass * 0.05 * (1.0 - smoothstep(0.0, 0.040, sd));
    highp vec2 uv = vec2(q.x / (2.0 * HALF.x) + 0.5, 0.5 - q.y / (2.0 * HALF.y));
    float ink = mix(texture(materialParams_labelA, uv, -0.7).a, texture(materialParams_labelB, uv, -0.7).a, seen) * face * formed;
    highp vec2 ub = uv - vec2(0.0, 0.020);
    float soft = mix(texture(materialParams_labelA, ub, 3.0).a, texture(materialParams_labelB, ub, 3.0).a, seen) * face * formed;

    // ---- luz ----
    vec3 h = normalize(l + e); float spec = pow(max(dot(n, h), 0.0), 60.0); float wide = pow(max(dot(n, h), 0.0), 9.0);
    float fres = pow(1.0 - clamp(dot(n, e), 0.0, 1.0), 2.5);
    vec3 ice = materialParams.ice; vec3 white = vec3(1.0);
    vec4 o;

    if (glass < 0.5) {
        float t = p.x / (2.0 * HALF.x) + 0.5 - p.y * 0.55 + materialParams.phase * 2.0;
        vec3 c = ramp(1.0 - abs(mod(t, 2.0) - 1.0));
        c *= mix(0.80, 1.06, smoothstep(0.0, 0.85, up));                                   // volume: embaixo mais cheio
        c *= mix(0.62, 1.0, smoothstep(-0.95, 0.25, n.y + n.z));                           // laterais e a barriga da borda
        // brilho macio de cima, com o fim curvo
        float cap = pill(vec2(p.x * 1.035, (p.y - 0.026) * 1.62));
        c = mix(c, white, smoothstep(0.0, 0.020, cap) * smoothstep(-0.012, 0.070, p.y) * 0.42 * face);
        c = mix(c, white, clamp(wide * 0.30 * (1.0 - face) + spec * 0.85, 0.0, 1.0));
        // luz que devolve de baixo
        c += ice * 0.16 * bump((p.y + 0.060) / 0.014) * face;
        // aro branco (o mesmo dos botões do launcher)
        float rim = smoothstep(0.0028 - px, 0.0028 + px, sd) * (1.0 - smoothstep(0.0066 - px, 0.0066 + px, sd));
        c = mix(c, white, rim * mix(0.20, 0.80, up));
        // letras gravadas: a borda de baixo pega luz
        c = mix(c, white, clamp(soft * 0.55 - ink, 0.0, 1.0) * 0.40);
        // um brilho que atravessa de vez em quando
        float s = mod(time, 4.6) * 0.62 - 0.36;
        c = mix(c, white, bump((p.x + p.y * 0.55 - s) / 0.026) * 0.34 * face * (1.0 - ink));
        c = mix(c, materialParams.ink, ink);
        o = vec4(c, 1.0);
    } else {
        // corpo: vidro azulado, mais claro perto da borda (onde a luz dobra)
        float lens = 1.0 - smoothstep(0.0, 0.034, sd); float deep = 1.0 - lens;
        o = vec4(0.0);
        over(o, mix(materialParams.navy, ice, 0.20 + 0.34 * lens + 0.10 * up), mix(0.48, 0.60, lens));
        // a luz entra por cima e junta embaixo
        float x2 = p.x / HALF.x; x2 *= x2;
        over(o, mix(ice, white, 0.45), bump((p.y + 0.054 - 0.010 * x2) / 0.013) * (1.0 - smoothstep(0.55, 1.0, x2)) * 0.34 * face);
        over(o, white, bump((p.y - 0.057 + 0.010 * x2 - 0.012 * l.x * p.x / HALF.x) / 0.0085) * (1.0 - smoothstep(0.30, 0.95, x2)) * 0.62 * face);
        over(o, mix(ice, white, 0.5), smoothstep(0.0, 0.075, p.y) * 0.13 * deep * face);
        // sombra curta e o texto
        over(o, materialParams.navy * 0.35, clamp(soft * 0.80, 0.0, 1.0) * 0.55 * (1.0 - ink));
        over(o, mix(white, ice, 0.06), ink);
        // aro de vidro: branco em cima, some no meio, gelo embaixo, com um fio de arco-íris
        vec3 line; for (int k = 0; k < 3; k++) { float at = 0.0030 + float(k - 1) * 0.0010; line[k] = bump((sd - at) / (0.0020 + px * 0.7)); }
        float lit = mix(0.70, 0.98, smoothstep(0.55, 1.0, up)) * (1.0 - 0.62 * bump((up - 0.42) / 0.20));
        vec3 lc = line * mix(mix(ice, white, 0.35), white, smoothstep(0.35, 0.8, up)) * lit; float la = max(max(lc.r, lc.g), lc.b);
        o = vec4(lc, la) + o * (1.0 - la);
        // borda grossa: reflexo da sala
        over(o, mix(ice, white, 0.6), clamp(fres * 0.75 + wide * 0.35 * (1.0 - face), 0.0, 1.0) * 0.80 * (1.0 - face));
        over(o, white, spec * (1.0 - 0.75 * face) * 0.95);
        // reflexo comprido que passeia devagar
        float s = mod(time, 6.4) * 0.40 - 0.42;
        over(o, white, (bump((p.x + p.y * 0.55 - s) / 0.030) * 0.16 + bump((p.x + p.y * 0.55 - s - 0.052) / 0.008) * 0.14) * face * (1.0 - ink));
    }

    // ---- surgindo: luz pura no começo; esfria do meio pras pontas e a borda fica acesa por último ----
    float heat = materialParams.heat;
    if (heat > 0.0) {
        float R = max(HALF.y * materialParams.seed, 0.004); float core = clamp(sd / R, 0.0, 1.0);
        float cool = clamp(heat * 1.9 - 0.9 * core * (1.0 - heat), 0.0, 1.0);
        float shine = 0.5 + 0.5 * sin(p.x * 46.0 - time * 7.0 + 3.0 * sin(p.y * 40.0 + time * 3.0));
        vec3 lava = mix(mix(ice, white, 0.12), white, clamp(smoothstep(0.15, 0.95, core) * (0.72 + 0.28 * heat) + 0.20 * shine * (1.0 - heat), 0.0, 1.0));
        over(o, lava, cool * cool * (3.0 - 2.0 * cool));
        over(o, white, heat * bump((sd - 0.005) / 0.007) * 0.9);
    }

    // ---- o clique ----
    float near = bump(td / 0.085) * glow;
    vec3 hot = mix(ice, white, 0.55);
    over(o, hot, clamp(ring * 0.70 + echo * 0.6 + near * 0.55, 0.0, 0.9) * (1.0 - 0.55 * ink * seen));
    over(o, white, glow * 0.75 * bump((sd - 0.0045) / 0.0045));

    // ---- instalando: uma luz corre pela borda ----
    if (materialParams.busy > 0.0) {
        float run = fract(-around(p) - time * 0.42); float run2 = fract(run + 0.5);
        float tail = (pow(1.0 - run, 5.0) * smoothstep(0.0, 0.035, run) + 0.55 * pow(1.0 - run2, 5.0) * smoothstep(0.0, 0.035, run2)) * 1.15;
        over(o, hot, clamp(tail * (bump((sd - 0.0045) / 0.0038) + 0.35 * bump((sd - 0.010) / 0.012)), 0.0, 1.0) * materialParams.busy);
    }
    float stay = 1.0 - smoothstep(0.35, 1.0, materialParams.gone);
    material.baseColor = o * stay;
}
