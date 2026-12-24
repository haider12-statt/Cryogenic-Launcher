#include <EGL/egl.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <string.h>
#include <malloc.h>
#include <stdlib.h>
#include <dlfcn.h>
#include <link.h>
#include <stdbool.h>
#include <environ/environ.h>
#include <unistd.h>
#include "gl_bridge.h"
#include "egl_loader.h"
#include "gpu_timer.h"
#include "gameclip_capture.h"

#ifndef EGL_RECORDABLE_ANDROID
#define EGL_RECORDABLE_ANDROID 0x3142
#endif

int cryo_desired_swap_interval(void);

//
// Created by maks on 17.09.2022.
//

static const char* g_LogTag = "GLBridge";
static __thread gl_render_window_t* currentBundle;
static EGLDisplay g_EglDisplay;

static int gameclip_log_renderer_library(struct dl_phdr_info *info, size_t size, void *data) {
    (void) size;
    (void) data;
    const char *name = info->dlpi_name;
    if (name == NULL || name[0] == '\0') return 0;
    if (strstr(name, "gl4es") != NULL
            || strstr(name, "krypton") != NULL
            || strstr(name, "Krypton") != NULL
            || strstr(name, "ng_gl") != NULL
            || strstr(name, "libGL") != NULL
            || strstr(name, "libEGL") != NULL) {
        __android_log_print(ANDROID_LOG_INFO, "GameClipEGL",
                "loaded renderer-related library: %s", name);
    }
    return 0;
}

static void gameclip_log_loaded_renderer_libraries(void) {
    dl_iterate_phdr(gameclip_log_renderer_library, NULL);
}

bool gl_init() {
    dlsym_EGL();
    g_EglDisplay = eglGetDisplay_p(EGL_DEFAULT_DISPLAY);

    if (g_EglDisplay == EGL_NO_DISPLAY)
    {
        __android_log_print(ANDROID_LOG_ERROR, g_LogTag, "%s",
                            "eglGetDisplay_p(EGL_DEFAULT_DISPLAY) returned EGL_NO_DISPLAY");
        return false;
    }
    if (eglInitialize_p(g_EglDisplay, 0, 0) != EGL_TRUE)
    {
        __android_log_print(ANDROID_LOG_ERROR, g_LogTag, "eglInitialize_p() failed: %04x",
                            eglGetError_p());
        return false;
    }
    return true;
}

gl_render_window_t* gl_get_current() {
    return currentBundle;
}

static void gl4esi_get_display_dimensions(int* width, int* height) {
    if (currentBundle == NULL) goto zero;
    EGLSurface surface = currentBundle->surface;
    EGLBoolean result_width = eglQuerySurface_p(g_EglDisplay, surface, EGL_WIDTH, width);
    EGLBoolean result_height = eglQuerySurface_p(g_EglDisplay, surface, EGL_HEIGHT, height);
    if (!result_width || !result_height) goto zero;
    return;

    zero:
    *width = 0;
    *height = 0;
}

