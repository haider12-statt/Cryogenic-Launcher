/*
 * Cryogenic Launcher
 * Copyright (C) 2026 RussoViller
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 *
 * Additional terms under Section 7 of the License: see RVCLapk1.2.md, Section 3.
 */

/*
 * Cryogenic: uso da GPU pelo jogo, medido pela própria GPU (o Android esconde o uso do sistema em /sys na maioria dos
 * celulares). Cada quadro é cronometrado com "timer queries" e a soma vira a porcentagem do último segundo.
 *
 * O driver que desenha muda com o renderizador, então as funções vêm de onde o contexto atual foi criado:
 *  - DRV_SYSTEM: driver do celular (GL4ES, Krypton, MobileGlues...). Eles traduzem OpenGL para OpenGL ES e escondem a
 *    extensão do driver, por isso ela é buscada direto na libEGL/libGLESv2 do sistema;
 *  - DRV_EGL: outro EGL (ANGLE, Mesa/Zink com janela);
 *  - DRV_OSMESA: Mesa sem janela (Zink, Turnip, Freedreno, Panfrost).
 *
 * Quem chama em volta da troca de quadro: gl_bridge.c e osm_bridge.c (GLFW), sdl_hook.c (Minecraft 26.3+, que usa o SDL). O jogo
 * que desenha por Vulkan é medido do lado Java (LWJGL/vulkan-timer/CryoGpuTimer.java) e só entrega o resultado aqui.
 */
#include <EGL/egl.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <time.h>
#include <jni.h>
#include <dlfcn.h>
#include <android/log.h>
#include "egl_loader.h"
#include "gpu_timer.h"

#define GL_VERSION_ 0x1F02
#define GL_EXTENSIONS_ 0x1F03
#define GL_NUM_EXTENSIONS_ 0x821D
#define GL_TIME_ELAPSED_ 0x88BF
#define GL_TIMESTAMP_ 0x8E28
#define GL_QUERY_COUNTER_BITS_ 0x8864
#define GL_CURRENT_QUERY_ 0x8865
#define GL_QUERY_RESULT_ 0x8866
#define GL_QUERY_RESULT_AVAILABLE_ 0x8867
#define GL_GPU_DISJOINT_ 0x8FBB
#define SLOTS 8
#define WINDOW_NS 1000000000LL
/** quadros sem nenhuma medida válida antes de trocar de método */
#define BAD_LIMIT 90
/** no método ELAPSED só 1 a cada N quadros é medido: o jogo também usa essa consulta (tela F3) e só pode existir uma por vez */
#define ELAPSED_EVERY 3
/** quantas vezes seguidas o jogo pode mexer na nossa consulta antes de a gente deixar ela só para ele */
#define CLASH_LIMIT 3

typedef __eglMustCastToProperFunctionPointerType (*proc_t)(const char*);
extern __eglMustCastToProperFunctionPointerType (*eglGetProcAddress_p) (const char *procname);
extern void* (*OSMesaGetProcAddress_p)(const char* funcName);

typedef const unsigned char* (*GetString_t)(unsigned int);
typedef const unsigned char* (*GetStringi_t)(unsigned int, unsigned int);
typedef void (*GetIntegerv_t)(unsigned int, int*);
typedef unsigned int (*GetError_t)(void);
typedef void (*GenQueries_t)(int, unsigned int*);
typedef void (*BeginQuery_t)(unsigned int, unsigned int);
typedef void (*EndQuery_t)(unsigned int);
typedef void (*QueryCounter_t)(unsigned int, unsigned int);
typedef void (*GetQueryiv_t)(unsigned int, unsigned int, int*);
typedef void (*GetQueryObjectuiv_t)(unsigned int, unsigned int, unsigned int*);
typedef void (*GetQueryObjectui64v_t)(unsigned int, unsigned int, uint64_t*);

static const char* TAG = "CryoGpuTimer";

enum { DRV_NONE, DRV_SYSTEM, DRV_EGL, DRV_OSMESA };
/*
 * ELAPSED é o principal: o driver soma só o tempo trabalhado. TIMESTAMP marca o começo e o fim do quadro e conta também a
 * GPU parada esperando a CPU no meio dele, então fica de reserva.
 */
