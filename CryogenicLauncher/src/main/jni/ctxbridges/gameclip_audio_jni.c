#include <jni.h>
#include <stdint.h>
#include <time.h>

#include "gameclip_audio_queue.h"

JNIEXPORT void JNICALL
Java_com_russoviller_cryogenic_gameclip_GameClipNativeAudioQueue_nativeSetEnabled(
        JNIEnv *env, jclass clazz, jboolean enabled) {
    (void) env; (void) clazz;
    gameclip_audio_queue_set_enabled(enabled == JNI_TRUE ? 1 : 0);
}

JNIEXPORT jint JNICALL
Java_com_russoviller_cryogenic_gameclip_GameClipNativeAudioQueue_nativePoll(
        JNIEnv *env, jclass clazz, jbyteArray output, jlongArray metadata) {
    (void) clazz;
    if (output == NULL || metadata == NULL ||
            (*env)->GetArrayLength(env, metadata) < 3) return -1;

    jsize capacity = (*env)->GetArrayLength(env, output);
    jbyte *bytes = (*env)->GetByteArrayElements(env, output, NULL);
    if (bytes == NULL) return -1;

    gameclip_audio_packet_info info;
    int read = gameclip_audio_queue_read((int16_t *) bytes,
            (size_t) capacity, &info);
    if (read) {
        jlong values[3] = {
            (jlong) info.sample_rate,
            (jlong) info.channels,
            (jlong) info.monotonic_ns
        };
        (*env)->SetLongArrayRegion(env, metadata, 0, 3, values);
    }
    (*env)->ReleaseByteArrayElements(env, output, bytes, read ? 0 : JNI_ABORT);
    return read ? (jint) info.byte_count : 0;
}

JNIEXPORT jlongArray JNICALL
Java_com_russoviller_cryogenic_gameclip_GameClipNativeAudioQueue_nativeDiagnostics(
        JNIEnv *env, jclass clazz) {
    (void) clazz;
    jlong values[5] = {
        (jlong) gameclip_audio_queue_written_packets(),
        (jlong) gameclip_audio_queue_read_packets(),
        (jlong) gameclip_audio_queue_dropped_packets(),
        (jlong) gameclip_audio_queue_high_water_packets(),
        (jlong) gameclip_audio_queue_tap_registered()
    };
    jlongArray result = (*env)->NewLongArray(env, 5);
    if (result != NULL) (*env)->SetLongArrayRegion(env, result, 0, 5, values);
    return result;
}
