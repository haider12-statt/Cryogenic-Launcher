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

import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import org.json.JSONObject
import com.russoviller.cryogenic.assistant.Lang
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import java.nio.ByteOrder

/**
 * Vozes realistas na nuvem (a chave é da própria pessoa e fica só no aparelho; nada vem embutido no app).
 * O que ela fala agora chega como som cru e toca enquanto ainda está vindo ([CloudTts.open]); o que é baixado para depois é MP3.
 * Os dois tocam no mesmo caminho da voz do aparelho, e a boca dela acompanha o volume.
 */
enum class CloudVoiceProvider(
    val label: String,
    /** Voz sugerida (vazio = a pessoa escolhe no site). */
    val defaultVoice: String,
    val defaultModel: String,
    val keyUrl: String
) {
    /** Fish Audio: a voz oficial da Hyoka (modelo ba6bc3c8...). Plano grátis de desenvolvedor: s3-pro-free. */
    FISH("Fish Audio", HYOKA_FISH_VOICE, "s3-pro-free", "https://fish.audio/app/api-keys/"),
    /** ElevenLabs: vozes muito naturais; "Elli" é jovem e fofa. Tem plano grátis. */
    ELEVENLABS("ElevenLabs", "MF3mGyEYCl7XYWbV9V6O", "eleven_multilingual_v2", "https://elevenlabs.io/app/settings/api-keys"),
    /** OpenAI: o modelo segue instruções de jeito de falar (doce, fofa). */
    OPENAI("OpenAI", "shimmer", "gpt-4o-mini-tts", "https://platform.openai.com/api-keys"),
    /** Pollinations: vozes ElevenLabs por uma chave grátis do pollinations.ai. */
    POLLINATIONS("Pollinations", "elli", "elevenlabs", "https://enter.pollinations.ai");
}

/** Voz oficial da Hyoka no Fish Audio. */
const val HYOKA_FISH_VOICE = "ba6bc3c80bc3400895f77f8f18b21a2c"

data class CloudVoiceConfig(val provider: CloudVoiceProvider, val key: String, val voice: String, val model: String) {
    val usable get() = key.isNotBlank()
}

object CloudTts {
    private const val AGENT = "CryogenicLauncher (Android; Hyoka)"

    /** Jeito de falar pedido à OpenAI. */
    private fun instructions(lang: Lang) = lang.of(
        "Fale em português do Brasil com voz de garota jovem de anime: doce, fofa, carinhosa e animada, com sorriso na voz, calma e natural.",
        "Speak with the voice of a young anime girl: sweet, cute, caring and cheerful, smiling while you talk, calm and natural.",
        "请用标准普通话，以年轻动漫少女的声音说话：甜美、可爱、温柔又开朗，带着微笑，语速从容自然。")

    /** Aceita o ID puro ou o link da voz no site (fish.audio/m/<id>). */
    fun voiceIdFrom(input: String): String {
        val t = input.trim()
        Regex("fish\\.audio/(?:[a-z-]+/)?m/([0-9a-fA-F]{32})").find(t)?.let { return it.groupValues[1] }
        Regex("/([0-9a-fA-F]{32})/?$").find(t)?.let { return it.groupValues[1] }
        return t
    }

    /** O serviço pediu calma (muitas frases ao mesmo tempo): dá para tentar de novo daqui a pouco. */
    class Busy : IOException(Lang.say("limite da voz atingido", "voice limit reached", "语音请求已达上限"))

    /** O serviço recusou de vez (chave, créditos, pedido errado): não adianta tentar de novo. */
    class Refused(val code: Int, message: String) : IOException(message)

    /** Os serviços que mandam o som cru enquanto ainda estão falando, e a taxa pedida. */
    fun rawRate(cfg: CloudVoiceConfig): Int = if (cfg.provider in noRaw) 0 else when (cfg.provider) {
        CloudVoiceProvider.FISH -> 32_000
        CloudVoiceProvider.ELEVENLABS, CloudVoiceProvider.OPENAI -> 24_000
        CloudVoiceProvider.POLLINATIONS -> 0
    }
    /** ...menos os que recusaram o som cru nesta visita */
    private val noRaw = java.util.concurrent.ConcurrentHashMap.newKeySet<CloudVoiceProvider>()
    fun withoutRaw(p: CloudVoiceProvider) { noRaw += p }

    /** Uma fala que está chegando. [head] = o começo do som, já lido. */
    class Stream internal constructor(val rate: Int, val head: ByteArray, private val input: java.io.InputStream, private val c: HttpURLConnection) {
        fun read(into: ByteArray): Int = input.read(into)
        /** Lida até o fim, a conexão serve a próxima frase; [whole] = false corta ela. */
        fun close(whole: Boolean) { if (whole) { usedAt = System.currentTimeMillis(); runCatching { input.close() } } else runCatching { c.disconnect() } }
    }

    /** Quando a conexão com o serviço foi usada pela última vez. */
    @Volatile private var usedAt = 0L

