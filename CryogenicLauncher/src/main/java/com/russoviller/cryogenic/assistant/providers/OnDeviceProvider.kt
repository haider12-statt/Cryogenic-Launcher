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

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.russoviller.cryogenic.assistant.AiMessage
import com.russoviller.cryogenic.assistant.AiProvider
import com.russoviller.cryogenic.assistant.AssistantException
import com.russoviller.cryogenic.assistant.DeviceHardware
import com.russoviller.cryogenic.assistant.Lang
import com.russoviller.cryogenic.assistant.ZhWords
import com.russoviller.cryogenic.assistant.LocalModel
import com.russoviller.cryogenic.assistant.LocalModels
import com.russoviller.cryogenic.assistant.ProviderKind
import com.russoviller.cryogenic.assistant.ProviderState
import com.russoviller.cryogenic.utils.logging.Logger
import com.russoviller.cryogenic.assistant.ChatLedger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * IA no próprio Android com o LiteRT-LM do Google (Gemma 4 / Qwen 3, formato .litertlm).
 * Roda na CPU (não disputa a GPU com o 3D da personagem) numa única thread de fundo, e só passa na frente do resto enquanto a
 * pessoa espera a resposta.
 * O motor fica carregado enquanto a sala está aberta, e a conversa também: cada resposta lê só a mensagem nova.
 */
class OnDeviceProvider(private val context: Context) : AiProvider {
    override val id = "on_device"
    override val displayName get() = Lang.say("IA no aparelho", "On-device AI", "设备上的 AI")
    override val kind = ProviderKind.LOCAL

    private val lock = Mutex()
    private var engine: Engine? = null
    @Volatile private var loadedModel: LocalModel? = null
    /** a conversa que continua aberta entre uma resposta e outra, e o que ela já sabe */
    @Volatile private var conversation: Conversation? = null
    private val ledger = ChatLedger()
    @Volatile private var generating = false
    /** o Engine atual já respondeu alguma conversa (ver LocalModel.freshEngine) */
    private var engineUsed = false

    /** Uma thread só dela; as que o motor cria nascem com a mesma prioridade (ver [hurry]). */
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread({ runCatching { android.os.Process.setThreadPriority(CALM) }; r.run() }, "HyokaLLM").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    /**
     * Preparando a IA antes da hora, ela cede a vez para tudo. Com a pessoa esperando a resposta não: num celular ocupado (live,
     * download) ceder a vez fazia ela demorar quase o dobro. O Android muda uma thread por vez; as do motor são achadas pela
     * prioridade, que nenhuma outra do app usa.
     */
    private fun hurry(on: Boolean) = runCatching {
        val to = if (!on) CALM else if (com.russoviller.cryogenic.live.LiveClient.active) LIVE else FAST
        for (tid in java.io.File("/proc/self/task").list().orEmpty().mapNotNull { it.toIntOrNull() }) runCatching {
            val now = android.os.Process.getThreadPriority(tid)
            if (now != to && now in LEVELS) android.os.Process.setThreadPriority(tid, to)
        }
    }

    private val hw by lazy { DeviceHardware.detect(context) }

    /** Modelo escolhido à mão (null = automático). */
    @Volatile var preferred: LocalModel? = null

    /** O escolhido à mão, se ainda estiver instalado. */
    fun chosen(): LocalModel? = preferred?.takeIf { it.isInstalled(context) }
    fun modelToUse(): LocalModel? = chosen() ?: LocalModels.bestInstalled(context, hw)
    /** O modelo que está mesmo aberto no motor (o que escreveu a última resposta). */
    val loaded: LocalModel? get() = loadedModel

    private val supported: Boolean by lazy {
        //o LiteRT-LM só tem biblioteca nativa para arm64
        hw.is64Bit && android.os.Build.SUPPORTED_64_BIT_ABIS.any { it == "arm64-v8a" }
    }

    override suspend fun state(): ProviderState = withContext(Dispatchers.IO) {
        if (!supported) return@withContext ProviderState.Unavailable(Lang.say("A IA no aparelho precisa de um celular arm64 (64 bits).", "On-device AI needs an arm64 (64-bit) phone.", "设备上的 AI 需要 arm64（64 位）手机。"))
        val model = modelToUse()
        if (model != null) ProviderState.Ready(model.shortLabel)
        else LocalModels.recommended(hw).let { ProviderState.NeedsModel(it.label, it.sizeBytes) }
    }