enum { METHOD_NONE, METHOD_TIMESTAMP, METHOD_ELAPSED };

static volatile int g_enabled = 0;
static volatile int g_percent = -1;
static volatile int g_supported = -1;
static volatile int g_reset_window = 0;

static void* g_context = NULL;
static int g_driver = DRV_NONE;
static int g_method = METHOD_NONE;
static bool g_has_timestamp = false, g_has_elapsed = false;
static bool g_es_disjoint = false;

static GetIntegerv_t p_GetIntegerv;
static BeginQuery_t p_BeginQuery;
static EndQuery_t p_EndQuery;
static QueryCounter_t p_QueryCounter;
static GetQueryiv_t p_GetQueryiv;
static GetQueryObjectuiv_t p_GetQueryObjectuiv;
static GetQueryObjectui64v_t p_GetQueryObjectui64v;

//uma consulta só serve para o tipo com que foi usada da primeira vez, por isso ELAPSED tem as dela
static unsigned int g_start[SLOTS];
static unsigned int g_end[SLOTS];
static unsigned int g_elapsed[SLOTS];
static bool g_pending[SLOTS];
/** quanto tempo (relógio) cada medida representa: no método ELAPSED, os quadros pulados contam junto */
static int64_t g_span[SLOTS];
static int g_slot = 0;
static bool g_open = false;
static int64_t g_last_end = 0;
static int g_frame = 0;
static int g_bad = 0;
static int g_clash = 0;
static bool g_switched = false;
static int64_t g_busy_ns = 0;
static int64_t g_wall_ns = 0;
static int64_t g_window_start = 0;

static int64_t now_ns(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (int64_t) ts.tv_sec * 1000000000LL + ts.tv_nsec;
}

static void reset_window(int64_t now) {
    g_window_start = now;
    g_busy_ns = 0;
    g_wall_ns = 0;
}

static void reset_slots(void) {
    g_open = false;
    g_slot = 0;
    g_bad = 0;
    g_clash = 0;
    g_frame = 0;
    memset(g_pending, 0, sizeof(g_pending));
    reset_window(0);
}

// ------------------------------------------------------------------------------------------- de onde vêm as funções
static void* g_sys_gles = NULL;
static proc_t g_sys_proc = NULL;
static EGLContext (*g_sys_current)(void) = NULL;

/** contexto do driver do celular nesta thread (mesmo quando quem criou foi um tradutor de OpenGL) */
static void* system_context(void) {
    static bool tried = false;
    if (!tried) {
        tried = true;
        void* egl = dlopen("libEGL.so", RTLD_LOCAL | RTLD_LAZY);
        g_sys_gles = dlopen("libGLESv2.so", RTLD_LOCAL | RTLD_LAZY);
        if (egl != NULL && g_sys_gles != NULL) {
            g_sys_current = (EGLContext (*)(void)) dlsym(egl, "eglGetCurrentContext");
            g_sys_proc = (proc_t) dlsym(egl, "eglGetProcAddress");
        }
    }
    return g_sys_current != NULL && g_sys_proc != NULL ? (void*) g_sys_current() : NULL;
}

static void* (*g_alt_current)(void) = NULL;
static void* (*g_alt_proc)(const char*) = NULL;

void cryo_gpu_timer_use_egl(void* (*get_current_context)(void), void* (*get_proc_address)(const char*)) {
    g_alt_current = get_current_context;
    g_alt_proc = get_proc_address;
}

static void* resolve(const char* name) {
    void* fn = NULL;
    switch (g_driver) {
        case DRV_SYSTEM:
            fn = dlsym(g_sys_gles, name);
            if (fn == NULL) fn = (void*) g_sys_proc(name);
            break;
        case DRV_EGL:
            if (g_alt_proc != NULL) fn = g_alt_proc(name);
            if (fn == NULL && eglGetProcAddress_p != NULL) fn = (void*) eglGetProcAddress_p(name);
            break;
        case DRV_OSMESA:
            if (OSMesaGetProcAddress_p != NULL) fn = OSMesaGetProcAddress_p(name);
            break;
        default: break;
    }
    return fn;
}

/** as consultas têm o mesmo formato no OpenGL ES (final EXT) e no OpenGL de computador (sem final) */
static void* resolve_query(const char* name, bool es) {
    char full[64];
    snprintf(full, sizeof(full), "%s%s", name, es ? "EXT" : "");
    return resolve(full);
}

