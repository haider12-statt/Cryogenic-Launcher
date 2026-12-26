#include "gameclip_capture.h"
#include "egl_loader.h"
#include "gl_bridge.h"

#include <GLES2/gl2.h>
#include <android/log.h>
#include <android/native_window.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

typedef EGLBoolean (EGLAPIENTRYP GameClipPresentationTimeProc)(
        EGLDisplay dpy, EGLSurface surface, int64_t time);

#define GAMECLIP_TAG "GameClipNative"
#define GAMECLIP_DEFAULT_TARGET_FPS 30

#ifndef EGL_RECORDABLE_ANDROID
#define EGL_RECORDABLE_ANDROID 0x3142
#endif

static ANativeWindow *encoder_window;
static EGLSurface encoder_surface = EGL_NO_SURFACE;
static EGLContext encoder_context = EGL_NO_CONTEXT;
static EGLContext shared_game_context = EGL_NO_CONTEXT;
static GLuint shared_frame_texture;
static GLuint encoder_program;
static GLint encoder_position = -1;
static GLint encoder_texcoord = -1;
static GLint encoder_sampler = -1;
static int source_width;
static int source_height;
static int output_width;
static int output_height;
static bool disabled_for_current_surface;
static int64_t last_capture_ns;
static volatile int gameclip_target_fps = GAMECLIP_DEFAULT_TARGET_FPS;
static GameClipPresentationTimeProc egl_presentation_time_android;

static const char *VERTEX_SHADER =
        "attribute vec2 aPosition;\n"
        "attribute vec2 aTexCoord;\n"
        "varying vec2 vTexCoord;\n"
        "void main() { gl_Position = vec4(aPosition, 0.0, 1.0); vTexCoord = aTexCoord; }\n";

static const char *FRAGMENT_SHADER =
        "precision mediump float;\n"
        "varying vec2 vTexCoord;\n"
        "uniform sampler2D uTexture;\n"
        "void main() { gl_FragColor = texture2D(uTexture, vTexCoord); }\n";

static int64_t monotonic_ns(void) {
    struct timespec ts;
    if (clock_gettime(CLOCK_MONOTONIC, &ts) != 0) return 0;
    return (int64_t) ts.tv_sec * 1000000000LL + ts.tv_nsec;
}

static GLuint compile_shader(GLenum type, const char *source) {
    GLuint shader = glCreateShader(type);
    if (shader == 0) return 0;
    glShaderSource(shader, 1, &source, NULL);
    glCompileShader(shader);
    GLint compiled = GL_FALSE;
    glGetShaderiv(shader, GL_COMPILE_STATUS, &compiled);
    if (compiled != GL_TRUE) {
        GLint length = 0;
        glGetShaderiv(shader, GL_INFO_LOG_LENGTH, &length);
        char *log = length > 1 ? calloc((size_t) length, 1) : NULL;
        if (log != NULL) glGetShaderInfoLog(shader, length, NULL, log);
        __android_log_print(ANDROID_LOG_ERROR, GAMECLIP_TAG,
                "encoder shader compile failed: %s", log != NULL ? log : "no shader log");
        free(log);
        glDeleteShader(shader);
        return 0;
    }
    return shader;
}