gl_render_window_t* gl_init_context(gl_render_window_t *share) {
    gl_render_window_t* bundle = malloc(sizeof(gl_render_window_t));
    memset(bundle, 0, sizeof(gl_render_window_t));
    const char *renderer_name = getenv("POJAV_RENDERER");
    const bool desktop_gl = renderer_name != NULL
            && !strncmp(renderer_name, "opengles3_desktopgl", 19);
    EGLint egl_attributes[] = { EGL_BLUE_SIZE, 8,
                    EGL_GREEN_SIZE, 8,
                    EGL_RED_SIZE, 8,
                    EGL_ALPHA_SIZE, 8,
                    EGL_DEPTH_SIZE, 24,
                    EGL_SURFACE_TYPE,
                    EGL_WINDOW_BIT|EGL_PBUFFER_BIT,
                    EGL_RENDERABLE_TYPE,
                    desktop_gl ? EGL_OPENGL_BIT : EGL_OPENGL_ES2_BIT,
                    EGL_NONE
                    };
    EGLint recordable_attributes[] = { EGL_BLUE_SIZE, 8,
                    EGL_GREEN_SIZE, 8,
                    EGL_RED_SIZE, 8,
                    EGL_ALPHA_SIZE, 8,
                    EGL_DEPTH_SIZE, 24,
                    EGL_SURFACE_TYPE,
                    EGL_WINDOW_BIT|EGL_PBUFFER_BIT,
                    EGL_RENDERABLE_TYPE,
                    desktop_gl ? EGL_OPENGL_BIT : EGL_OPENGL_ES2_BIT,
                    EGL_RECORDABLE_ANDROID, EGL_TRUE,
                    EGL_NONE
                    };
    const char *egl_extensions = eglQueryString_p != NULL
            ? eglQueryString_p(g_EglDisplay, EGL_EXTENSIONS) : NULL;
    EGLint *selected_attributes =
            egl_extensions != NULL && strstr(egl_extensions, "EGL_ANDROID_recordable") != NULL
            ? recordable_attributes : egl_attributes;
    EGLint num_configs = 0;

    if (eglChooseConfig_p(g_EglDisplay, selected_attributes, NULL, 0, &num_configs) != EGL_TRUE)
    {
        __android_log_print(ANDROID_LOG_ERROR, g_LogTag, "eglChooseConfig_p() failed: %04x",
                            eglGetError_p());
        free(bundle);
        return NULL;
    }

    if (num_configs == 0 && selected_attributes != egl_attributes)
    {
        __android_log_print(ANDROID_LOG_WARN, g_LogTag,
                "No recordable EGL config found; falling back to the normal game config (GameClip capture will be unavailable)");
        selected_attributes = egl_attributes;
        if (eglChooseConfig_p(g_EglDisplay, selected_attributes, NULL, 0, &num_configs) != EGL_TRUE) {
            __android_log_print(ANDROID_LOG_ERROR, g_LogTag,
                    "eglChooseConfig_p() fallback failed: %04x", eglGetError_p());
            free(bundle);
            return NULL;
        }
    }

    if (num_configs == 0)
    {
        __android_log_print(ANDROID_LOG_ERROR, g_LogTag, "%s",
                            "eglChooseConfig_p() found no matching config");
        free(bundle);
        return NULL;
    }

    eglChooseConfig_p(g_EglDisplay, selected_attributes, &bundle->config, 1, &num_configs);
    eglGetConfigAttrib_p(g_EglDisplay, bundle->config, EGL_NATIVE_VISUAL_ID, &bundle->format);
    EGLint recordable = EGL_FALSE;
    if (eglGetConfigAttrib_p(g_EglDisplay, bundle->config,
            EGL_RECORDABLE_ANDROID, &recordable) == EGL_TRUE) {
        __android_log_print(ANDROID_LOG_INFO, "GameClipEGL",
                "selected game EGL config recordable=%d", recordable);
    }

    {
        EGLBoolean bindResult;

        if (desktop_gl)
        {
            printf("EGLBridge: Binding to OpenGL\n");
            bindResult = eglBindAPI_p(EGL_OPENGL_API);
        } else {
            printf("EGLBridge: Binding to OpenGL ES\n");
            bindResult = eglBindAPI_p(EGL_OPENGL_ES_API);
        }
        if (!bindResult) printf("EGLBridge: bind failed: %p\n", eglGetError_p());
    }

    const char *libgl_es_str = getenv("LIBGL_ES");
    int libgl_es = libgl_es_str != NULL ? (int) strtol(libgl_es_str, NULL, 0) : 2;
    if (libgl_es < 0 || libgl_es > INT16_MAX) libgl_es = 2;
    const EGLint es_context_attributes[] = { EGL_CONTEXT_CLIENT_VERSION, libgl_es, EGL_NONE };
    const EGLint desktop_context_attributes[] = { EGL_NONE };
    const EGLint *context_attributes = desktop_gl
            ? desktop_context_attributes : es_context_attributes;
    bundle->context = eglCreateContext_p(g_EglDisplay, bundle->config,
            share == NULL ? EGL_NO_CONTEXT : share->context, context_attributes);

    if (bundle->context == EGL_NO_CONTEXT)
    {
        __android_log_print(ANDROID_LOG_ERROR, g_LogTag, "eglCreateContext_p() finished with error: %04x",
                            eglGetError_p());
        free(bundle);
        return NULL;
    }
    return bundle;
}

