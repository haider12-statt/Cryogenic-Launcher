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

import android.content.Context
import com.russoviller.cryogenic.R
import org.json.JSONObject
import java.io.File

/** Orientação do vídeo enviado para a live. */
enum class LiveOrientation { LANDSCAPE, PORTRAIT }

/** Canto da tela onde o chat aparece dentro do jogo. */
enum class LiveChatCorner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

/** O que quem assiste vê com a tela bloqueada: a tela do começo da live ou a de quando ela está pausada. */
enum class LiveLock(val title: Int, private val locked: Int, private val open: Int) {
    START(R.string.cryo_live_lock_start, R.string.cryo_live_lock_start_on, R.string.cryo_live_lock_start_off),
    PAUSE(R.string.cryo_live_lock_pause, R.string.cryo_live_lock_pause_on, R.string.cryo_live_lock_pause_off);

    /** O texto do botão de bloquear. */
    fun button(on: Boolean): Int = if (on) locked else open

    companion object {
        /**
         * A tela da vez depois de bloquear ou abrir a tela. Abrir a tela é o começo da live para quem assiste: daí em diante todo
         * bloqueio é uma pausa. [chosen] = a pessoa escolheu uma delas.
         */
        fun next(now: LiveLock, locked: Boolean, chosen: LiveLock?): LiveLock = chosen ?: if (locked) now else PAUSE
    }
}

/** Microfone da live. AUTO = o do sistema + a voz do Voice Chat quando ele estiver ligado. */
enum class LiveMicDevice { AUTO, PHONE, BLUETOOTH, WIRED }

/**
 * Configuração da live do TikTok (Painel da Live).
 * Fica num JSON privado do app (files/live/tiktok.json): o launcher e o processo do jogo leem o mesmo arquivo.
 * A chave da live nunca sai desse arquivo privado.
 */
