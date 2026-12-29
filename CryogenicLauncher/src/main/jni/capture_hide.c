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
 * Tira uma janela do Launcher da gravação da tela, sem tirar ela da tela: SurfaceControl.Transaction.setSkipScreenshot, que o
 * Android usa nos cantos arredondados do aparelho. Não é uma API pública, então cada passo pode faltar: aí a resposta é "não".
 * O Android só mostra esses métodos para quem não é app, e uma thread nativa sem nenhum código Java na pilha conta como o sistema.
 */
#include <jni.h>
#include <pthread.h>
#include <stdbool.h>

typedef struct {
    JavaVM *vm;
    jobject root;
    bool done;
} Hide;

static bool failed(JNIEnv *env) {
    if (!(*env)->ExceptionCheck(env)) return false;
    (*env)->ExceptionClear(env);
    return true;
}

static bool hide(JNIEnv *env, jobject root) {
    jclass rootClass = (*env)->GetObjectClass(env, root);
    jmethodID surfaceOf = (*env)->GetMethodID(env, rootClass, "getSurfaceControl", "()Landroid/view/SurfaceControl;");
    if (failed(env) || !surfaceOf) return false;
    jobject surface = (*env)->CallObjectMethod(env, root, surfaceOf);
    if (failed(env) || !surface) return false;
    jclass surfaceClass = (*env)->GetObjectClass(env, surface);
    jmethodID valid = (*env)->GetMethodID(env, surfaceClass, "isValid", "()Z");
    if (failed(env) || !valid || !(*env)->CallBooleanMethod(env, surface, valid) || failed(env)) return false;

    jclass change = (*env)->FindClass(env, "android/view/SurfaceControl$Transaction");
    if (failed(env) || !change) return false;
    jmethodID create = (*env)->GetMethodID(env, change, "<init>", "()V");
    if (failed(env) || !create) return false;
    jmethodID skip = (*env)->GetMethodID(env, change, "setSkipScreenshot", "(Landroid/view/SurfaceControl;Z)Landroid/view/SurfaceControl$Transaction;");
    if (failed(env) || !skip) return false;
    jmethodID apply = (*env)->GetMethodID(env, change, "apply", "()V");
    if (failed(env) || !apply) return false;

    jobject now = (*env)->NewObject(env, change, create);
    if (failed(env) || !now) return false;
    (*env)->CallObjectMethod(env, now, skip, surface, JNI_TRUE);
    if (failed(env)) return false;
    (*env)->CallVoidMethod(env, now, apply);
    return !failed(env);
}

static void *work(void *arg) {
    Hide *job = arg;
    JNIEnv *env = NULL;
    if ((*job->vm)->AttachCurrentThread(job->vm, &env, NULL) != JNI_OK) return NULL;
    job->done = hide(env, job->root);
    (*job->vm)->DetachCurrentThread(job->vm);
    return NULL;
}

JNIEXPORT jboolean JNICALL
Java_com_russoviller_cryogenic_live_OutOfCapture_hide(JNIEnv *env, jclass clazz, jobject root) {
    (void) clazz;
    Hide job = {0};
    if ((*env)->GetJavaVM(env, &job.vm) != JNI_OK) return JNI_FALSE;
    job.root = (*env)->NewGlobalRef(env, root);
    if (!job.root) return JNI_FALSE;
    pthread_t thread;
    if (pthread_create(&thread, NULL, work, &job) == 0) pthread_join(thread, NULL);
    (*env)->DeleteGlobalRef(env, job.root);
    return job.done ? JNI_TRUE : JNI_FALSE;
}
