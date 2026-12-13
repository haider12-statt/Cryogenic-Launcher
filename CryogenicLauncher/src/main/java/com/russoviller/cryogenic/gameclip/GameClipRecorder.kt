package com.russoviller.cryogenic.gameclip

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.Surface
import com.russoviller.cryogenic.bridge.ZLBridge
import java.io.IOException
import java.nio.ByteBuffer
import java.util.ArrayDeque
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Launcher-process AVC capture owner. The native EGL bridge submits Minecraft-only frames
 * to the MediaCodec input Surface; encoded samples feed both manual recording and replay.
 */
class GameClipRecorder(context: Context) : AutoCloseable {
    private val resolver = context.applicationContext.contentResolver
    private val ringLock = Any()
    private val recordingLock = Any()
    private val replayRing = ArrayDeque<EncodedSample>()

    @Volatile private var codec: MediaCodec? = null
    @Volatile private var inputSurface: Surface? = null
    @Volatile private var drainThread: Thread? = null
    @Volatile private var outputFormat: MediaFormat? = null
    @Volatile private var drainFailure: Throwable? = null
    @Volatile private var stopping = false
    @Volatile private var manualSession: ClipOutput? = null

    private var ringBytes = 0L
    @Volatile private var maxRingBytes = DEFAULT_RING_BYTES
    private val capturingFlag = AtomicBoolean(false)
    val isCapturing: Boolean get() = capturingFlag.get()
    val isRecording: Boolean get() = synchronized(recordingLock) { manualSession != null }

    @Throws(IOException::class)
    fun startCapture() {
        val profile = readCompanionSettings()
        configuredReplaySeconds = profile.replaySeconds
        try {
            startCapture(profile.width, profile.height, profile.fps, profile.bitrate)
        } catch (preferredFailure: Throwable) {
            if (profile.width == DEFAULT_WIDTH && profile.height == DEFAULT_HEIGHT &&
                profile.fps == DEFAULT_FPS
            ) throw preferredFailure
            try {
                startCapture(DEFAULT_WIDTH, DEFAULT_HEIGHT, DEFAULT_FPS, DEFAULT_BITRATE)
            } catch (fallbackFailure: Throwable) {
                fallbackFailure.addSuppressed(preferredFailure)
                throw fallbackFailure
            }
        }
    }

