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

import com.russoviller.cryogenic.game.account.AccountsManager
import com.russoviller.cryogenic.game.version.installed.Version
import com.russoviller.cryogenic.game.version.installed.VersionsManager
import kotlin.random.Random

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.russoviller.cryogenic.assistant.providers.CloudProvider
import com.russoviller.cryogenic.assistant.providers.OllamaProvider
import com.russoviller.cryogenic.assistant.providers.OnDeviceProvider
import com.russoviller.cryogenic.assistant.voice.CloudVoiceConfig
import com.russoviller.cryogenic.assistant.voice.CloudVoiceProvider
import com.russoviller.cryogenic.assistant.voice.HyokaVoice
import com.russoviller.cryogenic.assistant.voice.ReplyPace
import com.russoviller.cryogenic.assistant.voice.SpeechText
import com.russoviller.cryogenic.ui.screens.content.settings.CursorPacks
import com.russoviller.cryogenic.utils.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay

/**
 * Cérebro da personagem: guarda a conversa, escolhe o provedor (automático, local ou nuvem),
 * cuida dos downloads de modelo (sempre com autorização) e fala as respostas.
 * Todo o trabalho pesado fica fora da thread principal; a tela só lê os estados.
 */
@SuppressLint("StaticFieldLeak")
object AssistantBrain {
    private const val TAG = "AssistantBrain"
    private const val PREFS = "cryo_assistant"

    /** Nome da personagem. */
    var name by mutableStateOf("Hyoka")

