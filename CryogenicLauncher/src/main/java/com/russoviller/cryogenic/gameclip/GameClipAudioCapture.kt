package com.russoviller.cryogenic.gameclip

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Process
import androidx.annotation.RequiresApi
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Captures device playback (never the microphone) and encodes it as AAC.
 *
 * The caller owns the MediaProjection consent flow and must pass a fresh projection token.
 * Callbacks are invoked from the audio worker thread and must remain lightweight.
 */
@RequiresApi(Build.VERSION_CODES.Q)
internal class GameClipAudioCapture(
    private val projection: MediaProjection,
    private val onFormat: (MediaFormat) -> Unit,
    private val onSample: (ByteArray, Long, Int) -> Unit,
    private val onFailure: (Throwable) -> Unit
) : AutoCloseable {

    private val running = AtomicBoolean(false)
    @Volatile private var worker: Thread? = null
    @Volatile private var recorder: AudioRecord? = null
    @Volatile private var encoder: MediaCodec? = null
    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            if (running.get()) onFailure(IOException("Android stopped the GameClip playback capture session"))
            stop()
        }
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    @Throws(IOException::class)
    fun start() {
        if (!running.compareAndSet(false, true)) return
        var createdRecorder: AudioRecord? = null
        var createdEncoder: MediaCodec? = null
        try {
            val channelMask = AudioFormat.CHANNEL_IN_STEREO
            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, channelMask, AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) throw IOException("Internal audio capture is unsupported")
            val playbackConfig = AudioPlaybackCaptureConfiguration.Builder(projection)
                // The game is embedded in this app process; exclude audio from every other app.
                .addMatchingUid(Process.myUid())
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()
            createdRecorder = AudioRecord.Builder()
                .setAudioPlaybackCaptureConfig(playbackConfig)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(channelMask)
                        .build()
                )
                .setBufferSizeInBytes((minBuffer * 4).coerceAtLeast(PCM_CHUNK_BYTES * 4))
                .build()
            if (createdRecorder.state != AudioRecord.STATE_INITIALIZED) {
                throw IOException("Android did not initialize internal audio capture")
            }

            val format = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, CHANNEL_COUNT
            ).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, PCM_CHUNK_BYTES * 2)
            }
            createdEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            createdEncoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            createdEncoder.start()

            recorder = createdRecorder
            encoder = createdEncoder
            projection.registerCallback(projectionCallback, android.os.Handler(android.os.Looper.getMainLooper()))
            createdRecorder.startRecording()
            worker = Thread(::captureLoop, "GameClip-AudioCapture").apply {
                isDaemon = true
                start()
            }
        } catch (failure: Throwable) {
            running.set(false)
            runCatching { createdRecorder?.release() }
            runCatching { createdEncoder?.stop() }
            runCatching { createdEncoder?.release() }
            recorder = null
            encoder = null
            if (failure is IOException) throw failure
            throw IOException("Could not start internal game audio capture", failure)
        }
    }

    private fun captureLoop() {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
        val audio = recorder ?: return
        val codec = encoder ?: return
        val pcm = ShortArray(PCM_FRAMES * CHANNEL_COUNT)
        val info = MediaCodec.BufferInfo()
        var framesSubmitted = 0L
        // Native EGL stamps video frames with CLOCK_MONOTONIC; use the same clock domain.
        val timelineBaseUs = System.nanoTime() / 1_000L
        try {
            while (running.get()) {
                drainEncoder(codec, info, false)
                val read = audio.read(pcm, 0, pcm.size, AudioRecord.READ_BLOCKING)
                if (read < 0) throw IOException("AudioRecord.read failed: $read")
                if (read == 0) continue

                var inputIndex = codec.dequeueInputBuffer(INPUT_TIMEOUT_US)
                while (inputIndex < 0 && running.get()) {
                    drainEncoder(codec, info, false)
                    inputIndex = codec.dequeueInputBuffer(INPUT_TIMEOUT_US)
                }
                if (!running.get()) break
                val input = codec.getInputBuffer(inputIndex)
                    ?: throw IOException("AAC encoder returned no input buffer")
                input.clear()
                val byteCount = read * 2
                if (input.remaining() < byteCount) throw IOException("AAC input buffer is too small")
                for (i in 0 until read) {
                    val value = pcm[i].toInt()
                    input.put(value.toByte())
                    input.put((value shr 8).toByte())
                }
                val ptsUs = timelineBaseUs + framesSubmitted * 1_000_000L / SAMPLE_RATE
                codec.queueInputBuffer(inputIndex, 0, byteCount, ptsUs, 0)
                framesSubmitted += read / CHANNEL_COUNT
                drainEncoder(codec, info, false)
            }
            val inputIndex = codec.dequeueInputBuffer(INPUT_TIMEOUT_US)
            if (inputIndex >= 0) {
                codec.queueInputBuffer(
                    inputIndex, 0, 0,
                    timelineBaseUs + framesSubmitted * 1_000_000L / SAMPLE_RATE,
                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                )
            }
            drainEncoder(codec, info, true)
        } catch (failure: Throwable) {
            if (running.get()) onFailure(failure)
        } finally {
            running.set(false)
        }
    }

    private fun drainEncoder(codec: MediaCodec, info: MediaCodec.BufferInfo, endOfStream: Boolean) {
        var idleCount = 0
        val maxIdleLoops = if (endOfStream) 20 else 1
        while (idleCount < maxIdleLoops) {
            when (val index = codec.dequeueOutputBuffer(info, if (endOfStream) INPUT_TIMEOUT_US else 0L)) {
                MediaCodec.INFO_TRY_AGAIN_LATER -> idleCount++
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    onFormat(codec.outputFormat)
                    idleCount = 0
                }
                else -> if (index >= 0) {
                    try {
                        val output = codec.getOutputBuffer(index)
                        if (output != null && info.size > 0 &&
                            info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                        ) {
                            val bytes = ByteArray(info.size)
                            val copy = output.duplicate()
                            copy.position(info.offset)
                            copy.limit(info.offset + info.size)
                            copy.get(bytes)
                            val sampleFlags = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv()
                            onSample(bytes, info.presentationTimeUs, sampleFlags)
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    } finally {
                        codec.releaseOutputBuffer(index, false)
                    }
                    idleCount = 0
                } else {
                    idleCount++
                }
            }
        }
    }

    @Synchronized
    fun stop() {
        running.set(false)
        runCatching { recorder?.stop() }
        runCatching { worker?.join(STOP_TIMEOUT_MS) }
        worker = null
        runCatching { projection.unregisterCallback(projectionCallback) }
        runCatching { encoder?.stop() }
        runCatching { encoder?.release() }
        runCatching { recorder?.release() }
        encoder = null
        recorder = null
    }

    override fun close() = stop()

    companion object {
        private const val SAMPLE_RATE = 48_000
        private const val CHANNEL_COUNT = 2
        private const val PCM_FRAMES = 960
        private const val PCM_CHUNK_BYTES = PCM_FRAMES * CHANNEL_COUNT * 2
        private const val AUDIO_BITRATE = 128_000
        private const val INPUT_TIMEOUT_US = 10_000L
        private const val STOP_TIMEOUT_MS = 2_000L
    }
}
