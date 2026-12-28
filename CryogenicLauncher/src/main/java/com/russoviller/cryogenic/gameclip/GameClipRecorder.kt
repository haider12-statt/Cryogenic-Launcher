package com.russoviller.cryogenic.gameclip

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Bundle
import android.view.Surface
import com.russoviller.cryogenic.bridge.ZLBridge
import java.io.IOException
import java.nio.ByteBuffer
import java.util.ArrayDeque
import java.io.File
import android.os.Environment
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Game-process recorder. The native EGL bridge submits Minecraft frames to the AVC encoder;
 * its video and the AAC playback stream feed both manual recording and the replay buffer.
 */
class GameClipRecorder(context: Context) : AutoCloseable, GameClipAudioBridge.Sink {
    private val appContext = context.applicationContext
    private val ringLock = Any()
    private val recordingLock = Any()
    private val audioMuxExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "GameClip-AudioMux").apply { isDaemon = true }
    }
    private val replayRing = ArrayDeque<EncodedSample>()
    private val audioReplayRing = ArrayDeque<EncodedSample>()
    @Volatile private var audioFormat: MediaFormat? = null
    @Volatile private var audioCaptureActive = false
    @Volatile private var audioFailure: Throwable? = null
    private var audioRingBytes = 0L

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

    fun diagnostics(): String = synchronized(ringLock) {
        val samples = replayRing.toList()
        val keyframes = samples.count { it.isKeyFrame }
        val durationSeconds = if (samples.size > 1) {
            ((samples.last().presentationTimeUs - samples.first().presentationTimeUs).coerceAtLeast(0L) / 1_000_000L)
        } else 0L
        val drainError = drainFailure?.let { it.javaClass.simpleName + ":" + (it.message ?: "no message") } ?: "none"
        val audioError = audioFailure?.let { it.javaClass.simpleName + ":" + (it.message ?: "no message") } ?: "none"
        val audioSamples = audioReplayRing.size
        "capture=${capturingFlag.get()},format=${outputFormat != null},samples=${samples.size}," +
            "keyframes=$keyframes,duration=${durationSeconds}s,bytes=$ringBytes,drainError=$drainError," +
            "audioCapture=$audioCaptureActive,audioFormat=${audioFormat != null},audioSamples=$audioSamples,audioError=$audioError"
    }

    fun onAudioCaptureStarted() {
        audioCaptureActive = true
        audioFailure = null
    }

    fun onAudioCaptureStopped() {
        audioCaptureActive = false
    }

    override fun onAudioFormat(format: MediaFormat) {
        audioFormat = format
        audioCaptureActive = true
        audioFailure = null
        runCatching {
            audioMuxExecutor.execute { synchronized(recordingLock) { manualSession?.setAudioFormat(format) } }
        }.onFailure { audioFailure = it }
    }

    override fun onAudioSample(bytes: ByteArray, presentationTimeUs: Long, flags: Int) {
        val sample = EncodedSample(bytes, presentationTimeUs, flags)
        synchronized(ringLock) {
            audioReplayRing.addLast(sample)
            audioRingBytes += bytes.size
            while (audioReplayRing.isNotEmpty()) {
                val first = audioReplayRing.peekFirst()
                val tooOld = presentationTimeUs - first.presentationTimeUs > MAX_REPLAY_SECONDS * 1_000_000L
                val tooLarge = audioRingBytes > MAX_AUDIO_RING_BYTES
                if (!tooOld && !tooLarge) break
                audioRingBytes -= audioReplayRing.removeFirst().bytes.size
            }
        }
        runCatching {
            audioMuxExecutor.execute { writeManualAudioSample(sample) }
        }.onFailure { audioFailure = it }
    }

    override fun onAudioFailure(failure: Throwable) {
        audioCaptureActive = false
        audioFormat = null
        runCatching {
            audioMuxExecutor.execute { synchronized(recordingLock) { manualSession?.disableAudio() } }
        }
        audioFailure = failure
    }

    @Throws(IOException::class)
    fun startCapture() {
        val profile = readSettings()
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
                audioReplayRing.clear()
                audioRingBytes = 0L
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
        val output = createClipOutput(audioCaptureActive)
        audioFormat?.let(output::setAudioFormat)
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
        try {
            audioMuxExecutor.submit(Runnable {}).get(2, TimeUnit.SECONDS)
        } catch (failure: Throwable) {
            drainFailure = failure
        }
        val output = synchronized(recordingLock) {
            val current = manualSession
            manualSession = null
            current
        } ?: return
        try {
            output.finish()
        } catch (failure: Throwable) {
            output.abort()
            if (failure is IOException) throw failure
            throw IOException("Could not finalize GameClip recording", failure)
        }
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
            val videoSamples = all.subList(startIndex, all.size).toList()
            val startPts = videoSamples.first().presentationTimeUs
            val audioSamples = audioReplayRing.filter { it.presentationTimeUs >= startPts }
            ReplaySnapshot(format, audioFormat, videoSamples, audioSamples)
        }
        val output = createClipOutput(snapshot.audioFormat != null && snapshot.audioSamples.isNotEmpty())
        try {
            output.setVideoFormat(snapshot.videoFormat)
            snapshot.audioFormat?.let(output::setAudioFormat)
            output.writeReplaySamples(snapshot.videoSamples, snapshot.audioSamples)
            return output.finish()
        } catch (failure: Throwable) {
            output.abort()
            if (failure is IOException) throw failure
            throw IOException("Could not save GameClip replay", failure)
        }
    }

    @Synchronized
    fun saveConfiguredReplay(): String {
        val seconds = readSettings().replaySeconds
        configuredReplaySeconds = seconds
        return saveReplay(seconds)
    }

    @Volatile
    var configuredReplaySeconds: Int = DEFAULT_REPLAY_SECONDS
        private set

    private fun readSettings(): CaptureProfile {
        val preferences = appContext.getSharedPreferences("gameclip_settings", Context.MODE_PRIVATE)
        val resolution = preferences.getString("resolution", "720p") ?: "720p"
        val fps = preferences.getInt("fps", DEFAULT_FPS).coerceIn(15, 60)
        val replaySeconds = preferences.getInt("replay_seconds", DEFAULT_REPLAY_SECONDS)
            .coerceIn(30, MAX_REPLAY_SECONDS)
        return if (resolution == "1080p") {
            CaptureProfile(1920, 1080, fps, 8_000_000, replaySeconds)
        } else {
            CaptureProfile(DEFAULT_WIDTH, DEFAULT_HEIGHT, fps, DEFAULT_BITRATE, replaySeconds)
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

    private fun writeManualAudioSample(sample: EncodedSample) {
        synchronized(recordingLock) {
            val session = manualSession ?: return
            try {
                session.writeManualAudioSample(sample, audioFormat)
            } catch (failure: Throwable) {
                manualSession = null
                session.abort()
                drainFailure = failure
            }
        }
    }

    private fun clipsDirectory(): File {
        val movies = appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            ?: File(appContext.filesDir, "movies")
        return File(movies, "GameClip").apply {
            if (!exists() && !mkdirs()) throw IOException("Could not create GameClip library")
        }
    }

    private data class ReplaySnapshot(
        val videoFormat: MediaFormat,
        val audioFormat: MediaFormat?,
        val videoSamples: List<EncodedSample>,
        val audioSamples: List<EncodedSample>
    )

    private fun createClipOutput(audioExpected: Boolean = false): ClipOutput {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US)
            .format(java.util.Date())
        val directory = clipsDirectory()
        val pending = File(directory, "GameClip-$stamp-${System.currentTimeMillis() % 1000}.part")
        if (!pending.createNewFile()) throw IOException("Could not reserve GameClip clip")
        try {
            val muxer = MediaMuxer(pending.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            return ClipOutput(pending, muxer, audioExpected)
        } catch (failure: Throwable) {
            pending.delete()
            if (failure is IOException) throw failure
            throw IOException("Could not create GameClip MP4 muxer", failure)
        }
    }

    private inner class ClipOutput(
        private val pendingFile: File,
        private val muxer: MediaMuxer,
        private var audioExpected: Boolean
    ) {
        private val audioWaitDeadlineMs = if (audioExpected)
            android.os.SystemClock.elapsedRealtime() + AUDIO_TRACK_START_TIMEOUT_MS else 0L
        private var muxerStarted = false
        private var videoTrack = -1
        private var audioTrack = -1
        private var samplesWritten = 0L
        private var basePtsUs = -1L
        private var closed = false
        private var videoFormat: MediaFormat? = null
        private var audioTrackFormat: MediaFormat? = null
        private val pendingVideo = ArrayList<EncodedSample>()
        private val pendingAudio = ArrayList<EncodedSample>()

        @Synchronized
        fun setVideoFormat(format: MediaFormat) {
            videoFormat = format
            startIfReady()
        }

        @Synchronized
        fun setAudioFormat(format: MediaFormat) {
            if (closed || !audioExpected) return
            audioTrackFormat = format
            startIfReady()
        }

        @Synchronized
        fun disableAudio() {
            if (closed) return
            audioExpected = false
            audioTrackFormat = null
            pendingAudio.clear()
            startIfReady()
        }

        @Synchronized
        fun writeManualSample(sample: EncodedSample, format: MediaFormat?) {
            if (closed) return
            if (format != null && videoFormat == null) videoFormat = format
            if (basePtsUs < 0L && !sample.isKeyFrame) return
            pendingVideo.add(sample)
            startIfReady()
            if (muxerStarted) flushPending()
        }

        @Synchronized
        fun writeManualAudioSample(sample: EncodedSample, format: MediaFormat?) {
            if (closed || !audioExpected) return
            if (format != null && audioTrackFormat == null) audioTrackFormat = format
            pendingAudio.add(sample)
            startIfReady()
            if (muxerStarted) flushPending()
        }

        @Synchronized
        fun writeReplaySamples(videoSamples: List<EncodedSample>, audioSamples: List<EncodedSample>) {
            if (closed) throw IOException("Replay output is already closed")
            pendingVideo.addAll(videoSamples)
            if (audioExpected) pendingAudio.addAll(audioSamples)
            startIfReady()
            if (muxerStarted) flushPending()
        }

        private fun startIfReady() {
            if (closed || muxerStarted || videoFormat == null) return
            if (audioExpected && audioTrackFormat == null) {
                if (android.os.SystemClock.elapsedRealtime() < audioWaitDeadlineMs) return
                // Do not let a silent/unavailable OpenAL stream block video finalization.
                audioExpected = false
                pendingAudio.clear()
            }
            try {
                basePtsUs = pendingVideo.firstOrNull { it.isKeyFrame }?.presentationTimeUs ?: return
                videoTrack = muxer.addTrack(videoFormat!!)
                if (audioExpected) audioTrack = muxer.addTrack(audioTrackFormat!!)
                muxer.start()
                muxerStarted = true
                flushPending()
            } catch (failure: Throwable) {
                throw IOException("Could not initialize GameClip MP4 tracks", failure)
            }
        }

        private fun flushPending() {
            if (!muxerStarted || closed) return
            val ready = ArrayList<Pair<Boolean, EncodedSample>>()
            pendingVideo.forEach { ready.add(true to it) }
            pendingAudio.forEach { ready.add(false to it) }
            ready.sortBy { it.second.presentationTimeUs }
            pendingVideo.clear()
            pendingAudio.clear()
            ready.forEach { (isVideo, sample) ->
                if (sample.presentationTimeUs < basePtsUs) return@forEach
                val track = if (isVideo) videoTrack else audioTrack
                if (track < 0) return@forEach
                val buffer = ByteBuffer.wrap(sample.bytes)
                val info = MediaCodec.BufferInfo().apply {
                    set(0, sample.bytes.size, sample.presentationTimeUs - basePtsUs, sample.flags)
                }
                try {
                    muxer.writeSampleData(track, buffer, info)
                    samplesWritten++
                } catch (failure: Throwable) {
                    throw IOException("GameClip muxer writeSampleData failed", failure)
                }
            }
        }

        @Synchronized
        fun finish(): String {
            if (closed) throw IOException("Clip output is already closed")
            // A short recording may finish before the audio warm-up grace period expires.
            // In that case finalize a valid video-only MP4 instead of failing the whole clip.
            if (audioExpected && audioTrackFormat == null) {
                audioExpected = false
                pendingAudio.clear()
            }
            startIfReady()
            if (!muxerStarted || samplesWritten == 0L) {
                abort()
                throw IOException("No keyframe reached the MP4 muxer")
            }
            var failure: Throwable? = null
            try {
                muxer.stop()
            } catch (error: Throwable) {
                failure = IOException("GameClip muxer stop failed", error)
            } finally {
                closed = true
                runCatching { muxer.release() }
            }
            if (failure != null) {
                pendingFile.delete()
                throw failure
            }
            val stagedFile = File(pendingFile.parentFile, pendingFile.name.removeSuffix(".part") + ".mp4")
            if (!pendingFile.isFile || pendingFile.length() == 0L || stagedFile.exists() ||
                !pendingFile.renameTo(stagedFile)
            ) {
                pendingFile.delete()
                throw IOException("Could not finalize GameClip MP4")
            }
            return try {
                GameClipLibrary(appContext).publish(stagedFile).name
            } catch (failure: Throwable) {
                stagedFile.delete()
                throw if (failure is IOException) failure else IOException("Could not save MP4 to public Clips folder", failure)
            }
        }

        @Synchronized
        fun abort() {
            if (closed) return
            closed = true
            runCatching { muxer.release() }
            pendingFile.delete()
        }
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
        audioMuxExecutor.shutdown()
    }

    private data class EncodedSample(
        val bytes: ByteArray,
        val presentationTimeUs: Long,
        val flags: Int
    ) {
        val isKeyFrame: Boolean get() = flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0
    }

    companion object {
        private const val DEFAULT_WIDTH = 1280
        private const val DEFAULT_HEIGHT = 720
        private const val DEFAULT_FPS = 30
        private const val DEFAULT_BITRATE = 6_000_000
        private const val DEFAULT_REPLAY_SECONDS = 60
        private const val MAX_REPLAY_SECONDS = 120
        private const val DEFAULT_RING_BYTES = 96L * 1024L * 1024L
        private const val MAX_RING_BYTES = 128L * 1024L * 1024L
        private const val MAX_AUDIO_RING_BYTES = 32L * 1024L * 1024L
        private const val DRAIN_TIMEOUT_US = 10_000L
        private const val FINALIZE_TIMEOUT_MS = 15_000L
        private const val AUDIO_TRACK_START_TIMEOUT_MS = 2_500L
    }
}
