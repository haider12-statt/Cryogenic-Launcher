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

package com.russoviller.cryogenic.live

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.russoviller.cryogenic.streamer.StreamExtrasStore
import com.russoviller.cryogenic.streamer.StreamOverlayStore

/** Estado da transmissão. */
enum class LiveStatus { IDLE, CONNECTING, LIVE, RECONNECTING, ERROR }

/** Mensagens entre os processos (launcher / jogo) e o [LiveService]. */
internal object LiveProtocol {
    // cliente -> serviço
    const val MSG_REGISTER = 1
    const val MSG_UNREGISTER = 2
    const val MSG_SET_MIC = 3
    const val MSG_SET_MIC_VOLUME = 4
    const val MSG_SET_INTERNAL_VOLUME = 5
    /** arg1 = 1 com a tela bloqueada; arg2 = tela de bloqueio escolhida + 1, ou 0 (o serviço decide) */
    const val MSG_SET_PRIVACY = 6
    const val MSG_STOP = 7
    const val MSG_FOREGROUND = 8
    const val MSG_CONFIG_CHANGED = 9
    const val MSG_RELOAD_CHAT = 10
    /** microfone do Voice Chat do jogo (PCM 16 bits mono) */
    const val MSG_VOICE_PCM = 11
    /** prévia da live numa tela de outro processo (painel da live dentro do jogo) */
    const val MSG_PREVIEW = 12
    /** os overlays mudaram (arg1 = página para abrir de novo + 1, ou 0; arg2 = 1 enquanto a pessoa põe eles no lugar) */
    const val MSG_OVERLAYS = 13

    // serviço -> cliente
    const val MSG_STATE = 100
    const val MSG_CHAT = 101
    const val MSG_CHAT_CLEAR = 102

    const val KEY_STATUS = "status"
    const val KEY_ERROR = "error"
    const val KEY_MIC = "mic"
    const val KEY_MIC_VOLUME = "micVolume"
    const val KEY_INTERNAL_VOLUME = "internalVolume"
    const val KEY_PRIVACY = "privacy"
    /** a tela de bloqueio da vez (nome do [LiveLock]) */
    const val KEY_LOCK = "lock"
    const val KEY_BITRATE = "bitrate"
    const val KEY_STARTED_AT = "startedAt"
    const val KEY_CHAT_STATE = "chatState"
    const val KEY_CHAT_DETAIL = "chatDetail"
    const val KEY_PCM = "pcm"
    const val KEY_RATE = "rate"
    const val KEY_VOICE_SHARED = "voiceShared"
    const val KEY_MIC_NOTE = "micNote"
    /** Messenger da voz (thread de áudio do serviço) */
    const val KEY_VOICE_BINDER = "voiceBinder"
    const val KEY_HAS_MIC = "hasMic"
    const val KEY_VIEWERS = "viewers"
    const val KEY_IDS = "ids"
    const val KEY_USERS = "users"
    const val KEY_TEXTS = "texts"
    const val KEY_CLIENT = "client"
    const val KEY_SURFACE = "surface"
    const val KEY_WIDTH = "width"
    const val KEY_HEIGHT = "height"
    const val KEY_TALL = "tall"
    const val KEY_OVERLAYS_BROKEN = "overlaysBroken"
}

/**
 * Lado cliente da live (um por processo: launcher e jogo).
 * Liga-se ao [LiveService] sem criá-lo: quando a live começa, a conexão acontece sozinha.
 * O estado fica em Compose state para a UI.
 */
object LiveClient {
    var status by mutableStateOf(LiveStatus.IDLE)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var micOn by mutableStateOf(true)
        private set
    var hasMic by mutableStateOf(false)
        private set
    var micVolume by mutableStateOf(100)
        private set
    var internalVolume by mutableStateOf(100)
        private set
    var privacy by mutableStateOf(false)
        private set
    /** a tela que aparece ao bloquear agora */
    var lock by mutableStateOf(LiveLock.START)
        private set
    var bitrateKbps by mutableLongStateOf(0L)
        private set
    var startedAt by mutableLongStateOf(0L)
        private set
    /** estado do leitor de chat (texto curto para a UI) */
    var chatState by mutableStateOf("")
        private set
    /** linha de diagnóstico do leitor do chat */
    var chatDetail by mutableStateOf("")
        private set
    /** espectadores como a página da live mostra (vazio = desconhecido) */
    var viewers by mutableStateOf("")
        private set
    val chat = mutableStateListOf<LiveChatMessage>()

