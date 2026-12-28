package com.russoviller.cryogenic.gameclip

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaMuxer
import android.util.Log
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.Base64
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Loopback control endpoint used by the Fabric mod running in the embedded game JVM.
 * It lives in VMActivity's :game Android process, alongside the native EGL renderer.
 */
class GameClipIpcServer(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private val recorder = GameClipRecorder(appContext)
    @Volatile private var nativeAudioCapture: GameClipNativeAudioCapture? = null
    private val running = AtomicBoolean(false)
    private val clients: ExecutorService = Executors.newCachedThreadPool()
    private val server = ServerSocket()
    private val frameDecoderLock = Any()
    private var frameDecoder: MediaMetadataRetriever? = null
    private var frameDecoderPath: String? = null
    private var acceptThread: Thread? = null
    private var tokenFile: File? = null
    private var token: String = ""

    fun start(gameDirectory: File) {
        if (running.get()) return
        token = UUID.randomUUID().toString().replace("-", "")
        val directory = File(gameDirectory, "config/gameclip")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("Could not create GameClip IPC directory")
        }
        server.reuseAddress = true
        try {
            server.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 4)
            val publishedToken = File(directory, "bridge.properties")
            val temporary = File(directory, "bridge.properties.tmp")
            temporary.writeText("port=${server.localPort}\ntoken=$token\n")
            if (!temporary.renameTo(publishedToken)) {
                temporary.delete()
                throw IllegalStateException("Could not publish GameClip IPC token")
            }
            tokenFile = publishedToken
        } catch (failure: Throwable) {
            runCatching { server.close() }
            throw failure
        }
        GameClipAudioBridge.sink = recorder
        val videoReady = runCatching {
            recorder.startCapture()
            true
        }.getOrElse {
            Log.w(TAG, "GameClip video capture backend could not start", it)
            false
        }
        val audioCaptureEnabled = appContext
            .getSharedPreferences("gameclip_settings", Context.MODE_PRIVATE)
            .getBoolean("audio_capture_enabled", true)
        if (videoReady && audioCaptureEnabled) {
            val audioCapture = GameClipNativeAudioCapture(
                onFormat = recorder::onAudioFormat,
                onSample = recorder::onAudioSample,
                onFailure = recorder::onAudioFailure
            )
            audioCapture.start()
            nativeAudioCapture = audioCapture
            if (audioCapture.isRunning) recorder.onAudioCaptureStarted()
        } else if (videoReady) {
            Log.i(TAG, "GameClip internal audio capture disabled in settings")
        }
        running.set(true)
        Thread({
            runCatching { GameClipLibrary(appContext).migrateLegacyClips() }
                .onFailure { Log.w(TAG, "Could not migrate existing GameClip videos to Movies/Clips", it) }
        }, "GameClip-LibraryMigration").apply {
            isDaemon = true
            start()
        }
        acceptThread = Thread({
            while (running.get()) {
                try {
                    val socket = server.accept()
                    clients.execute { handleClient(socket) }
                } catch (failure: Throwable) {
                    if (running.get()) Log.w(TAG, "GameClip IPC accept failed", failure)
                }
            }
        }, "GameClip-IPC-Accept").apply {
            isDaemon = true
            start()
        }
        Log.i(TAG, "GameClip IPC listening on loopback:${server.localPort}")
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            client.soTimeout = CLIENT_TIMEOUT_MS
            val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8))
            val writer = PrintWriter(OutputStreamWriter(client.getOutputStream(), Charsets.UTF_8), true)
            val auth = reader.readLine()
            if (auth != "AUTH $token") {
                writer.println("ERR AUTH")
                return
            }
            writer.println("OK AUTH")
            val request = reader.readLine()?.trim() ?: return
            val parts = request.split(" ", limit = 2)
            val command = parts[0].uppercase()
            val argument = parts.getOrNull(1).orEmpty()
            try {
                val response = when (command) {
                    "DIAGNOSTICS" -> "OK " + recorder.diagnostics() + "," +
                        (nativeAudioCapture?.diagnostics() ?: "nativeAudio=stopped")
                    "LIST" -> {
                        val clips = GameClipLibrary(appContext).clips()
                        val payload = clips.joinToString(",") { clip ->
                            val name = Base64.getUrlEncoder().withoutPadding()
                                .encodeToString(clip.name.toByteArray(Charsets.UTF_8))
                            val sizeMb = String.format(java.util.Locale.US, "%.1f", clip.sizeBytes / 1048576.0)
                            "$name:$sizeMb"
                        }
                        "OK CLIPS $payload"
                    }
                    "THUMB" -> {
                        val fileName = String(Base64.getUrlDecoder().decode(argument), Charsets.UTF_8)
                        val library = GameClipLibrary(appContext)
                        val clip = library.clips().firstOrNull { it.name == fileName }
                            ?: throw IllegalArgumentException("Clip not found")
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(clip.file.absolutePath)
                            val frame = retriever.getFrameAtTime(-1L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                ?: throw IllegalStateException("Could not decode clip thumbnail")
                            val scale = minOf(320.0 / frame.width, 180.0 / frame.height, 1.0)
                            val targetWidth = (frame.width * scale).toInt().coerceAtLeast(1)
                            val targetHeight = (frame.height * scale).toInt().coerceAtLeast(1)
                            val scaled = if (targetWidth == frame.width && targetHeight == frame.height)
                                frame else Bitmap.createScaledBitmap(frame, targetWidth, targetHeight, true)
                            val output = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 72, output)
                            if (scaled !== frame) scaled.recycle()
                            frame.recycle()
                            "OK THUMB " + Base64.getEncoder().encodeToString(output.toByteArray())
                        } finally {
                            retriever.release()
                        }
                    }
                    "FRAME" -> {
                        val frameArgs = argument.split(":", limit = 2)
                        require(frameArgs.size == 2) { "FRAME requires filename and timestamp" }
                        val fileName = String(Base64.getUrlDecoder().decode(frameArgs[0]), Charsets.UTF_8)
                        val timeMs = frameArgs[1].toLongOrNull()?.coerceAtLeast(0L)
                            ?: throw IllegalArgumentException("Invalid frame timestamp")
                        val library = GameClipLibrary(appContext)
                        val clip = library.clips().firstOrNull { it.name == fileName }
                            ?: throw IllegalArgumentException("Clip not found")
                        synchronized(frameDecoderLock) {
                            val canonicalPath = clip.file.canonicalPath
                            if (frameDecoderPath != canonicalPath || frameDecoder == null) {
                                runCatching { frameDecoder?.release() }
                                frameDecoder = null
                                frameDecoderPath = null
                                val decoder = MediaMetadataRetriever()
                                try {
                                    decoder.setDataSource(canonicalPath)
                                    frameDecoder = decoder
                                    frameDecoderPath = canonicalPath
                                } catch (failure: Throwable) {
                                    runCatching { decoder.release() }
                                    throw failure
                                }
                            }
                            val retriever = frameDecoder ?: throw IllegalStateException("Video decoder unavailable")
                            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                                ?.toLongOrNull() ?: 0L
                            val frameTimeUs = timeMs.coerceAtMost(durationMs.coerceAtLeast(1L)) * 1_000L
                            val frame = retriever.getFrameAtTime(frameTimeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                                ?: throw IllegalStateException("Could not decode video frame")
                            val scale = minOf(320.0 / frame.width, 180.0 / frame.height, 1.0)
                            val targetWidth = (frame.width * scale).toInt().coerceAtLeast(1)
                            val targetHeight = (frame.height * scale).toInt().coerceAtLeast(1)
                            val scaled = if (targetWidth == frame.width && targetHeight == frame.height)
                                frame else Bitmap.createScaledBitmap(frame, targetWidth, targetHeight, true)
                            val output = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 58, output)
                            if (scaled !== frame) scaled.recycle()
                            frame.recycle()
                            "OK FRAME $durationMs " + Base64.getEncoder().encodeToString(output.toByteArray())
                        }
                    }
                    "TRIM" -> {
                        val fields = argument.split(":", limit = 4)
                        require(fields.size == 4) { "TRIM requires filename, start, end and audio mode" }
                        val fileName = String(Base64.getUrlDecoder().decode(fields[0]), Charsets.UTF_8)
                        val startMs = fields[1].toLongOrNull()?.coerceAtLeast(0L)
                            ?: throw IllegalArgumentException("Invalid trim start")
                        val endMs = fields[2].toLongOrNull()?.coerceAtLeast(0L)
                            ?: throw IllegalArgumentException("Invalid trim end")
                        require(fields[3] == "0" || fields[3] == "1") { "Invalid audio mode" }
                        val keepAudio = fields[3] == "1"
                        require(endMs > startMs) { "Trim end must be after trim start" }
                        val library = GameClipLibrary(appContext)
                        val clip = library.clips().firstOrNull { it.name == fileName }
                            ?: throw IllegalArgumentException("Clip not found")
                        val trimmedStaged = trimClip(clip.file, startMs * 1_000L, endMs * 1_000L, keepAudio, library.directory())
                        val trimmed = library.publish(trimmedStaged)
                        val resultName = Base64.getUrlEncoder().withoutPadding()
                            .encodeToString(trimmed.name.toByteArray(Charsets.UTF_8))
                        "OK TRIMMED $resultName"
                    }
                    "DELETE" -> {
                        val fileName = String(Base64.getUrlDecoder().decode(argument), Charsets.UTF_8)
                        val library = GameClipLibrary(appContext)
                        val clip = library.clips().firstOrNull { it.name == fileName }
                            ?: throw IllegalArgumentException("Clip not found")
                        synchronized(frameDecoderLock) {
                            if (frameDecoderPath == clip.file.canonicalPath) {
                                runCatching { frameDecoder?.release() }
                                frameDecoder = null
                                frameDecoderPath = null
                            }
                        }
                        if (!library.delete(clip)) throw IllegalStateException("Could not delete clip")
                        "OK DELETED"
                    }
                    "STATUS" -> when {
                        recorder.isRecording -> "OK RECORDING"
                        recorder.isCapturing -> "OK CAPTURING"
                        else -> "ERR CAPTURE_UNAVAILABLE"
                    }
                    "START" -> {
                        recorder.startManualRecording()
                        "OK RECORDING"
                    }
                    "STOP" -> {
                        recorder.stopManualRecording()
                        "OK STOPPED"
                    }
                    "TOGGLE" -> {
                        if (recorder.isRecording) {
                            recorder.stopManualRecording()
                            "OK STOPPED"
                        } else {
                            recorder.startManualRecording()
                            "OK RECORDING"
                        }
                    }
                    "SAVE_LAST_CONFIGURED" -> "OK SAVED " + recorder.saveConfiguredReplay()
                    "SAVE_LAST_30" -> "OK SAVED " + recorder.saveReplay(30)
                    "SAVE_LAST_60" -> "OK SAVED " + recorder.saveReplay(60)
                    "SAVE_LAST_120" -> "OK SAVED " + recorder.saveReplay(120)
                    else -> "ERR UNKNOWN_COMMAND"
                }
                writer.println(response)
            } catch (failure: Throwable) {
                val message = generateSequence(failure as Throwable?) { it.cause }
                    .map { cause -> cause.javaClass.simpleName + ":" + (cause.message ?: "no message") }
                    .distinct()
                    .joinToString(" <- ")
                    .replace('\n', ' ')
                    .replace('\r', ' ')
                    .take(500)
                writer.println("ERR $message")
                Log.w(TAG, "GameClip command failed: $command", failure)
            }
        }
    }

    private fun trimClip(source: File, startUs: Long, endUs: Long, keepAudio: Boolean, outputDirectory: File): File {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var outputFile: File? = null
        var partialFile: File? = null
        try {
            extractor.setDataSource(source.absolutePath)
            val trackMap = HashMap<Int, Int>()
            val selectedTracks = ArrayList<Int>()
            var hasVideo = false
            var orientationHint = 0
            for (trackIndex in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(trackIndex)
                val mime = format.getString(android.media.MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") || (keepAudio && mime.startsWith("audio/"))) {
                    val outputTrack = (muxer ?: run {
                        val baseName = source.nameWithoutExtension + "_trim_" + System.currentTimeMillis()
                        outputFile = File(outputDirectory, "$baseName.mp4")
                        partialFile = File(outputDirectory, "$baseName.mp4.part")
                        MediaMuxer(partialFile!!.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                            .also { muxer = it }
                    }).addTrack(format)
                    trackMap[trackIndex] = outputTrack
                    selectedTracks.add(trackIndex)
                    if (mime.startsWith("video/")) {
                        hasVideo = true
                        if (format.containsKey(android.media.MediaFormat.KEY_ROTATION)) {
                            orientationHint = format.getInteger(android.media.MediaFormat.KEY_ROTATION)
                        }
                    }
                }
            }
            require(hasVideo && selectedTracks.isNotEmpty()) { "Clip has no video track" }
            if (orientationHint in setOf(90, 180, 270)) muxer?.setOrientationHint(orientationHint)
            selectedTracks.forEach(extractor::selectTrack)
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val buffer = java.nio.ByteBuffer.allocate(16 * 1024 * 1024)
            val info = MediaCodec.BufferInfo()
            var wroteSamples = 0
            var includedPreStartVideoKeyframe = false
            while (true) {
                val sourceTrack = extractor.sampleTrackIndex
                if (sourceTrack < 0) break
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs >= endUs) break
                val outputTrack = trackMap[sourceTrack]
                if (outputTrack != null) {
                    val mime = extractor.getTrackFormat(sourceTrack).getString(android.media.MediaFormat.KEY_MIME) ?: ""
                    val isVideo = mime.startsWith("video/")
                    val include = if (isVideo) {
                        if (sampleTimeUs >= startUs) true
                        else if (!includedPreStartVideoKeyframe) {
                            includedPreStartVideoKeyframe = true
                            true
                        } else false
                    } else sampleTimeUs >= startUs
                    if (include) {
                        buffer.clear()
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) throw IllegalStateException("Could not read source media sample")
                        if (size > 0) {
                            info.set(0, size, (sampleTimeUs - startUs).coerceAtLeast(0L),
                                extractor.sampleFlags)
                            if (!muxerStarted) {
                                muxer?.start()
                                muxerStarted = true
                            }
                            buffer.position(0)
                            buffer.limit(size)
                            muxer?.writeSampleData(outputTrack, buffer, info)
                            wroteSamples++
                        }
                    }
                }
                if (!extractor.advance()) break
            }
            require(wroteSamples > 0 && muxerStarted) { "No media samples found in selected range" }
            muxer?.stop()
            muxerStarted = false
            muxer?.release()
            muxer = null
            val partial = partialFile ?: throw IllegalStateException("Trim output was not created")
            val output = outputFile ?: throw IllegalStateException("Trim output was not created")
            if (!partial.renameTo(output)) throw IllegalStateException("Could not finalize trimmed MP4")
            return output
        } catch (failure: Throwable) {
            if (muxerStarted) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            partialFile?.delete()
            throw failure
        } finally {
            runCatching { extractor.release() }
            if (muxer != null) runCatching { muxer?.release() }
        }
    }

    override fun close() {
        running.set(false)
        runCatching { server.close() }
        runCatching { acceptThread?.join(1_000L) }
        acceptThread = null
        clients.shutdownNow()
        synchronized(frameDecoderLock) {
            runCatching { frameDecoder?.release() }
            frameDecoder = null
            frameDecoderPath = null
        }
        runCatching { nativeAudioCapture?.close() }
        nativeAudioCapture = null
        recorder.onAudioCaptureStopped()
        if (GameClipAudioBridge.sink === recorder) GameClipAudioBridge.sink = null
        runCatching { appContext.stopService(android.content.Intent(appContext, GameClipAudioService::class.java)) }
        runCatching { recorder.close() }
        tokenFile?.let { runCatching { it.delete() } }
        tokenFile = null
        Log.i(TAG, "GameClip IPC stopped")
    }

    companion object {
        private const val TAG = "GameClipIPC"
        private const val CLIENT_TIMEOUT_MS = 120_000
    }
}