    private lateinit var app: Context
    /** o idioma dela agora (o do Launcher) */
    private val lang: Lang get() = Lang.of(app)
    private val prefs by lazy { app.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // ------------------- estado que a tela lê -------------------
    val messages = mutableStateListOf<AiMessage>()
    var streaming by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set
    var mode by mutableStateOf(AiMode.AUTO); private set
    var status by mutableStateOf("…"); private set
    var activeProvider by mutableStateOf<String?>(null); private set
    /** Nome do modelo que vai responder agora (null = nenhum pronto). */
    var activeModel by mutableStateOf<String?>(null); private set
    /** O modelo do aparelho que está em uso (null = quem responde é a nuvem, o Ollama ou ninguém). */
    var localInUse by mutableStateOf<LocalModel?>(null); private set
    /** O modelo do aparelho escolhido à mão (null = automático). Fica salvo para as próximas vezes. */
    var localChoice by mutableStateOf<LocalModel?>(null); private set
    var hardware by mutableStateOf<DeviceHardware?>(null); private set
    var voiceOn by mutableStateOf(true); private set
    var speaking by mutableStateOf(false); private set
    /** Pedido de autorização para baixar um modelo (a tela mostra o diálogo). */
    var downloadOffer by mutableStateOf<DownloadOffer?>(null)
    var downloadProgress by mutableStateOf<Float?>(null); private set
    /** Aviso com o passo a passo da voz realista na nuvem (Fish Audio etc.). */
    var voiceTip by mutableStateOf(false)
    private var voiceTipAfterOffer = false
    private var chainVoiceOffer = false
    private var chainVoice = false
    /** downloads um depois do outro (a IA e a voz podem ser aceitas em seguida) */
    private val downloadLock = kotlinx.coroutines.sync.Mutex()
    private var setupTipsShown = false
    var lastError by mutableStateOf<String?>(null)

    sealed interface DownloadOffer {
        /** [intro] = recomendação que aparece depois da apresentação (em seguida vem a dica da voz). */
        data class OnDevice(val model: LocalModel, val intro: Boolean = false) : DownloadOffer
        data class Ollama(val model: String) : DownloadOffer
        /** Voz neural da Hyoka (Kokoro). */
        data object Voice : DownloadOffer
    }

    /** true quando a voz neural já está baixada. */
    var voiceInstalled by mutableStateOf(false); private set

    // ------------------- configurações -------------------
    var ollamaEndpoint: String
        get() = prefs.getString("ollama_endpoint", OllamaProvider.DEFAULT_ENDPOINT) ?: OllamaProvider.DEFAULT_ENDPOINT
        set(v) { prefs.edit().putString("ollama_endpoint", v.trim()).apply() }
    var cloudBaseUrl: String
        get() = prefs.getString("cloud_base", "") ?: ""
        set(v) { prefs.edit().putString("cloud_base", v.trim()).apply() }
    var cloudKey: String
        get() = prefs.getString("cloud_key", "") ?: ""
        set(v) { prefs.edit().putString("cloud_key", v.trim()).apply() }
    var cloudModel: String
        get() = prefs.getString("cloud_model", "") ?: ""
        set(v) { prefs.edit().putString("cloud_model", v.trim()).apply() }

    // ------------------- voz da nuvem (chave da própria pessoa) -------------------
    var cloudVoiceProvider: CloudVoiceProvider
        get() = runCatching { CloudVoiceProvider.valueOf(prefs.getString("cv_provider", CloudVoiceProvider.FISH.name)!!) }.getOrDefault(CloudVoiceProvider.FISH)
        set(v) { prefs.edit().putString("cv_provider", v.name).apply() }
    var cloudVoiceKey: String
        get() = prefs.getString("cv_key", "") ?: ""
        set(v) { prefs.edit().putString("cv_key", v.trim()).apply() }
    var cloudVoiceId: String
        //vazio no Fish Audio = a voz oficial da Hyoka (fica salva como padrão)
        get() = (prefs.getString("cv_voice", "") ?: "").ifBlank { if (cloudVoiceProvider == CloudVoiceProvider.FISH) com.russoviller.cryogenic.assistant.voice.HYOKA_FISH_VOICE else "" }
        set(v) { prefs.edit().putString("cv_voice", v.trim()).apply() }
    var cloudVoiceModel: String
        get() = prefs.getString("cv_model", "") ?: ""
        set(v) { prefs.edit().putString("cv_model", v.trim()).apply() }

    fun cloudVoiceConfig(): CloudVoiceConfig? =
        if (!::app.isInitialized || cloudVoiceKey.isBlank()) null
        else CloudVoiceConfig(cloudVoiceProvider, cloudVoiceKey, cloudVoiceId, cloudVoiceModel)

    /** Toca a apresentação para testar a voz escolhida. */
    fun testVoice() { if (initialized) { lastError = null; voice.speak(greeting().text) } }

    // ------------------- provedores (adicione novos aqui) -------------------
    private lateinit var onDevice: OnDeviceProvider
    private lateinit var ollama: OllamaProvider
    private lateinit var cloud: CloudProvider
    private val providers: List<AiProvider> get() = listOf(ollama, onDevice, cloud)

    private lateinit var voice: HyokaVoice
    private var job: Job? = null
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        app = context.applicationContext
        initialized = true
        ZhScript.source = { name -> app.assets.open("companion/zh/$name") }
        LauncherGuide.label = { id -> Lang.localized(app).getString(id) }
        noticeLanguage()
        //sobrou memória de uma conversa cortada no meio (app fechado de repente): apaga
        forget()
        mode = runCatching { AiMode.valueOf(prefs.getString("mode", AiMode.AUTO.name)!!) }.getOrDefault(AiMode.AUTO)
        voiceOn = prefs.getBoolean("voice", true)
        onDevice = OnDeviceProvider(app)
        localChoice = prefs.getString("local_model", null)?.let { n -> LocalModel.entries.firstOrNull { it.name == n } }?.takeIf { it.isInstalled(app) }
        onDevice.preferred = localChoice
        ollama = OllamaProvider({ ollamaEndpoint }, { hardware ?: DeviceHardware.detect(app) })
        cloud = CloudProvider({ cloudBaseUrl }, { cloudKey }, { cloudModel }, prefs)
        voice = HyokaVoice(
            app, scope,
            onSpeaking = { on -> scope.launch(Dispatchers.Main) { speaking = on } },
            cloud = { cloudVoiceConfig() },
            onCloudError = { msg ->
                lastError = lang.of("Voz da nuvem: $msg. Esta fala ficou só no texto.", "Cloud voice: $msg. This line stayed as text only.", "云端语音：$msg。这句话只显示文字。")
            }
        )
        voiceInstalled = HyokaVoice.installed(app)
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { LocalModels.cleanup(app) } }
            hardware = withContext(Dispatchers.IO) { DeviceHardware.detect(app) }
            refresh()
        }
    }

    /** Chamado ao entrar na sala: o idioma do Launcher pode ter mudado desde a última visita. */
    fun noticeLanguage() { if (initialized) { lang; ZhScript.traditionalScreen = Lang.traditional(app) } }

    fun changeMode(m: AiMode) { mode = m; prefs.edit().putString("mode", m.name).apply(); scope.launch { refresh(); getReady() } }

    fun changeVoice(on: Boolean) {
        voiceOn = on; prefs.edit().putBoolean("voice", on).apply()
        if (!on) { voice.stop(); speaking = false }
    }

    /** Escolhe o provedor conforme o modo; null = nenhum pronto (status explica o porquê). */
    private suspend fun choose(): AiProvider? {
        val hw = hardware ?: withContext(Dispatchers.IO) { DeviceHardware.detect(app) }.also { hardware = it }
        //modelo do aparelho escolhido à mão: é ele que responde, antes do Ollama e da nuvem
        val picked = withContext(Dispatchers.IO) { onDevice.chosen() } != null
        val order: List<AiProvider> = when (mode) {
            AiMode.LOCAL -> if (picked) listOf(onDevice, ollama) else listOf(ollama, onDevice)
            AiMode.CLOUD -> listOf(cloud)
            //automático: local primeiro quando o aparelho tem desempenho; aparelho fraco vai para a nuvem antes
            AiMode.AUTO -> if (picked) listOf(onDevice, ollama, cloud) else if (hw.localIsFast) listOf(ollama, onDevice, cloud) else listOf(ollama, cloud, onDevice)
        }
        var firstNeed: ProviderState.NeedsModel? = null
        var needFrom: AiProvider? = null
        var firstReason: String? = null
        for (p in order) {
            when (val st = p.state()) {
                is ProviderState.Ready -> {
                    activeProvider = p.id
                    activeModel = st.model
                    localInUse = if (p === onDevice) onDevice.modelToUse() else null
                    status = "${st.model} · ${where(p)}"
                    return p
                }
                is ProviderState.NeedsModel -> if (firstNeed == null) { firstNeed = st; needFrom = p }
                is ProviderState.Unavailable -> if (firstReason == null) firstReason = st.reason
            }
        }
        activeProvider = null; activeModel = null; localInUse = null
        status = when {
            firstNeed != null -> lang.of("${needFrom?.displayName}: baixe o modelo ${firstNeed.suggested}", "Download the ${firstNeed.suggested} model", "请下载模型 ${firstNeed.suggested}")
            else -> firstReason ?: lang.of("Nenhuma IA disponível", "No AI available", "没有可用的 AI")
        }
        return null
    }

    private fun where(p: AiProvider): String = when (p) { onDevice -> lang.of("no aparelho", "on device", "设备上"); cloud -> lang.of("nuvem", "cloud", "云端"); else -> p.displayName }

    suspend fun refresh() { runCatching { choose() }.onFailure { status = it.message ?: "Erro" } }

    /** Modelo local recomendado para este aparelho (para o diálogo de modelos). */
    fun recommendedLocal(): LocalModel? = hardware?.let { LocalModels.recommended(it) }
    fun installedLocal(): List<LocalModel> = if (initialized) LocalModels.installed(app) else emptyList()
    /** Passa a usar este modelo do aparelho (null = volta para o automático). A escolha fica salva. */
    fun selectLocal(model: LocalModel?) {
        onDevice.preferred = model; localChoice = model
        prefs.edit().apply { if (model == null) remove("local_model") else putString("local_model", model.name) }.apply()
        //no modo Nuvem ele nunca responderia: escolher um modelo do aparelho é pedir para usar ele
        if (model != null && mode == AiMode.CLOUD) changeMode(AiMode.LOCAL) else scope.launch { refresh(); getReady() }
    }
    fun deleteLocal(model: LocalModel) { if (localChoice == model) selectLocal(null); scope.launch { onDevice.releaseSafely(); withContext(Dispatchers.IO) { LocalModels.delete(app, model) }; refresh() } }
    suspend fun ollamaModels() = ollama.installedModels()
    fun ollamaSuggested() = ollama.suggested()

    fun send(text: String) {
        val msg = text.trim()
        if (msg.isEmpty() || busy) return
        lastError = null
        touch()
        //o que ela estava segurando ou mostrando dá lugar ao novo pedido
        val choosing = packMenu?.wanted == null && packMenu != null || System.currentTimeMillis() - packAskedAt < 3 * 60_000L
        handing?.cancel(); packMenu = null; packAskedAt = 0L
        post(AiMessage(AiMessage.Role.USER, msg))
        //pedido que ela cumpre com as próprias mãos: instalar o ZALITH OPTIMIZED
        val before = zalithTopic()
        //"26.4", "sim": a resposta de uma pergunta dela continua no clima do pedido
        val said = Tone.of(msg)
        if (said != Tone.PLAIN || (before?.asked != true && playTopic()?.asked != true)) tone = said
        //"aperta também", "entra na versão que você acabou de instalar", "abre a 26.4"
        val names = VersionsManager.versions.value.map { it.getVersionName() }
        //"aplica as setas da Miku", "me leva pro Discord"
        CursorIntent.understand(msg, choosing) { CursorPacks.find(it, atLeast = 0.75).isNotEmpty() }?.let { runPacks(it); return }
        //uma dúvida que ela sabe de cabeça? "e de 8 GB?" só vale logo depois da resposta
        val ask = HyokaHelp.understand(msg, lastAsk?.takeIf { System.currentTimeMillis() - lastAskAt < 5 * 60_000L })
        lastAsk = null
        if (ask?.id == HyokaHelp.Id.DISCORD) { runDiscord(); return }
        val play = PlayIntent.understand(msg, playTopic(), names, asked)
        if (play != null) { runPlay(play); return }
        val order = AssistantIntent.understand(msg, before)
        if (order != null) { setTopic(null); openAfterInstall = PlayIntent.wantsOpenAfter(msg); runZalith(order); return }
        if (ask != null && HyokaHelp.direct(ask, msg)) { runHelp(ask); return }
        //falou do modpack sem pedir pra instalar: fica em assunto ("instala então" na mensagem seguinte já basta)
        AssistantIntent.topicOf(msg, before)?.let { setTopic(it) } ?: before?.takeIf { it.asked }?.let { setTopic(it.copy(asked = false, offer = null)) }
        busy = true
        streaming = ""
        val turn = ++replies
        job = scope.launch {
            var teller: Teller? = null
            try {
                val provider = choose()
                val local = provider === onDevice
                if (provider == null) {
                    //sem IA, mas é sobre o launcher: ela sabe de cor
                    (ask?.let { HyokaHelp.reply(it, lang, phone(), tone, LauncherGuide.label).text } ?: LauncherGuide.answer(msg, lang))?.let { known ->
                        val voiced = voiceOn && voice.hasVoice()
                        if (voiced) { voice.startStream(held = true); voice.enqueue(known); voice.finishStream() }
                        teller = Teller(voiced).also { it.finish(known) }
                        streaming = null
                        post(AiMessage(AiMessage.Role.ASSISTANT, known))
                        return@launch
                    }
                    offerDownloadIfPossible()
                    val reply = lang.of("Ainda não tenho uma IA pronta para responder. ${status}.", "I don't have an AI ready to answer yet. ${status}.", "我现在还没有准备好用来回答的 AI。${status}。")
                    post(AiMessage(AiMessage.Role.ASSISTANT, reply))
                    return@launch
                }
                val guide = LauncherGuide.context(msg, lang, brief = local)
                //pergunta de jogo: busca rapidinho na Minecraft Wiki para não inventar
                val wiki = if (guide == null && AssistantKnowledge.wantsWiki(msg)) AssistantKnowledge.wikiContext(msg, lang, brief = local) else null
                //a dúvida veio no meio de uma história: a IA responde o conjunto, com a informação certa na mão
                val sure = ask?.let { lang.of("INFORMAÇÃO CERTA SOBRE ISSO (use, com as suas palavras): ", "CORRECT INFORMATION ABOUT THIS (use it, in your own words): ", "关于这个的准确信息（请用自己的话说）：") + HyokaHelp.reply(it, lang, phone(), Tone.HURRY, LauncherGuide.label).text }
                val persona = persona(local)
                val excerpt = wiki?.let {
                    lang.of("TRECHO DA MINECRAFT WIKI SOBRE A PERGUNTA (fonte confiável, use se for relevante):\n$it",
                        "MINECRAFT WIKI EXCERPT ABOUT THE QUESTION (reliable, use it if relevant):\n$it", "Minecraft Wiki 中与问题相关的内容（可靠来源，相关时使用）：\n$it")
                }
                //a memória da conversa: o que já aconteceu e os trechos antigos que têm a ver com a pergunta
                val recent = if (local) 6 else 24
                val notes = withContext(memoryLine) { runCatching { memory.notesFor(msg, recent, if (local) 700 else 2_600, lang) }.getOrDefault("") }
                //falando de versões: a IA precisa saber os nomes certos para não inventar um
                val owned = if (names.isEmpty() || !PlayIntent.aboutVersions(msg, playTopic())) null else lang.of("Versões instaladas no Launcher: ", "Versions installed in the launcher: ", "启动器里已安装的版本：") + names.take(12).joinToString("; ") + "."
                //transmitindo a tela, o celular e a internet já estão ocupados: resposta curta chega antes
                val brief = if (!com.russoviller.cryogenic.live.LiveClient.active) null else lang.of("A pessoa está fazendo uma live agora: responda em no máximo 3 frases curtas.", "The person is live streaming right now: answer in at most 3 short sentences.", "对方正在直播：最多用三句短句回答。")
                //voz acompanhando o texto: cada frase vai para a voz assim que a IA termina de escrever ela
                val talk = if (voiceOn && voice.hasVoice()) VoiceFeeder().also { voice.startStream(held = true) } else null
                val screen = Teller(talk != null).also { teller = it }
                //em chinês, as palavras soltas em inglês que a IA deixou viram chinês antes de aparecer e de virar voz
                val partial = { text: String -> val said = if (lang == Lang.ZH) ZhWords.written(text, open = true) else text; scope.launch { screen.write(said); talk?.feed(said, false) }; Unit }
                val answer = (if (local) {
                    //no aparelho a conversa continua aberta: vai só o que é novo, e a resposta começa bem antes
                    onDevice.converse(persona, spoken(), listOfNotNull(sure, guide, excerpt, AssistantKnowledge.factsFor(msg, lang)) + notes.lines().drop(1) + listOfNotNull(owned, brief), lang, partial)
                } else {
                    val system = listOfNotNull(persona, sure, guide, excerpt, notes.ifEmpty { null }, owned, brief).joinToString("\n\n")
                    provider.reply(listOf(AiMessage(AiMessage.Role.SYSTEM, system)) + ChatLedger.merged(spoken().takeLast(recent)), partial)
                })
                    .let { if (lang == Lang.ZH) ZhWords.written(it) else it }
                    .ifBlank { lang.of("Hmm, não consegui pensar em nada agora.", "Hmm, I couldn't think of anything right now.", "唔，我现在什么都想不出来呢。") }
                //o nome vem do modelo que está aberto de verdade, não do que foi pedido
                val by = if (local) onDevice.loaded?.shortLabel ?: activeModel else activeModel
                talk?.feed(answer, true)
                //o fim do texto termina de aparecer antes de virar uma mensagem do chat
                screen.finish(answer)
                streaming = null
                post(AiMessage(AiMessage.Role.ASSISTANT, answer, by = by))
                //a IA disse que está abrindo o jogo, mas só falou: ela cumpre de verdade
                val promised = PlayIntent.promised(answer, msg, playTopic(), names, asked)
                AssistantIntent.topicOfReply(answer, zalithTopic())?.let { setTopic(it) }
                if (promised == null) PlayIntent.topicOfReply(answer, freshInstall ?: VersionsManager.currentVersion.value?.getVersionName())?.let { setPlayTopic(it) }
                if (promised != null) {
                    if (talk != null) speechOver(answer)
                    openGame(this, promised, playTopic()?.choices.orEmpty(), lang)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                Logger.warning(TAG, "Reply failed", e)
                lastError = (e as? AssistantException)?.message ?: lang.of("Erro na IA", "AI error", "AI 出错了") + ": ${e.message ?: e.javaClass.simpleName}"
            } finally {
                teller?.close(turn == replies)
                //(parada no meio, ela já deu lugar a outra: não mexe no que é da nova)
                if (turn == replies) {
                    streaming = null
                    busy = false
                    //resposta acabou (ou deu erro): a voz fala o que já recebeu e termina
                    if (voiceOn) voice.finishStream()
                    //a próxima pergunta já encontra a IA pronta (conversa cheia ou cortada é aberta de novo agora, não na hora)
                    getReady()
                }
            }
        }
    }
    /** cada resposta tem um número */
    private var replies = 0

    /**
     * Escreve a resposta na tela aos poucos, e manda a voz começar a ler meio segundo depois da primeira letra (ver [ReplyPace]).
     */
    private class Teller(private val voiced: Boolean) {
        private val pace = ReplyPace(voiced)
        private var text = ""
        private var done = false
        private val pen = scope.launch {
            while (true) {
                val now = System.currentTimeMillis(); val waiting = pace.startedAt == 0L
                val n = pace.step(now, text, if (voiced && waiting && voice.active) voice.startsIn() else 0L)
                if (waiting && pace.startedAt != 0L && voiced) voice.startAt(now + ReplyPace.LEAD)
                if (n > 0 && n != streaming?.length) streaming = text.take(n)
                if (done && n >= text.length) break
                delay(33)
            }
        }
        /** tudo que a IA já escreveu */
        fun write(all: String) { if (!done) text = all }
        /** A resposta inteira: volta quando a última letra aparecer. */
        suspend fun finish(all: String) { text = all; done = true; pen.join() }
        /** [last] = é a resposta de agora: a voz, se ainda estava esperando, pode sair */
        fun close(last: Boolean) { pen.cancel(); if (voiced && last) voice.startAt(if (pace.startedAt == 0L) 0L else pace.startedAt + ReplyPace.LEAD) }
    }

    /** As instruções dela: no aparelho vão as curtas, que o modelo lê bem mais rápido. */
    private fun persona(local: Boolean) = if (local) AssistantPersona.shortPrompt(name, lang) else AssistantPersona.systemPrompt(name, lang)

    /** a sala está aberta: só com ela aberta vale manter um modelo na memória */
    private var inRoom = false
    /** a IA está sendo preparada agora */
    private var preparing: Job? = null
    /**
     * Deixa tudo pronto para a próxima pergunta: a IA do aparelho carregada e com as instruções já lidas (era a parte que mais
     * demorava na primeira resposta), a conexão com a nuvem aberta e, depois delas, a voz.
     */
    private fun getReady(withVoice: Boolean = true) {
        if (!initialized || !inRoom || busy) return
        voiceNext = voiceNext || withVoice
        if (preparing?.isActive == true) return
        preparing = scope.launch {
            val provider = runCatching { choose() }.getOrNull()
            if (!inRoom) return@launch
            when (provider) {
                onDevice -> onDevice.warm(persona(true), spoken())
                cloud -> cloud.warm()
                else -> {}
            }
            if (voiceOn && voiceNext) { voiceNext = false; voice.warmUp() }
        }
    }
    /** a voz também tem que ficar pronta depois da IA */
    private var voiceNext = false

    // ------------------- "instala pra mim" -------------------
    /** O palco 3D da sala (a tela liga); null = sem 3D, ela só fala e instala. */
    @Volatile var actor: StageActor? = null
    /** Instalação confirmada por ela: a tela abre a instalação padrão de modpack do Launcher. */
    var installOrder by mutableStateOf<InstallOrder?>(null); private set
    private var errand: ZalithErrand? = null
    /** o jeito como a pessoa pediu (com carinho, com pressa, animada...): as falas das cenas seguem ele */
    private var tone = Tone.PLAIN
    /** O modpack está em assunto? Vale por alguns minutos e algumas mensagens. */
    private var topic: AssistantIntent.Topic? = null
    private var topicAt = 0L
    private var topicMessages = 0
    private fun setTopic(t: AssistantIntent.Topic?) {
        topic = t; topicAt = System.currentTimeMillis(); topicMessages = messages.count { it.role == AiMessage.Role.USER }
        //a última pergunta dela é a que vale para um "sim"
        if (t?.asked == true) playTopic = null
    }
    private fun zalithTopic(): AssistantIntent.Topic? = topic?.takeIf {
        System.currentTimeMillis() - topicAt < 10 * 60_000L && messages.count { m -> m.role == AiMessage.Role.USER } - topicMessages <= 4
    }

    // ------------------- a memória desta conversa (numa pasta só dela) -------------------
    private val memory by lazy { AssistantMemory(java.io.File(app.filesDir, "hyoka/memoria_da_conversa")) }
    /** uma coisa de cada vez, na ordem: guardar, consultar e apagar nunca se atropelam */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val memoryLine = Dispatchers.IO.limitedParallelism(1)
    /** Põe a mensagem no chat e na memória. */
    private fun post(said: AiMessage) {
        val m = if (lang == Lang.ZH && said.role == AiMessage.Role.ASSISTANT) said.copy(text = ZhWords.written(said.text)) else said
        messages += m
        scope.launch(memoryLine) { runCatching { memory.add(m.role == AiMessage.Role.ASSISTANT, m.text) }.onFailure { Logger.warning(TAG, "Memory write failed", it) } }
    }
    private fun remember(kind: String, what: String) { scope.launch(memoryLine) { runCatching { memory.remember(kind, what) } } }
    /** O histórico para a IA: as falas de cena viram uma nota curta (ou somem). */
    private fun spoken(): List<AiMessage> = messages.mapNotNull { m -> (m.note ?: m.text).takeIf { it.isNotBlank() }?.let { AiMessage(m.role, it) } }
    /** Limpou o chat, saiu da sala ou abriu o app de novo: a pasta inteira some. */
    private fun forget() {
        installedHere = null; freshInstall = null; playTopic = null; openAfterInstall = false
        asked.clear(); installs.clear()
        scope.launch(memoryLine) { runCatching { memory.wipe() } }
    }

    // ------------------- as dúvidas que ela sabe de cabeça -------------------
    private var lastAsk: HyokaHelp.Ask? = null
    private var lastAskAt = 0L
    private suspend fun phone(): HyokaHelp.Phone = withContext(Dispatchers.IO) {
        val hw = hardware ?: DeviceHardware.detect(app)
        val free = runCatching { com.russoviller.cryogenic.utils.platform.getFreeMemory(app) / (1024f * 1024f * 1024f) }.getOrDefault(0f)
        HyokaHelp.Phone(hw.totalRamGb, free, hw.gpu)
    }

    private fun runHelp(ask: HyokaHelp.Ask) {
        busy = true; streaming = ""
        val turn = ++replies
        job = scope.launch {
            var teller: Teller? = null
            try {
                val answer = HyokaHelp.reply(ask, lang, phone(), tone, LauncherGuide.label)
                lastAsk = ask; lastAskAt = System.currentTimeMillis()
                val voiced = voiceOn && voice.hasVoice()
                if (voiced) { voice.startStream(held = true); voice.enqueue(answer.text); voice.finishStream() }
                teller = Teller(voiced).also { it.finish(answer.text) }
                streaming = null
                post(AiMessage(AiMessage.Role.ASSISTANT, answer.text))
                if (answer.discord && actor != null) { if (voiced) speechOver(answer.text) else delay(1_200); handDiscord("DISCORD.after") }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Throwable) { Logger.warning(TAG, "Help failed", e); lastError = e.message ?: e.javaClass.simpleName }
            finally {
                teller?.close(turn == replies)
                if (turn == replies) { streaming = null; busy = false; touch() }
            }
        }
    }

    // ------------------- "me leva pro Discord" -------------------
    /** ela está com o botão do Discord na mão, esperando o toque */
    private var handing: Job? = null
    /** a pessoa tocou no botão: a tela pergunta se pode sair do Launcher */
    var discordAsk by mutableStateOf(false); private set
    private const val HAND_MS = 60_000L

    private fun runDiscord() {
        busy = true
        job = scope.launch {
            try { if (!handDiscord("DISCORD.go")) discordAsk = true }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Throwable) { Logger.warning(TAG, "Discord button failed", e); discordAsk = true }
            finally { busy = false; touch() }
        }
    }

    /** Abre a mão com o botão DISCORD em cima e volta quando ela terminou de falar; o botão continua lá, esperando. false = sem 3D. */
    private suspend fun handDiscord(line: String): Boolean {
        val stage = kotlinx.coroutines.withTimeoutOrNull(14_000) { while (actor?.standing != true) { if (actor == null) return@withTimeoutOrNull null; delay(120) }; actor } ?: return false
        val offered = kotlinx.coroutines.CompletableDeferred<Unit>(); val touched = kotlinx.coroutines.CompletableDeferred<Unit>()
        stage.onCue = { when (it) { "offer" -> offered.complete(Unit); "touch" -> touched.complete(Unit) } }
        stage.discordLabel()
        if (!stage.offer()) return false
        val text = HyokaHelp.scene(line, lang, LauncherGuide.label)
        if (voiceOn) voice.prepareLine(text)
        handing = scope.launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(HAND_MS) { touched.await() } ?: return@launch
                //o clarão do toque aparece antes da pergunta
                delay(380)
                discordAsk = true
                while (discordAsk) delay(80)
            } finally { stage.finish(); discordAsk = false }
        }
        kotlinx.coroutines.withTimeoutOrNull(8_000) { offered.await() }
        sayLine(text, "")
        return true
    }

    fun discordAnswer(open: Boolean) {
        discordAsk = false
        if (open || busy || !initialized) return
        busy = true
        job = scope.launch { try { sayLine(HyokaHelp.scene("DISCORD.no", lang, LauncherGuide.label), "") } finally { busy = false; touch() } }
    }

    // ------------------- "aplica as setas da Miku" -------------------
    /** O menu dos packs de setas, aberto do lado dela. */
    var packMenu by mutableStateOf<PackMenu?>(null); private set
    /** o menu das versões que ela abriu na sala (instalando o modpack ou abrindo o jogo) */
    var versionMenu by mutableStateOf<VersionMenu?>(null); private set
    /** quando ela perguntou qual pack: um nome solto, logo depois, é a resposta */
    private var packAskedAt = 0L

    private fun runPacks(order: CursorIntent.Order) {
        busy = true
        job = scope.launch {
            fun line(key: String, name: String = "") = HyokaHelp.scene(key, lang, LauncherGuide.label, name)
            suspend fun choose(list: List<CursorPacks.Pack>, key: String) {
                packMenu = PackMenu(list); packAskedAt = System.currentTimeMillis()
                sayLine(line(key))
            }
            try {
                CursorPacks.load(app)
                val all = CursorPacks.packs; val asked = (order as? CursorIntent.Order.Apply)?.name
                when {
                    order is CursorIntent.Order.Reset -> { CursorPacks.reset(); sayLine(line("PACKS.reset")) }
                    all.isEmpty() -> sayLine(line("PACKS.none"))
                    asked == null -> choose(all, "PACKS.pick")
                    else -> {
                        val found = CursorPacks.find(asked)
                        when (found.size) {
                            0 -> sayLine(line("PACKS.missing", CursorIntent.shown(asked)))
                            1 -> putOn(this, found.first(), all, line("PACKS.look"), line("PACKS.done", found.first().name))
                            else -> choose(found, "PACKS.many")
                        }
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) { packMenu = null; throw e }
            catch (e: Throwable) { Logger.warning(TAG, "Cursor pack failed", e); packMenu = null; lastError = e.message ?: e.javaClass.simpleName }
            finally { busy = false; touch() }
        }
    }

    /** Ela abre o menu, arrasta os cartões até achar o pack e toca nele. */
    private suspend fun putOn(scope: CoroutineScope, pack: CursorPacks.Pack, all: List<CursorPacks.Pack>, look: String, done: String) {
        if (voiceOn) { voice.prepareLine(look); voice.prepareLine(done) }
        val menu = PackMenu(all, pack); val begun = kotlinx.coroutines.CompletableDeferred<Unit>()
        val talk = scope.launch { try { sayLine(look, "") { begun.complete(Unit) } } finally { begun.complete(Unit) } }
        begun.await()
        //ela estava ocupada com outro movimento (ou não tem 3D): o menu abre e anda sozinho
        val stage = actor?.takeIf { it.standing }; val hand = MenuHand(stage, menu) { packMenu = it }
        stage?.onCue = hand::cue
        try {
            hand.open { it.openMenu(menu.ways) }
            hand.search(); hand.touch()
            menu.picked = pack.id
            CursorPacks.apply(pack)
            delay(1_000)
        } finally { packMenu = null; stage?.finish() }
        talk.join()
        sayLine(done)
    }

    /** A pessoa tocou num pack do menu. */
    fun packPicked(pack: CursorPacks.Pack) {
        val menu = packMenu ?: return
        if (menu.wanted != null || menu.picked != null || !initialized) return
        menu.picked = pack.id
        scope.launch {
            CursorPacks.apply(pack)
            delay(650)
            if (packMenu === menu) packMenu = null
            packAskedAt = 0L
            if (busy) return@launch
            busy = true
            job = launch { try { sayLine(HyokaHelp.scene("PACKS.picked", lang, LauncherGuide.label)) } finally { busy = false; touch() } }
        }
    }
    fun closePacks() { if (packMenu?.wanted == null) packMenu = null }

    // ------------------- "aperta Jogar pra mim" -------------------
    /** Pedido de abrir o jogo: a tela manda para o Launcher, igual ao botão Jogar. */
    var playOrder by mutableStateOf<Version?>(null); private set
    fun playSent() { playOrder = null }
    /** a cena de abrir o jogo de agora, e a versão que o Launcher está abrindo a pedido dela */
    private var playScene: PlayErrand? = null
    private var playName: String? = null
    private var opening = false
    /** a última versão que ela instalou nesta conversa */
    private var installedHere: String? = null
    /**
     * A versão instalada há pouco e que ainda não foi trocada por outra: é dela que a pessoa fala quando pede só "abre pra mim".
     * Vale a conversa toda, e também para quem saiu da sala e voltou logo depois de instalar.
     */
    private var freshInstall: String? = null
    private suspend fun noticeFreshInstall() {
        if (freshInstall != null || asked.isNotEmpty()) return
        val newest = installedGames().map { it.first }.maxByOrNull { it.time } ?: return
        //a instalação já deixa a versão nova selecionada: se agora é outra, a pessoa trocou depois
        if (newest.name != VersionsManager.currentVersion.value?.getVersionName()) return
        if (System.currentTimeMillis() - newest.time in 0..FRESH_MS && freshInstall == null && asked.isEmpty()) freshInstall = newest.name
    }
    private const val FRESH_MS = 60 * 60_000L
    /** tudo que ela instalou e tudo que a pessoa pediu para abrir nesta conversa, na ordem ("a primeira que eu pedi") */
    private val installs = ArrayList<String>()
    private val asked = ArrayList<Asked>()
    private fun keepAsked() {
        val list = asked.map { if (it.cancelled) it.name + lang.of(" (a pessoa cancelou)", " (the person cancelled)", "（对方取消了）") else it.name }
        scope.launch(memoryLine) { runCatching { memory.set("pediu", list) } }
    }
    /** "instala e já abre pra mim" */
    private var openAfterInstall = false
    private var playTopic: PlayIntent.Topic? = null
    private var playTopicAt = 0L
    private var playTopicMessages = 0
    private fun setPlayTopic(t: PlayIntent.Topic?) {
        playTopic = t; playTopicAt = System.currentTimeMillis(); playTopicMessages = messages.count { it.role == AiMessage.Role.USER }
        if (t?.asked == true) topic = topic?.copy(asked = false, offer = null)
    }
    private fun playTopic(): PlayIntent.Topic? = playTopic?.takeIf {
        System.currentTimeMillis() - playTopicAt < 10 * 60_000L && messages.count { m -> m.role == AiMessage.Role.USER } - playTopicMessages <= 4
    } ?: freshInstall?.let { PlayIntent.Topic(offered = it, quiet = true) }

    private suspend fun installedGames(): List<Pair<InstalledGame, Version>> {
        //com as versões já na lista, não deixa a pessoa esperando uma nova leitura
        kotlinx.coroutines.withTimeoutOrNull(if (VersionsManager.versions.value.isEmpty()) 6_000L else 1_000L) { VersionsManager.waitForRefresh() }
        return withContext(Dispatchers.IO) {
            VersionsManager.versions.value.filter { it.isValid() }.map { v ->
                val info = v.getVersionInfo(); val n = v.getVersionName()
                InstalledGame(n, info?.minecraftVersion, info?.primaryLoader?.loader?.displayName, java.io.File(v.getVersionPath(), "$n.json").lastModified()) to v
            }
        }
    }

    private fun runPlay(play: PlayIntent.Play) {
        val choices = playTopic()?.choices.orEmpty()
        busy = true
        job = scope.launch {
            try { openGame(this, play, choices, lang) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Throwable) {
                Logger.warning(TAG, "Opening the game failed", e)
                lastError = e.message ?: e.javaClass.simpleName
            } finally { busy = false; touch() }
        }
    }

    private suspend fun openGame(scope: CoroutineScope, play: PlayIntent.Play, choices: List<String>, lang: Lang, tone: Tone = this.tone) {
        val games = installedGames(); val list = games.map { it.first }
        val last = installedHere ?: withContext(memoryLine) { runCatching { memory.recall("instalou").lastOrNull() }.getOrNull() } ?: freshInstall
        fun names(l: List<InstalledGame>) = l.take(5).map { it.name }.let { if (it.size < 2) it.joinToString() else it.dropLast(1).joinToString(lang.of(", ", ", ", "、")) + lang.of(" e ", " and ", "和") + it.last() }
        if (list.isEmpty()) {
            setTopic(AssistantIntent.Topic(asked = true, offer = AssistantIntent.InstallZalith(null, false)))
            sayLine(lang.of("Ih, meu bem, você ainda não tem nenhuma versão instalada. Quer que eu instale o Zalith Optimized pra você?", "Oh sweetie, you don't have any version installed yet. Want me to install Zalith Optimized for you?", "哎呀，亲爱的，你还没有安装任何版本呢。要我帮你安装 Zalith Optimized 吗？"))
            return
        }
        when (val found = PlayFinder.choose(list, play, last, VersionsManager.currentVersion.value?.getVersionName(), choices, asked, installs, freshInstall)) {
            is PlayFinder.Pick.Ask -> {
                setPlayTopic(PlayIntent.Topic(offered = found.games.singleOrNull()?.name, asked = true, choices = found.games.take(5).map { it.name }, opening = true))
                sayLine(PlayFinder.askLine(found, names(found.games), lang))
            }
            is PlayFinder.Pick.Many -> {
                setPlayTopic(PlayIntent.Topic(asked = true, choices = found.games.map { it.name }, opening = true))
                sayLine(lang.of("Você tem mais de uma assim: ${names(found.games)}. Qual delas eu abro?", "You have more than one like that: ${names(found.games)}. Which one should I open?", "这样的版本你有好几个：${names(found.games)}。要打开哪一个呢？"))
            }
            is PlayFinder.Pick.None -> {
                setPlayTopic(PlayIntent.Topic(asked = true, choices = list.take(5).map { it.name }, opening = true))
                sayLine(lang.of("Poxa, não achei a ${found.asked} nas suas versões. Você tem ${names(list)}. Qual eu abro?", "Aw, I couldn't find ${found.asked} in your versions. You have ${names(list)}. Which one should I open?", "哎呀，你的版本里没有找到 ${found.asked}。你有${names(list)}。要打开哪一个？"))
            }
            is PlayFinder.Pick.One -> {
                val name = found.game.name; val version = games.first { it.first.name == name }.second
                if (play.tell) {
                    //"qual foi a primeira que eu pedi?"
                    setPlayTopic(PlayIntent.Topic(offered = name, asked = true, opening = true))
                    sayLine(PlayFinder.tellLine(play.recall, name, lang))
                    return
                }
                if (play.again) {
                    setPlayTopic(PlayIntent.Topic(offered = name, asked = true, opening = true))
                    sayLine(lang.of("Mas essa eu já instalei, meu bem! A $name tá prontinha aqui. Quer que eu abra ela pra você?", "But I already installed that one, sweetie! $name is ready right here. Want me to open it for you?", "可是这个我已经装好啦，亲爱的！${name}就在这里等着呢。要我帮你打开吗？"))
                    return
                }
                if (AccountsManager.currentAccountFlow.value == null) {
                    setPlayTopic(PlayIntent.Topic(offered = name, opening = true))
                    sayLine(lang.of("Quase! Pra eu abrir o jogo você precisa entrar numa conta primeiro. Vai em Contas, no menu da esquerda, e depois me chama de novo, tá?", "Almost! I need you to sign in to an account before I open the game. Go to Accounts on the left menu and call me again, okay?",
                        LauncherGuideZh.fill("就差一步啦！要先登录账号我才能打开游戏。去左侧菜单的{accounts}登录，然后再叫我一次，好不好？", LauncherGuide.label)))
                    return
                }
                setPlayTopic(null)
                //cancelou e voltou atrás: ela brinca com isso
                val gaveUpOnIt = asked.filter { it.name == name }.takeLastWhile { it.cancelled }.size
                val mood = when {
                    gaveUpOnIt > 1 -> PlayErrand.Mood.BACK_AGAIN
                    gaveUpOnIt == 1 -> PlayErrand.Mood.BACK
                    asked.lastOrNull()?.cancelled == true -> PlayErrand.Mood.SWITCHED
                    else -> PlayErrand.Mood.FIRST
                }
                asked += Asked(name); keepAsked()
                if (name != freshInstall) freshInstall = null
                //para a IA a cena vira só o que aconteceu: repetindo as falas daqui ela prometia abrir e não abria nada
                var lines = 0
                val menu = VersionMenu(VersionMenu.Kind.MINE, games.map { (g, v) -> VersionMenu.Row(g.name, g.name, listOfNotNull(g.minecraft, g.loader).joinToString(" • "), v) }, games.indexOfFirst { it.first.name == name })
                val scene = PlayErrand(lang, { actor }, { line, started -> sayLine(line, if (lines++ > 0) "" else lang.of("Pronto, abri a versão $name.", "Done, I opened $name.", "好了，我打开了$name。"), started) }, { if (voiceOn) voice.prepareLine(it) }, mood, tone, { !voiceOn || !voice.hasVoice() || voice.isLineDone(it) }, ::voiceStored, { versionMenu = it }) {
                    opening = true
                    playOrder = version
                }
                playScene = scene; playName = name; opening = false
                //depois de abrir, a janela do Launcher ainda pode ser cancelada: a cena só é esquecida na próxima ou ao sair da sala
                try { scene.run(scope, name, menu) } finally { if (!opening && playScene === scene) playScene = null }
            }
        }
    }

    private fun runZalith(order: AssistantIntent.InstallZalith) {
        busy = true
        job = scope.launch {
            try {
                if (order.version == null && !order.latest) {
                    //não disse a versão: mostra as que existem e espera a resposta
                    val games = kotlinx.coroutines.withTimeoutOrNull(4_000) { runCatching { ZalithFinder.games(order.loader) }.getOrNull() }.orEmpty()
                    setTopic(AssistantIntent.Topic(extras = order.extras, loader = order.loader, words = order.words, asked = true))
                    val list = games.take(6).joinToString(", ")
                    val kind = order.loader?.takeIf { it != AssistantIntent.FABRIC }?.let { lang.of(" (a $it)", " (the $it one)", " $it 版") }.orEmpty()
                    sayLine(lang.of("Claro que eu instalo$kind! Mas em qual versão do Minecraft?" + (if (list.isEmpty()) "" else " Tem na $list.") + " Se quiser, é só falar: a mais nova.",
                        "Of course I'll install it$kind! But on which Minecraft version?" + (if (list.isEmpty()) "" else " There's $list.") + " Or just say: the latest.",
                        "当然可以帮你安装$kind！不过要哪个 Minecraft 版本呢？" + (if (list.isEmpty()) "" else "有 $list。") + "也可以直接说：最新的。"))
                    return@launch
                }
                val e = ZalithErrand(lang, tone, { actor }, { line, started -> sayLine(line, onStart = started) }, { if (voiceOn) voice.prepareLine(it) }, { installOrder = it }, { versionMenu = it }, { setTopic(it) }, ::voiceStored, { if (voiceOn) voice.rushLine(it) }).also { errand = it }
                e.run(this, order)
                //"agora instala a 26.3 também": o modpack continua em assunto depois de instalar
                if (zalithTopic() == null) setTopic(AssistantIntent.Topic(installing = true))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                Logger.warning(TAG, "Errand failed", e)
                lastError = e.message ?: e.javaClass.simpleName
            } finally {
                busy = false
                touch()
            }
        }
    }

    /** Escreve no chat, fala e só volta quando a fala termina (sem voz, espera o tempo de ler). */
    private suspend fun sayLine(text: String, note: String? = null, onStart: () -> Unit = {}) {
        val voiced = voiceOn && voice.hasVoice()
        if (voiced && !voice.isLineReady(text)) {
            //a voz desta ainda está sendo feita: o texto espera um pouquinho, para os dois saírem juntos
            voice.rushLine(text)
            streaming = ""
            try { kotlinx.coroutines.withTimeoutOrNull(LINE_WAIT_MS) { while (!voice.canStart(text)) delay(20) } } finally { streaming = null }
        }
        post(AiMessage(AiMessage.Role.ASSISTANT, text, note = note))
        lastActivity = System.currentTimeMillis()
        if (!voiced) { onStart(); delay(700L + weight(text) * 45L); return }
        //a que já estava sendo gerada é aproveitada; ela só abre a boca quando dá para ir até o fim sem parar no meio
        voice.speakLine(text, LINE_LATE_MS)
        var w = 0L
        while (!speaking && voice.active && w < LINE_LATE_MS) { delay(20); w += 20 }
        onStart()
        //a voz não veio: a cena espera o tempo de ler, em vez de atropelar o texto
        if (!speaking && !voice.active) { delay(700L + weight(text) * 45L); lastActivity = System.currentTimeMillis(); return }
        speechOver(text, begun = true)
    }

    private const val LINE_WAIT_MS = 3_000L
    /** ...e uma voz que não veio até aqui não vem mais: a cena continua sem ela */
    private const val LINE_LATE_MS = 9_000L
    /** a voz desta fala sai na hora (já está guardada no aparelho), ou ela está calada mesmo */
    private fun voiceStored(text: String): Boolean = !voiceOn || !::app.isInitialized || HyokaVoice.stored(app, cloudVoiceConfig()?.takeIf { it.usable }, lang, text)

    /** A sala está aberta e em uso: a voz da nuvem fica com a conexão pronta. */
    fun keepVoiceWarm() { if (initialized && voiceOn && System.currentTimeMillis() - lastActivity < 5 * 60_000L) voice.keepWarm() }

    /** O tamanho do texto em letras latinas: um caractere chinês é uma sílaba inteira. */
    private fun weight(text: String): Int = SpeechText.weight(text)

    /** Espera ela terminar de falar [text] (com um limite, para nunca ficar presa). */
    private suspend fun speechOver(text: String, begun: Boolean = false) {
        if (voiceOn && voice.hasVoice()) {
            var w = 0L
            while (!begun && !speaking && voice.active && w < 30_000L) { delay(40); w += 40 }
            val limit = 12_000L + weight(text) * 160L
            w = 0L
            while ((speaking || voice.active) && w < limit) { delay(40); w += 40 }
        }
        lastActivity = System.currentTimeMillis()
    }

    /** A tela avisa como a instalação terminou. */
    fun installFinished(result: String, installed: String?) {
        installOrder = null; versionMenu = null
        val r = when (result) { "done" -> ZalithErrand.Result.DONE; "failed" -> ZalithErrand.Result.FAILED; else -> ZalithErrand.Result.CANCELLED }
        val name = installed?.takeIf { r == ZalithErrand.Result.DONE }
        if (name != null) { installedHere = name; freshInstall = name; installs += name; remember("instalou", name) }
        val e = errand ?: return
        errand = null
        val open = openAfterInstall && name != null; openAfterInstall = false
        job = scope.launch {
            busy = true
            try {
                val line = if (open) "" else e.ending(r)
                val away = actor?.standing == false
                if (!open && r == ZalithErrand.Result.DONE && away) {
                    //avisa que terminou e já vai voltando pro lugar dela enquanto fala
                    sayLine(e.homeLine()) { if (voiceOn) voice.prepareLine(line); scope.launch { delay(550); actor?.finish() } }
                    e.atHome(6_000)
                } else {
                    if (!open && voiceOn) voice.prepareLine(line)
                    actor?.finish()
                    delay(500)
                }
                if (open) {
                    //"instala e já abre pra mim": emenda direto no botão Jogar
                    openGame(this, PlayIntent.Play(name = name), emptyList(), lang, e.tone)
                } else {
                    //daqui pra frente "aperta também", "abre ela" ou "sim" (se ela perguntou) abre a que acabou de instalar
                    if (name != null) setPlayTopic(PlayIntent.Topic(offered = name, asked = '?' in line))
                    //(sem "opening": aqui "a 26.3" sozinha ainda é instalar outra)
                    //o pulinho de comemoração sai junto com a voz
                    sayLine(line) { if (r == ZalithErrand.Result.DONE) actor?.celebrate() }
                }
            } catch (t: kotlinx.coroutines.CancellationException) {
                throw t
            } catch (t: Throwable) {
                Logger.warning(TAG, "After install failed", t)
                lastError = t.message ?: t.javaClass.simpleName
            } finally { busy = false; touch() }
        }
    }

    fun stop() { replies++; handing?.cancel(); packMenu = null; versionMenu = null; providers.forEach { it.cancel() }; job?.cancel(); if (::voice.isInitialized) voice.finishStream(); if (::voice.isInitialized) voice.stop(); speaking = false; busy = false; streaming = null }

    /** O botão de parar do chat. No meio da cena de abrir o jogo é desistir: ela guarda o botão e comenta. */
    fun stopByUser() {
        val scene = playScene.takeIf { busy && !opening }
        if (scene == null) stop() else gaveUp(scene)
    }

    /** A pessoa cancelou a abertura do jogo que ela tinha apertado (na janela do Launcher). */
    fun playCancelled() {
        if (!opening) return
        playScene?.let { gaveUp(it) }
    }

    private fun gaveUp(play: PlayErrand) {
        val name = playName; val before = job
        playScene = null; playName = null; opening = false; playOrder = null
        stop()
        busy = true
        job = scope.launch {
            try {
                val line = play.giveUp()
                if (voiceOn) voice.prepareLine(line)
                //a cena para e ela guarda o botão antes de falar
                before?.join()
                busy = true
                actor?.finish()
                if (name != null) {
                    asked.indexOfLast { it.name == name }.takeIf { it >= 0 }?.let { asked[it] = asked[it].copy(cancelled = true); keepAsked() }
                    //"abre então": continua em assunto, mas um "sim" solto (ela pergunta "desistiu?") não abre
                    setPlayTopic(PlayIntent.Topic(offered = name, opening = true))
                }
                delay(450)
                sayLine(line, if (name == null) null else lang.of("Tudo bem, você cancelou a versão $name.", "That's okay, you cancelled $name.", "没关系，你取消了$name。"))
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Throwable) { Logger.warning(TAG, "Cancel line failed", e) }
            finally { busy = false; touch() }
        }
    }

    fun clearChat() { stop(); playScene = null; opening = false; messages.clear(); topic = null; lastError = null; forget(); getReady() }

    private suspend fun offerDownloadIfPossible() {
        val hw = hardware ?: return
        when {
            mode != AiMode.CLOUD && ollama.state() is ProviderState.NeedsModel -> downloadOffer = DownloadOffer.Ollama(ollama.suggested())
            mode != AiMode.CLOUD && hw.is64Bit -> downloadOffer = DownloadOffer.OnDevice(LocalModels.recommended(hw))
        }
    }

    /** Só roda depois de a pessoa aceitar no diálogo. */
    fun acceptDownload(offer: DownloadOffer) {
        downloadOffer = null
        afterOffer(offer)
        scope.launch {
          downloadLock.lock()
          downloadProgress = 0f
            try {
                when (offer) {
                    is DownloadOffer.OnDevice -> LocalModels.download(app, offer.model) { p -> scope.launch { downloadProgress = p } }
                    is DownloadOffer.Ollama -> ollama.pull(offer.model) { p -> scope.launch { downloadProgress = p } }
                    is DownloadOffer.Voice -> {
                        HyokaVoice.download(app) { p -> scope.launch { downloadProgress = p } }
                        voiceInstalled = HyokaVoice.installed(app)
                        voice.warmUp()
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                Logger.warning(TAG, "Model download failed", e)
                lastError = (e as? AssistantException)?.message ?: lang.of("Falha no download", "Download failed", "下载失败") + ": ${e.message}"
            } finally {
                downloadProgress = null
                downloadLock.unlock()
                refresh()
                //acabou de baixar com a sala aberta: já deixa pronta
                getReady()
            }
        }
    }

    // ------------------- voz -------------------
    /** Trechos da apresentação em que ela aponta o indicador pra pessoa. */
    private val POINT_WORDS = listOf("pra te ajudar", "te ajudar", "todinha sua", "help you", "to help", "all yours", "帮你", "全都是你的")
    /** A tela liga isso ao 3D: aponta daqui a N segundos. */
    @Volatile var onPointAt: ((Float) -> Unit)? = null
    /** Trechos da apresentação em que ela põe as duas mãos no peito. */
    private val HEART_WORDS = listOf("sou sua assistente", "i'm your personal assistant", "是你的私人助手", "就是你的私人助手")
    /** A tela liga isso ao 3D: mãos no peito daqui a N segundos. */
    @Volatile var onHeartAt: ((Float) -> Unit)? = null
    /**
     * As falas da entrada são sorteadas uma visita antes: assim a voz da nuvem já baixa as da próxima ([lookAhead]). A da visita
     * seguinte nunca é igual à de agora.
     */
    private fun <T> next(key: String, list: List<T>, weight: (T) -> Int = { 1 }): T {
        val i = prefs.getInt(key, -1).takeIf { it in list.indices } ?: pick(list, list.indices.toList(), weight).also { prefs.edit().putInt(key, it).apply() }
        return list[i]
    }
    private fun <T> draw(key: String, list: List<T>, weight: (T) -> Int = { 1 }): T {
        val now = next(key, list, weight); val others = list.indices.filter { list[it] !== now }
        if (others.isNotEmpty()) prefs.edit().putInt(key, pick(list, others, weight)).apply()
        return now
    }
    private fun <T> pick(list: List<T>, from: List<Int>, weight: (T) -> Int): Int {
        var r = Random.nextInt(from.sumOf { weight(list[it]) }); return from.first { r -= weight(list[it]); r < 0 }
    }
    private var greetingNow: HyokaLines.Greeting? = null
    private fun greeting(): HyokaLines.Greeting = greetingNow ?: draw("greet_next", HyokaLines.greetings(name, lang)) { it.weight }.also { greetingNow = it }
    /** a animação da apresentação de agora (null = o aceno com as mãos no peito e o dedinho) */
    val helloScene: String? get() = if (initialized) greeting().scene else null
    /** em que segundo da voz cai cada gesto dela, e quanto ela dura (null = vai se apresentar calada, ou a fala ainda não está pronta) */
    fun helloBeats(): Pair<FloatArray, Float>? = if (!initialized || !voiceOn) null else greeting().let { g -> voice.timingOf(g.text)?.let { it.at(g.text, g.marks) to it.total } }
    private var startledText: String? = null
    private fun startledLine(): String = startledText ?: draw("startled_next", HyokaLines.startled(lang)).also { startledText = it }
    /** a animação do susto de agora */
    val startleScene: String get() = if (!initialized) "stand_up" else startledLine().let { line -> HyokaLines.startles(lang).firstOrNull { it.text == line }?.scene ?: "stand_up" }
    private var seenText: String? = null
    private fun seenLine(): String = seenText ?: draw("seen_next", HyokaLines.seen(lang)).also { seenText = it }

    /**
     * As falas da próxima entrada na sala, com a voz da nuvem: baixadas antes (uma vez só, ficam guardadas), para ela nunca acenar
     * esperando a internet. A voz do aparelho não precisa: as falas dela já vêm no app. Chamado ao abrir o Launcher, depois
     * de cada apresentação e ao sair da sala.
     */
    fun lookAhead(context: Context) {
        if (!::app.isInitialized) app = context.applicationContext
        val cfg = cloudVoiceConfig() ?: return
        if (!prefs.getBoolean("voice", true)) return
        val lang = lang
        val texts = listOf(next("startled_next", HyokaLines.startled(lang)), next("seen_next", HyokaLines.seen(lang)), next("greet_next", HyokaLines.greetings(name, lang)) { it.weight }.text, HyokaLines.count(lang)) + touchMemory.upcoming(lang)
        scope.launch { HyokaVoice.fetchAhead(app, cfg, lang, texts + withContext(Dispatchers.IO) { sceneStock(cfg, lang) }) { busy || speaking } }
    }

    /**
     * De cada momento das cenas (sair para buscar, voltar com o botão, "tá pronto?"...) ela guarda algumas falas com a voz da nuvem:
     * quando a pessoa pede, a resposta sai falada na hora, mesmo com a internet ruim.
     */
    private fun sceneStock(cfg: CloudVoiceConfig, lang: Lang): List<String> = (ZalithErrand.groups(lang) + PlayErrand.groups(lang)).flatMap { g ->
        val missing = g.filterNot { HyokaVoice.stored(app, cfg, lang, it) }
        missing.shuffled().take((SCENE_STOCK - (g.size - missing.size)).coerceAtLeast(0))
    }
    private const val SCENE_STOCK = 3

    /** A tela liga isso ao 3D: "look_around", "look_back", "angry" ou "secret". */
    @Volatile var onReaction: ((String) -> Unit)? = null

    fun idleRemark() {
        if (!initialized || !voiceOn || talkingSoon() || handing?.isActive == true || packMenu != null || versionMenu != null) return
        val lines = HyokaLines.remarks(lang)
        val pool = lines.filter { it.text != lastRemark }
        var r = Random.nextInt(pool.sumOf { it.weight })
        val pick = pool.first { r -= it.weight; r < 0 }
        lastRemark = pick.text
        scope.launch {
            //gera o áudio antes: a animação só começa quando a fala inteira está pronta
            if (voice.hasVoice()) {
                voice.prepare(pick.text)
                var w = 0L
                while (!voice.isPrepared(pick.text) && w < 30_000L) { delay(60); w += 60 }
                //demorou demais, ou a pessoa falou com ela enquanto isso
                if (!voice.isPrepared(pick.text) || busy || speaking || listening || !voiceOn) return@launch
            }
            when (pick.anim) {
                //olha pra trás (o plano de fundo), volta pra frente e só então fala
                "look_back" -> { onReaction?.invoke("look_back"); delay(2900) }
                //bravinha: a pose, o símbolo de raiva e a fala saem juntos
                "angry" -> { onReaction?.invoke("angry"); delay(280) }
                //segredo: espia para os dois lados e se inclina antes de cochichar
                "secret" -> { onReaction?.invoke("secret"); delay(960) }
                else -> { onReaction?.invoke("look_around"); delay(900) }
            }
            if (!busy && !speaking && !listening && voiceOn) voice.speakPrepared(pick.text)
        }
    }
    private var lastRemark: String? = null

    /** distraída no sofá, ela leva um sustinho; e, quando vê quem é, pede um instante. Voz que não ficou pronta a tempo não sai. */
    fun startled() { if (initialized && voiceOn && !busy && !listening) voice.speakLine(startledLine(), 120L) }
    fun seen() {
        if (!initialized || !voiceOn || busy || listening) return
        scope.launch {
            //o susto termina antes
            var w = 0L
            while (speaking && w < 450L) { delay(30); w += 30 }
            if (!busy && !listening) voice.speakLine(seenLine(), 250L)
        }
    }
    /** As duas falas do susto já estão prontas (ou ela vai ficar calada)? */
    fun introReady(): Boolean = !initialized || !voiceOn || !voice.hasVoice() || (voice.isLineReady(startledLine()) && voice.isLineReady(seenLine()))

    /** Ela está falando, ou tem uma fala já marcada para sair (a voz entra um segundo depois do texto): uma reação cortaria ela. */
    private fun talkingSoon() = busy || speaking || voice.active || listening

    /** o microfone do chat está aberto: ela fica quieta, para não se ouvir */
    var listening by mutableStateOf(false); private set
    fun listen(on: Boolean) {
        if (on && initialized && !busy) { lastError = null; voice.finishStream(); voice.stop(); speaking = false }
        listening = on; touch()
    }

    /** contando nos dedos quando está à toa */
    private fun countLine() = HyokaLines.count(lang)

    fun counted() {
        if (!initialized || !voiceOn || talkingSoon()) return
        if (voice.isLineReady(countLine())) voice.speakLine(countLine()) else prepareCount()
    }
    private fun prepareCount() { val b = com.russoviller.cryogenic.ui.screens.content.companion.BeatWarp.BEATS; voice.prepareCount(countLine(), floatArrayOf(b[1] - b[0], b[2] - b[0])) }

    /** Quando a voz fala cada número (null = ela vai contar calada, ou a fala ainda não está pronta). */
    fun countBeats(): FloatArray? = if (!initialized || !voiceOn || talkingSoon()) null else voice.countAt(countLine())

    private val touchMemory = TouchMemory()
    private var touchNow: HyokaLines.Touch? = null
    /** Tocaram nela em [spot]: a animação desta vez. A fala dela sai depois, no gesto certo ([touchSaid]). */
    internal fun touchScene(spot: HyokaLines.Spot): String { touch(); return touchMemory.next(spot, lang, System.currentTimeMillis()).also { touchNow = it }.scene }
    fun touchSaid() {
        val line = touchNow ?: return
        touchNow = null
        if (!initialized || !voiceOn || talkingSoon()) return
        //áudio já gerado antes: sai na hora do gesto, sem travar
        voice.speakLine(line.text, REACTION_MS)
        prepareTouches()
    }
    /** as reações que podem vir a seguir já ficam com a voz pronta */
    private fun prepareTouches() { for (l in touchMemory.upcoming(lang)) voice.prepareLine(l) }
    /** uma reação que chega depois disto já perdeu a hora: fica para a próxima (o áudio continua sendo guardado) */
    private const val REACTION_MS = 500L
    /**
     * Manda para a voz a resposta que está chegando, uma frase inteira de cada vez. Antes o primeiro pedaço saía por tempo, no
     * meio da frase: ela falava uma palavra e ficava muda esperando o resto.
     */
    private class VoiceFeeder {
        private var sent = 0
        private var pieces = 0
        private var done = false
        private var from = 0L

        fun feed(text: String, final: Boolean) {
            if (done) return
            val now = System.currentTimeMillis()
            if (from == 0L && text.isNotEmpty()) from = now
            while (text.length > sent) {
                val pending = text.substring(sent)
                val cut = if (final) pending.length else SpeechText.cut(pending, pieces, voice.slow)
                if (cut <= 0) break
                voice.enqueue(pending.substring(0, cut)); sent += cut; pieces++
            }
            if (now - from > 200) voice.writing(SpeechText.weight(text) * 1000f / (now - from), SpeechText.weight(text.drop(sent)))
            if (final) { done = true; voice.finishStream() }
        }
    }

    /** Gera o áudio da apresentação enquanto ela ainda está sentada: na hora do aceno a voz sai na hora. */
    fun prepareGreeting() {
        inRoom = true
        noticeLanguage()
        //a IA começa a abrir já na entrada, cedendo a vez para a sala: quem chega perguntando não espera ela carregar
        if (initialized) scope.launch { delay(2_500); getReady(withVoice = false) }
        if (initialized) scope.launch { runCatching { CursorPacks.load(app) } }
        if (initialized) scope.launch { runCatching { noticeFreshInstall() } }
        if (!initialized || !voiceOn) return
        //na ordem em que ela vai falar
        voice.prepareLine(startledLine()); voice.prepareLine(seenLine())
        voice.prepare(greeting().text)
        prepareTouches()
        prepareCount()
    }

    /** O aceno da apresentação: espera a voz, sai agora, ou nem acontece (a pessoa já começou a conversar). */
    enum class Hello { WAIT, NOW, SKIP }
    fun hello(): Hello = when {
        !initialized -> Hello.NOW
        busy || listening || messages.isNotEmpty() -> Hello.SKIP
        !voiceOn || !voice.hasVoice() || voice.isPrepared(greeting().text) -> Hello.NOW
        else -> Hello.WAIT
    }
    /** Ela ficou sem se apresentar (a voz demorou demais ou a pessoa falou antes): a sala segue como se tivesse acenado. */
    fun helloMissed() { if (lastActivity == 0L) lastActivity = System.currentTimeMillis(); getReady() }

    /** A pessoa começou a escrever: se a IA ainda não está pronta, já vai ficando. */
    fun typing(text: String) {
        touch()
        //pergunta de jogo: a wiki já vai sendo consultada quando ela para de digitar
        looking?.cancel()
        if (initialized && !busy && AssistantKnowledge.wantsWiki(text)) looking = scope.launch {
            delay(450)
            if (LauncherGuide.context(text, lang, brief = true) == null) AssistantKnowledge.lookUp(text, lang, brief = activeProvider == onDevice.id)
        }
        if (text.isBlank() || System.currentTimeMillis() - typedAt < 20_000L) return
        typedAt = System.currentTimeMillis()
        getReady()
    }
    private var typedAt = 0L
    private var looking: Job? = null

    /** Ela se apresenta (só com a voz) quando levanta a mão, uma vez por visita à sala; a fala não entra no chat. */
    /** Última vez que a pessoa fez algo na sala (ms); 0 = ela ainda não se apresentou. */
    @Volatile var lastActivity = 0L
    fun touch() { if (lastActivity != 0L) lastActivity = System.currentTimeMillis() }

    fun greet() {
        lastActivity = System.currentTimeMillis()
        val hello = greeting().text; val own = greeting().scene != null
        scope.launch {
            //enquanto ela se apresenta a IA vai ficando pronta; as falas da próxima visita vêm depois de tudo
            delay(400)
            getReady()
            delay(6_000)
            lookAhead(app)
        }
        if (voiceOn && !listening) voice.speakPrepared(hello) { timing ->
            //as outras têm uma animação só delas, que já sabe a hora de cada gesto
            if (own) return@speakPrepared
            val total = timing.total
            val lower = hello.lowercase()
            //"...sou sua assistente pessoal": as duas mãos vão pro peito, logo depois da pausa da vírgula
            val heart = HEART_WORDS.map { lower.indexOf(it) }.filter { it >= 0 }.minOrNull()
            if (heart != null && total > 0f) {
                onHeartAt?.invoke((timing.afterPause(total * heart / hello.length) - 0.35f).coerceAtLeast(0f))
            }
            //"...pra te ajudar" / "...todinha sua": fecha a mão e aponta pra pessoa bem nessa hora
            val at = POINT_WORDS.map { lower.indexOf(it) }.filter { it >= 0 }.minOrNull()
            if (at != null && total > 0f) {
                val delaySec = (total * at / hello.length.coerceAtLeast(1) - 0.55f).coerceAtLeast(0f)
                onPointAt?.invoke(delaySec)
            }
        }
    }

    /**
     * Ao entrar na sala (depois do fade): 1º a IA local recomendada, depois a voz natural dela,
     * depois o aviso da voz personalizada (Fish Audio com a chave da própria pessoa).
     */
    fun onRoomEntered() {
        if (setupTipsShown || !initialized) return
        setupTipsShown = true
        scope.launch { showSetupTips() }
    }

    private suspend fun showSetupTips() {
        if (downloadOffer != null || downloadProgress != null) return
        val hw = hardware ?: withContext(Dispatchers.IO) { DeviceHardware.detect(app) }.also { hardware = it }
        val cloudAi = mode == AiMode.CLOUD && cloudKey.isNotBlank()
        val needsModel = hw.is64Bit && !cloudAi && LocalModels.installed(app).isEmpty()
        val noCloudVoice = cloudVoiceConfig() == null
        chainVoiceOffer = noCloudVoice && !HyokaVoice.installed(app)
        voiceTipAfterOffer = noCloudVoice
        when {
            needsModel -> downloadOffer = DownloadOffer.OnDevice(LocalModels.recommended(hw), intro = true)
            else -> nextSetupStep(fromModel = true)
        }
    }

    /** Próximo aviso da sequência de boas-vindas. */
    private fun nextSetupStep(fromModel: Boolean) {
        if (fromModel && chainVoiceOffer) { chainVoiceOffer = false; chainVoice = true; downloadOffer = DownloadOffer.Voice; return }
        if (voiceTipAfterOffer) { voiceTipAfterOffer = false; voiceTip = true }
    }

    /** A pessoa fechou o aviso de download (cancelou). */
    fun dismissOffer() {
        val offer = downloadOffer ?: return
        downloadOffer = null
        afterOffer(offer)
    }

    private fun afterOffer(offer: DownloadOffer) {
        when {
            offer is DownloadOffer.OnDevice && offer.intro -> nextSetupStep(fromModel = true)
            offer is DownloadOffer.Voice && chainVoice -> { chainVoice = false; nextSetupStep(fromModel = false) }
        }
    }

    /** Boca da voz que está tocando: abertura (0..1) e formato (-1 "u/o" .. 1 "i/e"). */
    fun voiceMouth(out: FloatArray) { if (initialized) voice.mouth(out) else out.fill(0f) }
    /** Segundos de fala que ainda faltam: ela só começa um gesto novo se der tempo de terminar. */
    fun speechLeft(): Float = if (initialized) voice.speechLeft() else 0f

    fun deleteVoice() { voice.release(); HyokaVoice.delete(app); voiceInstalled = false }

    private fun speak(text: String) {
        if (!voiceOn) return
        voice.speak(text)
    }

    /** Ao sair da tela: para tudo e libera o modelo carregado (a conversa continua guardada). */
    fun onScreenClosed() {
        com.russoviller.cryogenic.assistant.voice.HyokaEar.stop(); listening = false
        stop()
        //próxima visita: outra apresentação
        greetingNow = null; startledText = null; seenText = null; typedAt = 0L
        inRoom = false; preparing?.cancel(); preparing = null
        topic = null; installOrder = null; errand = null; actor = null; playOrder = null
        playScene = null; playName = null; opening = false
        lastAsk = null; packAskedAt = 0L; discordAsk = false
        lastActivity = 0L
        //sair da sala zera a conversa: na próxima visita o chat começa limpo
        messages.clear()
        forget()
        scope.launch { runCatching { onDevice.releaseSafely() } }
        voice.release()
        //a voz pode ter mudado nesta visita: as falas da próxima entrada
        lookAhead(app)
    }
}
