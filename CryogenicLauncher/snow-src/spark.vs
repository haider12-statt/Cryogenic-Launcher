void materialVertex(inout MaterialVertexInputs material) {
    // cada partícula é um quadradinho virado pra câmera; k = canto (metros, já girado), brilho, tipo + quanto é branca
    vec4 k = getCustom0(); mat4 w = getWorldFromViewMatrix();
    material.worldPosition.xyz += w[0].xyz * k.x + w[1].xyz * k.y;
    material.look = vec4(material.uv0, k.z, k.w);
}