    /**
     * Uma conexão parada por um tempo pode ter caído sem avisar ninguém (a rede do celular faz isso): o pedido sai, a resposta nunca
     * chega e ela ficava muda esperando. As conexões guardadas são separadas por fábrica: com uma nova, o Android abre outra.
     */
    @Volatile private var sockets: SSLSocketFactory? = null
    private const val STALE_MS = 45_000L
    /** conexão usada há menos que isto ainda está quente */
    private const val WARM_MS = 25_000L
    private fun HttpURLConnection.secure(fresh: Boolean) = apply {
        if (this !is HttpsURLConnection) return@apply
        if (fresh || sockets == null || System.currentTimeMillis() - usedAt > STALE_MS) sockets = SSLContext.getInstance("TLS").apply { init(null, null, null) }.socketFactory
        sslSocketFactory = sockets
    }

    /** só os testes: um serviço de mentira no lugar dos de verdade */
    @Volatile internal var base: String? = null

    private fun host(p: CloudVoiceProvider) = when (p) {
        CloudVoiceProvider.FISH -> "https://api.fish.audio/"
        CloudVoiceProvider.ELEVENLABS -> "https://api.elevenlabs.io/"
        CloudVoiceProvider.OPENAI -> "https://api.openai.com/"
        CloudVoiceProvider.POLLINATIONS -> "https://gen.pollinations.ai/"
    }

    /**
     * Deixa a conexão segura aberta antes da primeira frase. Com a internet cheia (uma live enviando vídeo) só esse aperto de mão
     * levava segundos, e era refeito a cada frase. Não manda a chave nem texto nenhum.
     */
    fun warm(cfg: CloudVoiceConfig) {
        if (System.currentTimeMillis() - usedAt < WARM_MS) return
        runCatching {
            val c = (URL(base ?: host(cfg.provider)).openConnection() as HttpURLConnection).secure(false)
            usedAt = System.currentTimeMillis()
            c.requestMethod = "HEAD"; c.connectTimeout = 8_000; c.readTimeout = 8_000
            c.setRequestProperty("User-Agent", AGENT)
            c.responseCode
            runCatching { (c.errorStream ?: c.inputStream)?.use { it.readBytes() } }
        }
    }

    /** O pedido de uma frase: endereço, cabeçalhos e texto; [raw] = o som cru, que dá para tocar enquanto chega (senão, MP3). */
    private fun order(cfg: CloudVoiceConfig, text: String, lang: Lang, raw: Boolean): Triple<String, Map<String, String>, JSONObject> {
        val voice = voiceIdFrom(cfg.voice.ifBlank { cfg.provider.defaultVoice })
        val model = cfg.model.ifBlank { cfg.provider.defaultModel }; val key = cfg.key.trim(); val at = base ?: host(cfg.provider)
        return when (cfg.provider) {
            CloudVoiceProvider.FISH -> Triple(
                "${at}v1/tts", mapOf("Authorization" to "Bearer $key", "model" to model),
                JSONObject().put("text", text).put("latency", "balanced").apply {
                    if (raw) put("format", "pcm").put("sample_rate", rawRate(cfg)).put("chunk_length", 100) else put("format", "mp3").put("mp3_bitrate", 128)
                    if (voice.isNotBlank()) put("reference_id", voice)
                }
            )
            CloudVoiceProvider.ELEVENLABS -> Triple(
                "${at}v1/text-to-speech/$voice" + if (raw) "/stream?output_format=pcm_24000" else "?output_format=mp3_44100_128", mapOf("xi-api-key" to key),
                JSONObject().put("text", text).put("model_id", model)
                    .put("voice_settings", JSONObject().put("stability", 0.45).put("similarity_boost", 0.8).put("style", 0.35).put("use_speaker_boost", true))
            )
            CloudVoiceProvider.OPENAI -> Triple(
                "${at}v1/audio/speech", mapOf("Authorization" to "Bearer $key"),
                JSONObject().put("model", model).put("input", text).put("voice", voice).put("response_format", if (raw) "pcm" else "mp3")
                    .apply { if (model.contains("tts") && !model.startsWith("tts-1")) put("instructions", instructions(lang)) }
            )
            CloudVoiceProvider.POLLINATIONS -> Triple("${at}v1/audio/speech", mapOf("Authorization" to "Bearer $key"), JSONObject().put("model", model).put("input", text).put("voice", voice))
        }
    }