    val active: Boolean get() = status == LiveStatus.CONNECTING || status == LiveStatus.LIVE || status == LiveStatus.RECONNECTING

    private const val MAX_CHAT = 150
    private val clientId = "${android.os.Process.myPid()}"
    private var service: Messenger? = null
    private var bound = false
    private var appContext: Context? = null
    private var foreground = false

    private val incoming = Messenger(object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            when (msg.what) {
                LiveProtocol.MSG_STATE -> applyState(msg.data)
                LiveProtocol.MSG_CHAT -> {
                    val data = msg.data
                    val ids = data.getLongArray(LiveProtocol.KEY_IDS) ?: return
                    val users = data.getStringArray(LiveProtocol.KEY_USERS) ?: return
                    val texts = data.getStringArray(LiveProtocol.KEY_TEXTS) ?: return
                    val known = chat.lastOrNull()?.id ?: -1L
                    for (i in ids.indices) {
                        if (ids[i] > known) chat.add(LiveChatMessage(ids[i], users[i], texts[i]))
                    }
                    while (chat.size > MAX_CHAT) chat.removeAt(0)
                }
                LiveProtocol.MSG_CHAT_CLEAR -> chat.clear()
                else -> super.handleMessage(msg)
            }
        }
    })

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null) return
            service = Messenger(binder)
            send(LiveProtocol.MSG_REGISTER)
            send(LiveProtocol.MSG_FOREGROUND, if (foreground) 1 else 0, if (gameProcess) 1 else 0)
            // prévia aberta antes da ligação (ou de um serviço novo): manda de novo
            LivePreview.resendRemote()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            serviceGone()
        }

        /**
         * O serviço da live terminou (fim da live ou erro): o Android marca esta ligação como morta e
         * ela nunca mais recebe o serviço novo. Sem refazer a ligação, a próxima live começava mas o
         * painel (launcher e jogo) continuava em "Iniciar live" sem receber nenhum estado.
         */
        override fun onBindingDied(name: ComponentName?) {
            rebind()
        }

        override fun onNullBinding(name: ComponentName?) {
            rebind()
        }
    }

    /** Serviço sumiu: volta ao estado parado, mas mantém o último erro para o usuário ver. */
    private fun serviceGone() {
        val keepError = status == LiveStatus.ERROR
        val lastError = error
        applyState(Bundle())
        voiceService = null
        voiceTeeWanted = false
        if (keepError) {
            status = LiveStatus.ERROR
            error = lastError
        }
    }

    /** Desfaz a ligação morta e liga de novo (sem criar o serviço: conecta na próxima live). */
    private fun rebind() {
        val app = appContext ?: return
        service = null
        serviceGone()
        if (bound) runCatching { app.unbindService(connection) }
        bound = false
        connect(app)
    }

    private fun applyState(b: Bundle) {
        val wasActive = active
        status = runCatching { LiveStatus.valueOf(b.getString(LiveProtocol.KEY_STATUS) ?: "IDLE") }.getOrDefault(LiveStatus.IDLE)
        //acabou: daqui em diante o formato vem do que está guardado, e o outro processo pode ter mudado ele
        if (wasActive && !active) appContext?.let(LiveConfigStore::reload)
        error = b.getString(LiveProtocol.KEY_ERROR)
        micOn = b.getBoolean(LiveProtocol.KEY_MIC, micOn)
        hasMic = b.getBoolean(LiveProtocol.KEY_HAS_MIC, false)
        micVolume = b.getInt(LiveProtocol.KEY_MIC_VOLUME, micVolume)
        internalVolume = b.getInt(LiveProtocol.KEY_INTERNAL_VOLUME, internalVolume)
        privacy = b.getBoolean(LiveProtocol.KEY_PRIVACY, privacy)
        lock = runCatching { LiveLock.valueOf(b.getString(LiveProtocol.KEY_LOCK) ?: "") }.getOrDefault(LiveLock.START)
        bitrateKbps = b.getLong(LiveProtocol.KEY_BITRATE, 0L)
        startedAt = b.getLong(LiveProtocol.KEY_STARTED_AT, 0L)
        chatState = b.getString(LiveProtocol.KEY_CHAT_STATE) ?: ""
        chatDetail = b.getString(LiveProtocol.KEY_CHAT_DETAIL) ?: ""
        viewers = b.getString(LiveProtocol.KEY_VIEWERS) ?: ""
        voiceShared = b.getBoolean(LiveProtocol.KEY_VOICE_SHARED, false)
        voiceService = b.getBinder(LiveProtocol.KEY_VOICE_BINDER)?.let { Messenger(it) }
        micNote = b.getString(LiveProtocol.KEY_MIC_NOTE) ?: ""
        tall = b.getBoolean(LiveProtocol.KEY_TALL, false)
        overlaysBroken = b.getBoolean(LiveProtocol.KEY_OVERLAYS_BROKEN, false)
        voiceTeeWanted = active && micOn && hasMic
    }

    /** Só para testes/prévias de UI. */
    @androidx.annotation.VisibleForTesting
    internal fun applyTestState(status: LiveStatus, startedAt: Long, privacy: Boolean, micOn: Boolean, messages: List<LiveChatMessage>, tall: Boolean = false, overlaysBroken: Boolean = false, lock: LiveLock = LiveLock.START) {
        this.tall = tall
        this.overlaysBroken = overlaysBroken
        this.status = status
        this.startedAt = startedAt
        this.privacy = privacy
        this.lock = lock
        this.micOn = micOn
        this.hasMic = true
        chat.clear()
        chat.addAll(messages)
    }

    /** Conecta ao serviço (idempotente). Chame em onCreate da Activity. */
    fun connect(context: Context) {
        if (bound) return
        val app = context.applicationContext
        appContext = app
        bound = runCatching {
            // sem BIND_AUTO_CREATE: só conecta quando a live estiver rodando
            app.bindService(Intent(app, LiveService::class.java), connection, 0)
        }.getOrDefault(false)
    }

    /** Liga de novo depois que a live foi iniciada: refaz a ligação se ela não estiver conectada. */
    fun reconnect(context: Context) {
        if (appContext == null) appContext = context.applicationContext
        if (!bound) connect(context) else if (service == null) rebind()
    }

    /** Avisa se alguma tela do app está visível (o botão flutuante só aparece fora do app). */
    fun setForeground(value: Boolean) {
        foreground = value
        //voltou para esta tela: o outro processo pode ter mudado os overlays
        if (value) { appContext?.let(LiveConfigStore::reload); StreamOverlayStore.refresh(); StreamExtrasStore.refresh() }
        send(LiveProtocol.MSG_FOREGROUND, if (value) 1 else 0, if (gameProcess) 1 else 0)
    }

    fun setMic(on: Boolean) {
        micOn = on
        send(LiveProtocol.MSG_SET_MIC, if (on) 1 else 0)
    }

    fun changeMicVolume(value: Int) {
        micVolume = value
        send(LiveProtocol.MSG_SET_MIC_VOLUME, value)
    }

    fun changeInternalVolume(value: Int) {
        internalVolume = value
        send(LiveProtocol.MSG_SET_INTERNAL_VOLUME, value)
    }

    /** Bloqueia ou abre a tela para quem assiste; [screen] escolhe a tela de bloqueio (null = a da vez). */
    fun changePrivacy(on: Boolean, screen: LiveLock? = null) {
        privacy = on
        lock = LiveLock.next(lock, on, screen)
        send(LiveProtocol.MSG_SET_PRIVACY, if (on) 1 else 0, if (screen == null) 0 else screen.ordinal + 1)
    }

    fun configChanged() = send(LiveProtocol.MSG_CONFIG_CHANGED)

    /** Prévia num processo que não é o do serviço (jogo): a superfície vai para o [LiveService]. */
    internal fun sendPreview(surface: android.view.Surface?, width: Int, height: Int) {
        val target = service ?: return
        try {
            target.send(Message.obtain(null, LiveProtocol.MSG_PREVIEW).apply {
                replyTo = incoming
                data = Bundle().apply {
                    putString(LiveProtocol.KEY_CLIENT, clientId)
                    if (surface != null && surface.isValid) putParcelable(LiveProtocol.KEY_SURFACE, surface)
                    putInt(LiveProtocol.KEY_WIDTH, width)
                    putInt(LiveProtocol.KEY_HEIGHT, height)
                }
            })
        } catch (e: RemoteException) {
            service = null
        } catch (e: RuntimeException) {
        }
    }

    // ---------------------------------------------------------------- overlays

    /** Os overlays, a posição deles ou o volume mudaram: o serviço lê de novo. [reload] = página para abrir de novo. */
    fun overlaysChanged(reload: Int = -1) { send(LiveProtocol.MSG_OVERLAYS, reload + 1, if (com.russoviller.cryogenic.streamer.StreamOverlayStore.editing) 1 else 0) }

    /** A live de agora é em pé (9:16)? */
    var tall by mutableStateOf(false)
        private set
    /** o aparelho não aceitou desenhar os overlays no vídeo */
    var overlaysBroken by mutableStateOf(false)
        private set

    /** Este processo é o do jogo? */
    val gameProcess: Boolean by lazy {
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 28) android.app.Application.getProcessName()
            else java.io.File("/proc/self/cmdline").readText().trimEnd('\u0000')
        }.getOrNull().orEmpty().contains(":game")
    }

    /** Reabre a página do chat (depois de entrar na conta / resolver a verificação). */
    fun reloadChat() = send(LiveProtocol.MSG_RELOAD_CHAT)

    fun stop(context: Context) {
        if (!send(LiveProtocol.MSG_STOP)) {
            runCatching { context.startService(Intent(context, LiveService::class.java).setAction(LiveService.ACTION_STOP)) }
        }
    }

    /**
     * Lido pelo jogo (Voice Chat): a live quer o microfone dele? Só com a live ligada e o microfone
     * dela ativo. Pode ser lido de qualquer thread.
     */
    @Volatile
    var voiceTeeWanted: Boolean = false
        private set

    /** A live está usando a voz do Voice Chat agora (mostrado no painel). */
    var voiceShared by mutableStateOf(false)
        private set

    /** Situação do microfone escolhido (fone encontrado ou não). */
    var micNote by mutableStateOf("")
        private set

    /** Microfone do Voice Chat -> live (qualquer thread; chamado pelo jogo ~50x por segundo). */
    fun sendVoice(pcm: ByteArray, sampleRate: Int) {
        if (!voiceTeeWanted || pcm.isEmpty() || sampleRate !in 8000..192000) return
        val target = voiceService ?: service ?: return
        try {
            target.send(Message.obtain(null, LiveProtocol.MSG_VOICE_PCM, sampleRate, 0).apply {
                data = Bundle().apply { putByteArray(LiveProtocol.KEY_PCM, pcm) }
            })
        } catch (e: RemoteException) {
            voiceService = null
        } catch (e: RuntimeException) {
        }
    }

    @Volatile
    private var voiceService: Messenger? = null

    private fun send(what: Int, arg1: Int = 0, arg2: Int = 0): Boolean {
        val target = service ?: return false
        return try {
            target.send(Message.obtain(null, what, arg1, arg2).apply {
                replyTo = incoming
                data = Bundle().apply { putString(LiveProtocol.KEY_CLIENT, clientId) }
            })
            true
        } catch (e: RemoteException) {
            service = null
            false
        } catch (e: RuntimeException) {
            false
        }
    }
}
