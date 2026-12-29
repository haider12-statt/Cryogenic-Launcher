/*
 * Cryogenic Launcher
 * Copyright (C) 2026 RussoViller
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 *
 * Additional terms under Section 7 of the License: see RVCLapk1.2.md, Section 3.
 */

package com.russoviller.cryogenic.assistant

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler
import java.net.URLStreamHandlerFactory
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList

/** Uma conversa inteira com uma IA da nuvem de mentira: o texto escrito aos poucos, parar no meio e os modelos que pensam. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class AssistantBrainTest {
    private val asked = CopyOnWriteArrayList<JSONObject>()
    private var answer: (JSONObject, HttpExchange) -> Unit = { _, x -> say(x, "Oi! Tudo bem por aqui, e com você?") }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = java.util.concurrent.Executors.newCachedThreadPool { r -> Thread(r).apply { isDaemon = true } }
        createContext("/") { x ->
            if (x.requestMethod == "HEAD") { x.sendResponseHeaders(404, -1); x.close() }
            else JSONObject(String(x.requestBody.readBytes())).let { asked += it; runCatching { answer(it, x) }; x.close() }
        }
        start()
    }

    /** a resposta em pedacinhos, como a nuvem manda */
    private fun say(x: HttpExchange, text: String, pause: Long = 8) {
        x.sendResponseHeaders(200, 0)
        x.responseBody.use { o ->
            for (p in text.chunked(4)) {
                o.write("data: ${JSONObject().put("choices", org.json.JSONArray().put(JSONObject().put("delta", JSONObject().put("content", p))))}\n\n".toByteArray()); o.flush(); Thread.sleep(pause)
            }
            o.write("data: [DONE]\n\n".toByteArray())
        }
    }
    private fun refuse(x: HttpExchange, why: String) { val b = """{"error":{"message":"$why"}}""".toByteArray(); x.sendResponseHeaders(400, b.size.toLong()); x.responseBody.use { it.write(b) } }

    private fun start(model: String) {
        port = server.address.port
        val app = ApplicationProvider.getApplicationContext<Context>()
        app.getSharedPreferences("cryo_assistant", Context.MODE_PRIVATE).edit().clear().putString("mode", "CLOUD").putBoolean("voice", false).commit()
        AssistantBrain.init(app)
        AssistantBrain.changeMode(AiMode.CLOUD); AssistantBrain.changeVoice(false)
        AssistantBrain.cloudBaseUrl = "https://ia.de.mentira/v1"; AssistantBrain.cloudKey = "k"; AssistantBrain.cloudModel = model
        AssistantBrain.clearChat(); asked.clear()
    }

    /** Deixa o app andar até [done] (ou o tempo acabar). */
    private fun wait(limit: Long = 20_000, each: () -> Unit = {}, done: () -> Boolean) {
        val end = System.nanoTime() + limit * 1_000_000
        while (!done() && System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10)); each(); Thread.sleep(10) }
        assertTrue("não terminou", done())
    }
    private fun replies() = AssistantBrain.messages.filter { it.role == AiMessage.Role.ASSISTANT }.map { it.text }

    @After fun close() { AssistantBrain.stop(); server.stop(0) }

    @Test fun writesTheAnswerLittleByLittle() {
        start("m"); val seen = ArrayList<String>()
        AssistantBrain.send("oi hyoka")
        wait(each = { AssistantBrain.streaming?.let { if (it.isNotEmpty() && it != seen.lastOrNull()) seen += it } }) { !AssistantBrain.busy }
        val whole = "Oi! Tudo bem por aqui, e com você?"
        assertEquals(listOf(whole), replies())
        assertTrue("$seen", seen.size > 4 && seen.zipWithNext().all { (a, b) -> b.startsWith(a) } && seen.all { whole.startsWith(it) })
        assertEquals(null, AssistantBrain.streaming); assertEquals("m", AssistantBrain.messages.last().by)
    }

    @Test fun aStoppedAnswerDoesNotTouchTheNextOne() {
        start("m")
        answer = { q, x -> if ("primeira" in q.toString()  && "segunda" !in q.toString()) say(x, "Resposta da primeira pergunta, bem comprida. ".repeat(20), 30) else say(x, "Resposta da segunda.", 40) }
        AssistantBrain.send("primeira pergunta")
        wait { AssistantBrain.streaming.orEmpty().length > 10 }
        AssistantBrain.stopByUser(); assertFalse(AssistantBrain.busy)
        AssistantBrain.send("segunda pergunta")
        var idle = false
        wait(each = { if (replies().isEmpty() && !AssistantBrain.busy) idle = true }) { replies().isNotEmpty() }
        assertEquals(listOf("Resposta da segunda."), replies()); assertFalse("a primeira desligou a segunda", idle)
        wait { !AssistantBrain.busy }
    }

    @Test fun learnsWhatAThinkingModelAccepts() {
        start("gpt-5-mini")
        answer = { q, x ->
            when {
                q.optString("reasoning_effort") == "none" -> refuse(x, "Unsupported value: 'reasoning_effort' does not support 'none' with this model.")
                q.has("max_tokens") -> refuse(x, "Unsupported parameter: 'max_tokens' is not supported with this model.")
                else -> say(x, "Pronto, meu bem!")
            }
        }
        AssistantBrain.send("oi"); wait { !AssistantBrain.busy }
        assertEquals(listOf("Pronto, meu bem!"), replies()); assertEquals(3, asked.size); assertEquals("low", asked.last().getString("reasoning_effort"))
        AssistantBrain.send("de novo"); wait { !AssistantBrain.busy }
        assertEquals(2, replies().size); assertEquals("a segunda já vai do jeito certo", 4, asked.size)
    }

    private companion object {
        @Volatile var port = 0
        init {
            URL.setURLStreamHandlerFactory(URLStreamHandlerFactory { p ->
                if (p != "https") null else object : URLStreamHandler() { override fun openConnection(u: URL): URLConnection = URL("http://127.0.0.1:$port${u.path}").openConnection(java.net.Proxy.NO_PROXY) }
            })
        }
    }
}
