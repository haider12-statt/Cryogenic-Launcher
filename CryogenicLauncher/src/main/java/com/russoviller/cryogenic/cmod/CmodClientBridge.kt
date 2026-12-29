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

package com.russoviller.cryogenic.cmod

import android.os.Handler
import android.os.Looper
import com.russoviller.cryogenic.bridge.LoggerBridge
import com.russoviller.cryogenic.cmod.api.CryoModApi
import com.russoviller.cryogenic.game.addons.modloader.ModLoader
import com.russoviller.cryogenic.game.path.getLibrariesHome
import com.russoviller.cryogenic.game.path.getVersionsHome
import com.russoviller.cryogenic.game.version.installed.Version
import com.russoviller.cryogenic.game.account.isLocalAccount
import com.russoviller.cryogenic.path.LibPath
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.utils.logging.Logger
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

/**
 * API 4: ponte com o lado cliente dos CryoMods, que roda DENTRO do Minecraft Java.
 *
 * Antes do jogo abrir: escreve a config do CryoBridge (porta, token, versão, loader, nomes que o
 * jogo usa e os jars "client/" dos mods ativos), baixa da Mojang os mapeamentos do cliente quando o
 * jogo é ofuscado (1.14.4 a 1.21.x) e abre um socket local só para o jogo. O agente
 * (-javaagent:CryoBridge.jar) conecta, manda logs, mensagens e camadas de desenho.
 *
 * Protocolo: uma linha por mensagem, campos separados por TAB (escapados). Ver bridge-src/.
 */
object CmodClientBridge {
    private const val TAG = "CryoMods/Bridge"
    /** Quanto a partida espera, na primeira vez de cada versão, pelos nomes que só o próprio Launcher usa. */
    private const val NAMES_WAIT_MS = 8000L
    private val namesLock = Any()
    private val main = Handler(Looper.getMainLooper())

    private var server: ServerSocket? = null
    @Volatile private var socket: Socket? = null
    @Volatile private var out: OutputStream? = null
    private var token = ""
    private var jvmArgs: List<String> = emptyList()

    @Volatile var linked = false
        private set
    @Volatile var namespace: String? = null
        private set

    /** Mods com lado cliente nesta partida. */
    @Volatile var clientMods: Set<String> = emptySet()
        private set

    /** Mensagem do lado cliente (modId, canal, texto) — entregue na thread principal. */
    var onMessage: ((String, String, String) -> Unit)? = null

    /** Camadas de desenho: "modId\u0000layer" -> operações já lidas. */
    internal val layers = ConcurrentHashMap<String, CmodDrawList>()
    internal val hiddenLayers = ConcurrentHashMap.newKeySet<String>()
    /** A camada de desenho mudou (o overlay redesenha). */
    @Volatile var onFrame: (() -> Unit)? = null

    private fun bridgeDir() = File(PathManager.DIR_CACHE, "cryobridge").apply { mkdirs() }

    /** Argumentos da JVM para esta partida (vazio = nenhum mod com lado cliente). */
    fun jvmArgs(): List<String> = jvmArgs

    /**
     * Prepara a partida: chamar numa thread de fundo antes de montar os argumentos da JVM.
     * Nunca impede o jogo de abrir.
     */
    fun prepare(version: Version, gameHome: String) {
        stop()
        jvmArgs = emptyList()
        runCatching { prepareInternal(version, gameHome) }.onFailure {
            Logger.error(TAG, "Client bridge not prepared", it)
            LoggerBridge.appendInfo("CryoMods: client bridge not prepared: ${it.message}")
        }
    }

