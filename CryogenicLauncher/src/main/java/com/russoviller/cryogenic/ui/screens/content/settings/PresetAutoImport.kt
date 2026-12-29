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

package com.russoviller.cryogenic.ui.screens.content.settings

import android.app.DownloadManager
import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.compose.runtime.mutableStateMapOf
import com.russoviller.cryogenic.extras.CryoPresets
import com.russoviller.cryogenic.utils.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * Predefinição baixada pela WebPage dentro do Launcher: assim que o download termina ela entra na lista de predefinições, sem
 * precisar importar o arquivo. Continua mesmo que a pessoa saia da tela do site.
 */
object PresetAutoImport {
    private const val TAG = "PresetAutoImport"
    /** quantas predefinições um .zip pode trazer, e o tamanho de cada uma dentro dele */
    private const val MAX_IN_ZIP = 20
    private const val MAX_BYTES = 400L * 1024 * 1024

    /** os nomes das predefinições que cada download trouxe (pelo id do download) */
    val results = mutableStateMapOf<Long, List<String>>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Quem diz se é predefinição é o começo do arquivo: o nome pode chegar trocado. Instaladores e mods nem são olhados. */
    fun mayBe(fileName: String): Boolean = fileName.substringAfterLast('.', "").lowercase() !in setOf("apk", "jar", "cmod", "mrpack", "png", "jpg", "jpeg", "gif", "webp", "mp4", "pdf")

    fun watch(context: Context, id: Long) {
        val app = context.applicationContext
        scope.launch {
            val manager = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            if (!webDownloadFinished(manager, id)) return@launch
            fun <T> read(block: (InputStream) -> T): T = ParcelFileDescriptor.AutoCloseInputStream(manager.openDownloadedFile(id)).buffered(1 shl 16).use(block)
            val temp = File(app.cacheDir, "preset_download_$id")
            runCatching {
                val files: List<() -> InputStream> =
                    if (read(CryoPresets::looksLikePreset)) listOf { ParcelFileDescriptor.AutoCloseInputStream(manager.openDownloadedFile(id)) }
                    else read { unpack(it, temp) }.map { file -> { file.inputStream() } }
                if (files.isEmpty()) return@runCatching emptyList()
                //sem a lista na memória, a nova apagaria as que já estavam guardadas
                CryoPresets.load()
                files.map { CryoPresets.import(app, once = true, open = it).name }
            }.onSuccess { names ->
                if (names.isEmpty()) return@onSuccess
                Logger.info(TAG, "Presets added from the WebPage: ${names.size}")
                withContext(Dispatchers.Main) { results[id] = names }
            }.onFailure { Logger.warning(TAG, "Preset could not be added", it) }
            temp.deleteRecursively()
        }
    }

    /** Os .cryo de dentro de um .zip, cada um num arquivo de [dir] com nome nosso (o de dentro do .zip nunca vira caminho). */
    internal fun unpack(input: InputStream, dir: File): List<File> {
        val out = ArrayList<File>()
        ZipInputStream(input).use { zip ->
            while (out.size < MAX_IN_ZIP) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory || !entry.name.endsWith(".cryo", ignoreCase = true)) continue
                dir.mkdirs()
                val file = File(dir, "${out.size}.cryo"); var total = 0L; val buffer = ByteArray(1 shl 16)
                file.outputStream().use { o -> while (true) { val n = zip.read(buffer); if (n < 0) break; total += n; if (total > MAX_BYTES) throw java.io.IOException("Preset too large"); o.write(buffer, 0, n) } }
                if (file.inputStream().use(CryoPresets::looksLikePreset)) out += file else file.delete()
            }
        }
        return out
    }
}