    private fun ensureEngine(model: LocalModel): Engine {
        engine?.let { if (loadedModel == model && !(model.freshEngine && engineUsed)) return it }
        engineUsed = false
        release()
        Logger.info("OnDeviceAI", "Loading ${model.fileName} (${hw.summary()})")
        //4 threads nos núcleos rápidos: com mais que isso ele não anda mais rápido e tira CPU da voz e da live
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        fun open(tokens: Int?) = Engine(
            EngineConfig(
                modelPath = model.file(context).absolutePath,
                backend = Backend.CPU(threads),
                maxNumTokens = tokens,
                cacheDir = LocalModels.engineCache(context).absolutePath
            )
        ).also { runCatching { it.initialize() }.onFailure { t -> runCatching { it.close() }; throw t } }
        val from = System.currentTimeMillis()
        room = model.memory
        val e = runCatching { open(room) }.getOrElse {
            Logger.warning("OnDeviceAI", "Could not open with ${model.memory} tokens, using the default", it)
            room = DEFAULT_ROOM; open(null)
        }
        Logger.info("OnDeviceAI", "Loaded in ${System.currentTimeMillis() - from} ms ($room tokens)")
        engine = e; loadedModel = model
        return e
    }
    /** quantos tokens a conversa aberta guarda */
    private var room = DEFAULT_ROOM

    override suspend fun reply(history: List<AiMessage>, onPartial: (String) -> Unit): String =
        converse(history.firstOrNull { it.role == AiMessage.Role.SYSTEM }?.text.orEmpty(), history.filter { it.role != AiMessage.Role.SYSTEM }, emptyList(), Lang.now, onPartial)

    private fun load(model: LocalModel): Engine = try { ensureEngine(model) } catch (t: Throwable) {
        release()
        throw AssistantException(Lang.say("Não foi possível carregar o modelo local", "Could not load the local model", "无法加载本地模型") + " (${t.message ?: t.javaClass.simpleName}).", t)
    }