    private fun prepareInternal(version: Version, gameHome: String) {
        val wanted = AllSettings.cryoEnabledMods.getValue().toSet()
        val infos = CmodPaths.order(CmodPaths.readInstalled().map { it.first }, wanted).first
            .filter { it.needsBridge && it.apiVersion <= CryoModApi.API_VERSION }
        //toque na tela no automático: o jogo conta o que está na mira
        val aim = GameAim.wanted()
        //ícone do Launcher ao lado do nick de quem joga com o Cryogenic
        val nick = AllSettings.nickIcon.getValue()
        if (infos.isEmpty() && !aim && !nick) return
        //skins do menu: valores padrão dos módulos e se algum widget de HUD precisa das informações do jogo
        val wantStats = infos.isNotEmpty() && (runCatching { CmodSkins.prepare() }.getOrDefault(false) || infos.any { it.gameInfo })
        //texturas dos itens (ícones dos widgets e do CryoCanvas)
        if (infos.isNotEmpty()) runCatching { CmodGameAssets.prepare(version, gameHome) }
        val agent = LibPath.CRYO_BRIDGE
        if (!agent.isFile) {
            LoggerBridge.appendInfo("CryoMods: CryoBridge.jar missing, client mods are off")
            return
        }
        val info = version.getVersionInfo()
        val mc = info?.minecraftVersion ?: version.getVersionName()
        val loader = info?.primaryLoader?.loader
        val loaderName = when (loader) {
            ModLoader.FABRIC, ModLoader.LEGACY_FABRIC, ModLoader.BABRIC -> "fabric"
            ModLoader.QUILT -> "quilt"
            ModLoader.FORGE -> "forge"
            ModLoader.NEOFORGE -> "neoforge"
            ModLoader.OPTIFINE -> "optifine"
            else -> "vanilla"
        }
        val ns = namespaceFor(mc, loaderName)
        //sem mods, o jogo carrega só o que o próprio Launcher usa; e sem os nomes desta versão não há o que carregar
        val lite = infos.isEmpty()
        val mojang = if (ns == "named") null else mojangMappings(version, gameHome, if (lite) NAMES_WAIT_MS else Long.MAX_VALUE)
        val srg = if (ns == "srg") findMcpConfig(gameHome, mc) else null
        if (lite && ns != "named" && (mojang == null || ns == "srg" && srg == null)) {
            LoggerBridge.appendInfo("Client bridge: no game names for Minecraft $mc ($loaderName) yet, nick icon and automatic touch are off this time")
            return
        }
        val lines = ArrayList<String>()
        val srv = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        server = srv
        token = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        lines += "port=${srv.localPort}"
        lines += "token=$token"
        lines += "mc=$mc"
        lines += "loader=$loaderName"
        lines += "ns=$ns"
        lines += "gameDir=${version.getGameDir().absolutePath}"
        if (wantStats) lines += "stats=1"
        if (aim) lines += "aim=1"
        if (nick) lines += "nick=1"
        if (nick) {
            if (AllSettings.ownNick.getValue()) lines += "ownNick=1"
            lines += "device=phone"
            //a capa do Guarda-roupa só existe neste aparelho: para os outros jogadores ela não conta
            lines += "cape=" + capeOf(com.russoviller.cryogenic.game.account.AccountsManager.currentAccountFlow.value)
        }
        if (lite) lines += "lite=1"
        if (ns != "named") {
            if (mojang != null) lines += "mojang=${mojang.absolutePath}"
            else LoggerBridge.appendInfo("CryoMods: Mojang mappings not available for $mc, client mods will use Mojang names as they are")
            srg?.let { lines += "srg=${it.absolutePath}" }
        }
        val ids = LinkedHashSet<String>()
        for (m in infos.filter { it.hasClientSide }) {
            val dir = CmodPaths.modDir(m.id)
            val jars = File(dir, "client").listFiles { f -> f.name.endsWith(".jar") }?.sortedBy { it.name }.orEmpty()
            if (jars.isEmpty()) continue
            jars.forEach { it.setReadOnly() }
            val data = CmodPaths.dataDir(m.id).apply { mkdirs() }
            lines += "mod=${m.id}|${jars.joinToString(File.pathSeparator) { it.absolutePath }}|${m.clientMain}|${dir.absolutePath}|${data.absolutePath}"
            ids += m.id
            runCatching { CmodPaths.gameLogFile(m.id).apply { parentFile?.mkdirs(); appendText("") } }
        }
        if (ids.isEmpty() && !wantStats && !aim && !nick && infos.none { it.hasMenu }) {
            stop()
            return
        }
        clientMods = ids
        val cfg = File(bridgeDir(), "bridge.cfg")
        cfg.writeText(lines.joinToString("\n", postfix = "\n"))
        jvmArgs = listOf("-javaagent:${agent.absolutePath}=${cfg.absolutePath}")
        LoggerBridge.appendInfo("CryoMods: client bridge for ${(infos.map { it.id } + listOfNotNull("touch controls".takeIf { aim }, "nick icon".takeIf { nick })).joinToString()} (Minecraft $mc, $loaderName, names: $ns${if (wantStats) ", game info" else ""})")
        acceptLoop(srv)
    }

    /** "local" = só neste aparelho, "none" = nenhuma, "maybe" = a conta pode ter uma. */
    private fun capeOf(account: com.russoviller.cryogenic.game.account.Account?): String = when {
        account == null -> "maybe"
        account.isLocalAccount() -> if (account.getCapeFile().isFile) "local" else "none"
        account.getCapeOverrideFile().isFile -> "local"
        else -> "maybe"
    }

