package com.russoviller.cryogenic.gameclip

import androidx.annotation.Keep

/** JNI consumer for the real-time OpenAL PCM queue. All polling/encoding happens off the mixer thread. */
@Keep
object GameClipNativeAudioQueue {
    init {
        // libpojavexec is loaded by the game runtime before GameClip IPC starts.
    }

    @JvmStatic external fun nativeSetEnabled(enabled: Boolean)
    @JvmStatic external fun nativePoll(output: ByteArray, metadata: LongArray): Int
    @JvmStatic external fun nativeDiagnostics(): LongArray
}

/** Drains native PCM and encodes AAC on a dedicated worker; never requests microphone or projection. */
internal class GameClipNativeAudioCapture(
    private val onFormat: (android.media.MediaFormat) -> Unit,
    private val onSample: (ByteArray, Long, Int) -> Unit,
    private val onFailure: (Throwable) -> Unit
) : AutoCloseable {
    private val running = java.util.concurrent.atomic.AtomicBoolean(false)
    val isRunning: Boolean get() = running.get() && worker?.isAlive == true
    @Volatile private var worker: Thread? = null
    @Volatile private var encoder: android.media.MediaCodec? = null
    @Volatile private var activeRate = 0
    @Volatile private var activeChannels = 0

    @Synchronized
    fun start() {
        if (!running.compareAndSet(false, true)) return
        if (worker?.isAlive == true) {
            running.set(false)
            onFailure(java.io.IOException("Previous native audio worker is still stopping"))
            return
        }
        worker = null
        try {
            GameClipNativeAudioQueue.nativeSetEnabled(true)
            worker = Thread(::captureLoop, "GameClip-NativeAudio").apply {
                isDaemon = true
                start()
            }
        } catch (failure: Throwable) {
            runCatching { GameClipNativeAudioQueue.nativeSetEnabled(false) }
            running.set(false)
            onFailure(failure)
        }
    }

    private fun captureLoop() {
        runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO) }
        val packet = ByteArray(8192)
        val metadata = LongArray(3)
        val info = android.media.MediaCodec.BufferInfo()
        val captureStartNs = System.nanoTime()
        try {
            while (running.get()) {
                val size = GameClipNativeAudioQueue.nativePoll(packet, metadata)
                if (size < 0) throw java.io.IOException("Native GameClip PCM queue read failed")
                if (size == 0) {
                    try { Thread.sleep(5L) } catch (_: InterruptedException) {
                        if (!running.get()) break
                    }
                    continue
                }
                val rate = metadata[0].toInt()
                val channels = metadata[1].toInt()
                val packetTimeNs = metadata[2]
                if (packetTimeNs < captureStartNs) continue
                val ptsUs = packetTimeNs / 1_000L
                if (rate !in 8_000..192_000 || channels !in 1..2 ||
                    size > packet.size || size % (channels * 2) != 0) {
                    throw java.io.IOException("Invalid native PCM packet: bytes=$size rate=$rate channels=$channels")
                }
                ensureEncoder(rate, channels)
                val codec = encoder ?: throw java.io.IOException("AAC encoder unavailable")
                var inputIndex = codec.dequeueInputBuffer(10_000L)
                while (inputIndex < 0 && running.get()) {
                    drainEncoder(codec, info, false)
                    inputIndex = codec.dequeueInputBuffer(10_000L)
                }
                if (!running.get()) break
                val input = codec.getInputBuffer(inputIndex)
                    ?: throw java.io.IOException("AAC encoder returned no input buffer")
                input.clear()
                if (input.remaining() < size) throw java.io.IOException("AAC input buffer too small for PCM packet")
                input.put(packet, 0, size)
                codec.queueInputBuffer(inputIndex, 0, size, ptsUs, 0)
                drainEncoder(codec, info, false)
            }
            encoder?.let { codec ->
                val deadlineNs = System.nanoTime() + 1_000_000_000L
                var inputIndex = -1
                while (inputIndex < 0 && System.nanoTime() < deadlineNs) {
                    inputIndex = codec.dequeueInputBuffer(10_000L)
                    if (inputIndex < 0) drainEncoder(codec, info, false)
                }
                if (inputIndex >= 0) {
                    codec.queueInputBuffer(inputIndex, 0, 0, System.nanoTime() / 1_000L,
                        android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    drainEncoder(codec, info, true)
                }
            }
        } catch (failure: Throwable) {
            if (running.get()) onFailure(failure)
        } finally {
            running.set(false)
            runCatching { GameClipNativeAudioQueue.nativeSetEnabled(false) }
            releaseEncoder()
        }
    }

    private fun ensureEncoder(rate: Int, channels: Int) {
        if (encoder != null) {
            if (activeRate != rate || activeChannels != channels) {
                throw java.io.IOException("OpenAL PCM format changed during capture")
            }
            return
        }
        val format = android.media.MediaFormat.createAudioFormat(
            android.media.MediaFormat.MIMETYPE_AUDIO_AAC, rate, channels
        ).apply {
            setInteger(android.media.MediaFormat.KEY_AAC_PROFILE,
                android.media.MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(android.media.MediaFormat.KEY_BIT_RATE, 128_000)
            setInteger(android.media.MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        }
        val codec = android.media.MediaCodec.createEncoderByType(android.media.MediaFormat.MIMETYPE_AUDIO_AAC)
        try {
            codec.configure(format, null, null, android.media.MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            activeRate = rate
            activeChannels = channels
            encoder = codec
        } catch (failure: Throwable) {
            runCatching { codec.stop() }
            codec.release()
            throw failure
        }
    }

    private fun drainEncoder(codec: android.media.MediaCodec,
                             info: android.media.MediaCodec.BufferInfo,
                             endOfStream: Boolean) {
        var idle = 0
        while (idle < if (endOfStream) 20 else 1) {
            when (val index = codec.dequeueOutputBuffer(info, if (endOfStream) 10_000L else 0L)) {
                android.media.MediaCodec.INFO_TRY_AGAIN_LATER -> idle++
                android.media.MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    onFormat(codec.outputFormat)
                    idle = 0
                }
                else -> if (index >= 0) {
                    try {
                        val output = codec.getOutputBuffer(index)
                        if (output != null && info.size > 0 &&
                            info.flags and android.media.MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            val bytes = ByteArray(info.size)
                            val copy = output.duplicate()
                            copy.position(info.offset)
                            copy.limit(info.offset + info.size)
                            copy.get(bytes)
                            onSample(bytes, info.presentationTimeUs,
                                info.flags and android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv())
                        }
                        if (info.flags and android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    } finally {
                        codec.releaseOutputBuffer(index, false)
                    }
                    idle = 0
                } else idle++
            }
        }
    }

    fun diagnostics(): String {
        val values = runCatching { GameClipNativeAudioQueue.nativeDiagnostics() }.getOrNull()
        return if (values == null || values.size < 5) "nativeAudio=unavailable"
        else {
            val tap = if (values[4] != 0L) "registered" else "not_registered"
            val pcm = if (values[0] > 0L) "seen" else "not_seen"
            val workerState = if (isRunning) "running" else "stopped"
            "worker=" + workerState + ",tap=" + tap + ",pcm=" + pcm +
                ",rate=" + activeRate + ",channels=" + activeChannels +
                ",written=" + values[0] + ",read=" + values[1] +
                ",dropped=" + values[2] + ",queueHighWater=" + values[3]
        }
    }
    @Synchronized
    fun stop() {
        running.set(false)
        runCatching { GameClipNativeAudioQueue.nativeSetEnabled(false) }
        val activeWorker = worker
        activeWorker?.interrupt()
        if (activeWorker != null && activeWorker !== Thread.currentThread()) {
            runCatching { activeWorker.join(5_000L) }
            if (activeWorker.isAlive) {
                // The worker owns MediaCodec. Never release it concurrently from this thread.
                onFailure(java.io.IOException("Native audio worker did not stop within 5 seconds"))
                return
            }
        }
        worker = null
        // captureLoop() releases MediaCodec in its finally block.
    }

    private fun releaseEncoder() {
        val codec = encoder
        encoder = null
        activeRate = 0
        activeChannels = 0
        if (codec != null) {
            runCatching { codec.stop() }
            runCatching { codec.release() }
        }
    }

    override fun close() = stop()
}
