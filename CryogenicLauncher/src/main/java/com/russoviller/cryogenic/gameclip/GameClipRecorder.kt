package com.russoviller.cryogenic.gameclip

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.view.Surface
import com.russoviller.cryogenic.bridge.ZLBridge
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Launcher-process owner for GameClip's AVC encoder and MP4 muxer.
 *
 * Minecraft frames must be submitted by the native renderer bridge to [inputSurface].
 * This class never captures the Android display and does not use MediaProjection.
 */
class GameClipRecorder(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver

    @Volatile private var codec: MediaCodec? = null
    @Volatile private var muxer: MediaMuxer? = null
    @Volatile private var inputSurface: Surface? = null
    @Volatile private var descriptor: ParcelFileDescriptor? = null
    @Volatile private var pendingClipUri: Uri? = null
    @Volatile private var drainThread: Thread? = null
    @Volatile private var stopping = false
    @Volatile private var drainFailure: Throwable? = null
    @Volatile private var muxerStarted = false
    @Volatile private var samplesWritten = 0L

    private val recordingFlag = AtomicBoolean(false)
    val isRecording: Boolean get() = recordingFlag.get()

    @Synchronized
    @Throws(IOException::class)
    fun start(
        width: Int = 1280,
        height: Int = 720,
        fps: Int = 30,
        bitrate: Int = 6_000_000
    ) {
        if (recordingFlag.get() || codec != null) {
            throw IllegalStateException("GameClip recording is already active")
        }
        require(width >= 320 && height >= 240 && width % 2 == 0 && height % 2 == 0)
        require(fps in 15..60 && bitrate >= 500_000)

        var createdCodec: MediaCodec? = null
        var createdMuxer: MediaMuxer? = null
        var createdSurface: Surface? = null
        var createdDescriptor: ParcelFileDescriptor? = null
        var createdClipUri: Uri? = null
        try {
            val provider = Uri.parse("content://$PROVIDER_AUTHORITY")
            val request = Bundle().apply {
                putString(EXTRA_DISPLAY_NAME, "GameClip-${System.currentTimeMillis()}.mp4")
            }
            val reservation = resolver.call(provider, METHOD_CREATE_CLIP, null, request)
                ?: throw IOException("GameClip companion provider did not respond")
            val rawUri = reservation.getString(EXTRA_CLIP_URI)
                ?: throw IOException("GameClip companion returned no clip URI")
            createdClipUri = Uri.parse(rawUri)
            createdDescriptor = resolver.openFileDescriptor(createdClipUri, "w")
                ?: throw IOException("Could not open private GameClip output")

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
            createdMuxer = MediaMuxer(
                createdDescriptor.fileDescriptor,
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            )
            createdCodec.start()

            codec = createdCodec
            inputSurface = createdSurface
            muxer = createdMuxer
            descriptor = createdDescriptor
            pendingClipUri = createdClipUri
            stopping = false
            drainFailure = null
            muxerStarted = false
            samplesWritten = 0L
            // Native renderer retains its own ANativeWindow reference.
            ZLBridge.setGameClipInputSurface(createdSurface)
            recordingFlag.set(true)
            drainThread = Thread(::drainOutput, "GameClip-MP4Drain").apply { start() }
        } catch (failure: Throwable) {
            runCatching { ZLBridge.setGameClipInputSurface(null) }
            recordingFlag.set(false)
            releaseAfterFailedStart(createdCodec, createdMuxer, createdSurface, createdDescriptor)
            createdClipUri?.let { runCatching { abortClip(it) } }
            if (failure is IOException) throw failure
            throw IOException("Could not start GameClip AVC recording", failure)
        }
    }

    @Synchronized
    @Throws(IOException::class)
    fun stop() {
        if (!recordingFlag.get()) return

        // Stop new frame submissions before signaling encoder EOS.
        runCatching { ZLBridge.setGameClipInputSurface(null) }
            .onFailure { drainFailure = it }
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
                throw IOException("Interrupted while finalizing GameClip MP4", interrupted)
            }
            if (worker.isAlive) {
                throw IOException("GameClip encoder is still draining; resources were retained safely")
            }
        }

        val failure = drainFailure
        val clipUri = pendingClipUri
        var finalizationFailure: Throwable? = null
        try {
            val outputMuxer = muxer
            if (failure != null) throw IOException("GameClip encoder drain failed", failure)
            if (!muxerStarted || samplesWritten == 0L) {
                throw IOException("No Minecraft frames reached the GameClip encoder")
            }
            outputMuxer?.stop()
        } catch (error: Throwable) {
            finalizationFailure = error
        } finally {
            releaseResources()
            recordingFlag.set(false)
        }

        if (finalizationFailure != null) {
            clipUri?.let { runCatching { abortClip(it) } }
            val error = finalizationFailure
            if (error is IOException) throw error
            throw IOException("Could not finalize GameClip MP4", error)
        }

        if (clipUri != null) {
            try {
                finishClip(clipUri)
            } catch (failure: Throwable) {
                runCatching { abortClip(clipUri) }
                throw IOException("MP4 was encoded but could not be added to the GameClip library", failure)
            }
        }
    }

    private fun drainOutput() {
        val activeCodec = codec ?: return
        val activeMuxer = muxer ?: return
        val info = MediaCodec.BufferInfo()
        try {
            var endOfStream = false
            while (!endOfStream) {
                when (val index = activeCodec.dequeueOutputBuffer(info, DRAIN_TIMEOUT_US)) {
                    MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (stopping) continue
                    }
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (muxerStarted) throw IllegalStateException("Encoder output format changed twice")
                        activeMuxer.addTrack(activeCodec.outputFormat).also { track ->
                            videoTrack = track
                        }
                        activeMuxer.start()
                        muxerStarted = true
                    }
                    else -> if (index >= 0) {
                        val encoded = activeCodec.getOutputBuffer(index)
                        try {
                            if (encoded != null && info.size > 0 &&
                                info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
                            ) {
                                if (!muxerStarted) {
                                    throw IllegalStateException("Encoded sample arrived before output format")
                                }
                                encoded.position(info.offset)
                                encoded.limit(info.offset + info.size)
                                activeMuxer.writeSampleData(videoTrack, encoded, info)
                                samplesWritten++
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

    private fun finishClip(uri: Uri) {
        val extras = Bundle().apply { putString(EXTRA_CLIP_URI, uri.toString()) }
        resolver.call(Uri.parse("content://$PROVIDER_AUTHORITY"), METHOD_FINISH_CLIP, null, extras)
            ?: throw IOException("GameClip companion did not finalize the clip")
    }

    private fun abortClip(uri: Uri) {
        val extras = Bundle().apply { putString(EXTRA_CLIP_URI, uri.toString()) }
        resolver.call(Uri.parse("content://$PROVIDER_AUTHORITY"), METHOD_ABORT_CLIP, null, extras)
    }

    private fun releaseAfterFailedStart(
        failedCodec: MediaCodec?,
        failedMuxer: MediaMuxer?,
        failedSurface: Surface?,
        failedDescriptor: ParcelFileDescriptor?
    ) {
        runCatching { failedSurface?.release() }
        runCatching { failedCodec?.stop() }
        runCatching { failedCodec?.release() }
        runCatching { failedMuxer?.release() }
        runCatching { failedDescriptor?.close() }
        codec = null
        muxer = null
        inputSurface = null
        descriptor = null
        pendingClipUri = null
        drainThread = null
    }

    private fun releaseResources() {
        runCatching { inputSurface?.release() }
        inputSurface = null
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        codec = null
        runCatching { muxer?.release() }
        muxer = null
        runCatching { descriptor?.close() }
        descriptor = null
        drainThread = null
        pendingClipUri = null
        stopping = false
    }

    override fun close() {
        if (isRecording) runCatching { stop() }
    }

    private var videoTrack = -1

    companion object {
        private const val PROVIDER_AUTHORITY = "io.gameclip.companion.clipstore"
        private const val METHOD_CREATE_CLIP = "createClip"
        private const val METHOD_FINISH_CLIP = "finishClip"
        private const val METHOD_ABORT_CLIP = "abortClip"
        private const val EXTRA_DISPLAY_NAME = "displayName"
        private const val EXTRA_CLIP_URI = "clipUri"
        private const val DRAIN_TIMEOUT_US = 10_000L
        private const val FINALIZE_TIMEOUT_MS = 15_000L
    }
}