    /** Manda o pedido e volta com a resposta aberta; [stall] = quanto esperar sem chegar nada, em ms. */
    private fun send(cfg: CloudVoiceConfig, text: String, lang: Lang, raw: Boolean, fresh: Boolean, stall: Int, onOpen: (HttpURLConnection) -> Unit): HttpURLConnection {
        val (url, headers, body) = order(cfg, text, lang, raw)
        val c = (URL(url).openConnection() as HttpURLConnection).secure(fresh)
        onOpen(c)
        var clean = false; var good = false
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 6_000
            c.readTimeout = stall
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("Accept", if (raw) "*/*" else "audio/mpeg")
            c.setRequestProperty("User-Agent", AGENT)
            if (raw) c.setRequestProperty("Accept-Encoding", "identity")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            if (code !in 200..299) {
                clean = runCatching { c.errorStream?.use { it.readBytes() } }.isSuccess
                when (code) {
                    429 -> throw Busy()
                    401, 403 -> throw Refused(code, Lang.say("chave da voz recusada", "voice key refused", "语音密钥被拒绝"))
                    402 -> throw Refused(code, Lang.say("créditos da voz acabaram", "voice credits ran out", "语音额度用完了"))
                }
                val what = Lang.say("a voz na nuvem respondeu HTTP $code", "the cloud voice answered HTTP $code", "云端语音返回 HTTP $code")
                throw if (code in 400..499 && code != 408) Refused(code, what) else IOException(what)
            }
            good = true
            return c
        } finally {
            //lida até o fim, a conexão volta para a reserva e serve a próxima frase
            if (!good && !clean) c.disconnect()
        }
    }

    /**
     * Baixa o áudio de uma frase inteira, em MP3. Lança IOException com uma mensagem curta se falhar. A conexão fica aberta para a
     * próxima frase; [onOpen] entrega ela, para quem pediu poder cortar no meio. [fresh] = por uma conexão nova.
     */
    fun fetch(cfg: CloudVoiceConfig, text: String, lang: Lang, fresh: Boolean = false, onOpen: (HttpURLConnection) -> Unit = {}): ByteArray {
        val c = send(cfg, text, lang, raw = false, fresh, 15_000, onOpen)
        var clean = false
        try {
            val bytes = c.inputStream.use { it.readBytes() }
            clean = true
            usedAt = System.currentTimeMillis()
            if (bytes.size < 256) throw IOException(silent())
            return bytes
        } finally { if (!clean) c.disconnect() }
    }

    /** Pede uma frase e volta assim que o começo do som chega (ver [rawRate]). */
    fun open(cfg: CloudVoiceConfig, text: String, lang: Lang, fresh: Boolean = false, onOpen: (HttpURLConnection) -> Unit = {}): Stream {
        val c = send(cfg, text, lang, raw = true, fresh, 7_000, onOpen)
        var good = false
        try {
            //um texto no lugar do som: o serviço não entendeu o pedido
            if (c.contentType?.contains("json", true) == true) throw Refused(400, silent())
            val input = c.inputStream; val head = ByteArray(HEAD); var n = 0
            while (n < HEAD) { val k = input.read(head, n, HEAD - n); if (k < 0) break; n += k }
            if (n < 256) throw IOException(silent())
            good = true
            return Stream(rawRate(cfg), head.copyOf(n), input, c)
        } finally { if (!good) c.disconnect() }
    }
    private const val HEAD = 2_048
    private fun silent() = Lang.say("a voz na nuvem não mandou áudio", "the cloud voice sent no audio", "云端语音没有返回音频")

    /** MP3 (ou outro formato que o Android abra) → PCM float mono. */
    fun decode(bytes: ByteArray): Pair<FloatArray, Int> {
        val ex = MediaExtractor()
        ex.setDataSource(object : MediaDataSource() {
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                if (position >= bytes.size) return -1
                val n = minOf(size.toLong(), bytes.size - position).toInt()
                System.arraycopy(bytes, position.toInt(), buffer, offset, n)
                return n
            }
            override fun getSize(): Long = bytes.size.toLong()
            override fun close() {}
        })
        var codec: MediaCodec? = null
        try {
            val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?: throw IOException(Lang.say("áudio da nuvem sem faixa de som", "cloud audio has no sound track", "云端音频里没有声音"))
            ex.selectTrack(track)
            val fmt = ex.getTrackFormat(track)
            var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            codec = dec
            dec.configure(fmt, null, null, 0)
            dec.start()
            val out = FloatList()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (!outputDone) {
                if (!inputDone) {
                    val i = dec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = dec.getInputBuffer(i)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) { dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                        else { dec.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val o = dec.dequeueOutputBuffer(info, 10_000)
                when {
                    o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val of = dec.outputFormat
                        rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    o >= 0 -> {
                        val buf = dec.getOutputBuffer(o)!!
                        buf.position(info.offset); buf.limit(info.offset + info.size)
                        val sb = buf.order(ByteOrder.nativeOrder()).asShortBuffer()
                        val frames = sb.remaining() / channels.coerceAtLeast(1)
                        for (f in 0 until frames) {
                            var acc = 0f
                            for (ch in 0 until channels) acc += sb.get() / 32768f
                            out.add(acc / channels)
                        }
                        dec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
            return out.toArray() to rate
        } finally {
            runCatching { codec?.stop() }; runCatching { codec?.release() }
            ex.release()
        }
    }

    private class FloatList {
        private var a = FloatArray(1 shl 16)
        private var n = 0
        fun add(v: Float) { if (n == a.size) a = a.copyOf(n * 2); a[n++] = v }
        fun toArray() = a.copyOf(n)
    }
}
