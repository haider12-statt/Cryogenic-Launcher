#ifndef CRYOGENIC_GAMECLIP_CAPTURE_H
#define CRYOGENIC_GAMECLIP_CAPTURE_H

#include <EGL/egl.h>

/* Called on the active Minecraft EGL render thread immediately before present. */
void gameclip_capture_frame(EGLDisplay display, EGLConfig config,
                            EGLContext game_context, EGLSurface game_surface);

/* Must be called on the render thread while the game's EGL context is current. */
void gameclip_set_target_fps(int fps);

void gameclip_capture_release(EGLDisplay display, EGLContext game_context,
                              EGLSurface game_surface);

#endif
