// As partículas da cena do botão: 0 = pontinho de luz, 1 = brilho de quatro pontas, 2 = floquinho, 3 = risco (rastro), 4 = clarão macio.
void material(inout MaterialInputs material) {
    prepareMaterial(material);
    vec2 p = variable_look.xy; float kind = floor(variable_look.w + 0.001); float hot = fract(variable_look.w + 0.001); float r = length(p); float soft = max(0.0, 1.0 - r); float a;
    if (kind < 0.5) a = min(1.0, 0.55 * soft * soft + 1.6 * smoothstep(0.62, 1.0, soft));
    else if (kind < 1.5) { vec2 q = abs(p); a = max(exp(-q.y * 26.0 * (0.35 + q.x)) * (1.0 - q.x), exp(-q.x * 26.0 * (0.35 + q.y)) * (1.0 - q.y)); a = min(1.0, a * a * 1.5 + 1.4 * smoothstep(0.72, 1.0, soft)) * smoothstep(0.0, 0.15, soft + 0.12); }
    else if (kind < 2.5) {
        float g = atan(p.y, p.x); g = abs(mod(g + 0.5235988, 1.0471976) - 0.5235988); vec2 q = r * vec2(cos(g), sin(g)); float w = max(fwidth(r), 0.02);
        float arm = (1.0 - smoothstep(0.036, 0.036 + w, q.y)) * step(q.x, 0.92);
        float b1 = abs(dot(q - vec2(0.40, 0.0), vec2(-0.866, 0.5))); float b2 = abs(dot(q - vec2(0.66, 0.0), vec2(-0.866, 0.5)));
        a = max(arm, max((1.0 - smoothstep(0.032, 0.032 + w, b1)) * step(q.y, 0.26), (1.0 - smoothstep(0.032, 0.032 + w, b2)) * step(q.y, 0.17)) * step(q.x, 0.9)); a = max(a, 0.28 * soft * soft);
    }
    else if (kind < 3.5) { float t = 1.0 - abs(p.x); float y = p.y / max(0.18 + 0.82 * smoothstep(-1.0, 0.7, p.x), 0.05); a = max(0.0, 1.0 - y * y) * smoothstep(0.0, 0.5, t) * smoothstep(-1.0, 0.6, p.x); a *= a; }
    else a = soft * soft * (3.0 - 2.0 * soft) * 0.8;
    a *= variable_look.z;
    vec3 c = mix(materialParams.color, vec3(1.0), clamp(0.45 * hot + 0.45 * smoothstep(0.55, 1.0, soft), 0.0, 1.0));
    material.baseColor = vec4(c, 1.0) * a;                                    // a cor nunca passa da opacidade: senão o motor corta e ela vira cinza
}