void gl_swap_surface(gl_render_window_t* bundle) {
    // 有新 Surface 待切换，这里直接切换
    if (bundle->newNativeSurface != NULL)
    {
        __android_log_print(ANDROID_LOG_ERROR, g_LogTag, "Switching to new native surface");
        bundle->nativeSurface = bundle->newNativeSurface;
        bundle->newNativeSurface = NULL;
        ANativeWindow_acquire(bundle->nativeSurface);
        ANativeWindow_setBuffersGeometry(bundle->nativeSurface, 0, 0, bundle->format);
        bundle->surface = eglCreateWindowSurface_p(g_EglDisplay, bundle->config, bundle->nativeSurface, NULL);
        return;
    }

    /*
     * In some cases (see MinecraftGLSurface.start(), android kills the surface automatically for
     * us, if we try to release/destroy it, we SIGSEGV. Check if we are -19x-19 or some other
     * invalid value and skip the release because Android decided to handle releasing it for us.
     * This goes against every piece of documentation I have ever seen but who actually reads those?
     *
     * Some drivers take forever to properly destroy the surface, they do it part at a time or
     * some other garbage while SIGSEGVing us if we try releasing while they're in the middle of
     * turning the surface dead. This makes the width and height make it look valid when it actually
     * isn't so we wait for them and hope there is no race condition of both us and Android trying
     * to release the surface. This seems driver dependent as AVD and Waydroid do not need 0.75s
     * to set the bloody height and width to their proper values. They just do it, instantly.
     */
    usleep(750000); // An overkill amount of time to wait for a surface to finish dying
    int32_t nativeWindowWidth = ANativeWindow_getWidth(pojav_environ->pojavWindow);
    int32_t nativeWindowHeight = ANativeWindow_getHeight(pojav_environ->pojavWindow);
    if ((nativeWindowWidth > 0) || (nativeWindowHeight > 0)) {
        __android_log_print(ANDROID_LOG_INFO, g_LogTag, "Native surface dimensions (%d x %d)\n",
                            nativeWindowWidth, nativeWindowHeight);
        if (bundle->nativeSurface != NULL) {
            ANativeWindow_release(bundle->nativeSurface);
        }
        if (bundle->surface != NULL) eglDestroySurface_p(g_EglDisplay, bundle->surface);
    } else {
        __android_log_print(ANDROID_LOG_WARN, g_LogTag,
                            "Native surface dimensions (%d x %d) are invalid! Assuming android has already released window.\n",
                            nativeWindowWidth, nativeWindowHeight);
    }

    // 无新窗口可用，回退到 1x1 pbuffer 避免渲染彻底中断
    __android_log_print(ANDROID_LOG_ERROR, g_LogTag, "No new native surface, switching to 1x1 pbuffer");
    bundle->nativeSurface = NULL;
    const EGLint pbuffer_attrs[] = {EGL_WIDTH, 1 , EGL_HEIGHT, 1, EGL_NONE};
    bundle->surface = eglCreatePbufferSurface_p(g_EglDisplay, bundle->config, pbuffer_attrs);
}

