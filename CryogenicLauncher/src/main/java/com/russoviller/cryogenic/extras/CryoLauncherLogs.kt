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

package com.russoviller.cryogenic.extras

import android.content.Context
import android.net.Uri
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.utils.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Logs do Launcher (Funções Extras): só os arquivos do próprio Launcher, nada do Minecraft.
 * - Logs: logs/log_*.log (um por abertura do Launcher).
 * - Crashes: logs/crashes/launcher_crash_*.log (histórico) + logs/launcher_crash.log, o último crash,
 *   quando ainda não tem cópia no histórico (crashes de antes desta versão).
 */
object CryoLauncherLogs {
    enum class Kind { LAUNCHER, CRASH }

    class LogFile(val file: File, val kind: Kind, val modified: Long, val size: Long, val active: Boolean)

    class Content(val lines: List<String>, val truncated: Boolean)

    /** Quanto do fim do arquivo é mostrado no visualizador. */
    private const val VIEW_LIMIT = 512L * 1024
    private const val KEEP_CRASHES = 30

    private val crashDir: File get() = File(PathManager.DIR_LAUNCHER_LOGS, "crashes")

    suspend fun list(kind: Kind): List<LogFile> = withContext(Dispatchers.IO) {
        runCatching {
            when (kind) {
                Kind.LAUNCHER -> {
                    val active = Logger.activeLogFile?.absolutePath
                    PathManager.DIR_LAUNCHER_LOGS.listFiles { f -> f.isFile && f.name.startsWith("log_") && f.name.endsWith(".log") && f.length() > 0 }
                        .orEmpty()
                        .map { LogFile(it, kind, it.lastModified(), it.length(), it.absolutePath == active) }
                }
                Kind.CRASH -> {
                    val history = crashDir.listFiles { f -> f.isFile && f.name.endsWith(".log") && f.length() > 0 }.orEmpty().toList()
                    val main = PathManager.FILE_CRASH_REPORT.takeIf { it.isFile && it.length() > 0 }
                    //o último crash sem cópia (de antes desta versão) também aparece
                    val extra = main?.takeIf { m -> history.none { kotlin.math.abs(it.lastModified() - m.lastModified()) < 10_000L } }
                    (history + listOfNotNull(extra)).map { LogFile(it, kind, it.lastModified(), it.length(), false) }
                }
            }.sortedByDescending { it.modified }
        }.getOrDefault(emptyList())
    }

    /** Apaga todos os logs do Launcher e de crash (o log que está sendo escrito agora fica). Retorna quantos apagou. */
    suspend fun deleteAll(): Int = withContext(Dispatchers.IO) {
        var n = 0
        for (k in Kind.values()) for (log in list(k)) {
            if (log.active) continue
            if (runCatching { log.file.delete() }.getOrDefault(false)) n++
        }
        n
    }

    /** Lê o fim do arquivo (até 512 KB) em linhas. */
    suspend fun read(file: File): Content = withContext(Dispatchers.IO) {
        RandomAccessFile(file, "r").use { raf ->
            val length = raf.length()
            val start = (length - VIEW_LIMIT).coerceAtLeast(0L)
            raf.seek(start)
            val bytes = ByteArray((length - start).toInt())
            raf.readFully(bytes)
            var text = String(bytes, Charsets.UTF_8)
            //começou no meio de uma linha: descarta o pedaço
            if (start > 0) text = text.substringAfter('\n', text)
            Content(text.replace("\r\n", "\n").split('\n').dropLastWhile { it.isEmpty() }, start > 0)
        }
    }

    /** Copia o log para onde a pessoa escolheu (Baixar). */
    suspend fun export(context: Context, file: File, uri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        } ?: error("cannot open $uri")
    }

    /** Chamado ao gravar launcher_crash.log: guarda uma cópia com data e hora no histórico. */
    fun keepCrashCopy(crashFile: File) {
        if (crashFile.name != "launcher_crash.log" || !crashFile.isFile) return
        val dir = crashDir
        if (!dir.isDirectory && !dir.mkdirs()) return
        val stamp = SimpleDateFormat("yyyy-MM-dd'T'HH-mm-ss", Locale.US).format(Date())
        var target = File(dir, "launcher_crash_$stamp.log")
        var n = 1
        while (target.exists()) target = File(dir, "launcher_crash_$stamp.${n++}.log")
        crashFile.copyTo(target)
        //só os mais recentes ficam
        dir.listFiles { f -> f.isFile && f.name.endsWith(".log") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(KEEP_CRASHES)
            ?.forEach { it.delete() }
    }
}