static GLuint create_encoder_program(void) {
    GLuint vertex = compile_shader(GL_VERTEX_SHADER, VERTEX_SHADER);
    if (vertex == 0) return 0;
    GLuint fragment = compile_shader(GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
    if (fragment == 0) {
        glDeleteShader(vertex);
        return 0;
    }
    GLuint program = glCreateProgram();
    if (program == 0) {
        glDeleteShader(vertex);
        glDeleteShader(fragment);
        return 0;
    }
    glAttachShader(program, vertex);
    glAttachShader(program, fragment);
    glBindAttribLocation(program, 0, "aPosition");
    glBindAttribLocation(program, 1, "aTexCoord");
    glLinkProgram(program);
    glDeleteShader(vertex);
    glDeleteShader(fragment);

    GLint linked = GL_FALSE;
    glGetProgramiv(program, GL_LINK_STATUS, &linked);
    if (linked != GL_TRUE) {
        GLint length = 0;
        glGetProgramiv(program, GL_INFO_LOG_LENGTH, &length);
        char *log = length > 1 ? calloc((size_t) length, 1) : NULL;
        if (log != NULL) glGetProgramInfoLog(program, length, NULL, log);
        __android_log_print(ANDROID_LOG_ERROR, GAMECLIP_TAG,
                "encoder shader link failed: %s", log != NULL ? log : "no program log");
        free(log);
        glDeleteProgram(program);
        return 0;
    }
    return program;
}

static void destroy_encoder_objects(EGLDisplay display, EGLContext game_context,
                                    EGLSurface game_surface, bool release_window) {
    if (encoder_context != EGL_NO_CONTEXT && encoder_surface != EGL_NO_SURFACE) {
        if (eglMakeCurrent_p(display, encoder_surface, encoder_surface, encoder_context)) {
            if (encoder_program != 0) glDeleteProgram(encoder_program);
            encoder_program = 0;
        }
    }

    if (game_context != EGL_NO_CONTEXT && game_surface != EGL_NO_SURFACE) {
        eglMakeCurrent_p(display, game_surface, game_surface, game_context);
        if (shared_frame_texture != 0 && shared_game_context == game_context) {
            glDeleteTextures(1, &shared_frame_texture);
        }
    }
    shared_frame_texture = 0;
    source_width = 0;
    source_height = 0;
    encoder_position = -1;
    encoder_texcoord = -1;
    encoder_sampler = -1;

    if (encoder_context != EGL_NO_CONTEXT || encoder_surface != EGL_NO_SURFACE) {
        eglMakeCurrent_p(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        if (encoder_surface != EGL_NO_SURFACE) eglDestroySurface_p(display, encoder_surface);
        if (encoder_context != EGL_NO_CONTEXT) eglDestroyContext_p(display, encoder_context);
    }
    encoder_surface = EGL_NO_SURFACE;
    encoder_context = EGL_NO_CONTEXT;
    shared_game_context = EGL_NO_CONTEXT;
    encoder_program = 0;
    output_width = 0;
    output_height = 0;

    if (game_context != EGL_NO_CONTEXT && game_surface != EGL_NO_SURFACE) {
        eglMakeCurrent_p(display, game_surface, game_surface, game_context);
    }
    if (release_window && encoder_window != NULL) {
        ANativeWindow_release(encoder_window);
        encoder_window = NULL;
    }
    last_capture_ns = 0;
}

static bool create_encoder_context(EGLDisplay display, EGLConfig config,
                                   EGLContext game_context, EGLSurface game_surface) {
    const char *version = (const char *) glGetString(GL_VERSION);
    if (version == NULL || strstr(version, "OpenGL ES") == NULL) {
        __android_log_print(ANDROID_LOG_ERROR, GAMECLIP_TAG,
                "capture disabled: active renderer context is not OpenGL ES (%s)",
                version != NULL ? version : "unknown");
        return false;
    }

    EGLint recordable = EGL_FALSE;
    if (eglGetConfigAttrib_p == NULL
            || eglGetConfigAttrib_p(display, config, EGL_RECORDABLE_ANDROID, &recordable) != EGL_TRUE
            || recordable != EGL_TRUE) {
        __android_log_print(ANDROID_LOG_ERROR, GAMECLIP_TAG,
                "capture disabled: selected game EGL config is not Android-recordable");
        return false;
    }

    int client_version = strstr(version, "OpenGL ES 3") != NULL ? 3 : 2;
    const EGLint context_attributes[] = {
            EGL_CONTEXT_CLIENT_VERSION, client_version,
            EGL_NONE
    };
    if (eglBindAPI_p(EGL_OPENGL_ES_API) != EGL_TRUE) {
        __android_log_print(ANDROID_LOG_ERROR, GAMECLIP_TAG,
                "capture could not bind OpenGL ES API: 0x%x", eglGetError_p());
        return false;
    }

    encoder_surface = eglCreateWindowSurface_p(display, config, encoder_window, NULL);
    if (encoder_surface == EGL_NO_SURFACE) {
        __android_log_print(ANDROID_LOG_ERROR, GAMECLIP_TAG,
                "capture could not create encoder EGL surface: 0x%x", eglGetError_p());
        return false;
    }

    encoder_context = eglCreateContext_p(display, config, game_context, context_attributes);
    if (encoder_context == EGL_NO_CONTEXT && client_version > 2) {
        const EGLint fallback_attributes[] = {
                EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL_NONE
        };
        __android_log_print(ANDROID_LOG_WARN, GAMECLIP_TAG,
                "GLES%d shared context failed; retrying with GLES2: 0x%x",
                client_version, eglGetError_p());
        encoder_context = eglCreateContext_p(display, config, game_context, fallback_attributes);
    }
    if (encoder_context == EGL_NO_CONTEXT) {
        __android_log_print(ANDROID_LOG_ERROR, GAMECLIP_TAG,
                "capture could not create shared EGL context: 0x%x", eglGetError_p());
        return false;
    }

    /* Viewport sizing is calculated after the encoder surface dimensions are known. */

    if (!eglMakeCurrent_p(display, encoder_surface, encoder_surface, encoder_context)) {
        __android_log_print(ANDROID_LOG_ERROR, GAMECLIP_TAG,
                "capture could not make encoder context current: 0x%x", eglGetError_p());
        return false;
    }
    if (eglSwapInterval_p != NULL) eglSwapInterval_p(display, 0);
    if (egl_presentation_time_android == NULL && eglGetProcAddress_p != NULL) {
        egl_presentation_time_android = (GameClipPresentationTimeProc)
                eglGetProcAddress_p("eglPresentationTimeANDROID");
    }

    encoder_program = create_encoder_program();
    if (encoder_program == 0) return false;
    encoder_position = glGetAttribLocation(encoder_program, "aPosition");
    encoder_texcoord = glGetAttribLocation(encoder_program, "aTexCoord");
    encoder_sampler = glGetUniformLocation(encoder_program, "uTexture");
    if (encoder_position < 0 || encoder_texcoord < 0 || encoder_sampler < 0) return false;

    EGLint width = 0;
    EGLint height = 0;
    if (!eglQuerySurface_p(display, encoder_surface, EGL_WIDTH, &width)
            || !eglQuerySurface_p(display, encoder_surface, EGL_HEIGHT, &height)
            || width <= 0 || height <= 0) {
        __android_log_print(ANDROID_LOG_ERROR, GAMECLIP_TAG,
                "capture encoder surface has invalid dimensions: %d x %d", width, height);
        return false;
    }
    output_width = width;
    output_height = height;
    shared_game_context = game_context;

    if (!eglMakeCurrent_p(display, game_surface, game_surface, game_context)) {
        __android_log_print(ANDROID_LOG_ERROR, GAMECLIP_TAG,
                "capture could not restore Minecraft EGL context: 0x%x", eglGetError_p());
        return false;
    }
    __android_log_print(ANDROID_LOG_INFO, GAMECLIP_TAG,
            "GPU capture bridge ready: shared GLES%d context, encoder surface %d x %d",
            client_version, output_width, output_height);
    return true;
}

static bool copy_game_frame_to_shared_texture(int width, int height) {
    if (shared_frame_texture == 0) glGenTextures(1, &shared_frame_texture);
    if (shared_frame_texture == 0) return false;

    GLint previous_active = GL_TEXTURE0;
    GLint previous_binding = 0;
    glGetIntegerv(GL_ACTIVE_TEXTURE, &previous_active);
    glActiveTexture(GL_TEXTURE0);
    glGetIntegerv(GL_TEXTURE_BINDING_2D, &previous_binding);
    glBindTexture(GL_TEXTURE_2D, shared_frame_texture);
    GLenum preexisting_error = glGetError();
    if (preexisting_error != GL_NO_ERROR) {
        __android_log_print(ANDROID_LOG_WARN, GAMECLIP_TAG,
                "pre-existing GL error before capture copy: 0x%x", preexisting_error);
    }
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);

    if (source_width != width || source_height != height) {
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, width, height, 0,
                     GL_RGBA, GL_UNSIGNED_BYTE, NULL);
        source_width = width;
        source_height = height;
    }
    /* Capture the final window framebuffer, not an intermediate Minecraft FBO. */
    GLint previous_framebuffer = 0;
    glGetIntegerv(GL_FRAMEBUFFER_BINDING, &previous_framebuffer);
    glBindFramebuffer(GL_FRAMEBUFFER, 0);
    glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
    GLenum error = glGetError();
    glBindFramebuffer(GL_FRAMEBUFFER, (GLuint) previous_framebuffer);

    glBindTexture(GL_TEXTURE_2D, (GLuint) previous_binding);
    glActiveTexture((GLenum) previous_active);
    if (error != GL_NO_ERROR) {
        __android_log_print(ANDROID_LOG_ERROR, GAMECLIP_TAG,
                "GPU framebuffer copy failed: GL error 0x%x (source %d x %d)",
                error, width, height);
        return false;
    }

    /* Correctness-first fence for the first device feasibility pass. This is GPU-side;
       it does not read pixels back to CPU memory. Replace with EGL fences after validation. */
    glFinish();
    return true;
}