static bool has_extension(GetString_t getString, GetStringi_t getStringi, const char* wanted) {
    const char* all = (const char*) getString(GL_EXTENSIONS_);
    if (all != NULL && strstr(all, wanted) != NULL) return true;
    if (getStringi == NULL) return false;
    int count = 0;
    p_GetIntegerv(GL_NUM_EXTENSIONS_, &count);
    for (int i = 0; i < count; i++) {
        const char* one = (const char*) getStringi(GL_EXTENSIONS_, (unsigned int) i);
        if (one != NULL && strcmp(one, wanted) == 0) return true;
    }
    return false;
}

static bool setup(void) {
    reset_slots();
    g_method = METHOD_NONE;
    g_switched = false;
    g_has_timestamp = g_has_elapsed = false;
    GetString_t getString = (GetString_t) resolve("glGetString");
    GetStringi_t getStringi = (GetStringi_t) resolve("glGetStringi");
    GetError_t getError = (GetError_t) resolve("glGetError");
    p_GetIntegerv = (GetIntegerv_t) resolve("glGetIntegerv");
    if (getString == NULL || p_GetIntegerv == NULL) return false;
    const char* version = (const char*) getString(GL_VERSION_);
    if (version == NULL) return false;
    bool es = strstr(version, "OpenGL ES") != NULL;
    int major = 0, minor = 0;
    if (!es) sscanf(version, "%d.%d", &major, &minor);
    bool supported = es ? has_extension(getString, getStringi, "GL_EXT_disjoint_timer_query")
        : (major > 3 || (major == 3 && minor >= 3) || has_extension(getString, getStringi, "GL_ARB_timer_query"));
    //perguntar pela extensão pode deixar um erro no contexto; o jogo não pode encontrar um erro que não é dele
    if (getError != NULL) for (int i = 0; i < 8 && getError() != 0; i++) {}
    if (!supported) {
        __android_log_print(ANDROID_LOG_INFO, TAG, "driver %d (%s) has no timer queries", g_driver, version);
        return false;
    }
    GenQueries_t genQueries = (GenQueries_t) resolve_query("glGenQueries", es);
    p_GetQueryiv = (GetQueryiv_t) resolve_query("glGetQueryiv", es);
    p_GetQueryObjectuiv = (GetQueryObjectuiv_t) resolve_query("glGetQueryObjectuiv", es);
    p_GetQueryObjectui64v = (GetQueryObjectui64v_t) resolve_query("glGetQueryObjectui64v", es);
    p_QueryCounter = (QueryCounter_t) resolve_query("glQueryCounter", es);
    p_BeginQuery = (BeginQuery_t) resolve_query("glBeginQuery", es);
    p_EndQuery = (EndQuery_t) resolve_query("glEndQuery", es);
    if (!genQueries || !p_GetQueryiv || !p_GetQueryObjectuiv || !p_GetQueryObjectui64v) return false;

    int stampBits = 0, elapsedBits = 0;
    p_GetQueryiv(GL_TIMESTAMP_, GL_QUERY_COUNTER_BITS_, &stampBits);
    p_GetQueryiv(GL_TIME_ELAPSED_, GL_QUERY_COUNTER_BITS_, &elapsedBits);
    g_has_timestamp = stampBits > 0 && p_QueryCounter != NULL;
    g_has_elapsed = elapsedBits > 0 && p_BeginQuery != NULL && p_EndQuery != NULL;
    if (g_has_timestamp || g_has_elapsed) {
        genQueries(SLOTS, g_start);
        genQueries(SLOTS, g_end);
        genQueries(SLOTS, g_elapsed);
        g_es_disjoint = es;
        int disjoint = 0;
        if (es) p_GetIntegerv(GL_GPU_DISJOINT_, &disjoint);
        g_method = g_has_elapsed ? METHOD_ELAPSED : METHOD_TIMESTAMP;
    }
    if (getError != NULL) for (int i = 0; i < 8 && getError() != 0; i++) {}
    __android_log_print(ANDROID_LOG_INFO, TAG, "driver %d (%s): timestamp %d bits, elapsed %d bits, method %d", g_driver, version, stampBits, elapsedBits, g_method);
    return g_method != METHOD_NONE && g_start[0] != 0 && g_elapsed[0] != 0;
}

