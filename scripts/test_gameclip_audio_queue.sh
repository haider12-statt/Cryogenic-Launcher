#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CC="${CC:-cc}"
OUT="${TMPDIR:-/tmp}/gameclip-audio-queue-test"
"$CC" -std=c11 -O2 -Wall -Wextra -Werror \
  "$ROOT/CryogenicLauncher/src/main/jni/ctxbridges/gameclip_audio_queue.c" \
  "$ROOT/tests/gameclip_audio_queue_test.c" -o "$OUT"
python3 "$ROOT/tests/test_openal_patcher.py"
"$OUT"