static bool render_shared_texture_to_encoder(EGLDisplay display) {
    const GLfloat positions[] = {
            -1.0f, -1.0f,  1.0f, -1.0f,
            -1.0f,  1.0f,  1.0f,  1.0f
    };
    const GLfloat texcoords[] = {
            0.0f, 0.0f,  1.0f, 0.0f,
            0.0f, 1.0f,  1.0f, 1.0f
    };

    if (!eglMakeCurrent_p(display, encoder_surface, encoder_surface, encoder_context)) {
        __android_log_print(ANDROID_LOG_ERROR, GAMECLIP_TAG,
                "could not switch to encoder context: 0x%x", eglGetError_p());
        return false;
    }

    /* Fit the game frame inside the encoder surface without stretching it. */
    float source_aspect = (float) source_width / (float) source_height;
    float output_aspect = (float) output_width / (float) output_height;
    int viewport_width = output_width;
    int viewport_height = output_height;
    if (source_aspect > output_aspect) {
        viewport_height = (int) ((float) output_width / source_aspect + 0.5f);
    } else {
        viewport_width = (int) ((float) output_height * source_aspect + 0.5f);
    }
    if (viewport_width < 1) viewport_width = 1;
    if (viewport_height < 1) viewport_height = 1;
    glViewport((output_width - viewport_width) / 2,
               (output_height - viewport_height) / 2,
               viewport_width, viewport_height);
    glDisable(GL_SCISSOR_TEST);
    glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
    glClear(GL_COLOR_BUFFER_BIT);
    glDisable(GL_BLEND);
    glDisable(GL_DEPTH_TEST);
    glDisable(GL_CULL_FACE);
    glUseProgram(encoder_program);
    glActiveTexture(GL_TEXTURE0);
    glBindTexture(GL_TEXTURE_2D, shared_frame_texture);
    glUniform1i(encoder_sampler, 0);
    glBindBuffer(GL_ARRAY_BUFFER, 0);
    glEnableVertexAttribArray((GLuint) encoder_position);
    glEnableVertexAttribArray((GLuint) encoder_texcoord);
    glVertexAttribPointer((GLuint) encoder_position, 2, GL_FLOAT, GL_FALSE, 0, positions);
    glVertexAttribPointer((GLuint) encoder_texcoord, 2, GL_FLOAT, GL_FALSE, 0, texcoords);
    glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    glDisableVertexAttribArray((GLuint) encoder_position);
    glDisableVertexAttribArray((GLuint) encoder_texcoord);
    glBindTexture(GL_TEXTURE_2D, 0);

    GLenum error = glGetError();
    if (error != GL_NO_ERROR) {
        __android_log_print(ANDROID_LOG_ERROR, GAMECLIP_TAG,
                "encoder GPU draw failed: GL error 0x%x", error);
        return false;
    }

    if (egl_presentation_time_android != NULL) {
        egl_presentation_time_android(display, encoder_surface,
                monotonic_ns());
    }
    if (!eglSwapBuffers_p(display, encoder_surface)) {
        __android_log_print(ANDROID_LOG_ERROR, GAMECLIP_TAG,
                "encoder EGL swap failed: 0x%x", eglGetError_p());
        return false;
    }
    return true;
}

