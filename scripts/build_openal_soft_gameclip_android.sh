#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PIN="1e3764ed0622195b9fa1b67982daf93f5736420d"
WORK="${TMPDIR:-/tmp}/cryogenic-openal-soft-${PIN}"
NDK="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"
AAR="$ROOT/CryogenicLauncher/libs/openal-soft-release.aar"

if [[ -z "$NDK" || ! -f "$NDK/build/cmake/android.toolchain.cmake" ]]; then
  echo "Set ANDROID_NDK_HOME to the installed Android NDK." >&2
  exit 2
fi
if [[ ! -f "$AAR" ]]; then
  echo "Expected OpenAL AAR not found: $AAR" >&2
  exit 2
fi

if [[ ! -d "$WORK/.git" ]]; then
  git clone --no-checkout https://github.com/AngelAuraMC/openal-soft.git "$WORK"
fi
git -C "$WORK" fetch --depth 1 origin "$PIN"
git -C "$WORK" checkout --detach "$PIN"
python3 "$ROOT/scripts/patch_openal_soft_gameclip.py" "$WORK"

# Verify the shared queue before rebuilding the third-party audio library.
bash "$ROOT/scripts/test_gameclip_audio_queue.sh"

OUT="$ROOT/build/openal-soft-gameclip"
mkdir -p "$OUT"
mkdir -p "$ROOT/build/openal-soft-backup"
if [[ ! -f "$ROOT/build/openal-soft-backup/openal-soft-release.original.aar" ]]; then
  cp "$AAR" "$ROOT/build/openal-soft-backup/openal-soft-release.original.aar"
fi
for ABI in arm64-v8a armeabi-v7a; do
  BUILD="$OUT/cmake-$ABI"
  cmake -S "$WORK" -B "$BUILD" \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI="$ABI" -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_shared \
    -DCMAKE_BUILD_TYPE=Release -DLIBTYPE=SHARED \
    -DALSOFT_BACKEND_OPENSL=ON -DALSOFT_REQUIRE_OPENSL=ON -DALSOFT_BACKEND_OBOE=OFF \
    -DALSOFT_BACKEND_ALSA=OFF -DALSOFT_BACKEND_PULSEAUDIO=OFF \
    -DALSOFT_BACKEND_PIPEWIRE=OFF -DALSOFT_BACKEND_JACK=OFF \
    -DALSOFT_BACKEND_COREAUDIO=OFF -DALSOFT_BACKEND_WINMM=OFF \
    -DALSOFT_UTILS=OFF -DALSOFT_EXAMPLES=OFF -DALSOFT_TESTS=OFF \
    -DALSOFT_INSTALL=OFF -DALSOFT_INSTALL_CONFIG=OFF \
    -DALSOFT_INSTALL_HRTF_DATA=OFF -DALSOFT_INSTALL_AMBDEC_PRESETS=OFF
  cmake --build "$BUILD" --target OpenAL --parallel
  LIB="$(find -L "$BUILD" -name 'libopenal.so' -print -quit)"
  [[ -n "$LIB" ]] || { echo "libopenal.so missing for $ABI" >&2; exit 3; }
  NM="$(find "$NDK/toolchains/llvm/prebuilt" -type f -name llvm-nm -print -quit)"
  if [[ -z "$NM" ]]; then NM="$(command -v llvm-nm || command -v nm || true)"; fi
  [[ -n "$NM" ]] || { echo "llvm-nm/nm is required to verify the patched export" >&2; exit 4; }
  if ! "$NM" -D --defined-only "$LIB" | grep -q 'alcGameClipSetPcmTap'; then
    echo "Patched OpenAL export alcGameClipSetPcmTap is missing for $ABI" >&2
    exit 5
  fi
  mkdir -p "$OUT/$ABI"
  cp "$LIB" "$OUT/$ABI/libopenal.so"
done

python3 "$ROOT/scripts/replace_openal_in_aar.py" "$AAR" "$OUT"

# Verify the actual AAR payload, not only the intermediate build outputs.
VERIFY_DIR="$(mktemp -d)"
trap 'rm -rf "$VERIFY_DIR"' EXIT
python3 - "$AAR" "$VERIFY_DIR" <<'PY'
from pathlib import Path
import sys
import zipfile

aar = Path(sys.argv[1])
out = Path(sys.argv[2])
with zipfile.ZipFile(aar, "r") as archive:
    for abi in ("arm64-v8a", "armeabi-v7a"):
        entry = f"jni/{abi}/libopenal.so"
        try:
            payload = archive.read(entry)
        except KeyError:
            raise SystemExit(f"Patched OpenAL payload missing from AAR: {entry}")
        target = out / abi / "libopenal.so"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(payload)
PY

for ABI in arm64-v8a armeabi-v7a; do
  if ! "$NM" -D --defined-only "$VERIFY_DIR/$ABI/libopenal.so" | grep -q 'alcGameClipSetPcmTap'; then
    echo "Packaged AAR is missing alcGameClipSetPcmTap for $ABI" >&2
    exit 6
  fi
done

echo "Patched OpenAL libraries packaged and verified inside $AAR"