void gl_make_current(gl_render_window_t* bundle) {

    if (bundle == NULL)
    {
        if (eglMakeCurrent_p(g_EglDisplay, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT))
        {
            currentBundle = NULL;
        }
        return;
    }

    bool hasSetMainWindow = false;
    if (pojav_environ->mainWindowBundle == NULL)
    {
        pojav_environ->mainWindowBundle = (basic_render_window_t*)bundle;
        __android_log_print(ANDROID_LOG_INFO, g_LogTag, "Main window bundle is now %p", pojav_environ->mainWindowBundle);
        pojav_environ->mainWindowBundle->newNativeSurface = pojav_environ->pojavWindow;
        hasSetMainWindow = true;
    }

    if (bundle->surface == NULL)
        gl_swap_surface(bundle);

    if (eglMakeCurrent_p(g_EglDisplay, bundle->surface, bundle->surface, bundle->context))
    {
        currentBundle = bundle;
    } else {
        if (hasSetMainWindow)
        {
            pojav_environ->mainWindowBundle->newNativeSurface = NULL;
            gl_swap_surface((gl_render_window_t*)pojav_environ->mainWindowBundle);
            pojav_environ->mainWindowBundle = NULL;
        }
        __android_log_print(ANDROID_LOG_ERROR, g_LogTag, "eglMakeCurrent returned with error: %04x", eglGetError_p());
    }

}

static EGLContext gameclip_logged_context = EGL_NO_CONTEXT;

static bool gameclip_has_extension(const char* extensions, const char* wanted) {
    if (extensions == NULL || wanted == NULL || wanted[0] == '\0') return false;
    size_t wanted_len = strlen(wanted);
    const char* cursor = extensions;
    while ((cursor = strstr(cursor, wanted)) != NULL) {
        bool left_ok = cursor == extensions || cursor[-1] == ' ';
        bool right_ok = cursor[wanted_len] == '\0' || cursor[wanted_len] == ' ';
        if (left_ok && right_ok) return true;
        cursor += wanted_len;
    }
    return false;
}

/*
 * GameClip feasibility probe.
 * Runs on the renderer thread immediately before the present call. It only
 * observes the active EGL objects; it does not change the current context,
 * surface, swap interval, or frame contents.
 */