void gameclip_capture_frame(EGLDisplay display, EGLConfig config,
                            EGLContext game_context, EGLSurface game_surface) {
    ANativeWindow *window = gameclip_acquire_encoder_window();
    if (window == NULL) {
        if (encoder_window != NULL) {
            destroy_encoder_objects(display, game_context, game_surface, true);
            disabled_for_current_surface = false;
        }
        return;
    }

    if (window != encoder_window) {
        destroy_encoder_objects(display, game_context, game_surface, true);
        encoder_window = window;
        /* Keep a separate reference for the encoder EGLSurface after this frame ends. */
        ANativeWindow_acquire(encoder_window);
        disabled_for_current_surface = false;
    }
    if (disabled_for_current_surface) goto done;
    if (game_context == EGL_NO_CONTEXT || game_surface == EGL_NO_SURFACE) goto done;

    if (encoder_context != EGL_NO_CONTEXT && shared_game_context != game_context) {
        __android_log_print(ANDROID_LOG_INFO, GAMECLIP_TAG,
                "Minecraft EGL context changed; rebuilding the shared encoder context");
        destroy_encoder_objects(display, game_context, game_surface, false);
        disabled_for_current_surface = false;
    }

    if (encoder_surface == EGL_NO_SURFACE || encoder_context == EGL_NO_CONTEXT) {
        if (!create_encoder_context(display, config, game_context, game_surface)) {
            disabled_for_current_surface = true;
            destroy_encoder_objects(display, game_context, game_surface, false);
            disabled_for_current_surface = true;
            goto done;
        }
    }

    EGLint width = 0;
    EGLint height = 0;
    if (!eglQuerySurface_p(display, game_surface, EGL_WIDTH, &width)
            || !eglQuerySurface_p(display, game_surface, EGL_HEIGHT, &height)
            || width <= 0 || height <= 0) goto done;

    int64_t now = monotonic_ns();
    const int64_t interval = 1000000000LL / gameclip_target_fps;
    if (last_capture_ns != 0 && now - last_capture_ns < interval) goto done;
    last_capture_ns = now;

    if (!copy_game_frame_to_shared_texture(width, height)) {
        disabled_for_current_surface = true;
        goto done;
    }

    if (!render_shared_texture_to_encoder(display)) {
        disabled_for_current_surface = true;
    }
    if (!eglMakeCurrent_p(display, game_surface, game_surface, game_context)) {
        __android_log_print(ANDROID_LOG_ERROR, GAMECLIP_TAG,
                "failed to restore Minecraft EGL context after capture: 0x%x", eglGetError_p());
        /* Retry once before returning to the launcher's normal game swap path. */
        if (!eglMakeCurrent_p(display, game_surface, game_surface, game_context)) {
            __android_log_print(ANDROID_LOG_FATAL, GAMECLIP_TAG,
                    "Minecraft EGL context restore failed twice; capture disabled");
        }
        disabled_for_current_surface = true;
    }

done:
    /* Unblocks Java EOS only after the in-flight GPU submission has returned. */
    gameclip_release_encoder_window(window);
}

void gameclip_set_target_fps(int fps) {
    if (fps < 15) fps = 15;
    if (fps > 60) fps = 60;
    gameclip_target_fps = fps;
    __android_log_print(ANDROID_LOG_INFO, GAMECLIP_TAG,
            "capture frame-rate limit set to %d FPS", fps);
}

void gameclip_capture_release(EGLDisplay display, EGLContext game_context,
                              EGLSurface game_surface) {
    destroy_encoder_objects(display, game_context, game_surface, true);
    disabled_for_current_surface = false;
}
