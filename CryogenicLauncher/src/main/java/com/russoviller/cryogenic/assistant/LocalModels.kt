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

import android.content.Context
import com.russoviller.cryogenic.utils.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/**
 * Modelos que rodam no próprio celular (formato .litertlm do LiteRT-LM do Google), do menor para o maior.
 * Gemma 4 (Google) e Qwen 3 (Alibaba): modelos novos, bem mais espertos que os antigos (Qwen 2.5/Phi-4),
 * de licença aberta e sem login para baixar. LFM 2.5 (Liquid AI): licença própria (LFM Open License 1.0), livre para quem fatura
 * menos de 10 milhões de dólares por ano, e também sem login.
 */
enum class LocalModel(
    /** nome curto, igual em todos os idiomas */
    val shortLabel: String,
    /** o que vem entre parênteses: português, inglês e chinês */
    private val kind: Triple<String, String, String>,
    val fileName: String,
    val url: String,
    val sizeBytes: Long,
    val minRamGb: Float,
    val tier: DeviceHardware.Tier,
    /** false = nunca escolhido sozinho (só se a pessoa baixar), por ser pesado demais */
    val autoPick: Boolean = true,
    /** RAM "de caixa" mostrada na tela (o Android informa menos que o anunciado: 12 GB aparecem como ~10,5-11) */
    val ramLabel: Int = minRamGb.toInt(),
    /** a partir de quantos GHz ele responde sem demora (os maiores precisam dos processadores mais novos) */
    private val quickGhz: Float = 0f,
    /** pesado: a tela avisa que é para celulares com 16 GB ou mais */
    val heavy: Boolean = false,
    /**
     * true = abre o modelo de novo a cada resposta. O Qwen 3.5 guarda um estado interno (atenção linear) que o
     * LiteRT-LM não zera ao abrir outra conversa no mesmo Engine, e aí ele responde errado a partir da 2ª mensagem.
     */
    val freshEngine: Boolean = false,
    /**
     * Quantos tokens a conversa aberta guarda. O modelo trabalha em cima desse espaço inteiro a cada palavra, mesmo vazio: com os
     * 4096 de fábrica, os dois pequenos levavam até o dobro do tempo para responder e o Qwen ocupava 680 MB a mais. Conversa mais
     * comprida que isto continua numa nova, que já nasce sabendo as últimas mensagens.
     */
    val memory: Int = 2048
) {
    LFM25_12B(
        "LFM 2.5 1.2B", Triple("a mais leve", "the lightest", "最轻量"),
        "LFM2.5-1.2B-Instruct_int4.litertlm",
        "https://huggingface.co/litert-community/LFM2.5-1.2B-Instruct/resolve/main/LFM2.5-1.2B-Instruct_int4.litertlm",
        736_015_744L, 4f, DeviceHardware.Tier.LOW, ramLabel = 6, memory = 1536
    ),
    QWEN3_17B(
        "Qwen 3 1.7B", Triple("para pouca RAM", "for low RAM", "适合小内存"),
        "Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
        "https://huggingface.co/litert-community/Qwen3-1.7B/resolve/main/Qwen3-1.7B_dynamic_wi4b32_afp32.litertlm",
        977_184_032L, 4f, DeviceHardware.Tier.LOW, ramLabel = 6, memory = 1536
    ),
    GEMMA4_E2B(
        "Gemma 4 E2B", Triple("a mais rápida", "the fastest", "速度最快"),
        "gemma-4-E2B-it.litertlm",
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
        2_481_831_936L, 6f, DeviceHardware.Tier.MID
    ),
    GEMMA4_E4B(
        "Gemma 4 E4B", Triple("Inteligente", "Intelligent", "聪明"),
        "gemma-4-E4B-it.litertlm",
        "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
        3_486_040_064L, 10f, DeviceHardware.Tier.HIGH, quickGhz = 3.6f
    ),
    QWEN35_4B(
        "Qwen 3.5 4B", Triple("Ainda mais Inteligente", "Even smarter", "更聪明"),
        "Qwen3.5-4B_int8.litertlm",
        "https://huggingface.co/litert-community/Qwen3.5-4B/resolve/main/Qwen3.5-4B_int8.litertlm",
        4_418_863_104L, 9.5f, DeviceHardware.Tier.HIGH, autoPick = false, ramLabel = 12, quickGhz = 4f, freshEngine = true
    ),
    GEMMA4_12B(
        "Gemma 4 12B", Triple("Super Inteligente", "Super smart", "超级聪明"),
        "gemma-4-12B-it.litertlm",
        "https://huggingface.co/litert-community/gemma-4-12B-it-litert-lm/resolve/main/gemma-4-12B-it.litertlm",
        6_883_278_368L, 9.5f, DeviceHardware.Tier.HIGH, autoPick = false, ramLabel = 12, quickGhz = 99f,
        heavy = true
    );

    val label: String get() = shortLabel + " (" + ZhScript.shown(Lang.say(kind.first, kind.second, kind.third)) + ")"
    fun file(context: Context) = File(LocalModels.dir(context), fileName)
    fun isInstalled(context: Context) = file(context).let { it.isFile && it.length() == sizeBytes }
    fun quickOn(hw: DeviceHardware) = hw.maxCpuGhz >= quickGhz
}

