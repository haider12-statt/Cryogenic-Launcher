// A poltrona vira gelo e se desfaz em neve, de cima para baixo. 'front' é até onde a neve já chegou.
highp float h31(highp vec3 p) { p = fract(p * vec3(0.1031, 0.1030, 0.0973)); p += dot(p, p.yzx + 33.33); return fract((p.x + p.y) * p.z); }
highp float vn(highp vec3 p) {
    highp vec3 i = floor(p); highp vec3 f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(h31(i), h31(i + vec3(1,0,0)), f.x), mix(h31(i + vec3(0,1,0)), h31(i + vec3(1,1,0)), f.x), f.y),
               mix(mix(h31(i + vec3(0,0,1)), h31(i + vec3(1,0,1)), f.x), mix(h31(i + vec3(0,1,1)), h31(i + vec3(1,1,1)), f.x), f.y), f.z);
}
void material(inout MaterialInputs material) {
    prepareMaterial(material);
    vec3 c = texture(materialParams_baseColorMap, getUV0()).rgb;
    float a = 1.0;
    float front = materialParams.front;
    if (front > -0.60) {
        highp vec3 p = variable_obj.xyz + vec3(3.0, 1.0, 2.0);
        highp float order = 0.80 * (1.0 - variable_obj.y / 0.92) + 0.20 * abs(variable_obj.x) / 0.504;
        highp float n = 0.55 * vn(p * 7.0) + 0.30 * vn(p * 17.0) + 0.15 * vn(p * 41.0);
        highp float d = order + (n - 0.5) * 0.42 - front;          // > 0: ainda é poltrona
        // antes da neve chegar, o tecido congela: clareia, fica azulado e com cristais brilhando
        float frost = 1.0 - smoothstep(0.02, 0.27, d);
        float lum = dot(c, vec3(0.30, 0.59, 0.11));
        float grain = vn(p * 70.0);
        vec3 ice = mix(vec3(0.10, 0.33, 0.62), vec3(0.62, 0.86, 1.0), clamp(lum * 1.6 + 0.42 * n + 0.38 * grain - 0.12, 0.0, 1.0));
        c = mix(c, ice, frost * 0.92);
        float spark = step(0.965, h31(floor(p * 170.0))) * frost;
        c += vec3(0.75, 0.92, 1.0) * spark * 0.8;
        // a beirada que está virando neve brilha
        float edge = 1.0 - smoothstep(0.0, 0.042, d);
        c = mix(c, vec3(0.86, 0.97, 1.0), edge * edge);
        a = clamp(0.5 + d / max(fwidth(d), 1e-5), 0.0, 1.0);
    }
    material.baseColor = vec4(c, a);
}
