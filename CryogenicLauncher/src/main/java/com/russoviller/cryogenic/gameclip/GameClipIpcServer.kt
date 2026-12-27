package com.russoviller.cryogenic.gameclip

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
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
        runCatching { recorder.startCapture() }
            .onFailure { Log.w(TAG, "GameClip capture backend could not start", it) }
        running.set(true)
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
                    "DIAGNOSTICS" -> "OK " + recorder.diagnostics()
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
        runCatching { recorder.stopCapture() }
        tokenFile?.let { runCatching { it.delete() } }
        tokenFile = null
        Log.i(TAG, "GameClip IPC stopped")
    }

    companion object {
        private const val TAG = "GameClipIPC"
        private const val CLIENT_TIMEOUT_MS = 15_000
    }
}
