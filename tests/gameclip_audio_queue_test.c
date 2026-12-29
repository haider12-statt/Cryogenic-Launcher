#include "../CryogenicLauncher/src/main/jni/ctxbridges/gameclip_audio_queue.h"

#include <assert.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>

int main(void) {
    int16_t source[2048u * 2u];
    int16_t output[2048u * 2u];
    gameclip_audio_packet_info info;
    for (size_t i = 0; i < sizeof(source) / sizeof(source[0]); ++i)
        source[i] = (int16_t)((i * 37u) & 0x7fffu);

    gameclip_audio_queue_reset();
    assert(gameclip_audio_queue_tap_registered() == 0u);
    gameclip_audio_queue_mark_tap_registered();
    assert(gameclip_audio_queue_tap_registered() == 1u);
    gameclip_audio_queue_set_enabled(1);
    assert(gameclip_audio_queue_write(source, 1024u, 48000u, 2u, 123456789u) == 1);
    assert(gameclip_audio_queue_read(output, sizeof(output), &info) == 1);
    assert(info.byte_count == 4096u);
    assert(info.sample_rate == 48000u && info.channels == 2u);
    assert(info.monotonic_ns == 123456789u);
    assert(memcmp(source, output, info.byte_count) == 0);

    gameclip_audio_queue_reset();
    gameclip_audio_queue_set_enabled(1);
    for (uint64_t i = 0; i < 63u; ++i)
        assert(gameclip_audio_queue_write(source, 1u, 48000u, 2u, i + 1u) == 1);
    assert(gameclip_audio_queue_write(source, 1u, 48000u, 2u, 99u) == 0);
    assert(gameclip_audio_queue_dropped_packets() == 1u);
    assert(gameclip_audio_queue_high_water_packets() == 63u);
    for (uint64_t i = 0; i < 63u; ++i) {
        assert(gameclip_audio_queue_read(output, sizeof(output), &info) == 1);
        assert(info.monotonic_ns == i + 1u);
    }
    assert(gameclip_audio_queue_read(output, sizeof(output), &info) == 0);
    assert(gameclip_audio_queue_written_packets() == 63u);
    assert(gameclip_audio_queue_read_packets() == 63u);

    gameclip_audio_queue_reset();
    gameclip_audio_queue_set_enabled(1);
    assert(gameclip_audio_queue_write(source, 2048u, 48000u, 2u, 1u) == 1);
    assert(gameclip_audio_queue_write(source, 2049u, 48000u, 2u, 2u) == 0);
    assert(gameclip_audio_queue_write(source, 10u, 48000u, 3u, 3u) == 0);
    assert(gameclip_audio_queue_dropped_packets() == 2u);
    gameclip_audio_queue_set_enabled(0);
    assert(gameclip_audio_queue_write(source, 1u, 48000u, 2u, 4u) == 0);
    assert(gameclip_audio_queue_dropped_packets() == 2u);
    puts("GameClip native audio queue tests passed");
    return 0;
}
