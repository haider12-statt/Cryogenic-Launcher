#ifndef CRYOGENIC_GAMECLIP_AUDIO_QUEUE_H
#define CRYOGENIC_GAMECLIP_AUDIO_QUEUE_H

#include <stddef.h>
#include <stdint.h>

/*
 * Real-time PCM handoff for the OpenAL mixer callback.
 *
 * Producer contract:
 * - One audio callback producer (OpenSL mixer OR Oboe callback).
 * - Never blocks, allocates, locks, or calls JNI.
 * - Input is interleaved signed 16-bit PCM.
 *
 * Consumer contract:
 * - A non-real-time worker drains packets with gameclip_audio_queue_read().
 * - Returned timestamps are CLOCK_MONOTONIC nanoseconds from the producer.
 */

#define GAMECLIP_AUDIO_MAX_PACKET_BYTES 8192u

typedef struct gameclip_audio_packet_info {
    uint32_t byte_count;
    uint32_t sample_rate;
    uint32_t channels;
    uint64_t monotonic_ns;
} gameclip_audio_packet_info;

/* Returns 1 when queued, 0 when the bounded queue is full or input is invalid. */
void gameclip_audio_queue_mark_tap_registered(void);
uint64_t gameclip_audio_queue_tap_registered(void);
void gameclip_audio_queue_set_enabled(int enabled);
int gameclip_audio_queue_write(const int16_t *pcm, uint32_t frames,
                               uint32_t sample_rate, uint32_t channels,
                               uint64_t monotonic_ns);

/* Copies one packet into caller-owned memory; returns 1 if a packet was read. */
int gameclip_audio_queue_read(int16_t *destination, size_t destination_bytes,
                              gameclip_audio_packet_info *info);

/* Diagnostics; safe to read from a non-real-time thread. */
uint64_t gameclip_audio_queue_dropped_packets(void);
uint64_t gameclip_audio_queue_written_packets(void);
uint64_t gameclip_audio_queue_read_packets(void);
uint64_t gameclip_audio_queue_high_water_packets(void);
void gameclip_audio_queue_reset(void);

#endif
