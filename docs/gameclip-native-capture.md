# GameClip native capture integration

## Current launcher-side pieces

- `bridge/GameClipRecorder.java` creates an AVC surface-input encoder and an MP4 muxer.
- It asks the installed GameClip companion provider for a private destination file descriptor. The companion owns the file; Cryogenic writes through the returned descriptor.
- `ZLBridge.setGameClipInputSurface(Surface)` hands the encoder Surface to native code.
- `egl_bridge.c` converts that Java Surface to an acquired `ANativeWindow` and stores it behind a mutex.
- `gl_bridge.h` exposes `gameclip_acquire_encoder_window()` so the EGL render-thread adapter can safely obtain its own native-window reference.

The recorder is not exposed in the in-game UI yet. The Java encoder class is infrastructure, not a claim that gameplay frames are currently recorded.

## Remaining capture work

The EGL adapter must run on the existing Minecraft render thread, acquire the encoder native window, create a compatible EGL window surface and a context sharing the game's context, then transfer the final Minecraft framebuffer into a shared texture and draw that texture to the encoder surface. It must restore the game's EGL context/surface before the normal swap and release all EGL/ANativeWindow resources on stop, renderer change, or surface recreation.

The first adapter target is the `EGL_GL` route. OSMesa, VirGL server-present, and native Vulkan have distinct frame paths and must not be treated as supported merely because the encoder Surface is available.

## Lifecycle requirements

- Never make the encoder EGL context current on the Compose/UI thread.
- Never release the encoder Surface or descriptor while the native renderer still references the ANativeWindow.
- Handle surface replacement and renderer shutdown without destroying a current EGL context from another thread.
- Stop must signal MediaCodec EOS, drain the encoder, stop the muxer, then close the descriptor.
- No Android screen capture or MediaProjection is used; the intended source is the Minecraft render output only.