data class LiveConfig(
    /** "URL do servidor" do TikTok LIVE Producer (rtmp://…) */
    val serverUrl: String = "",
    /** "Chave da transmissão" */
    val streamKey: String = "",
    /** altura do vídeo: 480, 540 ou 720 */
    val resolution: Int = 720,
    /** 30 ou 60 */
    val fps: Int = 60,
    /** kbps; 0 = automático pela qualidade */
    val bitrateKbps: Int = 0,
    val orientation: LiveOrientation = LiveOrientation.LANDSCAPE,
    val micEnabled: Boolean = true,
    /** 0..100 */
    val micVolume: Int = 100,
    /** 0..100 */
    val internalVolume: Int = 100,
    /** tela bloqueada para quem assiste */
    val privacyEnabled: Boolean = false,
    /** a tela de bloqueio escolhida para começar a próxima live (durante a live quem manda é o serviço) */
    val lock: LiveLock = LiveLock.START,
    /** imagem ou GIF da tela inicial e da tela pausada (vazio = tela preta) */
    val startImage: String = "",
    val pauseImage: String = "",
    /** @usuário do TikTok para ler o chat da live */
    val tiktokUser: String = "",
    val chatInGame: Boolean = true,
    /** 70..160 (% do tamanho do texto) */
    val chatSize: Int = 100,
    /** 10..100 */
    val chatOpacity: Int = 80,
    /** 20..60 (% da largura da tela) */
    val chatWidth: Int = 34,
    val chatCorner: LiveChatCorner = LiveChatCorner.TOP_LEFT,
    /** botão flutuante com chat e controles quando o app sai da tela */
    val floatingBubble: Boolean = true,
    val micDevice: LiveMicDevice = LiveMicDevice.AUTO,
    /** chave (opcional) do Euler Stream para o chat: mais conexões por dia que o grátis */
    val chatApiKey: String = "",
    /** cor do botão/menu flutuante e do chat na tela: índice de [MENU_THEMES] */
    val menuTheme: Int = 0
) {
    /** Endereço completo para o RTMP: servidor + chave. */
    fun fullUrl(): String {
        val server = serverUrl.trim().trimEnd('/')
        val key = streamKey.trim().trimStart('/')
        return if (key.isEmpty()) server else "$server/$key"
    }

    val isReady: Boolean
        get() = serverUrl.trim().let { it.startsWith("rtmp://", true) || it.startsWith("rtmps://", true) } &&
            streamKey.isNotBlank()

    fun lockImage(screen: LiveLock): String = if (screen == LiveLock.START) startImage else pauseImage

    fun withLockImage(screen: LiveLock, path: String): LiveConfig =
        if (screen == LiveLock.START) copy(startImage = path) else copy(pauseImage = path)

    /** Tamanho do vídeo (largura x altura) com dimensões pares. */
    fun videoSize(): Pair<Int, Int> {
        val h = resolution.coerceIn(360, 720)
        val w = ((h * 16 / 9) + 1) and 1.inv()
        return if (orientation == LiveOrientation.LANDSCAPE) w to h else h to w
    }

    /** kbps efetivo (automático: valores recomendados para live de jogo). */
    fun effectiveBitrateKbps(): Int {
        if (bitrateKbps > 0) return bitrateKbps.coerceIn(500, 8000)
        val base = when {
            resolution >= 720 -> 3500
            resolution >= 540 -> 2500
            else -> 1500
        }
        return if (fps >= 60) base * 3 / 2 else base
    }

    fun toJson(): JSONObject = JSONObject()
        .put("serverUrl", serverUrl)
        .put("streamKey", streamKey)
        .put("resolution", resolution)
        .put("fps", fps)
        .put("bitrateKbps", bitrateKbps)
        .put("orientation", orientation.name)
        .put("micEnabled", micEnabled)
        .put("micVolume", micVolume)
        .put("internalVolume", internalVolume)
        .put("privacyEnabled", privacyEnabled)
        .put("lock", lock.name)
        .put("privacyImagePath", startImage)
        .put("pauseImage", pauseImage)
        .put("tiktokUser", tiktokUser)
        .put("chatInGame", chatInGame)
        .put("chatSize", chatSize)
        .put("chatOpacity", chatOpacity)
        .put("chatWidth", chatWidth)
        .put("chatCorner", chatCorner.name)
        .put("floatingBubble", floatingBubble)
        .put("micDevice", micDevice.name)
        .put("chatApiKey", chatApiKey)
        .put("menuTheme", menuTheme)

    companion object {
        val RESOLUTIONS = listOf(480, 540, 720)
        val FRAME_RATES = listOf(30, 60)

        /** A tela de bloqueio é um vídeo (o arquivo guardado tem sempre este final). */
        fun isVideo(path: String): Boolean = path.endsWith(".mp4", ignoreCase = true)

        /** Cores do menu flutuante e do chat: fundo e destaque (nomes, bordas, barras). */
        val MENU_THEMES = listOf(
            LiveMenuTheme(0xFF101820.toInt(), 0xFF69D2E7.toInt()),
            LiveMenuTheme(0xFF121212.toInt(), 0xFFFE2C55.toInt()),
            LiveMenuTheme(0xFF0B2236.toInt(), 0xFF8FD8FF.toInt()),
            LiveMenuTheme(0xFF1B1030.toInt(), 0xFFB9A2FF.toInt()),
            LiveMenuTheme(0xFF0C2219.toInt(), 0xFF7CF5A8.toInt()),
            LiveMenuTheme(0xFF26160A.toInt(), 0xFFFFB36B.toInt()),
            LiveMenuTheme(0xFF2A0F22.toInt(), 0xFFFF8FC7.toInt()),
            LiveMenuTheme(0xFF000000.toInt(), 0xFFFFFFFF.toInt())
        )

        fun menuTheme(index: Int): LiveMenuTheme = MENU_THEMES.getOrElse(index) { MENU_THEMES[0] }

        fun fromJson(o: JSONObject): LiveConfig {
            val d = LiveConfig()
            return LiveConfig(
                serverUrl = o.optString("serverUrl", d.serverUrl),
                streamKey = o.optString("streamKey", d.streamKey),
                resolution = o.optInt("resolution", d.resolution).let { r -> RESOLUTIONS.firstOrNull { it == r } ?: d.resolution },
                fps = o.optInt("fps", d.fps).let { f -> if (f >= 60) 60 else 30 },
                bitrateKbps = o.optInt("bitrateKbps", d.bitrateKbps).coerceIn(0, 8000),
                orientation = runCatching { LiveOrientation.valueOf(o.optString("orientation")) }.getOrDefault(d.orientation),
                micEnabled = o.optBoolean("micEnabled", d.micEnabled),
                micVolume = o.optInt("micVolume", d.micVolume).coerceIn(0, 100),
                internalVolume = o.optInt("internalVolume", d.internalVolume).coerceIn(0, 100),
                privacyEnabled = o.optBoolean("privacyEnabled", d.privacyEnabled),
                lock = runCatching { LiveLock.valueOf(o.optString("lock")) }.getOrDefault(d.lock),
                startImage = o.optString("privacyImagePath", d.startImage),
                //antes havia uma imagem só: ela continua valendo para as duas telas
                pauseImage = o.optString("pauseImage", o.optString("privacyImagePath", d.pauseImage)),
                tiktokUser = o.optString("tiktokUser", d.tiktokUser),
                chatInGame = o.optBoolean("chatInGame", d.chatInGame),
                chatSize = o.optInt("chatSize", d.chatSize).coerceIn(70, 160),
                chatOpacity = o.optInt("chatOpacity", d.chatOpacity).coerceIn(10, 100),
                chatWidth = o.optInt("chatWidth", d.chatWidth).coerceIn(20, 60),
                chatCorner = runCatching { LiveChatCorner.valueOf(o.optString("chatCorner")) }.getOrDefault(d.chatCorner),
                floatingBubble = o.optBoolean("floatingBubble", d.floatingBubble),
                micDevice = runCatching { LiveMicDevice.valueOf(o.optString("micDevice")) }.getOrDefault(d.micDevice),
                chatApiKey = o.optString("chatApiKey", d.chatApiKey).trim().take(200),
                menuTheme = o.optInt("menuTheme", d.menuTheme).coerceIn(0, MENU_THEMES.size - 1)
            )
        }

        fun file(context: Context): File = File(context.filesDir, "live/tiktok.json")

        fun load(context: Context): LiveConfig = runCatching {
            val f = file(context)
            if (f.isFile) fromJson(JSONObject(f.readText())) else LiveConfig()
        }.getOrDefault(LiveConfig())

        fun save(context: Context, config: LiveConfig) {
            runCatching {
                val f = file(context)
                f.parentFile?.mkdirs()
                val tmp = File(f.parentFile, "tiktok.json.tmp")
                tmp.writeText(config.toJson().toString())
                if (!tmp.renameTo(f)) {
                    f.writeText(config.toJson().toString())
                    tmp.delete()
                }
            }
        }

        /** Limpa o @ e espaços do usuário do TikTok. */
        fun normalizeUser(raw: String): String =
            raw.trim().removePrefix("https://www.tiktok.com/").removePrefix("@").substringBefore('/').substringBefore('?').trim()
    }
}

/** Mensagem do chat da live. */
data class LiveChatMessage(val id: Long, val user: String, val text: String)

/** Cor do menu flutuante/chat da live: [background] e [accent] em ARGB. */
data class LiveMenuTheme(val background: Int, val accent: Int)
