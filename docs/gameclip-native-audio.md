# GameClip native Minecraft audio capture

## Source and current packaging

- The launcher currently consumes local AARs through `implementation(fileTree(... include *.jar, *.aar))` in `CryogenicLauncher/build.gradle.kts`.
- The OpenAL package is `CryogenicLauncher/libs/openal-soft-release.aar`; the archive contains `jni/arm64-v8a/libopenal.so`.
- The matching Android build recipe/source lineage was located in `AngelAuraMC/amethyst-prebuilt-libraries` at commit `bbe72131b4bae1cbe113728454b3e23eff17cc4c`.
- That repository pins `misc/openal-soft/openal-soft` to `AngelAuraMC/openal-soft` commit `1e3764ed0622195b9fa1b67982daf93f5736420d`.
- The pinned OpenAL Soft source reports version **1.24.3** in its CMakeLists.
- Its Android library recipe builds the OpenAL CMake project, but the Cryogenic app currently packages the resulting AAR as a prebuilt binary. Cryogenic does not currently build OpenAL from source.
- The OpenAL source carries the GNU Library General Public License v2 (LGPL-2.0), not the ordinary GPL. Any redistributed modified binary must retain the applicable notices and source/relinking compliance.

## Mixer tap point

The clean capture point is the Android playback backend after OpenAL Soft has mixed Minecraft's sources and immediately before the mixed PCM buffers are enqueued to Android.

In the pinned source, `alc/backends/opensl.cpp`, `OpenSLPlayback::mixerProc()` calls `mDevice->renderSamples(...)` for each ring-buffer segment, then queues those same buffers with `bufferQueue->Enqueue(...)`. A tap between those operations receives the already-mixed game output, rather than microphone input or individual source events.

The OpenSL backend configures signed 16-bit PCM and stereo output in this source path. The implementation must still report the actual channel count and sample rate from the active device rather than hard-code assumptions.

## Integration design

1. Rebuild the pinned OpenAL Soft source as an Android AAR with a small exported setter API for a PCM tap callback. The callback is invoked on the mixer thread with PCM bytes, frame count, channels, sample rate, and a monotonic timestamp.
2. Keep the callback real-time safe: copy into a bounded, preallocated single-producer/single-consumer queue only. No JNI calls, allocations, file I/O, MediaCodec calls, locks that can block, or waits on the OpenAL mixer thread.
3. Attach the launcher-native bridge to the OpenAL library when LWJGL's existing `ndlopen` hook loads it. Register the callback function pointer there; do not rely on global symbol visibility or guess a library load order.
4. Drain the native queue from a normal Kotlin worker thread, feed PCM to AAC-LC `MediaCodec`, and forward encoded AAC samples through the existing `GameClipAudioBridge.Sink` to `GameClipRecorder`.
5. Use one monotonic clock domain for audio and video. Timestamp audio by sample position plus a monotonic base; do not timestamp every chunk using the later time at which Kotlin happens to dequeue it.
6. Keep the current Android Playback Capture implementation as a temporary fallback until the native route passes device tests. Only then remove the MediaProjection consent/service path.

## Backend verification still required

OpenAL Soft's backend list prefers Oboe over OpenSL when Oboe is available. The located AAR build recipe does not declare an Oboe dependency or an `OBOE_SOURCE` directory, so OpenSL is the likely Android playback backend, but the exact backend in the shipped binary has not yet been proven. Before relying on an OpenSL-only tap, inspect runtime OpenAL diagnostics on the device or inspect the AAR's actual native build metadata/symbols.

If the device selects Oboe, implement the equivalent tap in `alc/backends/oboe.cpp` at `OboePlayback::onAudioReady()`, immediately after `renderSamples()` and before returning to Oboe.

## Performance and correctness requirements

- The audio callback must never block the mixer thread. On queue overflow, drop a bounded chunk and expose a diagnostic counter; never stall Minecraft audio.
- The PCM staging queue should be small and bounded (for example, about 0.5–1 second), while the existing encoded AAC replay ring remains bounded by the configured replay duration.
- AAC encoding and MP4 muxing stay on worker/executor threads.
- Disable the tap without changing OpenAL playback when GameClip is stopped.
- Preserve sample ordering and PTS continuity across queue wrap; report discontinuities rather than silently presenting corrupted audio as continuous.
- Test music, sound effects, pause/menu transitions, sample-rate changes, audio-device changes, and repeated start/stop.
- Measure frame pacing and audio-thread time on the target POCO F6 Pro. Native capture avoids MediaProjection consent but is not automatically zero-cost.

## Current implementation status

The launcher-side native PCM path is now present on branch `gameclip-studio-simple`:

