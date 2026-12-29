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

package com.russoviller.cryogenic.assistant.providers

import com.russoviller.cryogenic.assistant.Lang
import com.russoviller.cryogenic.assistant.AiMessage
import com.russoviller.cryogenic.assistant.AiProvider
import com.russoviller.cryogenic.assistant.AssistantException
import com.russoviller.cryogenic.assistant.DeviceHardware
import com.russoviller.cryogenic.assistant.ProviderKind
import com.russoviller.cryogenic.assistant.ProviderState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

private fun AiMessage.Role.api() = when (this) {
    AiMessage.Role.SYSTEM -> "system"; AiMessage.Role.USER -> "user"; AiMessage.Role.ASSISTANT -> "assistant"
}

private fun messagesJson(history: List<AiMessage>) = JSONArray().apply {
    history.forEach { put(JSONObject().put("role", it.role.api()).put("content", it.text)) }
}

private fun open(url: String, method: String, connectMs: Int, readMs: Int, headers: Map<String, String> = emptyMap()) =
    (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = connectMs
        readTimeout = readMs
        setRequestProperty("Content-Type", "application/json")
        headers.forEach { (k, v) -> setRequestProperty(k, v) }
    }

/**
 * Ollama: no PC (Windows) roda nativo; no Android funciona se a pessoa tiver o Ollama rodando
 * (Termux) ou apontar para um PC da mesma rede. O endereço é configurável.
 */
class OllamaProvider(
    private val endpoint: () -> String,
    private val hardware: () -> DeviceHardware
) : AiProvider {
    override val id = "ollama"
    override val displayName = "Ollama"
    override val kind = ProviderKind.LOCAL

    /** Modelo escolhido à mão (vazio = automático). */
    var preferredModel: String = ""
    @Volatile private var active: HttpURLConnection? = null

    private fun base() = endpoint().trim().trimEnd('/').ifBlank { DEFAULT_ENDPOINT }

    /** Modelos instalados no Ollama (vazio se ele não estiver rodando). */
    suspend fun installedModels(): List<Pair<String, Long>> = withContext(Dispatchers.IO) {
        runCatching {
            val c = open("${base()}/api/tags", "GET", 1500, 3000)
            try {
                if (c.responseCode != 200) return@runCatching emptyList()
                val arr = JSONObject(c.inputStream.bufferedReader().use(BufferedReader::readText)).optJSONArray("models") ?: JSONArray()
                (0 until arr.length()).map { arr.getJSONObject(it).let { m -> m.optString("name") to m.optLong("size") } }
            } finally { c.disconnect() }
        }.getOrDefault(emptyList())
    }

    /** Sugestão de modelo do Ollama para o tamanho do aparelho/PC. */
    fun suggested(): String = when (hardware().tier) {
        DeviceHardware.Tier.HIGH -> "qwen2.5:3b"
        DeviceHardware.Tier.MID -> "qwen2.5:1.5b"
        DeviceHardware.Tier.LOW -> "qwen2.5:0.5b"
    }

    private suspend fun pick(): String? {
        val models = installedModels().map { it.first }
        if (models.isEmpty()) return null
        if (preferredModel.isNotBlank() && preferredModel in models) return preferredModel
        //o sugerido, se estiver instalado; senão o menor (mais rápido) que existir
        return models.firstOrNull { it == suggested() } ?: installedModels().minByOrNull { it.second }?.first
    }

    /** quando ele não respondeu pela última vez, e em qual endereço */
    private var missedAt = 0L
    private var missedBase = ""

    override suspend fun state(): ProviderState {
        val gone = ProviderState.Unavailable(Lang.say("Ollama não encontrado em", "Ollama not found at", "找不到 Ollama：") + " ${base()}")
        //PC desligado na rede: perguntar de novo a cada mensagem atrasava todas as respostas
        if (missedBase == base() && System.currentTimeMillis() - missedAt < 30_000L) return gone
        val running = withContext(Dispatchers.IO) {
            runCatching { open("${base()}/api/version", "GET", 1200, 2000).let { c -> try { c.responseCode == 200 } finally { c.disconnect() } } }.getOrDefault(false)
        }
        if (!running) { missedAt = System.currentTimeMillis(); missedBase = base(); return gone }
        val m = pick() ?: return ProviderState.NeedsModel(suggested(), 0)
        return ProviderState.Ready(m)
    }

    /** Baixa um modelo no Ollama (/api/pull), com progresso. Só com autorização da pessoa. */
    suspend fun pull(model: String, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        val c = open("${base()}/api/pull", "POST", 5000, 0)
        active = c
        try {
            c.doOutput = true
            c.outputStream.use { it.write(JSONObject().put("model", model).put("stream", true).toString().toByteArray()) }
            if (c.responseCode != 200) throw AssistantException(Lang.say("O Ollama recusou o download", "Ollama refused the download", "Ollama 拒绝了下载") + " (HTTP ${c.responseCode}).")
            c.inputStream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    coroutineContext.ensureActive()
                    val o = runCatching { JSONObject(line) }.getOrNull() ?: continue
                    o.optString("error").takeIf { it.isNotBlank() }?.let { throw AssistantException("Ollama: $it") }
                    val total = o.optLong("total"); val done = o.optLong("completed")
                    if (total > 0) onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                }
            }
            onProgress(1f)
        } finally { active = null; c.disconnect() }
    }

    override suspend fun reply(history: List<AiMessage>, onPartial: (String) -> Unit): String = withContext(Dispatchers.IO) {
        val model = pick() ?: throw AssistantException(Lang.say("Nenhum modelo instalado no Ollama.", "No model installed in Ollama.", "Ollama 里没有安装模型。"))
        val c = open("${base()}/api/chat", "POST", 3000, 120_000)
        active = c
        try {
            c.doOutput = true
            val body = JSONObject().put("model", model).put("stream", true).put("messages", messagesJson(history))
                .put("options", JSONObject().put("temperature", 0.7).put("num_predict", 220))
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            if (c.responseCode != 200) throw AssistantException(Lang.say("O Ollama respondeu", "Ollama answered", "Ollama 返回") + " HTTP ${c.responseCode}.")
            val sb = StringBuilder()
            c.inputStream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    coroutineContext.ensureActive()
                    val o = runCatching { JSONObject(line) }.getOrNull() ?: continue
                    o.optJSONObject("message")?.optString("content")?.let { if (it.isNotEmpty()) { sb.append(it); onPartial(sb.toString()) } }
                    if (o.optBoolean("done")) break
                }
            }
            sb.toString().trim()
        } catch (e: AssistantException) { throw e } catch (e: Exception) {
            throw AssistantException(Lang.say("Falha ao falar com o Ollama", "Could not talk to Ollama", "无法连接 Ollama") + " (${e.message ?: e.javaClass.simpleName}).", e)
        } finally { active = null; c.disconnect() }
    }

    override fun cancel() { runCatching { active?.disconnect() } }

    companion object { const val DEFAULT_ENDPOINT = "http://127.0.0.1:11434" }
}