object LocalModels {
    private const val TAG = "LocalModels"

    fun dir(context: Context) = File(context.filesDir, "assistant/models").apply { mkdirs() }

    /**
     * Onde o motor guarda os pesos já arrumados para este processador. Na pasta de cache do app o Android podia apagar quando
     * faltava espaço, e abrir o modelo voltava a levar vários segundos.
     */
    fun engineCache(context: Context) = File(context.filesDir, "assistant/engine_cache").apply { mkdirs() }

    /** Arruma as pastas: apaga modelos antigos e traz para o lugar certo o que o motor já tinha preparado. */
    fun cleanup(context: Context) {
        cleanupLegacy(context)
        val owners = LocalModel.entries
        fun owner(f: File) = owners.firstOrNull { f.isFile && f.name.startsWith(it.fileName + "_") }
        val home = engineCache(context)
        context.cacheDir.listFiles()?.forEach { f ->
            val m = owner(f) ?: return@forEach
            if (!m.isInstalled(context) || !f.renameTo(File(home, f.name))) f.delete()
        }
        //modelo apagado (ou baixado de novo): o preparado dele não serve mais e pesa quase tanto quanto ele
        home.listFiles()?.forEach { f ->
            val m = owner(f)
            if (m == null || !m.isInstalled(context) || !f.name.startsWith("${m.fileName}_${m.file(context).lastModified() / 1000}_")) { Logger.info(TAG, "Removing stale engine cache ${f.name}"); f.delete() }
        }
    }

    fun installed(context: Context) = LocalModel.entries.filter { it.isInstalled(context) }

    /** Apaga os modelos antigos (.task do MediaPipe, que não são mais usados) para liberar espaço. */
    fun cleanupLegacy(context: Context) {
        dir(context).listFiles()?.filter { it.name.endsWith(".task") || it.name.endsWith(".task.part") }?.forEach {
            Logger.info(TAG, "Removing legacy model ${it.name}")
            it.delete()
        }
    }

    /**
     * Escolha automática: o maior modelo que o aparelho aguenta (RAM e nota).
     * Se já houver um instalado que caiba, ele vem primeiro (sem baixar nada).
     */
    fun recommended(hw: DeviceHardware, lang: Lang = Lang.now): LocalModel =
        LocalModel.entries.filter { it.autoPick && it.minRamGb <= hw.totalRamGb && it.tier.ordinal <= hw.tier.ordinal && it.quickOn(hw) }
            .maxByOrNull { worth(it, lang) } ?: if (lang == Lang.ZH) LocalModel.QWEN3_17B else LocalModel.LFM25_12B