- `gameclip_audio_queue.c/.h`: fixed-capacity SPSC queue (63 usable packets, up to 8192 PCM bytes per packet), drop counters, written/read counters, queue high-water diagnostics, and an atomic enable switch. PCM copies are disabled when capture stops; the producer uses bounded copies and atomics only.
- `gameclip_audio_jni.c`: JNI consumer that copies queued PCM to a worker-owned byte array; it does not call JNI from the OpenAL mixer callback.
- `GameClipNativeAudioCapture.kt`: dedicated audio-priority worker drains PCM and encodes AAC-LC through `MediaCodec`, preserving the native monotonic timestamp for muxing. Worker state is reported separately from tap registration and lifetime PCM counters.
- Manual recordings mark audio as expected as soon as the native worker starts. The MP4 muxer waits up to 2.5 seconds for AAC format; if no format arrives, it finalizes video-only rather than leaving a `.part` file or failing the recording.
- `GameClipIpcServer.kt`: starts the native audio consumer alongside video capture and forwards AAC output to `GameClipRecorder`.
- `lwjgl_dlopen_hook.c`: when LWJGL loads an OpenAL library, it resolves `alcGameClipSetPcmTap` on that exact handle and registers the queue producer. Unpatched OpenAL remains load-compatible.
- `scripts/patch_openal_soft_gameclip.py`: patches the pinned OpenAL Soft 1.24.3 source at the OpenSL and Oboe mixer output points, and adds `alcGameClipSetPcmTap` to `libopenal.version` so `dlsym()` can actually resolve the setter.
- `scripts/build_openal_soft_gameclip_android.sh`: reproducibly checks out the pinned source, builds Android OpenSL libraries for arm64-v8a and armeabi-v7a, then replaces/adds the corresponding native payloads in the existing AAR.
- `tests/gameclip_audio_queue_test.c` and `scripts/test_gameclip_audio_queue.sh`: host-side tests for PCM copy integrity, metadata, ring capacity, overflow, packet-size validation, and high-water diagnostics. Run with `bash scripts/test_gameclip_audio_queue.sh`.
- The MediaProjection prompt flow has been removed from VMActivity, and `RECORD_AUDIO` plus `FOREGROUND_SERVICE_MICROPHONE` have been removed from the manifest. The old projection capture classes remain as source only; they are not started and cannot silently fall back to microphone/audio playback capture.

**Packaging and runtime verification:** the native verification workflow builds patched OpenAL for arm64-v8a and armeabi-v7a, checks the exported tap symbol, compiles the launcher Kotlin/native bridge, and commits the resulting AAR to this branch. Source-side verification does not prove the Android runtime loads that AAR or that the device receives audible PCM. A target-device test must confirm `tap=registered`, `pcm=seen`, increasing written/read counters, an AAC audio track in the MP4, audible playback, and stable Minecraft frame pacing.

A successful source build alone would not prove audio capture works; the device test must confirm nonzero PCM counters, audible AAC in exported clips, no queue overruns under normal play, and stable Minecraft playback on the POCO F6 Pro.

## Loader hook and reproducible source-build findings

- The current ndlopen_bugfix() in CryogenicLauncher/src/main/jni/lwjgl_dlopen_hook.c calls dlopen(filename, mode) and returns that exact handle to LWJGL. This is a better attachment point than RTLD_DEFAULT: after a successful load whose filename identifies OpenAL, the launcher can resolve the exported tap-registration function with dlsym(handle, ...) and register the native queue callback against that specific library instance.
- The current hook now checks the returned handle, detects OpenAL paths, resolves `alcGameClipSetPcmTap` on that exact handle, and registers `gameclip_audio_queue_write`. Older/unpatched OpenAL remains load-compatible; runtime logs distinguish a registered tap from an unpatched library. Repeated calls only replace the same atomic callback pointer.
- The upstream Android library recipe is a Gradle Android library module whose externalNativeBuild.cmake.path points into the pinned openal-soft/CMakeLists.txt; the source is a git submodule at the exact commit listed above. This gives us a reproducible build model, but it is not yet wired into Cryogenic.
- The Cryogenic repository currently has no .gitmodules file. If we vendor OpenAL as a submodule, CI checkout must explicitly use submodules: recursive; the existing GameClip workflow checkout does not do that. An alternative is to fetch a pinned source archive in a dedicated build step and verify its SHA before configuring CMake.
- OpenAL Soft 1.24.3 enables Oboe by default, but only compiles that backend if an Oboe source tree or discoverable Oboe package is present. The GameClip build explicitly disables Oboe and enables OpenSL. It now also sets `ALSOFT_REQUIRE_OPENSL=ON`, so CMake must fail rather than silently produce a library without the patched playback backend.
- The OpenSL tap must copy each rendered ring-buffer segment before mRing->writeAdvance(todo) and before that storage can be reused; copying after the Android enqueue is too late to assume the buffer lifetime. The Oboe equivalent is immediately after renderSamples() in OboePlayback::onAudioReady().
- The native verification workflow is scoped to `gameclip-studio-simple`; it rebuilds the pinned OpenAL library and compiles the launcher without producing an APK. The debug APK workflow remains unchanged and is not triggered by this branch.
