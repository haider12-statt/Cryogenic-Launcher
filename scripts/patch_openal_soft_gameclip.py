#!/usr/bin/env python3
"""Apply the Cryogenic native PCM tap to the pinned OpenAL Soft source."""
from pathlib import Path
import sys

root = Path(sys.argv[1]).resolve()

def edit(rel, old, new):
    path = root / rel
    data = path.read_text()
    if new in data:
        return
    if old not in data:
        raise SystemExit(f"Patch anchor not found in {rel}: {old[:100]!r}")
    path.write_text(data.replace(old, new, 1))

header = """#pragma once
#include <atomic>
#include <cstdint>
#include <time.h>

extern "C" {\ntypedef int (*GameClipPcmTap)(const int16_t *, uint32_t, uint32_t, uint32_t, uint64_t);\n}
inline std::atomic<GameClipPcmTap> gGameClipPcmTap{nullptr};

inline uint64_t gameclipMonotonicNs() noexcept {
    timespec ts{};
    if(clock_gettime(CLOCK_MONOTONIC, &ts) != 0) return 0;
    return static_cast<uint64_t>(ts.tv_sec) * 1000000000ull +
        static_cast<uint64_t>(ts.tv_nsec);
}

inline void gameclipSubmitPcm(const int16_t *pcm, uint32_t frames,
                              uint32_t rate, uint32_t channels,
                              uint64_t timestampNs) noexcept {
    const auto tap = gGameClipPcmTap.load(std::memory_order_acquire);
    if(tap != nullptr) (void)tap(pcm, frames, rate, channels, timestampNs);
}
"""
(root / "alc/gameclip_tap.h").write_text(header)

edit("alc/alc.cpp",
     '#include "version.h"\n',
     '#include "version.h"\n#include "gameclip_tap.h"\n')
edit("alc/alc.cpp",
     '#include "version.h"\n#include "gameclip_tap.h"\n',
     """#include "version.h"
#include "gameclip_tap.h"

extern "C" __attribute__((visibility("default")))
void alcGameClipSetPcmTap(GameClipPcmTap tap) noexcept
{
    gGameClipPcmTap.store(tap, std::memory_order_release);
}
""")

edit("libopenal.version",
     'alcGetStringiSOFT;\\n',
     'alcGetStringiSOFT;\\nalcGameClipSetPcmTap;\\n')

edit("alc/backends/opensl.cpp",
     '#include <array>\n',
     '#include <algorithm>\n#include <array>\n')
edit("alc/backends/opensl.cpp",
     '#include "ringbuffer.h"\n',
     '#include "ringbuffer.h"\n#include "../gameclip_tap.h"\n')
edit("alc/backends/opensl.cpp",
     """        const auto todo = size_t{data[0].len + data[1].len};
        mRing->writeAdvance(todo);""",
     """        /* Copy rendered PCM before the OpenSL ring storage is published/reused. */
        const auto tapStartNs = gameclipMonotonicNs();
        auto tapVector = [&](const auto &segment, uint64_t baseFrame) {
            const auto *pcm = reinterpret_cast<const int16_t*>(segment.buf);
            const uint64_t totalFrames = static_cast<uint64_t>(segment.len) *
                mDevice->mUpdateSize;
            for(uint64_t offset = 0; offset < totalFrames;) {
                const uint32_t frames = static_cast<uint32_t>(
                    std::min<uint64_t>(2048u, totalFrames - offset));
                const uint64_t timestamp = tapStartNs +
                    (baseFrame + offset) * 1000000000ull / mDevice->mSampleRate;
                gameclipSubmitPcm(pcm + offset * 2u, frames,
                    mDevice->mSampleRate, 2u, timestamp);
                offset += frames;
            }
        };
        tapVector(data[0], 0u);
        tapVector(data[1], static_cast<uint64_t>(data[0].len) * mDevice->mUpdateSize);

        const auto todo = size_t{data[0].len + data[1].len};
        mRing->writeAdvance(todo);""")

edit("alc/backends/oboe.cpp",
     '#include <cassert>\n',
     '#include <algorithm>\n#include <cassert>\n#include <cmath>\n')
edit("alc/backends/oboe.cpp",
     '#include "ringbuffer.h"\n',
     '#include "ringbuffer.h"\n#include "../gameclip_tap.h"\n')
edit("alc/backends/oboe.cpp",
     """    mDevice->renderSamples(audioData, static_cast<uint32_t>(numFrames),
        static_cast<uint32_t>(numChannels));
    return oboe::DataCallbackResult::Continue;""",
     """    mDevice->renderSamples(audioData, static_cast<uint32_t>(numFrames),
        static_cast<uint32_t>(numChannels));

    /* Bounded callback work only: no JNI, locks, or heap allocation. */
    if(numChannels == 1 || numChannels == 2) {
        constexpr uint32_t MaxFramesPerPacket{2048};
        const uint32_t channels = static_cast<uint32_t>(numChannels);
        const uint32_t totalFrames = static_cast<uint32_t>(numFrames);
        const uint32_t rate = static_cast<uint32_t>(oboeStream->getSampleRate());
        const uint64_t startNs = gameclipMonotonicNs();
        if(oboeStream->getFormat() == oboe::AudioFormat::I16) {
            const auto *pcm = static_cast<const int16_t*>(audioData);
            for(uint32_t offset = 0; offset < totalFrames;) {
                const uint32_t frames = std::min(MaxFramesPerPacket, totalFrames - offset);
                const uint64_t timestamp = startNs +
                    static_cast<uint64_t>(offset) * 1000000000ull / rate;
                gameclipSubmitPcm(pcm + static_cast<size_t>(offset) * channels,
                    frames, rate, channels, timestamp);
                offset += frames;
            }
        } else if(oboeStream->getFormat() == oboe::AudioFormat::Float) {
            int16_t converted[MaxFramesPerPacket * 2u];
            const auto *source = static_cast<const float*>(audioData);
            for(uint32_t offset = 0; offset < totalFrames;) {
                const uint32_t frames = std::min(MaxFramesPerPacket, totalFrames - offset);
                const size_t count = static_cast<size_t>(frames) * channels;
                for(size_t i = 0; i < count; ++i) {
                    const float value = std::clamp(
                        source[static_cast<size_t>(offset) * channels + i], -1.0f, 1.0f);
                    const float scale = value < 0.0f ? 32768.0f : 32767.0f;
                    converted[i] = static_cast<int16_t>(std::lrint(value * scale));
                }
                const uint64_t timestamp = startNs +
                    static_cast<uint64_t>(offset) * 1000000000ull / rate;
                gameclipSubmitPcm(converted, frames, rate, channels, timestamp);
                offset += frames;
            }
        }
    }
    return oboe::DataCallbackResult::Continue;""")

print("Patched OpenAL Soft source:", root)