static void gameclip_log_render_context_once(void) {
    EGLContext context = eglGetCurrentContext_p != NULL
            ? eglGetCurrentContext_p() : EGL_NO_CONTEXT;
    if (context == EGL_NO_CONTEXT || context == gameclip_logged_context) return;
    gameclip_logged_context = context;
    gameclip_log_loaded_renderer_libraries();
    EGLSurface draw = eglGetCurrentSurface_p != NULL
            ? eglGetCurrentSurface_p(EGL_DRAW) : EGL_NO_SURFACE;
    EGLSurface read = eglGetCurrentSurface_p != NULL
            ? eglGetCurrentSurface_p(EGL_READ) : EGL_NO_SURFACE;
    EGLint width = 0;
    EGLint height = 0;
    EGLBoolean width_ok = EGL_FALSE;
    EGLBoolean height_ok = EGL_FALSE;

    if (draw != EGL_NO_SURFACE && eglQuerySurface_p != NULL) {
        width_ok = eglQuerySurface_p(g_EglDisplay, draw, EGL_WIDTH, &width);
        height_ok = eglQuerySurface_p(g_EglDisplay, draw, EGL_HEIGHT, &height);
    }

    __android_log_print(ANDROID_LOG_INFO, "GameClipEGL",
            "render-thread EGL probe: display=%p currentContext=%p drawSurface=%p readSurface=%p bundleContext=%p bundleSurface=%p size=%s%d x %s%d",
            (void*)g_EglDisplay, (void*)context, (void*)draw, (void*)read,
            currentBundle ? (void*)currentBundle->context : NULL,
            currentBundle ? (void*)currentBundle->surface : NULL,
            width_ok ? "" : "?", width,
            height_ok ? "" : "?", height);

    const char* egl_vendor = eglQueryString_p != NULL ? eglQueryString_p(g_EglDisplay, EGL_VENDOR) : NULL;
    const char* egl_version = eglQueryString_p != NULL ? eglQueryString_p(g_EglDisplay, EGL_VERSION) : NULL;
    const char* egl_extensions = eglQueryString_p != NULL ? eglQueryString_p(g_EglDisplay, EGL_EXTENSIONS) : NULL;
    const char* renderer_route = getenv("POJAV_RENDERER");
    const char* libgl_fb = getenv("LIBGL_FB");
    const char* libgl_fbo = getenv("LIBGL_FBO");
    const char* libgl_es = getenv("LIBGL_ES");
    const char* libgl_egl = getenv("LIBGL_EGL");
    const char* libgl_gles = getenv("LIBGL_GLES");
    __android_log_print(ANDROID_LOG_INFO, "GameClipEGL",
            "renderer capture route: POJAV_RENDERER=%s LIBGL_FB=%s LIBGL_FBO=%s LIBGL_ES=%s LIBGL_EGL=%s LIBGL_GLES=%s",
            renderer_route != NULL ? renderer_route : "unset",
            libgl_fb != NULL ? libgl_fb : "default",
            libgl_fbo != NULL ? libgl_fbo : "unset",
            libgl_es != NULL ? libgl_es : "default",
            libgl_egl != NULL ? libgl_egl : "default",
            libgl_gles != NULL ? libgl_gles : "default");
    __android_log_print(ANDROID_LOG_INFO, "GameClipEGL",
            "EGL vendor=%s version=%s extensionsAvailable=%s",
            egl_vendor != NULL ? egl_vendor : "unavailable",
            egl_version != NULL ? egl_version : "unavailable",
            egl_extensions != NULL ? "yes" : "no");
    __android_log_print(ANDROID_LOG_INFO, "GameClipEGL",
            "interop extensions: KHR_image_base=%d KHR_gl_texture_2D_image=%d ANDROID_image_native_buffer=%d ANDROID_get_native_client_buffer=%d KHR_fence_sync=%d KHR_wait_sync=%d ANDROID_native_fence_sync=%d EXT_image_dma_buf_import=%d",
            gameclip_has_extension(egl_extensions, "EGL_KHR_image_base"),
            gameclip_has_extension(egl_extensions, "EGL_KHR_gl_texture_2D_image"),
            gameclip_has_extension(egl_extensions, "EGL_ANDROID_image_native_buffer"),
            gameclip_has_extension(egl_extensions, "EGL_ANDROID_get_native_client_buffer"),
            gameclip_has_extension(egl_extensions, "EGL_KHR_fence_sync"),
            gameclip_has_extension(egl_extensions, "EGL_KHR_wait_sync"),
            gameclip_has_extension(egl_extensions, "EGL_ANDROID_native_fence_sync"),
            gameclip_has_extension(egl_extensions, "EGL_EXT_image_dma_buf_import"));

    /*
     * EGL extension presence alone does not tell us whether the active game
     * context is GLES or desktop GL, nor whether the driver exposes the
     * framebuffer-copy/shader entry points needed by the first capture path.
     * Query GL from the actual render context; do not create or switch any
     * context during this diagnostic.
     */
    typedef const unsigned char* (*gameclip_gl_get_string_fn)(unsigned int name);
    gameclip_gl_get_string_fn get_gl_string = NULL;
    if (eglGetProcAddress_p != NULL) {
        get_gl_string = (gameclip_gl_get_string_fn)
                eglGetProcAddress_p("glGetString");
    }
    if (get_gl_string != NULL) {
        const char* gl_vendor = (const char*) get_gl_string(0x1F00); // GL_VENDOR
        const char* gl_renderer = (const char*) get_gl_string(0x1F01); // GL_RENDERER
        const char* gl_version = (const char*) get_gl_string(0x1F02); // GL_VERSION
        const char* glsl_version = (const char*) get_gl_string(0x8B8C); // GL_SHADING_LANGUAGE_VERSION
        __android_log_print(ANDROID_LOG_INFO, "GameClipEGL",
                "active GL context: vendor=%s renderer=%s version=%s shadingLanguage=%s",
                gl_vendor != NULL ? gl_vendor : "unavailable",
                gl_renderer != NULL ? gl_renderer : "unavailable",
                gl_version != NULL ? gl_version : "unavailable",
                glsl_version != NULL ? glsl_version : "unavailable");

        Dl_info gl_symbol_info;
        memset(&gl_symbol_info, 0, sizeof(gl_symbol_info));
        if (dladdr((void *) get_gl_string, &gl_symbol_info) != 0) {
            __android_log_print(ANDROID_LOG_INFO, "GameClipEGL",
                    "glGetString provider: symbol=%s library=%s base=%p",
                    gl_symbol_info.dli_sname != NULL ? gl_symbol_info.dli_sname : "unknown",
                    gl_symbol_info.dli_fname != NULL ? gl_symbol_info.dli_fname : "unknown",
                    gl_symbol_info.dli_fbase);
        } else {
            __android_log_print(ANDROID_LOG_WARN, "GameClipEGL",
                    "dladdr could not identify the active glGetString provider");
        }

        /*
         * Record the currently bound framebuffer and multisample state while
         * the game's context is still current. These values decide whether a
         * direct texture copy is legal or whether a resolve step is required.
         * This probe is read-only and intentionally does not touch GL state.
         */
        typedef void (*gameclip_gl_get_integer_fn)(unsigned int name, int *value);
        gameclip_gl_get_integer_fn get_gl_integer = NULL;
        if (eglGetProcAddress_p != NULL) {
            get_gl_integer = (gameclip_gl_get_integer_fn)
                    eglGetProcAddress_p("glGetIntegerv");
        }
        if (get_gl_integer != NULL) {
            int framebuffer_binding = -1;
            int sample_buffers = -1;
            int samples = -1;
            get_gl_integer(0x8CA6, &framebuffer_binding); // GL_FRAMEBUFFER_BINDING
            /*
             * GL_SAMPLE_BUFFERS / GL_SAMPLES are not core GLES 2.0 queries.
             * Avoid generating GL_INVALID_ENUM on older GLES contexts.
             */
            bool is_gles2 = gl_version != NULL
                    && strstr(gl_version, "OpenGL ES 2.") != NULL;
            if (!is_gles2) {
                get_gl_integer(0x80A8, &sample_buffers); // GL_SAMPLE_BUFFERS
                get_gl_integer(0x80A9, &samples);        // GL_SAMPLES
            }
            __android_log_print(ANDROID_LOG_INFO, "GameClipEGL",
                    "active framebuffer state: binding=%d sampleBuffers=%d samples=%d",
                    framebuffer_binding, sample_buffers, samples);
        } else {
            __android_log_print(ANDROID_LOG_WARN, "GameClipEGL",
                    "glGetIntegerv unavailable; framebuffer copy path remains unclassified");
        }
    } else {
        __android_log_print(ANDROID_LOG_WARN, "GameClipEGL",
                "glGetString is unavailable through eglGetProcAddress; capture API cannot be classified");
    }
}

