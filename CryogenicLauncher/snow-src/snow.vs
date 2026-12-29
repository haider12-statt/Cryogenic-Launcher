void materialVertex(inout MaterialVertexInputs material) {
    vec4 v = getCustom0(); vec4 k = getCustom1(); vec2 corner = material.uv0;   // v: velocidade + nascimento; k: tamanho, vida, sorte, tipo
    highp float a = materialParams.time - v.w; highp float u = a / k.y;
    float kind = k.w; float seed = k.z;
    if (u <= 0.0 || u >= 1.0) { material.worldPosition = vec4(0.0, -50.0, 0.0, 1.0); material.look = vec4(0.0); material.tint = vec4(0.0); return; }
    highp float q = (1.0 - exp(-2.4 * a)) / 2.4;                            // o sopro perde força no ar
    highp vec3 p = material.worldPosition.xyz + v.xyz * q;
    float swirl = min(a, 1.2) * (kind > 1.5 ? 0.02 : 0.055);
    p += swirl * vec3(sin(a * 2.3 + seed * 41.0), 0.6 * sin(a * 1.9 + seed * 77.0), cos(a * 2.1 + seed * 59.0));
    p.y += 0.10 * a - 0.085 * a * a;                                       // sobe um pouco e depois cai como neve
    float size = k.x * smoothstep(0.0, 0.14, u) * (kind > 1.5 ? 0.7 + 1.3 * u : 1.0 - 0.45 * u);
    float r = seed * 6.2832 + a * (seed - 0.5) * 3.4; float cs = cos(r); float sn = sin(r);
    vec2 c = vec2(corner.x * cs - corner.y * sn, corner.x * sn + corner.y * cs) * size;
    mat4 w = getWorldFromViewMatrix();
    material.worldPosition.xyz = p + w[0].xyz * c.x + w[1].xyz * c.y;
    float fade = smoothstep(0.0, 0.10, u) * (1.0 - smoothstep(0.50, 1.0, u));
    float twinkle = kind > 1.5 ? 1.0 : 0.72 + 0.28 * sin(a * 8.0 + seed * 90.0);
    material.look = vec4(corner, fade * twinkle, kind);
    material.tint = vec4(kind > 1.5 ? vec3(0.34, 0.62, 0.95) : mix(vec3(0.42, 0.74, 1.0), vec3(0.92, 0.98, 1.0), fract(seed * 7.31)), seed);
}
