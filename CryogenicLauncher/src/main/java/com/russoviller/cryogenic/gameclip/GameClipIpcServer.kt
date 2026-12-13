package com.russoviller.cryogenic.gameclip

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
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
            server.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), PORT), 4)
            val publishedToken = File(directory, "bridge.properties")
            val temporary = File(directory, "bridge.properties.tmp")
            temporary.writeText("port=$PORT\ntoken=$token\n")
            if (!temporary.renameTo(publishedToken)) {
                temporary.delete()
                throw IllegalStateException("Could not publish GameClip IPC token")
            }
            tokenFile = publishedToken
        } catch (failure: Throwable) {
            runCatching { server.close() }
            throw failure
        }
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
        Log.i(TAG, "GameClip IPC listening on loopback:$PORT")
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
            val command = reader.readLine()?.trim()?.uppercase() ?: return
            try {
                val response = when (command) {
                    "STATUS" -> if (recorder.isRecording) "OK RECORDING" else "OK IDLE"
                    "START" -> {
                        if (!recorder.isRecording) recorder.start()
                        "OK RECORDING"
                    }
                    "STOP" -> {
                        if (recorder.isRecording) recorder.stop()
                        "OK STOPPED"
                    }
                    "TOGGLE" -> {
                        if (recorder.isRecording) {
                            recorder.stop()
                            "OK STOPPED"
                        } else {
                            recorder.start()
                            "OK RECORDING"
                        }
                    }
                    "SAVE_LAST_30", "SAVE_LAST_60", "SAVE_LAST_120" ->
                        "ERR INSTANT_REPLAY_NOT_READY"
                    else -> "ERR UNKNOWN_COMMAND"
                }
                writer.println(response)
            } catch (failure: Throwable) {
                val message = failure.message?.replace('\n', ' ')?.replace('\r', ' ')
                    ?.take(180) ?: failure.javaClass.simpleName
                writer.println("ERR $message")
                Log.w(TAG, "GameClip command failed: $command", failure)
            }
        }
    }

    override fun close() {
        if (!running.compareAndSet(true, false)) return
        runCatching { server.close() }
        acceptThread?.join(1_000L)
        acceptThread = null
        clients.shutdownNow()
        runCatching { recorder.close() }
        tokenFile?.let { runCatching { it.delete() } }
        tokenFile = null
        Log.i(TAG, "GameClip IPC stopped")
    }

    companion object {
        const val PORT = 47681
        private const val TAG = "GameClipIPC"
        private const val CLIENT_TIMEOUT_MS = 5_000
    }
}