void gl_swap_buffers() {
    if (currentBundle == NULL) return;
    gameclip_log_render_context_once();

    if (currentBundle->state == STATE_RENDERER_NEW_WINDOW)
    {
        eglMakeCurrent_p(g_EglDisplay, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        gl_swap_surface(currentBundle);
        eglMakeCurrent_p(g_EglDisplay, currentBundle->surface, currentBundle->surface, currentBundle->context);
        currentBundle->state = STATE_RENDERER_ALIVE;
        // superfície EGL nova nasce com intervalo 1 (sincronizado): reaplica o que o jogo pediu
        if (currentBundle->surface != NULL) eglSwapInterval_p(g_EglDisplay, cryo_desired_swap_interval());
    }

    if (currentBundle->surface != NULL) {
        cryo_gpu_timer_frame_end();
        /* Capture the completed Minecraft frame before presenting it to Android. */
        gameclip_capture_frame(g_EglDisplay, currentBundle->config,
                currentBundle->context, currentBundle->surface);
        if (eglGetCurrentContext_p != NULL
                && eglGetCurrentContext_p() != currentBundle->context) {
            if (!eglMakeCurrent_p(g_EglDisplay, currentBundle->surface,
                    currentBundle->surface, currentBundle->context)) {
                __android_log_print(ANDROID_LOG_ERROR, "GameClipNative",
                        "skipping game present because the Minecraft EGL context could not be restored");
                return;
            }
        }
        bool swapped = eglSwapBuffers_p(g_EglDisplay, currentBundle->surface);
        if (swapped) cryo_gpu_timer_frame_begin();
        if (!swapped && eglGetError_p() == EGL_BAD_SURFACE)
        {
            eglMakeCurrent_p(g_EglDisplay, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
            currentBundle->newNativeSurface = NULL;
            gl_swap_surface(currentBundle);
            eglMakeCurrent_p(g_EglDisplay, currentBundle->surface, currentBundle->surface, currentBundle->context);
            if (currentBundle->surface != NULL) eglSwapInterval_p(g_EglDisplay, cryo_desired_swap_interval());
            // 清理过期状态，避免下一帧重复进入 gl_swap_surface 导致回退到 1×1 pbuffer
            if (currentBundle->nativeSurface != NULL && currentBundle->state == STATE_RENDERER_NEW_WINDOW) {
                currentBundle->state = STATE_RENDERER_ALIVE;
            }
            __android_log_print(ANDROID_LOG_INFO, g_LogTag, "The window has died, awaiting window change");
        }
    }

}

void gl_setup_window() {
    if (pojav_environ->mainWindowBundle != NULL)
    {
        __android_log_print(ANDROID_LOG_INFO, g_LogTag, "Main window bundle is not NULL, changing state");
        pojav_environ->mainWindowBundle->state = STATE_RENDERER_NEW_WINDOW;
        pojav_environ->mainWindowBundle->newNativeSurface = pojav_environ->pojavWindow;
    }
}

void gl_swap_interval(int swapInterval) {
    eglSwapInterval_p(g_EglDisplay, swapInterval);
}

void gl_release_gameclip_capture(void) {
    EGLContext context = currentBundle != NULL ? currentBundle->context : EGL_NO_CONTEXT;
    EGLSurface surface = currentBundle != NULL ? currentBundle->surface : EGL_NO_SURFACE;
    gameclip_capture_release(g_EglDisplay, context, surface);
}

JNIEXPORT void JNICALL
Java_org_lwjgl_opengl_PojavRendererInit_nativeInitGl4esInternals(JNIEnv *env, jclass clazz,
                                                            jobject function_provider) {
    __android_log_print(ANDROID_LOG_INFO, g_LogTag, "GL4ES internals initializing...");
    jclass funcProviderClass = (*env)->GetObjectClass(env, function_provider);
    jmethodID method_getFunctionAddress = (*env)->GetMethodID(env, funcProviderClass, "getFunctionAddress", "(Ljava/lang/CharSequence;)J");
#define GETSYM(N) ((*env)->CallLongMethod(env, function_provider, method_getFunctionAddress, (*env)->NewStringUTF(env, N)));

    void (*set_getmainfbsize)(void (*new_getMainFBSize)(int* width, int* height)) = (void*)GETSYM("set_getmainfbsize");
    if(set_getmainfbsize != NULL) {
        __android_log_print(ANDROID_LOG_INFO, g_LogTag, "GL4ES internals initialized dimension callback");
        set_getmainfbsize(gl4esi_get_display_dimensions);
    }

#undef GETSYM
}