    /**
     * O maior é o melhor, menos entre os dois pequenos: o LFM 2.5 ocupa metade da memória do Qwen 3 1.7B, responde em menos da metade
     * do tempo e escreve melhor em português e inglês. Em chinês o Qwen continua na frente.
     */
    private fun worth(m: LocalModel, lang: Lang): Long = if (m == (if (lang == Lang.ZH) LocalModel.LFM25_12B else LocalModel.QWEN3_17B)) 0L else m.sizeBytes

    /** O automático: o maior que cabe e ainda responde rápido neste processador; se só tiver dos pesados, o menor deles. */
    fun bestInstalled(context: Context, hw: DeviceHardware, lang: Lang = Lang.now): LocalModel? =
        installed(context).filter { it.minRamGb <= hw.totalRamGb }.let { l -> l.filter { it.quickOn(hw) }.maxByOrNull { worth(it, lang) } ?: l.minByOrNull { it.sizeBytes } }

    /** Espaço livre na pasta dos modelos. */
    fun freeBytes(context: Context) = dir(context).usableSpace

    /**
     * Baixa o modelo (só depois da pessoa autorizar). Continua de onde parou se cair a conexão;
     * o arquivo só ganha o nome final quando termina inteiro.
     */
    suspend fun download(context: Context, model: LocalModel, onProgress: (Float) -> Unit) =
        downloadFile(context, model.url, model.file(context), model.sizeBytes, onProgress)

    /** Download genérico com retomada (.part) e verificação de tamanho; usado pelos modelos e pela voz. */
    suspend fun downloadFile(context: Context, sourceUrl: String, target: File, sizeBytes: Long, onProgress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        target.parentFile?.mkdirs()
        val part = File(target.path + ".part")
        if (target.parentFile!!.usableSpace < sizeBytes - part.length() + 200_000_000L) {
            throw AssistantException(Lang.say("Espaço insuficiente: o modelo precisa de ${sizeBytes / 1_000_000} MB livres.", "Not enough space: the model needs ${sizeBytes / 1_000_000} MB free.", "空间不足：模型需要 ${sizeBytes / 1_000_000} MB 可用空间。"))
        }
        var url = sourceUrl
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "CryogenicLauncher (Android; assistant)")
                if (part.length() > 0) setRequestProperty("Range", "bytes=${part.length()}-")
            }
            val code = conn.responseCode
            if (code in 300..399 && redirects++ < 6) {
                url = URL(URL(url), conn.getHeaderField("Location")).toString(); conn.disconnect(); continue
            }
            if (code !in 200..299) { conn.disconnect(); throw AssistantException(Lang.say("Falha ao baixar o modelo", "Model download failed", "模型下载失败") + " (HTTP $code).") }
            break
        }
        try {
            val resume = conn.responseCode == 206
            if (!resume) part.delete()
            val total = sizeBytes.coerceAtLeast(1)
            var done = if (resume) part.length() else 0L
            var last = 0L
            conn.inputStream.use { input ->
                java.io.FileOutputStream(part, resume).use { out ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val r = input.read(buf); if (r < 0) break
                        out.write(buf, 0, r); done += r
                        val now = System.currentTimeMillis()
                        if (now - last > 150) { last = now; onProgress((done.toFloat() / total).coerceIn(0f, 0.999f)) }
                    }
                }
            }
            if (part.length() < sizeBytes * 0.98) throw IOException("download incompleto")
            if (!part.renameTo(target)) throw IOException(Lang.say("não foi possível salvar o modelo", "could not save the model", "无法保存模型"))
            onProgress(1f)
            Logger.info(TAG, "Downloaded: ${target.name} (${target.length()} bytes)")
        } finally {
            conn.disconnect()
        }
    }

    fun delete(context: Context, model: LocalModel) {
        engineCache(context).listFiles()?.filter { it.name.startsWith(model.fileName + "_") }?.forEach { it.delete() }
        model.file(context).delete()
        File(model.file(context).path + ".part").delete()
    }
}