static void* current_context(bool osmesa, void* osContext) {
    if (osmesa) return osContext;
    void* ctx = system_context();
    if (ctx == NULL && g_alt_current != NULL) ctx = g_alt_current();
    if (ctx == NULL && eglGetCurrentContext_p != NULL) ctx = (void*) eglGetCurrentContext_p();
    return ctx;
}

static bool ensure_ready(bool osmesa, void* osContext) {
    if (!g_enabled) return false;
    void* ctx = current_context(osmesa, osContext);
    if (ctx == NULL) return false;
    int driver = osmesa ? DRV_OSMESA : system_context() == ctx ? DRV_SYSTEM : DRV_EGL;
    if (ctx != g_context || driver != g_driver) {
        g_context = ctx; g_driver = driver;
        g_percent = -1;
        g_supported = setup() ? 1 : 0;
    }
    return g_supported == 1;
}

/** o método atual não serve aqui: passa para o outro uma vez, ou desiste */
static void next_method(const char* why) {
    int other = g_method == METHOD_ELAPSED ? (g_has_timestamp ? METHOD_TIMESTAMP : METHOD_NONE) : (g_has_elapsed ? METHOD_ELAPSED : METHOD_NONE);
    if (g_switched) other = METHOD_NONE;
    __android_log_print(ANDROID_LOG_INFO, TAG, "method %d: %s, next method %d", g_method, why, other);
    g_switched = true;
    reset_slots();
    g_method = other;
    if (other == METHOD_NONE) { g_supported = 0; g_percent = -1; }
}

static void collect(int64_t now) {
    for (int i = 0; i < SLOTS; i++) {
        if (!g_pending[i]) continue;
        unsigned int last = g_method == METHOD_TIMESTAMP ? g_end[i] : g_elapsed[i];
        unsigned int available = 0;
        p_GetQueryObjectuiv(last, GL_QUERY_RESULT_AVAILABLE_, &available);
        if (!available) continue;
        uint64_t ns = 0;
        if (g_method == METHOD_TIMESTAMP) {
            uint64_t t0 = 0, t1 = 0;
            p_GetQueryObjectui64v(g_start[i], GL_QUERY_RESULT_, &t0);
            p_GetQueryObjectui64v(g_end[i], GL_QUERY_RESULT_, &t1);
            if (t0 != 0 && t1 > t0) ns = t1 - t0;
        } else p_GetQueryObjectui64v(g_elapsed[i], GL_QUERY_RESULT_, &ns);
        g_pending[i] = false;
        int disjoint = 0;
        if (g_es_disjoint) p_GetIntegerv(GL_GPU_DISJOINT_, &disjoint);
        if (!disjoint && ns > 0 && ns < (uint64_t) WINDOW_NS) {
            g_busy_ns += (int64_t) ns;
            g_wall_ns += g_span[i];
            g_bad = 0;
        }
    }
    if (++g_bad > BAD_LIMIT) { next_method("no usable time"); return; }
    if (g_reset_window) { g_reset_window = 0; reset_window(0); }
    if (g_window_start == 0) { reset_window(now); return; }
    int64_t elapsed = now - g_window_start;
    if (elapsed < WINDOW_NS) return;
    if (g_wall_ns > 0) {
        //TIMESTAMP mede todos os quadros da janela; ELAPSED, só uma amostra deles
        int64_t pct = g_busy_ns * 100 / (g_method == METHOD_TIMESTAMP ? elapsed : g_wall_ns);
        g_percent = (int) (pct < 0 ? 0 : pct > 100 ? 100 : pct);
    }
    reset_window(now);
}

/** a consulta ELAPSED que está valendo neste contexto (0 = nenhuma) */
static unsigned int current_elapsed(void) {
    int current = 0;
    p_GetQueryiv(GL_TIME_ELAPSED_, GL_CURRENT_QUERY_, &current);
    return (unsigned int) current;
}

static bool is_ours(unsigned int query) {
    for (int i = 0; i < SLOTS; i++) if (query != 0 && query == g_elapsed[i]) return true;
    return false;
}

