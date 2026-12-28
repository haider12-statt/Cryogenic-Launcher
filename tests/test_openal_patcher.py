#!/usr/bin/env python3
from pathlib import Path
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[1]
patcher = root / "scripts/patch_openal_soft_gameclip.py"

with tempfile.TemporaryDirectory(prefix="gameclip-openal-patch-test-") as temp:
    source = Path(temp)
    (source / "alc/backends").mkdir(parents=True)
    (source / "alc/alc.cpp").write_text('#include "version.h"\n')
    (source / "libopenal.version").write_text(
        "alcGetStringiSOFT;\nlocal: *;\n};\n"
    )
    (source / "alc/backends/opensl.cpp").write_text(
        '#include <array>\n#include "ringbuffer.h"\n'
        "        const auto todo = size_t{data[0].len + data[1].len};\n"
        "        mRing->writeAdvance(todo);\n"
    )
    (source / "alc/backends/oboe.cpp").write_text(
        '#include <cassert>\n#include "ringbuffer.h"\n'
        "    mDevice->renderSamples(audioData, static_cast<uint32_t>(numFrames),\n"
        "        static_cast<uint32_t>(numChannels));\n"
        "    return oboe::DataCallbackResult::Continue;\n"
    )

    subprocess.run([sys.executable, str(patcher), str(source)], check=True)
    subprocess.run([sys.executable, str(patcher), str(source)], check=True)

    header = (source / "alc/gameclip_tap.h").read_text()
    alc = (source / "alc/alc.cpp").read_text()
    version = (source / "libopenal.version").read_text()
    opensl = (source / "alc/backends/opensl.cpp").read_text()
    oboe = (source / "alc/backends/oboe.cpp").read_text()

    assert 'extern "C" {\ntypedef' in header
    assert alc.count("alcGameClipSetPcmTap") == 1
    assert version.count("alcGameClipSetPcmTap;") == 1
    assert opensl.count("gameclipSubmitPcm") == 1
    assert oboe.count("gameclipSubmitPcm") == 2

print("OpenAL patcher tests passed")
