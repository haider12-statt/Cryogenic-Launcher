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

package com.russoviller.cryogenic.assistant.voice

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.russoviller.cryogenic.assistant.Lang
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin

/** A voz da nuvem contra um serviço de mentira: ela fala enquanto o som chega, insiste quando falha e nunca troca de voz. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class CloudVoiceTest {
    private lateinit var server: HttpServer
    private val asked = CopyOnWriteArrayList<String>()
    private val said = CopyOnWriteArrayList<Pair<Boolean, Long>>()
    private val errors = CopyOnWriteArrayList<String>()
    /** o que o serviço responde em cada pedido: código, espera até o começo (ms), segundos de som, quantas vezes mais rápido que a fala, onde cai */
    private class Answer(val code: Int = 200, val first: Long = 150, val sound: Float = 2f, val speed: Float = 2f, val dies: Float = 99f)
    private var answer: (Int) -> Answer = { Answer() }

    @Before fun open() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0); server.executor = Executors.newCachedThreadPool()
        server.createContext("/") { x ->
            if (x.requestMethod == "HEAD") { x.sendResponseHeaders(404, -1); x.close(); return@createContext }
            val n = asked.size; asked += String(x.requestBody.readBytes()); val a = answer(n)
            Thread.sleep(a.first)
            if (a.code != 200) { x.sendResponseHeaders(a.code, 2); x.responseBody.use { it.write("{}".toByteArray()) }; return@createContext }
            x.sendResponseHeaders(200, 0)
            runCatching {
                val step = 32_000 / 20; var at = 0; val total = (a.sound * 32_000).toInt()
                while (at < total) {
                    if (at > a.dies * 32_000) throw java.io.IOException("caiu")
                    val b = ByteArray(step * 2); for (i in 0 until step) { val v = (sin(2 * PI * 300 * (at + i) / 32_000) * 9_000).toInt(); b[i * 2] = v.toByte(); b[i * 2 + 1] = (v shr 8).toByte() }
                    x.responseBody.write(b); x.responseBody.flush(); at += step; Thread.sleep((50 / a.speed).toLong())
                }
                x.responseBody.close()
            }
            x.close()
        }
        server.start(); CloudTts.base = "http://127.0.0.1:${server.address.port}/"
    }
    @After fun close() { CloudTts.base = null; server.stop(0) }

    private val key = CloudVoiceConfig(CloudVoiceProvider.FISH, "chave", "", "")
    private fun voice() = HyokaVoice(ApplicationProvider.getApplicationContext(), CoroutineScope(SupervisorJob() + Dispatchers.Default), { said += it to System.currentTimeMillis() }, { key }, { errors += it })
    private fun wait(limit: Long, done: () -> Boolean): Boolean { val end = System.currentTimeMillis() + limit; while (!done() && System.currentTimeMillis() < end) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(5) }; return done() }
    private fun startedAt() = said.firstOrNull { it.first }?.second

    @Test fun theSoundComesOutWhileTheRestIsStillArriving() {
        val from = System.currentTimeMillis(); val s = CloudTts.open(key, "Oi! Tudo bem com você?", Lang.PT); val took = System.currentTimeMillis() - from
        assertTrue("$took ms", took < 700); assertTrue(s.head.isNotEmpty()); assertEquals(32_000, s.rate)
        val b = ByteArray(8_192); var n = s.head.size; while (true) { val k = s.read(b); if (k < 0) break; n += k }; s.close(true)
        assertEquals(2 * 32_000 * 2, n); assertTrue(System.currentTimeMillis() - from > 900)
        assertTrue(asked.last(), "\"format\":\"pcm\"" in asked.last() && "32000" in asked.last())
    }

    @Test fun sheStartsTalkingBeforeTheSentenceIsFinished() {
        answer = { Answer(first = 250, sound = 4f, speed = 1.6f) }
        val v = voice(); val from = System.currentTimeMillis(); v.speak("Claro que sim, meu bem! Vamos abrir o jogo agora mesmo.")
        assertTrue(wait(6_000) { startedAt() != null }); val at = startedAt()!! - from
        assertTrue("começou em $at ms", at < 1_300); assertEquals(1, asked.size); assertTrue(errors.isEmpty()); v.stop()
    }

    @Test fun aReplyWaitsForItsHour() {
        val v = voice(); v.startStream(held = true); v.enqueue("Oi, tudo bem sim! Que bom te ver."); v.finishStream()
        assertTrue(wait(4_000) { v.startsIn()?.let { it <= 250 } == true }); assertEquals(null, startedAt())
        val at = System.currentTimeMillis() + ReplyPace.LEAD; v.startAt(at)
        assertTrue(wait(3_000) { startedAt() != null }); assertTrue("${startedAt()!! - at} ms depois da hora", startedAt()!! - at in 0..150); v.stop()
    }

    @Test fun sheTriesAgainInsteadOfChangingHerVoice() {
        answer = { n -> if (n < 2) Answer(code = 503, first = 20) else Answer(first = 60, sound = 1f, speed = 6f) }
        val v = voice(); v.speak("Prontinho, já encontrei a versão que você queria."); assertTrue(wait(8_000) { startedAt() != null })
        assertEquals(3, asked.size); assertTrue(errors.isEmpty()); v.stop()
    }

    @Test fun aConnectionThatDropsIsAskedAgain() {
        //cai antes de ela começar a falar: o pedaço é pedido de novo e sai inteiro
        answer = { n -> if (n == 0) Answer(first = 20, dies = 0.1f) else Answer(first = 20, sound = 1f, speed = 6f) }
        val v = voice(); v.speak("Vou te contar uma coisa bem legal agora."); assertTrue(wait(8_000) { startedAt() != null }); assertTrue(errors.isEmpty()); v.stop()
    }

    @Test fun refusedForGoodStaysAsText() {
        answer = { Answer(code = 402, first = 10) }
        val v = voice(); v.speak("Primeira frase bem comprida aqui para ela falar. Segunda frase também bem comprida, só para garantir que são duas.")
        assertTrue(wait(5_000) { errors.isNotEmpty() && !v.active }); assertFalse(said.any { it.first }); assertEquals(1, errors.size); assertTrue("${asked.size}", asked.size <= 2)
        //a cena não fica presa esperando
        v.prepareLine("Achei!"); assertTrue(wait(4_000) { v.isLineDone("Achei!") }); assertTrue(v.canStart("Achei!")); assertFalse(v.isLineReady("Achei!"))
    }

    @Test fun aServiceDownForGoodGivesUpQuietly() {
        answer = { Answer(code = 500, first = 10) }
        val v = voice(); v.speak("Uma frase que não vai sair de jeito nenhum."); assertTrue(wait(15_000) { !v.active && errors.isNotEmpty() }); assertFalse(said.any { it.first }); assertEquals(5, asked.size); assertEquals(1, errors.size)
        //enquanto a nuvem está fora do ar, o texto não fica esperando por ela...
        v.startStream(held = true); v.enqueue("Outra frase que também não vai sair."); v.finishStream(); assertEquals(0L, v.startsIn()); v.startAt(System.currentTimeMillis() + ReplyPace.LEAD); assertTrue(wait(4_000) { !v.active }); assertEquals(7, asked.size)
        //...e quando ela volta, a voz volta junto
        answer = { Answer(first = 20, sound = 1f, speed = 6f) }
        v.speak("Agora sim, voltei a falar com você."); assertTrue(wait(4_000) { startedAt() != null }); v.stop()
    }

    @Test fun aSceneLineStreamsAndIsKeptForNextTime() {
        val line = "Achei! É essa aqui, ó."; val v = voice(); v.speakLine(line); assertTrue(wait(5_000) { startedAt() != null }); assertTrue(v.canStart(line))
        assertTrue(wait(6_000) { v.isLineReady(line) }); assertTrue(wait(3_000) { HyokaVoice.stored(ApplicationProvider.getApplicationContext(), key, Lang.of(ApplicationProvider.getApplicationContext()), line) })
        assertTrue(asked.last(), "\"format\":\"pcm\"" in asked.last()); v.stop()
    }

    @Test fun theMouthFollowsTheSoundThatArrives() {
        val whole = MouthTrack(); val parts = MouthTrack(); val rate = 32_000; val x = FloatArray(rate * 2) { i -> (sin(2 * PI * 420 * i / rate) * (0.25 + 0.2 * sin(2 * PI * 4 * i / rate))).toFloat() }
        whole.append(x, rate); var at = 0; while (at < x.size) { val n = minOf(rate / 5, x.size - at); parts.append(x.copyOfRange(at, at + n), rate, part = true); at += n }
        //o relógio da boca não se afasta do som
        assertEquals(2f, parts.seconds, 0.011f); val a = FloatArray(2); val b = FloatArray(2); var far = 0f
        for (k in 5 until 190) { whole.at(k / 100f, a); parts.at(k / 100f, b); far += kotlin.math.abs(a[0] - b[0]) }
        assertTrue("diferença ${far / 185}", far / 185 < 0.16f)
    }
}