    /**
     * Nomes que o jogo usa: 26.1+ sem ofuscação; Fabric/Quilt intermediary; Forge/NeoForge até
     * 1.20.4 SRG; vanilla/OptiFine ofuscado. O CryoBridge confere de novo quando o jogo carrega.
     */
    internal fun namespaceFor(mc: String, loader: String): String {
        val parts = Regex("^(\\d+)\\.(\\d+)(?:\\.(\\d+))?").find(mc)?.groupValues
        val major = parts?.getOrNull(1)?.toIntOrNull() ?: 0
        val minor = parts?.getOrNull(2)?.toIntOrNull() ?: 0
        val patch = parts?.getOrNull(3)?.toIntOrNull() ?: 0
        //26.1 em diante (e snapshots 26.x) não são ofuscados
        if (major >= 26) return "named"
        val atLeast1205 = major == 1 && (minor > 20 || minor == 20 && patch >= 5)
        return when (loader) {
            "fabric", "quilt" -> "intermediary"
            "forge", "neoforge" -> if (atLeast1205) "named" else "srg"
            else -> "official"
        }
    }

    /** client_mappings da versão (procura no json e nos que ela herda); baixa e guarda no cache. */
    private fun mojangMappings(version: Version, gameHome: String, waitMs: Long): File? {
        val versions = File(getVersionsHome(gameHome))
        var name: String? = version.getVersionName()
        var guard = 0
        while (name != null && guard++ < 8) {
            val json = File(versions, "$name/$name.json")
            if (!json.isFile) return null
            val o = JSONObject(json.readText())
            val dl = o.optJSONObject("downloads")?.optJSONObject("client_mappings")
            if (dl != null) {
                val url = dl.optString("url")
                val sha1 = dl.optString("sha1")
                if (url.isEmpty()) return null
                val dest = File(bridgeDir(), "mappings-${sha1.ifEmpty { name }}.txt")
                if (dest.isFile && (sha1.isEmpty() || sha1Of(dest) == sha1)) return dest
                //internet lenta não segura o jogo: o download continua e fica pronto para a próxima vez
                var file: File? = null
                val job = Thread({ file = synchronized(namesLock) { if (dest.isFile && sha1.isNotEmpty() && sha1Of(dest) == sha1) dest else download(url, sha1, dest) } }, "CryoBridge-names").apply { isDaemon = true; start() }
                job.join(if (waitMs == Long.MAX_VALUE) 0L else waitMs)
                return if (job.isAlive) null else file
            }
            name = o.optString("inheritsFrom").takeIf { it.isNotEmpty() && it != name }
        }
        return null
    }

    private fun download(url: String, sha1: String, dest: File): File? = runCatching {
        val tmp = File(dest.parentFile, dest.name + ".part")
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
        if (sha1.isNotEmpty() && sha1Of(tmp) != sha1) {
            tmp.delete()
            error("sha1 mismatch")
        }
        if (!tmp.renameTo(dest)) {
            dest.delete()
            tmp.renameTo(dest)
        }
        dest
    }.onFailure { Logger.warning(TAG, "Mappings download failed: $url", it) }.getOrNull()