    /** Abre uma conversa que já começa sabendo [system] e [seen]; [ahead] = lê tudo agora, sem esperar a pergunta. */
    private fun openConversation(model: LocalModel, system: String, seen: List<AiMessage>, ahead: Boolean): Conversation {
        dropConversation()
        val llm = load(model)
        val conv = llm.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(system),
                initialMessages = ChatLedger.merged(seen.map { it.copy(text = it.text.take(MESSAGE_CHARS)) }).map { if (it.role == AiMessage.Role.USER) Message.user(it.text) else Message.model(it.text) },
                //os menores inventam palavras (e receitas do jogo) quando ficam soltos demais
                samplerConfig = if (model == LocalModel.LFM25_12B) SamplerConfig(50, 0.9, 0.4, 0) else if (model.name.startsWith("QWEN")) SamplerConfig(20, 0.8, 0.6, 0) else SamplerConfig(40, 0.95, 0.8, 0),
                prefillPrefaceOnInit = ahead,
                maxOutputToken = ANSWER,
                thinkingConfig = ThinkingConfig(false)
            )
        )
        conversation = conv; engineUsed = true
        ledger.open(system, seen)
        return conv
    }

    private fun dropConversation() {
        val c = conversation; conversation = null; ledger.reset()
        runCatching { c?.close() }
    }

    /** O chat foi limpo: a próxima resposta começa do zero. */
    suspend fun newChat() { lock.withLock { withContext(worker) { dropConversation() } } }

    /** Ainda cabem [tokens] de pergunta, e a resposta, no que o modelo guarda de uma vez? */
    private fun fits(c: Conversation, tokens: Int) = runCatching { c.getTokenCount() }.getOrDefault(0) + tokens + ANSWER <= room

    /** As últimas mensagens que cabem numa conversa nova junto com as instruções e [ask] tokens de pergunta. */
    private fun latest(system: String, turns: List<AiMessage>, ask: Int, model: LocalModel): List<AiMessage> {
        //sobra lugar para mais umas perguntas antes de precisar de outra
        var left = minOf(model.memory / 2 - 540, model.memory - ANSWER - ChatLedger.tokens(system) - ask - SPARE)
        //a pergunta sempre vai
        val kept = turns.dropLast(1).takeLast(KEEP).takeLastWhile { left -= ChatLedger.tokens(it.text.take(MESSAGE_CHARS)) + 6; left >= 0 }
        return kept + turns.takeLast(1)
    }

    /** Sem memória sobrando, carregar antes da hora faria o Android fechar outros apps (ou este). */
    private fun crowded(): Boolean = runCatching {
        val m = android.app.ActivityManager.MemoryInfo().also { (context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).getMemoryInfo(it) }
        m.lowMemory
    }.getOrDefault(false)

    /**
     * Deixa o modelo carregado e com as instruções já lidas antes da pergunta: a resposta começa logo depois que ela chega.
     * [turns] = a conversa até agora (se a aberta não servir mais, a nova já nasce sabendo).
     */
    suspend fun warm(system: String, turns: List<AiMessage>) {
        if ((engine == null && crowded()) || !lock.tryLock()) return
        try {
            withContext(worker) {
                val model = modelToUse() ?: return@withContext
                val c = conversation
                val probe = turns + AiMessage(AiMessage.Role.USER, "?")
                if (c != null && loadedModel == model && fits(c, QUESTION) && ledger.missing(system, probe) != null) return@withContext
                val at = System.currentTimeMillis()
                runCatching { openConversation(model, system, ChatLedger.split(latest(system, probe, QUESTION, model)).first, true) }
                    .onSuccess { Logger.info("OnDeviceAI", "Ready ahead of the question in ${System.currentTimeMillis() - at} ms") }
                    .onFailure { Logger.warning("OnDeviceAI", "Warm up failed", it); dropConversation() }
            }
        } finally { lock.unlock() }
    }

    /**
     * Responde à última mensagem de [turns] na mesma conversa de antes, lendo só o que é novo. [facts] = o que ela precisa saber
     * para esta resposta (guia, wiki, memória); o que já foi contado nesta conversa não é repetido.
     */
    suspend fun converse(system: String, turns: List<AiMessage>, facts: List<String>, lang: Lang, onPartial: (String) -> Unit): String {
        //ela ainda estava se preparando: agora tem gente esperando
        if (lock.isLocked) withContext(Dispatchers.IO) { hurry(true) }
        return lock.withLock {
            withContext(worker) {
                hurry(true)
                try { answer(system, turns, facts, lang, onPartial) } finally { hurry(false) }
            }
        }
    }

    private suspend fun answer(system: String, turns: List<AiMessage>, facts: List<String>, lang: Lang, onPartial: (String) -> Unit): String {
        val model = modelToUse() ?: throw AssistantException(Lang.say("Nenhum modelo local baixado ainda.", "No local model downloaded yet.", "还没有下载本地模型。"))
        val upTo = turns.indexOfLast { it.role == AiMessage.Role.USER }
        if (upTo < 0) throw AssistantException(Lang.say("Mensagem vazia.", "Empty message.", "消息是空的。"))
        val talk = turns.take(upTo + 1)
        val strayHan = model == LocalModel.QWEN3_17B && lang != Lang.ZH
        var retried = false
        val asked = System.currentTimeMillis(); var began = 0L
        while (true) {
            var conv = conversation?.takeIf { loadedModel == model }
            var news = if (conv == null) null else ledger.missing(system, talk)
            var ask = news?.let { ledger.compose(it, facts, lang) }.orEmpty()
            if (conv == null || news == null || !fits(conv, ChatLedger.tokens(ask))) {
                val (seen, open) = ChatLedger.split(latest(system, talk, facts.sumOf { ChatLedger.tokens(it) } + ChatLedger.tokens(talk.last().text), model))
                conv = openConversation(model, system, seen, false)
                news = open; ask = ledger.compose(news, facts, lang)
            }
            //cópia de antes da pergunta: se a pessoa parar a resposta no meio, é dela que a conversa continua
            val spare = if (model.freshEngine) null else runCatching { conv.clone() }.getOrNull()
            val sb = StringBuilder()
            var finished = false
            val before = runCatching { conv.getTokenCount() }.getOrDefault(0) + ChatLedger.tokens(ask)
            generating = true
            try {
                conv.sendMessageAsync(ask).collect { msg ->
                    val chunk = msg.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
                    if (chunk.isEmpty()) return@collect
                    if (began == 0L) began = System.currentTimeMillis()
                    //alguns modelos mandam o texto inteiro a cada pedaço, outros só o pedaço novo
                    if (sb.isNotEmpty() && chunk.startsWith(sb)) { sb.setLength(0); sb.append(chunk) } else sb.append(chunk)
                    onPartial(clean(sb.toString(), strayHan))
                }
                finished = true
                //o que fica guardado na conversa é igual ao que foi para a tela, senão ela abriria outra a cada pergunta
                val all = clean(sb.toString(), strayHan).let { if (lang == Lang.ZH) ZhWords.written(it) else it }
                //chegou no tamanho máximo no meio de uma frase: termina na anterior
                val answer = if (runCatching { conv.getTokenCount() }.getOrDefault(0) - before < ANSWER / 2) all else ChatLedger.wholeSentences(all)
                ledger.learned(news, facts, answer)
                Logger.info("OnDeviceAI", "${model.shortLabel}: first word in ${began - asked} ms, ${answer.length} letters in ${System.currentTimeMillis() - began} ms")
                return answer
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                //a conversa aberta pode ter estragado (cheia, cortada...): tenta uma vez com uma nova, se ela ainda não falou nada
                if (sb.isNotEmpty() || retried) throw AssistantException(Lang.say("A IA local falhou", "The local AI failed", "本地 AI 出错了") + ": ${t.message ?: t.javaClass.simpleName}", t)
                Logger.warning("OnDeviceAI", "Conversation failed, opening another", t)
            } finally {
                generating = false
                if (finished) runCatching { spare?.close() }
                else {
                    runCatching { conv.close() }
                    if (spare != null) conversation = spare else { conversation = null; ledger.reset() }
                }
            }
            retried = true
            dropConversation()
        }
    }

    /**
     * Tira raciocínio escondido, marcas de fim de turno e enfeites que ela não usa (a resposta é falada). [strayHan] = tira também
     * os ideogramas que o Qwen pequeno deixa escapar no meio de outro idioma.
     */
    private fun clean(t: String, strayHan: Boolean): String = t
        .replace(THINKING, "")
        .replace("<end_of_turn>", "").replace("<|im_end|>", "").replace("<|endoftext|>", "")
        .replace("**", "").replace(SYMBOLS, "")
        .let { if (strayHan) it.replace(HAN, "") else it }
        .trim()

    override fun cancel() { if (generating) runCatching { conversation?.cancelProcess() } }

    override fun release() {
        dropConversation()
        runCatching { engine?.close() }
        engine = null; loadedModel = null
    }

    /** Libera o modelo só depois que a geração em andamento terminar (fechar no meio derruba o app). */
    suspend fun releaseSafely() {
        cancel()
        lock.withLock { withContext(worker) { release() } }
    }

    private companion object {
        /** abaixo do normal, sem cair no grupo de segundo plano (que só usa os núcleos lentos); nenhuma outra thread do app usa este valor */
        const val CALM = 5
        /** respondendo: na frente do que é comum, atrás da voz dela; na live, quase por igual com o vídeo */
        const val FAST = -3
        const val LIVE = -1
        val LEVELS = setOf(CALM, FAST, LIVE)
        /** o espaço de fábrica dos modelos, em tokens */
        const val DEFAULT_ROOM = 4096
        /** o maior tamanho de uma resposta, e o de uma pergunta comum com o que vai junto dela */
        const val ANSWER = 280
        const val QUESTION = 180
        /** folga, porque a conta dos tokens é aproximada */
        const val SPARE = 60
        /** quantas mensagens antigas uma conversa nova recebe, e quanto de cada uma */
        const val KEEP = 8
        const val MESSAGE_CHARS = 300
        val THINKING = Regex("(?s)<think>.*?(</think>|$)")
        val SYMBOLS = Regex("(?![°©®])\\p{So}|[\\x{1F000}-\\x{1FFFF}\\x{FE0F}\\x{200D}]")
        val HAN = Regex("[\\x{3400}-\\x{4DBF}\\x{4E00}-\\x{9FFF}]+")
    }
}
