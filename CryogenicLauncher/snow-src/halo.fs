// O clarão em volta do botão, o anel que escapa quando ele surge ou é clicado e o floco de gelo que se desenha atrás dele.
float line(float d, float w) { float k = d / w; return exp(-k * k); }
// um braço do floco (dobrado em 6): haste, dois pares de galhos e a pontinha; grow = até onde ele já se desenhou
float flake(highp vec2 p, float L, float grow) {
    highp float r = length(p); if (r > L * 1.12) return 0.0;
    highp float a = atan(p.y, p.x); const float S = 1.0471976;                // 60 graus
    a = abs(mod(a + S * 0.5, S) - S * 0.5); highp vec2 q = r * vec2(cos(a), sin(a)) / L;
    const vec2 B = vec2(0.5, 0.8660254); float e = 0.0; float w = 0.017;
    e = max(e, line(q.y, w) * step(q.x, 1.0));
    for (int i = 0; i < 3; i++) {
        float at = i == 0 ? 0.40 : (i == 1 ? 0.64 : 0.84); float len = i == 0 ? 0.26 : (i == 1 ? 0.20 : 0.10);
        vec2 v = q - vec2(at, 0.0); float t = clamp(dot(v, B), 0.0, len * clamp((grow - at) * 4.0, 0.0, 1.0));
        e = max(e, line(length(v - B * t), w * 0.9) * step(at, grow));
    }
    // o hexágono do meio
    e = max(e, line(q.x * 0.8660254 + q.y * 0.5 - 0.215, w * 0.9) * 0.9);
    float drawn = 1.0 - smoothstep(grow - 0.10, grow, r / L);
    float tip = line(r / L - grow, 0.05) * step(grow, 0.985);                 // a ponta acesa de onde o gelo está nascendo
    return e * (drawn + 1.2 * tip);
}
void material(inout MaterialInputs material) {
    prepareMaterial(material);
    highp vec2 p = variable_obj.xy; float R = 0.078 * materialParams.seed; highp vec2 q = vec2(max(abs(p.x) - 0.147 * materialParams.open, 0.0), p.y); float d = length(q) - R;
    float edge = (1.0 - smoothstep(0.245, 0.316, abs(p.y))) * (1.0 - smoothstep(0.395, 0.463, abs(p.x)));
    float g = (exp(-max(d, 0.0) / 0.030) + 0.55 * materialParams.heat * exp(-max(d, 0.0) / 0.055)) * smoothstep(-0.020, 0.0, d) * edge;
    float a = g * materialParams.power;
    float w = materialParams.wave; if (w > 0.0) { float x = (d - w * materialParams.reach) / (0.006 + 0.012 * w); a += exp(-x * x) * (1.0 - w) * (1.0 - w) * 0.85 * edge; }
    a = clamp(a, 0.0, 1.0); vec4 o = vec4(materialParams.color * a, a * 0.72);
    float f = materialParams.flakeGlow;
    if (f > 0.004) {
        float s = materialParams.flakeTurn; highp vec2 k = mat2(cos(s), -sin(s), sin(s), cos(s)) * p;
        float grow = materialParams.flake * 1.06; float L = 0.196 * materialParams.flakeSize; float fl = flake(k, L, grow);
        // miolo mais claro, e um clarão macio dentro do floco
        float soft = exp(-dot(p, p) / (L * L * 0.22)) * 0.20 * materialParams.flake;
        float e = clamp((fl + soft) * f, 0.0, 1.0) * edge; o = vec4(mix(materialParams.color, vec3(1.0), clamp(0.15 + fl * f * 0.60, 0.0, 0.8)) * e, e) + o * (1.0 - e);
    }
    material.baseColor = o;
}