    private fun sha1Of(f: File): String {
        val md = MessageDigest.getInstance("SHA-1")
        f.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** MCPConfig (official -> SRG) deixado pelo instalador do Forge na pasta libraries. */
    private fun findMcpConfig(gameHome: String, mc: String): File? {
        val base = File(getLibrariesHome(gameHome), "de/oceanlabs/mcp/mcp_config")
        val dirs = base.listFiles { f -> f.isDirectory && (f.name == mc || f.name.startsWith("$mc-")) }?.sortedByDescending { it.name }.orEmpty()
        for (d in dirs) {
            d.listFiles { f -> f.name.endsWith(".zip") }?.firstOrNull()?.let { return it }
        }
        return null
    }

    // ------------------------------------------------------------------ socket

    private fun acceptLoop(srv: ServerSocket) {
        Thread({
            try {
                srv.soTimeout = 0
                while (!srv.isClosed) {
                    val s = srv.accept()
                    handle(s)
                }
            } catch (_: Throwable) {
            }
        }, "CryoBridge-server").apply { isDaemon = true }.start()
    }

    private fun handle(s: Socket) {
        runCatching {
            s.tcpNoDelay = true
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
            val hello = reader.readLine() ?: return
            val h = split(hello)
            if (h.size < 2 || h[0] != "HELLO" || h[1] != token) {
                s.close()
                return
            }
            namespace = h.getOrNull(3)
            socket?.let { runCatching { it.close() } }
            socket = s
            out = s.getOutputStream()
            linked = true
            CmodGameHost.bump()
            LoggerBridge.appendInfo("CryoMods: client bridge linked (names: ${namespace})")
            while (true) {
                val line = reader.readLine() ?: break
                dispatch(split(line))
            }
        }
        if (socket === s) {
            linked = false
            socket = null
            out = null
            CmodGameHost.bump()
        }
        runCatching { s.close() }
    }

    private fun dispatch(p: List<String>) {
        when (p.firstOrNull()) {
            "M" -> if (p.size >= 4) {
                val (mod, channel, msg) = Triple(p[1], p[2], p[3])
                main.post { onMessage?.invoke(mod, channel, msg) }
            }
            "LOG" -> if (p.size >= 3) {
                val mod = p[1]
                val msg = p[2]
                runCatching {
                    val f = CmodPaths.gameLogFile(mod)
                    if (f.length() < 512 * 1024) f.appendText(CmodLogs.line('C', msg) + "\n")
                }
            }
            "D" -> if (p.size >= 4) {
                val key = p[1] + "\u0000" + p[2]
                if (p[3].isEmpty()) layers.remove(key) else layers[key] = CmodDrawList.parse(p[3])
                onFrame?.invoke()
            }
            "V" -> if (p.size >= 4) {
                val key = p[1] + "\u0000" + p[2]
                if (p[3] == "1") hiddenLayers.remove(key) else hiddenLayers.add(key)
                onFrame?.invoke()
            }
            "S" -> CmodSkins.onStats(p)
            "A" -> if (p.size >= 3) GameAim.update(p[1], p[2] == "1")
            "STATE" -> if (p.size >= 2 && p[1] == "ready") {
                LoggerBridge.appendInfo("CryoMods: client side ready")
                CmodGameHost.bump()
            }
        }
    }

    /** Manda uma mensagem para o lado cliente de um mod. Qualquer thread. */
    fun send(modId: String, channel: String, message: String) {
        val o = out ?: return
        val line = line("M", modId, channel, message) + "\n"
        Thread {
            runCatching { synchronized(this) { o.write(line.toByteArray(Charsets.UTF_8)); o.flush() } }
        }.apply { isDaemon = true }.start()
    }

    /** Linha de controle para o CryoBridge (MOD, SET, CMD, CHAT, STATS). Qualquer thread. */
    fun sendRaw(vararg fields: String) {
        val o = out ?: return
        val l = line(*fields) + "\n"
        Thread {
            runCatching { synchronized(this) { o.write(l.toByteArray(Charsets.UTF_8)); o.flush() } }
        }.apply { isDaemon = true }.start()
    }

    fun setLayerVisible(modId: String, layer: String, visible: Boolean) {
        val key = modId + "\u0000" + layer
        if (visible) hiddenLayers.remove(key) else hiddenLayers.add(key)
        onFrame?.invoke()
    }

    /** Fecha o socket (fim da partida). */
    fun stop() {
        runCatching { socket?.close() }
        runCatching { server?.close() }
        socket = null
        server = null
        out = null
        linked = false
        namespace = null
        GameAim.reset()
        clientMods = emptySet()
        layers.clear()
        hiddenLayers.clear()
    }

    // ------------------------------------------------------------------ formato

    internal fun line(vararg fields: String): String = buildString {
        fields.forEachIndexed { i, f ->
            if (i > 0) append('\t')
            for (c in f) when (c) {
                '\\' -> append("\\\\")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(c)
            }
        }
    }

    internal fun split(l: String): List<String> {
        val out = ArrayList<String>(4)
        val cur = StringBuilder()
        var i = 0
        while (i < l.length) {
            val c = l[i]
            when {
                c == '\t' -> { out += cur.toString(); cur.setLength(0) }
                c == '\\' && i + 1 < l.length -> {
                    i++
                    cur.append(when (val n = l[i]) { 't' -> '\t'; 'n' -> '\n'; 'r' -> '\r'; else -> n })
                }
                else -> cur.append(c)
            }
            i++
        }
        out += cur.toString()
        return out
    }
}

/**
 * Uma camada de desenho do lado cliente, já lida (o desenho não faz parse a cada quadro).
 * Posições normalizadas (0..1), tamanhos em dp, cores ARGB.
 */
internal class CmodDrawList(val ops: List<Op>) {
    sealed class Op {
        class Line(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val color: Int, val width: Float) : Op()
        class Rect(val x: Float, val y: Float, val w: Float, val h: Float, val color: Int, val stroke: Float, val radius: Float) : Op()
        class Circle(val x: Float, val y: Float, val radius: Float, val color: Int, val stroke: Float) : Op()
        class Text(val x: Float, val y: Float, val size: Float, val color: Int, val align: Int, val text: String) : Op()
        class Path(val color: Int, val width: Float, val closed: Boolean, val points: FloatArray) : Op()
        /** Ícone de item: canto (x,y), tamanho em dp. */
        class Item(val x: Float, val y: Float, val size: Float, val id: String) : Op()
        /** PNG do mod: canto (x,y), tamanho em dp (h 0 = proporção). */
        class Image(val x: Float, val y: Float, val w: Float, val h: Float, val name: String) : Op()
        /** PNG do mod pelo centro, com rotação e opacidade. */
        class ImageRot(val x: Float, val y: Float, val w: Float, val h: Float, val rotation: Float, val alpha: Float, val name: String) : Op()
        /** Ponto do mundo: raio em fração da altura da tela. */
        class Dot(val x: Float, val y: Float, val radius: Float, val color: Int) : Op()
        /** PNG do mod no mundo: centro, altura em fração da tela. */
        class WorldImage(val x: Float, val y: Float, val size: Float, val rotation: Float, val alpha: Float, val name: String) : Op()
        /** Item no mundo: centro, altura em fração da tela. */
        class WorldItem(val x: Float, val y: Float, val size: Float, val id: String) : Op()
    }

