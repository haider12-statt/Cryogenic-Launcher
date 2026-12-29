void materialVertex(inout MaterialVertexInputs material) {
    highp mat4 m = getWorldFromModelMatrix(); highp mat3 r = mat3(normalize(m[0].xyz), normalize(m[1].xyz), normalize(m[2].xyz));
    // surgindo: seed = quanto a bolinha de luz cresceu, open = quanto ela já se esticou no formato do botão
    highp float open = materialParams.open; highp float seed = materialParams.seed; highp vec3 q = getPosition().xyz;
    float side = q.x < 0.0 ? -1.0 : 1.0; highp float cap = max(abs(q.x) - 0.147, 0.0);
    highp vec3 b = vec3(side * (min(abs(q.x), 0.147) * open + cap * seed), q.y * seed, q.z * seed * mix(2.1, 1.0, clamp(open, 0.0, 1.0)));
    material.worldPosition.xyz += mat3(m) * (b - q);
    material.obj = vec4(b, 1.0);
    material.nrm = getCustom0();
    // enquanto é bolinha, a frente é redonda
    float ball = 1.0 - clamp(open * 1.6, 0.0, 1.0); material.nrm.xy += vec2(side * cap, q.y) / 0.078 * 1.3 * ball * step(0.0, q.z);
    material.eye = vec4((getUserWorldFromWorldMatrix() * vec4(getWorldCameraPosition(), 1.0)).xyz - (getUserWorldFromWorldMatrix() * material.worldPosition).xyz, 0.0);
    material.eye.xyz = material.eye.xyz * r;                              // para o espaço do botão
    material.lit = vec4(normalize(vec3(-0.42, 0.80, 0.62)) * r, 0.0);    // a luz fica parada na sala: o reflexo passeia quando ele vira
}