/**
 * IA na nuvem: qualquer serviço compatível com a API de chat da OpenAI (OpenAI, Groq, OpenRouter,
 * DeepSeek...). A chave é da própria pessoa e fica só no aparelho dela; nada vem embutido no app.
 */
class CloudProvider(
    private val baseUrl: () -> String,
    private val apiKey: () -> String,
    private val model: () -> String,
    private val prefs: android.content.SharedPreferences? = null
) : AiProvider {
    override val id = "cloud"
    override val displayName get() = Lang.say("Nuvem", "Cloud", "云端")
    override val kind = ProviderKind.CLOUD
    @Volatile private var active: HttpURLConnection? = null

    override suspend fun state(): ProviderState = when {
        apiKey().isBlank() || baseUrl().isBlank() -> ProviderState.Unavailable(Lang.say("Configure o serviço e a chave da IA na nuvem.", "Set the cloud AI service and key.", "请设置云端 AI 的服务地址和密钥。"))
        model().isBlank() -> ProviderState.Unavailable(Lang.say("Informe o modelo da IA na nuvem.", "Enter the cloud AI model.", "请填写云端 AI 的模型。"))
        else -> ProviderState.Ready(model())
    }

    private fun base() = baseUrl().trim().trimEnd('/')
    @Volatile private var usedAt = 0L

    /** Deixa a conexão segura aberta antes da pergunta (não manda a chave nem texto nenhum). */
    suspend fun warm() = withContext(Dispatchers.IO) {
        if (!base().startsWith("https://") || System.currentTimeMillis() - usedAt < 45_000L) return@withContext
        usedAt = System.currentTimeMillis()
        runCatching {
            val c = open(base() + "/", "HEAD", 8_000, 8_000)
            c.responseCode
            runCatching { (c.errorStream ?: c.inputStream)?.use { it.readBytes() } }
        }
        Unit
    }

    /**
     * O que este serviço aceita no pedido. [effort] = quanto os modelos de raciocínio pensam antes de escrever (numa conversa, o
     * mínimo: é essa parte que demora); [plain] = sem temperature nem limite de tamanho, que alguns recusam.
     */
    private data class Style(val effort: String?, val plain: Boolean) {
        /** o próximo jeito a tentar depois de um "não aceito isto" ([err]); null = o problema é outro */
        fun after(err: String): Style? = when {
            effort != null && "reasoning" in err -> copy(effort = if (effort == "none") "low" else null)
            !plain && (err.contains("temperature") || err.contains("max_tokens") || err.contains("max_completion_tokens")) -> copy(plain = true)
            effort != null -> copy(effort = null)
            else -> null
        }
    }
    private class Refused(val next: Style) : Exception()

    /** o jeito que deu certo fica guardado: antes, cada mensagem para um modelo de raciocínio começava com um pedido recusado */
    private fun styleKey() = "cloud_style_" + (base() + "|" + model().trim()).hashCode()
    private fun style(): Style = prefs?.getString(styleKey(), null)?.split('/')?.takeIf { it.size == 2 }?.let { Style(it[0].ifEmpty { null }, it[1] == "1") }
        ?: Style(if (THINKS.containsMatchIn(model().lowercase())) "none" else null, false)

    override suspend fun reply(history: List<AiMessage>, onPartial: (String) -> Unit): String = withContext(Dispatchers.IO) {
        val first = style(); var style = first
        while (true) {
            try {
                val answer = request(history, onPartial, style)
                if (style != first) prefs?.edit()?.putString(styleKey(), "${style.effort.orEmpty()}/${if (style.plain) 1 else 0}")?.apply()
                return@withContext answer
            } catch (e: Refused) { style = e.next }
        }
        @Suppress("UNREACHABLE_CODE") ""
    }

    private suspend fun request(history: List<AiMessage>, onPartial: (String) -> Unit, style: Style): String {
        val url = base() + "/chat/completions"
        if (!url.startsWith("https://")) throw AssistantException(Lang.say("Use um endereço https:// para a IA na nuvem.", "Use an https:// address for the cloud AI.", "云端 AI 请使用 https:// 开头的地址。"))
        val c = open(url, "POST", 15_000, 120_000, mapOf("Authorization" to "Bearer ${apiKey().trim()}", "Accept" to "text/event-stream"))
        active = c
        var clean = false
        try {
            c.doOutput = true
            val body = JSONObject().put("model", model().trim()).put("stream", true).put("messages", messagesJson(history))
            //pensando, o limite conta também o pensamento
            if (!style.plain) body.put("max_tokens", if (style.effort != null) 1_500 else 700).put("temperature", 0.75)
            style.effort?.let { body.put("reasoning_effort", it) }
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            if (code !in 200..299) {
                val err = runCatching { c.errorStream?.bufferedReader()?.use { it.readText() } }.also { clean = it.isSuccess }.getOrNull().orEmpty()
                val msg = runCatching { JSONObject(err).optJSONObject("error")?.optString("message") }.getOrNull()
                if (code == 400 || code == 422) style.after(err)?.let { throw Refused(it) }
                throw AssistantException(when (code) {
                    401, 403 -> Lang.say("Chave da IA na nuvem recusada.", "Cloud AI key refused.", "云端 AI 的密钥被拒绝。")
                    402 -> Lang.say("Os créditos da IA na nuvem acabaram.", "The cloud AI credits ran out.", "云端 AI 的额度用完了。")
                    404 -> Lang.say("Modelo da IA na nuvem não encontrado", "Cloud AI model not found", "找不到云端 AI 模型") + " (${model().trim()})."
                    429 -> Lang.say("Limite da IA na nuvem atingido; tente daqui a pouco.", "Cloud AI limit reached; try again soon.", "云端 AI 已达上限，请稍后再试。")
                    else -> Lang.say("A IA na nuvem respondeu", "The cloud AI answered", "云端 AI 返回") + " HTTP $code${msg?.let { ": $it" } ?: ""}."
                })
            }
            val sb = StringBuilder()
            c.inputStream.bufferedReader().useLines { lines ->
                for (raw in lines) {
                    coroutineContext.ensureActive()
                    val line = raw.trim()
                    if (!line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    val delta = runCatching {
                        JSONObject(data).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")?.optString("content")
                    }.getOrNull()
                    if (!delta.isNullOrEmpty() && delta != "null") { sb.append(delta); onPartial(sb.toString()) }
                }
            }
            clean = true
            usedAt = System.currentTimeMillis()
            return sb.toString().replace(Regex("(?s)<think>.*?(</think>|$)"), "").trim()
        } catch (e: AssistantException) { throw e } catch (e: Refused) { throw e } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            throw AssistantException(Lang.say("Sem conexão com a IA na nuvem", "No connection to the cloud AI", "无法连接云端 AI") + " (${e.message ?: e.javaClass.simpleName}).", e)
        } finally {
            active = null
            //lida até o fim, a conexão fica aberta e a próxima mensagem não refaz o aperto de mão
            if (!clean) c.disconnect()
        }
    }

    override fun cancel() { runCatching { active?.disconnect() } }

    private companion object {
        /** modelos que pensam antes de responder */
        val THINKS = Regex("gpt-5|gpt-oss|(^|/)o[1345](-|$)|qwen-?3|deepseek-(r|v[4-9]|v3\\.[1-9]|reasoner)|gemini-(2\\.5|[3-9])|gemma-?4|magistral|grok-(3-mini|[4-9])|glm-?(4\\.[5-9]|[5-9])|kimi|minimax|thinking|reason")
    }
}