    @Synchronized
    @Throws(IOException::class)
    fun startCapture(width: Int, height: Int, fps: Int, bitrate: Int) {
        if (capturingFlag.get() || codec != null) {
            throw IllegalStateException("GameClip capture is already active")
        }
        require(width >= 320 && height >= 240 && width % 2 == 0 && height % 2 == 0)
        require(fps in 15..60 && bitrate >= 500_000)
        maxRingBytes = minOf(MAX_RING_BYTES, maxOf(DEFAULT_RING_BYTES, bitrate.toLong() * MAX_REPLAY_SECONDS / 8L * 110L / 100L))

        var createdCodec: MediaCodec? = null
        var createdSurface: Surface? = null
        try {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                if (Build.VERSION.SDK_INT >= 29) setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
            }
            createdCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            createdCodec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            createdSurface = createdCodec.createInputSurface()
            createdCodec.start()

            codec = createdCodec
            inputSurface = createdSurface
            outputFormat = null
            drainFailure = null
            stopping = false
            synchronized(ringLock) {
                replayRing.clear()
                ringBytes = 0L
            }

            // VMActivity and the EGL bridge run in the same :game process.
            ZLBridge.setGameClipTargetFps(fps)
            ZLBridge.setGameClipInputSurface(createdSurface)
            capturingFlag.set(true)
            drainThread = Thread(::drainOutput, "GameClip-MP4Drain").apply {
                isDaemon = true
                start()
            }
        } catch (failure: Throwable) {
            runCatching { ZLBridge.setGameClipInputSurface(null) }
            capturingFlag.set(false)
            runCatching { createdSurface?.release() }
            runCatching { createdCodec?.stop() }
            runCatching { createdCodec?.release() }
            codec = null
            inputSurface = null
            drainThread = null
            if (failure is IOException) throw failure
            throw IOException("Could not start GameClip AVC capture", failure)
        }
    }

    @Synchronized
    @Throws(IOException::class)
    fun startManualRecording() {
        if (!capturingFlag.get()) throw IllegalStateException("GameClip capture is not active")
        val output = createClipOutput()
        synchronized(recordingLock) {
            if (manualSession != null) {
                output.abort()
                throw IllegalStateException("Manual recording is already active")
            }
            manualSession = output
        }
        requestSyncFrame()
    }

    @Synchronized
    @Throws(IOException::class)
    fun stopManualRecording() {
        val output = synchronized(recordingLock) {
            val current = manualSession
            manualSession = null
            current
        } ?: return
        output.finish()
    }

    /**
     * Writes a snapshot of the encoded ring. The snapshot begins at a sync frame,
     * uses the encoder's original codec configuration, and is muxed off the render thread.
     */
    @Synchronized
    @Throws(IOException::class)
    fun saveReplay(seconds: Int): String {
        require(seconds in 1..MAX_REPLAY_SECONDS)
        val snapshot = synchronized(ringLock) {
            val format = outputFormat ?: throw IOException("AVC encoder format is not ready")
            if (replayRing.isEmpty()) throw IOException("Replay buffer is empty")
            val all = replayRing.toList()
            val cutoff = all.last().presentationTimeUs - seconds * 1_000_000L
            var startIndex = -1
            for (index in all.indices) {
                val sample = all[index]
                if (sample.presentationTimeUs <= cutoff && sample.isKeyFrame) startIndex = index
            }
            if (startIndex < 0) startIndex = all.indexOfFirst { it.isKeyFrame }
            if (startIndex < 0) throw IOException("Replay buffer has no key frame yet")
            format to all.subList(startIndex, all.size).toList()
        }
        val format = snapshot.first
        val samples = snapshot.second

        val output = createClipOutput()
        try {
            samples.forEach { output.writeReplaySample(it, format) }
            return output.finish()
        } catch (failure: Throwable) {
            output.abort()
            if (failure is IOException) throw failure
            throw IOException("Could not save GameClip replay", failure)
        }
    }

    @Synchronized
    fun saveConfiguredReplay(): String {
        val seconds = readCompanionSettings().replaySeconds
        configuredReplaySeconds = seconds
        return saveReplay(seconds)
    }

    @Volatile
    var configuredReplaySeconds: Int = DEFAULT_REPLAY_SECONDS
        private set

    private fun readCompanionSettings(): CaptureProfile {
        return try {
            val settings = resolver.call(PROVIDER_URI, METHOD_GET_SETTINGS, null, null)
                ?: throw IOException("No GameClip settings response")
            val resolution = settings.getString(EXTRA_RESOLUTION) ?: "720p"
            val fps = settings.getInt(EXTRA_FPS, DEFAULT_FPS).coerceIn(15, 60)
            val replaySeconds = settings.getInt(EXTRA_REPLAY_SECONDS, DEFAULT_REPLAY_SECONDS)
                .coerceIn(30, MAX_REPLAY_SECONDS)
            if (resolution == "1080p") {
                CaptureProfile(1920, 1080, fps, 8_000_000, replaySeconds)
            } else {
                CaptureProfile(DEFAULT_WIDTH, DEFAULT_HEIGHT, fps, DEFAULT_BITRATE, replaySeconds)
            }
        } catch (_: Throwable) {
            CaptureProfile(DEFAULT_WIDTH, DEFAULT_HEIGHT, DEFAULT_FPS,
                DEFAULT_BITRATE, DEFAULT_REPLAY_SECONDS)
        }
    }

    private data class CaptureProfile(
        val width: Int,
        val height: Int,
        val fps: Int,
        val bitrate: Int,
        val replaySeconds: Int
    )

    private fun requestSyncFrame() {
        runCatching {
            codec?.setParameters(Bundle().apply {
                putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
            })
        }
    }

    private fun drainOutput() {
        val activeCodec = codec ?: return
        val info = MediaCodec.BufferInfo()
        try {
            var endOfStream = false
            while (!endOfStream) {
                val index = activeCodec.dequeueOutputBuffer(info, DRAIN_TIMEOUT_US)
                when {
                    index == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        outputFormat = activeCodec.outputFormat
                    }
                    index >= 0 -> {
                        try {
                            val encoded = activeCodec.getOutputBuffer(index)
                            if (encoded != null && info.size > 0 &&
                                info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                            ) {
                                val bytes = ByteArray(info.size)
                                val duplicate = encoded.duplicate()
                                duplicate.position(info.offset)
                                duplicate.limit(info.offset + info.size)
                                duplicate.get(bytes)
                                val sampleFlags = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM.inv()
                                val sample = EncodedSample(bytes, info.presentationTimeUs, sampleFlags)
                                appendReplaySample(sample)
                                writeManualSample(sample)
                            }
                            endOfStream = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        } finally {
                            activeCodec.releaseOutputBuffer(index, false)
                        }
                    }
                }
            }
        } catch (failure: Throwable) {
            drainFailure = failure
        }
    }

    private fun appendReplaySample(sample: EncodedSample) {
        synchronized(ringLock) {
            replayRing.addLast(sample)
            ringBytes += sample.bytes.size
            val newestPts = sample.presentationTimeUs
            while (replayRing.isNotEmpty()) {
                val first = replayRing.peekFirst()
                val tooOld = newestPts - first.presentationTimeUs > MAX_REPLAY_SECONDS * 1_000_000L
                val tooLarge = ringBytes > maxRingBytes
                if (!tooOld && !tooLarge) break
                ringBytes -= replayRing.removeFirst().bytes.size
            }
        }
    }

    private fun writeManualSample(sample: EncodedSample) {
        synchronized(recordingLock) {
            val session = manualSession ?: return
            try {
                session.writeManualSample(sample, outputFormat)
            } catch (failure: Throwable) {
                manualSession = null
                session.abort()
                drainFailure = failure
            }
        }
    }

    private fun createClipOutput(): ClipOutput {
        val request = Bundle().apply {
            putString(EXTRA_DISPLAY_NAME, "GameClip-${System.currentTimeMillis()}.mp4")
        }
        val reservation = resolver.call(PROVIDER_URI, METHOD_CREATE_CLIP, null, request)
            ?: throw IOException("GameClip companion provider did not respond")
        val rawUri = reservation.getString(EXTRA_CLIP_URI)
            ?: throw IOException("GameClip companion returned no clip URI")
        val uri = Uri.parse(rawUri)
        val descriptor = try {
            resolver.openFileDescriptor(uri, "w")
                ?: throw IOException("Could not open private GameClip output")
        } catch (failure: Throwable) {
            runCatching { abortClip(uri) }
            if (failure is IOException) throw failure
            throw IOException("Could not open private GameClip output", failure)
        }
        try {
            val muxer = MediaMuxer(
                descriptor.fileDescriptor,
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            )
            return ClipOutput(uri, descriptor, muxer)
        } catch (failure: Throwable) {
            runCatching { descriptor.close() }
            runCatching { abortClip(uri) }
            if (failure is IOException) throw failure
            throw IOException("Could not create GameClip MP4 muxer", failure)
        }
    }

    private inner class ClipOutput(
        private val uri: Uri,
        private val descriptor: android.os.ParcelFileDescriptor,
        private val muxer: MediaMuxer
    ) {
        private var muxerStarted = false
        private var track = -1
        private var samplesWritten = 0L
        private var basePtsUs = -1L
        private var closed = false

        fun writeManualSample(sample: EncodedSample, format: MediaFormat?) {
            if (basePtsUs < 0L && !sample.isKeyFrame) return
            val outputFormat = format ?: return
            if (!muxerStarted) {
                track = muxer.addTrack(outputFormat)
                muxer.start()
                muxerStarted = true
                basePtsUs = sample.presentationTimeUs
            }
            writeSample(sample)
        }

        fun writeReplaySample(sample: EncodedSample, format: MediaFormat) {
            if (basePtsUs < 0L && !sample.isKeyFrame) return
            if (!muxerStarted) {
                track = muxer.addTrack(format)
                muxer.start()
                basePtsUs = sample.presentationTimeUs
                if (!sample.isKeyFrame) throw IOException("Replay snapshot does not begin at a key frame")
            }
            writeSample(sample)
        }

        private fun writeSample(sample: EncodedSample) {
            val buffer = ByteBuffer.wrap(sample.bytes)
            val info = MediaCodec.BufferInfo().apply {
                set(0, sample.bytes.size, (sample.presentationTimeUs - basePtsUs).coerceAtLeast(0L), sample.flags)
            }
            muxer.writeSampleData(track, buffer, info)
            samplesWritten++
        }

        fun finish(): String {
            if (closed) throw IOException("Clip output is already closed")
            closed = true
            var failure: Throwable? = null
            try {
                if (!muxerStarted || samplesWritten == 0L) {
                    throw IOException("No keyframe reached the MP4 muxer")
                }
                muxer.stop()
            } catch (error: Throwable) {
                failure = error
            } finally {
                runCatching { muxer.release() }
                runCatching { descriptor.close() }
            }
            if (failure != null) {
                runCatching { abortClip(uri) }
                val error = failure
                if (error is IOException) throw error
                throw IOException("Could not finalize GameClip MP4", error)
            }
            return try {
                finalizeClip(uri)
            } catch (error: Throwable) {
                runCatching { abortClip(uri) }
                throw IOException("MP4 was encoded but could not be added to the GameClip library", error)
            }
        }

        fun abort() {
            if (closed) return
            closed = true
            runCatching { muxer.release() }
            runCatching { descriptor.close() }
            runCatching { abortClip(uri) }
        }
    }

    private fun finalizeClip(uri: Uri): String {
        val extras = Bundle().apply { putString(EXTRA_CLIP_URI, uri.toString()) }
        val result = resolver.call(PROVIDER_URI, METHOD_FINISH_CLIP, null, extras)
            ?: throw IOException("GameClip companion did not finalize the clip")
        val finalUri = result.getString(EXTRA_FINAL_URI)?.let(Uri::parse)
            ?: throw IOException("GameClip companion returned no finalized URI")
        return finalUri.lastPathSegment ?: "GameClip.mp4"
    }

    private fun abortClip(uri: Uri) {
        val extras = Bundle().apply { putString(EXTRA_CLIP_URI, uri.toString()) }
        resolver.call(PROVIDER_URI, METHOD_ABORT_CLIP, null, extras)
    }

    @Synchronized
    @Throws(IOException::class)
    fun stopCapture() {
        if (!capturingFlag.get()) return
        runCatching { ZLBridge.setGameClipInputSurface(null) }
        runCatching { stopManualRecording() }
        stopping = true
        try {
            codec?.signalEndOfInputStream()
        } catch (failure: Throwable) {
            drainFailure = failure
        }

        val worker = drainThread
        if (worker != null) {
            try {
                worker.join(FINALIZE_TIMEOUT_MS)
            } catch (interrupted: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Interrupted while stopping GameClip capture", interrupted)
            }
            if (worker.isAlive) {
                throw IOException("GameClip encoder is still draining; resources were retained safely")
            }
        }

        val failure = drainFailure
        releaseCaptureResources()
        if (failure != null) throw IOException("GameClip capture stopped after an encoder error", failure)
    }

    private fun releaseCaptureResources() {
        runCatching { inputSurface?.release() }
        inputSurface = null
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        codec = null
        drainThread = null
        capturingFlag.set(false)
        stopping = false
    }

    override fun close() {
        if (isCapturing) runCatching { stopCapture() }
    }

    private data class EncodedSample(
        val bytes: ByteArray,
        val presentationTimeUs: Long,
        val flags: Int
    ) {
        val isKeyFrame: Boolean get() = flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
    }

    companion object {
        private const val PROVIDER_AUTHORITY = "io.gameclip.companion.clipstore"
        private val PROVIDER_URI = Uri.parse("content://$PROVIDER_AUTHORITY")
        private const val METHOD_CREATE_CLIP = "createClip"
        private const val METHOD_FINISH_CLIP = "finishClip"
        private const val METHOD_ABORT_CLIP = "abortClip"
        private const val METHOD_GET_SETTINGS = "getSettings"
        private const val EXTRA_DISPLAY_NAME = "displayName"
        private const val EXTRA_CLIP_URI = "clipUri"
        private const val EXTRA_FINAL_URI = "finalUri"
        private const val EXTRA_RESOLUTION = "resolution"
        private const val EXTRA_FPS = "fps"
        private const val EXTRA_REPLAY_SECONDS = "replaySeconds"
        private const val DEFAULT_WIDTH = 1280
        private const val DEFAULT_HEIGHT = 720
        private const val DEFAULT_FPS = 30
        private const val DEFAULT_BITRATE = 6_000_000
        private const val DEFAULT_REPLAY_SECONDS = 60
        private const val MAX_REPLAY_SECONDS = 120
        private const val DEFAULT_RING_BYTES = 96L * 1024L * 1024L
        private const val MAX_RING_BYTES = 128L * 1024L * 1024L
        private const val DRAIN_TIMEOUT_US = 10_000L
        private const val FINALIZE_TIMEOUT_MS = 15_000L
    }
}