static void frame_end(bool osmesa, void* osContext) {
    if (!g_enabled && g_open && g_method == METHOD_ELAPSED && current_context(osmesa, osContext) == g_context) {
        //desligaram no meio do quadro: a consulta não pode ficar aberta no contexto do jogo
        if (is_ours(current_elapsed())) p_EndQuery(GL_TIME_ELAPSED_);
        g_open = false;
    }
    if (!ensure_ready(osmesa, osContext)) { g_last_end = 0; return; }
    int64_t now = now_ns();
    if (g_open) {
        g_open = false;
        if (g_method == METHOD_TIMESTAMP) {
            p_QueryCounter(g_end[g_slot], GL_TIMESTAMP_);
            g_pending[g_slot] = true;
        } else if (current_elapsed() == g_elapsed[g_slot]) {
            p_EndQuery(GL_TIME_ELAPSED_);
            g_pending[g_slot] = true;
            g_clash = 0;
        } else if (++g_clash >= CLASH_LIMIT) {
            //o jogo está medindo a GPU com a mesma consulta (tela F3): ela fica só para ele
            next_method("query in use by the game");
            g_last_end = now;
            return;
        }
        //o quadro inteiro, com a espera da troca de buffer
        g_span[g_slot] = g_last_end > 0 ? now - g_last_end : 0;
        if (g_span[g_slot] <= 0) g_pending[g_slot] = false;
        if (g_pending[g_slot]) g_slot = (g_slot + 1) % SLOTS;
    }
    g_last_end = now;
    collect(now);
}

static void frame_begin(bool osmesa, void* osContext) {
    if (!ensure_ready(osmesa, osContext)) return;
    if (g_open || g_pending[g_slot]) return;
    if (g_method == METHOD_TIMESTAMP) p_QueryCounter(g_start[g_slot], GL_TIMESTAMP_);
    else {
        if (g_frame++ % ELAPSED_EVERY != 0) return;
        unsigned int current = current_elapsed();
        //sobrou aberta de quando o contexto trocou no meio do quadro
        if (is_ours(current)) { p_EndQuery(GL_TIME_ELAPSED_); current = 0; }
        if (current != 0) {
            if (++g_clash >= CLASH_LIMIT) next_method("query in use by the game");
            return;
        }
        p_BeginQuery(GL_TIME_ELAPSED_, g_elapsed[g_slot]);
    }
    g_open = true;
}

void cryo_gpu_timer_frame_end(void) { frame_end(false, NULL); }
void cryo_gpu_timer_frame_begin(void) { frame_begin(false, NULL); }
void cryo_gpu_timer_osm_frame_end(void* context) { frame_end(true, context); }
void cryo_gpu_timer_osm_frame_begin(void* context) { frame_begin(true, context); }

JNIEXPORT void JNICALL
Java_org_lwjgl_glfw_CallbackBridge_setGpuTimerEnabled(JNIEnv* env, jclass clazz, jboolean enabled) {
    if (enabled && !g_enabled) g_reset_window = 1;
    g_enabled = enabled ? 1 : 0;
    g_percent = -1;
}

/** 0..100 = uso; -1 = ainda medindo (ou o jogo não desenha por OpenGL); -2 = o driver não mede */
JNIEXPORT jint JNICALL
Java_org_lwjgl_glfw_CallbackBridge_getGpuBusyPercent(JNIEnv* env, jclass clazz) {
    return g_supported == 0 ? -2 : g_percent;
}

// ------------------------------------------------------------------------------------------- jogo em Vulkan (CryoGpuTimer.java)
void calculateFPS(void);

JNIEXPORT jboolean JNICALL
Java_org_lwjgl_vulkan_CryoGpuTimer_wanted(JNIEnv* env, jclass clazz) {
    return g_enabled ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_org_lwjgl_vulkan_CryoGpuTimer_report(JNIEnv* env, jclass clazz, jint percent) {
    if (percent < 0) { g_supported = 0; g_percent = -1; return; }
    if (!g_enabled) return;
    g_supported = 1;
    g_percent = percent > 100 ? 100 : percent;
}

JNIEXPORT void JNICALL
Java_org_lwjgl_vulkan_CryoGpuTimer_frame(JNIEnv* env, jclass clazz) {
    calculateFPS();
}