    companion object {
        private fun f(s: String) = s.toFloatOrNull() ?: 0f
        private fun c(s: String) = s.toLongOrNull(16)?.toInt() ?: 0

        /** Campos com "\" escapando ";" "," e "\" (só o texto usa). */
        private fun fields(op: String): List<String> {
            val out = ArrayList<String>(8)
            val cur = StringBuilder()
            var i = 0
            while (i < op.length) {
                val ch = op[i]
                if (ch == '\\' && i + 1 < op.length) {
                    cur.append(op[i + 1]); i += 2; continue
                }
                if (ch == ',') { out += cur.toString(); cur.setLength(0) } else cur.append(ch)
                i++
            }
            out += cur.toString()
            return out
        }

        private fun ops(s: String): List<String> {
            val out = ArrayList<String>()
            val cur = StringBuilder()
            var i = 0
            while (i < s.length) {
                val ch = s[i]
                if (ch == '\\' && i + 1 < s.length) {
                    cur.append(ch).append(s[i + 1]); i += 2; continue
                }
                if (ch == ';') { out += cur.toString(); cur.setLength(0) } else cur.append(ch)
                i++
            }
            if (cur.isNotEmpty()) out += cur.toString()
            return out
        }

        fun parse(text: String): CmodDrawList {
            val list = ArrayList<Op>()
            for (raw in ops(text)) {
                val p = fields(raw)
                runCatching {
                    when (p.firstOrNull()) {
                        "L" -> list += Op.Line(f(p[1]), f(p[2]), f(p[3]), f(p[4]), c(p[5]), f(p[6]))
                        "R" -> list += Op.Rect(f(p[1]), f(p[2]), f(p[3]), f(p[4]), c(p[5]), f(p[6]), f(p[7]))
                        "C" -> list += Op.Circle(f(p[1]), f(p[2]), f(p[3]), c(p[4]), f(p[5]))
                        "T" -> list += Op.Text(f(p[1]), f(p[2]), f(p[3]), c(p[4]), f(p[5]).toInt(), p.getOrElse(6) { "" })
                        "I" -> list += Op.Item(f(p[1]), f(p[2]), f(p[3]), p[4])
                        "G" -> list += Op.Image(f(p[1]), f(p[2]), f(p[3]), f(p[4]), p[5])
                        "H" -> list += Op.ImageRot(f(p[1]), f(p[2]), f(p[3]), f(p[4]), f(p[5]), f(p[6]), p[7])
                        "O" -> list += Op.Dot(f(p[1]), f(p[2]), f(p[3]), c(p[4]))
                        "W" -> list += Op.WorldImage(f(p[1]), f(p[2]), f(p[3]), f(p[4]), f(p[5]), p[6])
                        "J" -> list += Op.WorldItem(f(p[1]), f(p[2]), f(p[3]), p[4])
                        "P" -> {
                            val pts = FloatArray(p.size - 4) { f(p[it + 4]) }
                            list += Op.Path(c(p[1]), f(p[2]), p[3] == "1", pts)
                        }
                    }
                }
            }
            return CmodDrawList(list)
        }
    }
}
