#include "gameclip_audio_queue.h"

#include <string.h>

/*
 * Fixed-capacity SPSC queue. Storage is static so the OpenAL callback never
 * allocates. Each slot owns its PCM bytes until the consumer advances read_idx.
 */
#define QUEUE_SLOT_COUNT 64u
#define QUEUE_SLOT_MASK (QUEUE_SLOT_COUNT - 1u)

typedef struct gameclip_audio_slot {
    gameclip_audio_packet_info info;
    int16_t pcm[GAMECLIP_AUDIO_MAX_PACKET_BYTES / sizeof(int16_t)];
} gameclip_audio_slot;

static gameclip_audio_slot g_slots[QUEUE_SLOT_COUNT];
static volatile uint32_t g_write_idx;
static volatile uint32_t g_read_idx;
static volatile uint32_t g_dropped;
static volatile uint32_t g_written;
static volatile uint32_t g_read;
static volatile uint32_t g_high_water;
static volatile uint32_t g_enabled;
static volatile uint32_t g_tap_registered;

static inline uint32_t load_acquire_u32(volatile uint32_t *value) {
    return __atomic_load_n(value, __ATOMIC_ACQUIRE);
}
static inline void store_release_u32(volatile uint32_t *value, uint32_t next) {
    __atomic_store_n(value, next, __ATOMIC_RELEASE);
}

void gameclip_audio_queue_mark_tap_registered(void) {
    __atomic_store_n(&g_tap_registered, 1u, __ATOMIC_RELEASE);
}

uint64_t gameclip_audio_queue_tap_registered(void) {
    return (uint64_t)__atomic_load_n(&g_tap_registered, __ATOMIC_ACQUIRE);
}

void gameclip_audio_queue_set_enabled(int enabled) {
    __atomic_store_n(&g_enabled, enabled ? 1u : 0u, __ATOMIC_RELEASE);
}

int gameclip_audio_queue_write(const int16_t *pcm, uint32_t frames,
                               uint32_t sample_rate, uint32_t channels,
                               uint64_t monotonic_ns) {
    if (!__atomic_load_n(&g_enabled, __ATOMIC_RELAXED)) return 0;
    if (!pcm || frames == 0u || sample_rate == 0u ||
        (channels != 1u && channels != 2u)) {
        __atomic_add_fetch(&g_dropped, 1u, __ATOMIC_RELAXED);
        return 0;
    }

    const uint64_t byte_count64 = (uint64_t) frames * channels * sizeof(int16_t);
    if (byte_count64 > GAMECLIP_AUDIO_MAX_PACKET_BYTES) {
        __atomic_add_fetch(&g_dropped, 1u, __ATOMIC_RELAXED);
        return 0;
    }

    const uint32_t write_idx = load_acquire_u32(&g_write_idx);
    const uint32_t next_idx = (write_idx + 1u) & QUEUE_SLOT_MASK;
    const uint32_t read_idx = load_acquire_u32(&g_read_idx);
    if (next_idx == read_idx) {
        __atomic_add_fetch(&g_dropped, 1u, __ATOMIC_RELAXED);
        return 0;
    }

    gameclip_audio_slot *slot = &g_slots[write_idx];
    const uint32_t byte_count = (uint32_t) byte_count64;
    memcpy(slot->pcm, pcm, byte_count);
    slot->info.byte_count = byte_count;
    slot->info.sample_rate = sample_rate;
    slot->info.channels = channels;
    slot->info.monotonic_ns = monotonic_ns;

    /* Publish only after the packet data and metadata are complete. */
    store_release_u32(&g_write_idx, next_idx);
    const uint32_t depth = (next_idx - read_idx) & QUEUE_SLOT_MASK;
    uint32_t observed = __atomic_load_n(&g_high_water, __ATOMIC_RELAXED);
    while (depth > observed &&
           !__atomic_compare_exchange_n(&g_high_water, &observed, depth, 1,
                                        __ATOMIC_RELAXED, __ATOMIC_RELAXED)) { }
    __atomic_add_fetch(&g_written, 1u, __ATOMIC_RELAXED);
    return 1;
}

int gameclip_audio_queue_read(int16_t *destination, size_t destination_bytes,
                              gameclip_audio_packet_info *info) {
    if (!destination || !info) return 0;

    const uint32_t read_idx = load_acquire_u32(&g_read_idx);
    if (read_idx == load_acquire_u32(&g_write_idx)) return 0;

    gameclip_audio_slot *slot = &g_slots[read_idx];
    const uint32_t byte_count = slot->info.byte_count;
    if (byte_count > destination_bytes) return 0;

    memcpy(destination, slot->pcm, byte_count);
    *info = slot->info;
    store_release_u32(&g_read_idx, (read_idx + 1u) & QUEUE_SLOT_MASK);
    __atomic_add_fetch(&g_read, 1u, __ATOMIC_RELAXED);
    return 1;
}

uint64_t gameclip_audio_queue_dropped_packets(void) {
    return (uint64_t) __atomic_load_n(&g_dropped, __ATOMIC_RELAXED);
}
uint64_t gameclip_audio_queue_written_packets(void) {
    return (uint64_t) __atomic_load_n(&g_written, __ATOMIC_RELAXED);
}
uint64_t gameclip_audio_queue_read_packets(void) {
    return (uint64_t) __atomic_load_n(&g_read, __ATOMIC_RELAXED);
}
uint64_t gameclip_audio_queue_high_water_packets(void) {
    return (uint64_t) __atomic_load_n(&g_high_water, __ATOMIC_RELAXED);
}

void gameclip_audio_queue_reset(void) {
    /* Call only while producer and consumer are stopped. */
    memset(g_slots, 0, sizeof(g_slots));
    __atomic_store_n(&g_write_idx, 0u, __ATOMIC_RELEASE);
    __atomic_store_n(&g_read_idx, 0u, __ATOMIC_RELEASE);
    __atomic_store_n(&g_dropped, 0u, __ATOMIC_RELAXED);
    __atomic_store_n(&g_written, 0u, __ATOMIC_RELAXED);
    __atomic_store_n(&g_read, 0u, __ATOMIC_RELAXED);
    __atomic_store_n(&g_high_water, 0u, __ATOMIC_RELAXED);
    __atomic_store_n(&g_enabled, 0u, __ATOMIC_RELEASE);
}
