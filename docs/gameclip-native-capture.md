# GameClip native capture integration

## Implemented launcher-side path

- `GameClipRecorder.kt` owns a surface-input AVC `MediaCodec`, drains encoded samples, maintains a bounded replay ring, and muxes manual/replay clips to MP4.
- `GameClipIpcServer.kt` runs in the `:game` process. It publishes a per-session loopback port and random token under `config/gameclip/bridge.properties`, authenticates the Fabric client, and handles status, recording, and replay commands.
- `ZLBridge.setGameClipInputSurface(Surface)` passes the encoder surface to native code. Native code converts it to an acquired `ANativeWindow` and synchronizes detach/EOS against in-flight render submissions.
- `gl_bridge.c` invokes `gameclip_capture_frame()` on the Minecraft render thread immediately before the normal EGL present.
- `gameclip_capture.c` creates an EGL window surface and a context sharing the game's context, copies the current framebuffer into a shared texture, draws it to the encoder surface, submits a monotonic presentation timestamp, swaps the encoder surface, and restores the Minecraft context before the game's normal swap.
- The companion provider owns pending `.part` files and only exposes completed MP4 files to the GameClip library after the muxer has finalized them.
- The companion settings (720p/1080p, 30/60 FPS, 30/60/120-second replay) are read when a Minecraft session starts. If the preferred encoder profile fails, the launcher retries with 720p30.
- Fabric controls: F8 toggles manual recording, F6 saves the configured instant replay, and F7 toggles the in-game GameClip HUD.

## Renderer scope

The first supported route is the launcher's **Krypton Wrapper** renderer (`opengles3`), which uses the EGL/OpenGL ES render bridge. The capture path checks the active context and disables itself for a non-OpenGL-ES context.

This implementation does **not** claim support for OSMesa, VirGL, Zink, or native Vulkan frame paths. Those routes require their own final-frame integration. MobileGlues is not the current target.

## Verification and known limits

- CI builds against Android API 37.0 because the current AndroidX dependency graph requires API 37; the APK targetSdk and minSdk are unchanged.
- The native/Kotlin compile-verification workflow checks source compilation only; it is not device validation.
- The arm64 debug workflow builds a Build-32-compatible APK, then checks the package ID, version, and stable debug signing certificate before uploading the artifact.
- A successful build cannot prove that the active Krypton driver accepts shared EGL contexts or that the copied framebuffer is the final, single-sample image. Those require an on-device run and inspection of the GameClip EGL diagnostics.
- The game EGL config is selected as Android-recordable when the active EGL implementation advertises `EGL_ANDROID_recordable`; the capture backend refuses to create an encoder surface from a non-recordable config.
- The framebuffer copy explicitly selects the default window framebuffer and restores the previous binding. The encoder draw uses a centered fit viewport, preserving the game's aspect ratio with black bars rather than stretching.
- The initial implementation uses `glFinish()` after the framebuffer copy for conservative cross-context synchronization. This can add GPU stalls; performance and frame pacing must be measured on the target device before considering the path production-ready.
- Multisampled or non-default framebuffer configurations may need an explicit resolve step. The current path must be treated as unvalidated for such configurations.
- The launcher does not capture Android UI or use MediaProjection; it intends to encode Minecraft render output only.

## Lifecycle and safety

- Encoder EGL objects are created and used only on the Minecraft render thread, never on the Compose/UI thread.
- The native-window handoff tracks in-flight submissions so detaching the encoder surface cannot race a frame currently being submitted.
- The render adapter restores the game's EGL context before the normal game swap and rebuilds its shared context when the game EGL context changes.
- Stop detaches the encoder surface, waits for in-flight native submissions, signals MediaCodec EOS, drains the encoder, finalizes MP4, and closes the descriptor.
- Runtime validation is still required for surface recreation, renderer shutdown, encoder fallback, replay finalization, and playback/export on the target Android device.
