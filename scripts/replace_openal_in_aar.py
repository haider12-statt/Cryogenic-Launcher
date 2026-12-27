#!/usr/bin/env python3
"""Replace/add OpenAL native payloads in the existing AAR, preserving its other contents."""
from pathlib import Path
import os
import sys
import tempfile
import zipfile

aar = Path(sys.argv[1]).resolve()
built = Path(sys.argv[2]).resolve()
abis = ("arm64-v8a", "armeabi-v7a")
replacements = {f"jni/{abi}/libopenal.so": built / abi / "libopenal.so" for abi in abis}
for entry, source in replacements.items():
    if not source.is_file():
        raise SystemExit(f"Missing patched native library: {source}")

fd, tmp_name = tempfile.mkstemp(prefix="openal-gameclip-", suffix=".aar", dir=str(aar.parent))
os.close(fd)
tmp = Path(tmp_name)
try:
    with zipfile.ZipFile(aar, "r") as src, zipfile.ZipFile(tmp, "w") as dst:
        existing = set(src.namelist())
        for info in src.infolist():
            if info.filename in replacements:
                dst.writestr(info, replacements[info.filename].read_bytes())
            else:
                dst.writestr(info, src.read(info.filename))
        for entry, source in replacements.items():
            if entry not in existing:
                info = zipfile.ZipInfo(entry)
                info.compress_type = zipfile.ZIP_STORED
                dst.writestr(info, source.read_bytes())
    os.replace(tmp, aar)
except Exception:
    tmp.unlink(missing_ok=True)
    raise
