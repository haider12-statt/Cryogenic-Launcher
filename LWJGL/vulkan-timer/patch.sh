#!/bin/bash
# Recompila o CryoGpuTimer e coloca ele nos lwjgl-vulkan.jar do launcher (rodar quando o jar ou o medidor mudar).
# Depois: ./gradlew :LWJGL:buildLwjgl, que leva os jars para os assets.
set -e
cd "$(dirname "$0")"
TMP="$(mktemp -d)"
#qualquer ASM 5 ou mais novo (o Gradle já baixa um)
ASM="${ASM:-$(find "${GRADLE_USER_HOME:-$HOME/.gradle}" -name "asm-9*.jar" ! -name "*sources*" | head -1)}"
javac -nowarn -d "$TMP/tool" -cp "$ASM" PatchVulkan.java
for V in 3.3.3 3.4.1; do
  L="$PWD/../$V/libs/$V"
  javac -nowarn --release 8 -d "$TMP/$V" -cp "$L/lwjgl-vulkan.jar:$L/lwjgl.jar" CryoGpuTimer.java
  java -cp "$TMP/tool:$ASM" PatchVulkan "$L/lwjgl-vulkan.jar" "$TMP/$V"
done
rm -r "$TMP"
