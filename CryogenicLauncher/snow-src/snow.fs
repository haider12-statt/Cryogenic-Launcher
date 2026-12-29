void material(inout MaterialInputs material) {
    prepareMaterial(material);
    vec2 c = variable_look.xy; float r = length(c); float kind = variable_look.w; float a;
    float soft = clamp(1.0 - r, 0.0, 1.0);
    if (kind > 1.5) a = soft * soft * (3.0 - 2.0 * soft) * 0.13;            // névoa fria
    else if (kind > 0.5) {                                                  // floco de seis pontas
        float s = mod(atan(c.y, c.x) + 0.5236, 1.0472) - 0.5236; vec2 q = r * vec2(cos(s), abs(sin(s)));
        float w = max(fwidth(r), 0.02);
        float arm = (1.0 - smoothstep(0.045, 0.045 + w, q.y)) * (1.0 - smoothstep(0.86, 0.92, q.x));
        float b1 = abs(dot(q - vec2(0.40, 0.0), vec2(-0.866, 0.5))); float b2 = abs(dot(q - vec2(0.62, 0.0), vec2(-0.866, 0.5)));
        float br = max((1.0 - smoothstep(0.035, 0.035 + w, b1)) * step(q.y, 0.26), (1.0 - smoothstep(0.035, 0.035 + w, b2)) * step(q.y, 0.18));
        a = max(max(arm, br * step(q.x, 0.9)), 0.30 * soft * soft);
    } else a = min(1.0, 1.5 * soft * soft);                                 // pontinho de neve
    a *= variable_look.z;
    material.baseColor = vec4(variable_tint.rgb * a, a * 0.85);
}
