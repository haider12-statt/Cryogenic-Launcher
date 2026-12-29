/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.russoviller.cryogenic.components.jre

import android.content.Context
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.ZLApplication
import com.russoviller.cryogenic.components.AbstractUnpackTask
import com.russoviller.cryogenic.components.CryoPack
import com.russoviller.cryogenic.components.InstallableItem
import com.russoviller.cryogenic.components.SharedExtraction
import com.russoviller.cryogenic.game.multirt.RuntimesManager
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.utils.device.Architecture
import com.russoviller.cryogenic.utils.file.readString
import com.russoviller.cryogenic.utils.logging.Logger
import kotlinx.coroutines.CancellationException
import org.apache.commons.io.FileUtils
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

private const val TAG = "UnpackJreTask"

/** Quantas vezes a extração é tentada de novo, do zero, se os dados vierem corrompidos. */
private const val MAX_ATTEMPTS = 3

/** O Java 8 ainda abre os .pack em .jar depois de extraído. */
private const val JAVA8_RATIO = 2.4
private const val EXTRA_SPACE = 64L * 1024 * 1024

/** Espaço livre insuficiente para extrair (não adianta tentar de novo). */
class UnpackSpaceException(message: String) : IOException(message)

/** Os quatro Java vêm no mesmo pacote (runtimes/java, ver CryoPack): o primeiro que começa extrai todos os que faltam. */
class UnpackJreTask(
    private val context: Context,
    private val jre: Jre
) : AbstractUnpackTask() {
    private lateinit var launcherRuntimeVersion: String
    private var isCheckFailed: Boolean = false

    init {
        runCatching {
            if (!isJreArchSupported()) {
                //当前设备架构不支持使用这个环境
                isCheckFailed = true
                return@runCatching
            }
            launcherRuntimeVersion = context.assets.open(jre.jrePath + "/version").readString()
        }.onFailure { e ->
            Logger.warning(TAG, "Failed to init jre version. assetsPath=${jre.jrePath}/version", e)
            isCheckFailed = true
        }
    }

    fun isCheckFailed() = isCheckFailed

    override fun checkState(): InstallableItem.State {
        if (isCheckFailed) return InstallableItem.State.NOT_EXISTS

        return runCatching {
            val installedRuntimeVersion = RuntimesManager.loadInternalRuntimeVersion(jre.jreName)
            when {
                //未安装该环境
                installedRuntimeVersion == null -> InstallableItem.State.NOT_STARTED
                //instalação incompleta ou danificada: refaz em vez de reaproveitar
                !RuntimesManager.isRuntimeComplete(jre.jreName) -> InstallableItem.State.NOT_STARTED
                launcherRuntimeVersion != installedRuntimeVersion -> InstallableItem.State.PENDING
                else -> InstallableItem.State.FINISHED
            }
        }.onFailure { e ->
            Logger.error("CheckJre", "An exception occurred while detecting the Java Runtime.", e)
        }.getOrElse {
            //检查失败，要求重新进行安装
            InstallableItem.State.NOT_STARTED
        }
    }

    private fun isJreArchSupported(): Boolean {
        return runCatching {
            //检查是否包含符合当前设备架构的环境
            val native = nativePart()
            CryoPack(context, JAVA_PACK).parts.any { it.name == native && jre.packGroup in it.groups }.also {
                Logger.info(TAG, "Device requires environment: ${jre.packGroup} in $native, contains = $it")
            }
        }.getOrElse { e ->
            Logger.warning(TAG, "Failed to read the runtime pack index", e)
            false
        }
    }

    private fun nativePart() = "bin-" + Architecture.archAsString(ZLApplication.DEVICE_ARCHITECTURE)

    override suspend fun run() {
        var lastError: IOException? = null
        for (attempt in 1..MAX_ATTEMPTS) {
            try {
                updateProgress(0f)
                shared.take(
                    group = jre.packGroup,
                    others = { Jre.entries.filter { UnpackJreTask(context, it).needsInstall() }.map { it.packGroup }.toSet() },
                    stillThere = { RuntimesManager.packDir(jre.jreName).isDirectory },
                    onProgress = { updateProgress(it * EXTRACT_SHARE) },
                    run = ::extract
                )
                updateMessage(context.getString(R.string.cryo_unpack_finishing))
                RuntimesManager.installExtractedRuntime(jre.jreName, launcherRuntimeVersion)
                RuntimesManager.postPrepare(jre.jreName)
                updateProgress(1f)
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                //CorruptedInputException, EOFException e outros erros de leitura/gravação
                lastError = e
                Logger.warning(TAG, "Internal JRE unpack failed (${jre.jreName}, attempt $attempt/$MAX_ATTEMPTS)", e)
                if (isOutOfSpace(e)) break
            }
        }

        val error = lastError!!
        Logger.error("UnpackJre", "Internal JRE unpack failed", error)
        throw when {
            error is UnpackSpaceException -> error
            isOutOfSpace(error) -> UnpackSpaceException(spaceMessage(error) ?: context.getString(R.string.cryo_unpack_no_space_simple)).apply { initCause(error) }
            else -> IOException(
                context.getString(R.string.cryo_unpack_corrupt, MAX_ATTEMPTS) + "\n(" + (error.message ?: error.javaClass.simpleName) + ")",
                error
            )
        }
    }

    private fun needsInstall() = checkState().let { it == InstallableItem.State.NOT_STARTED || it == InstallableItem.State.PENDING }

    /** Extrai de uma vez os Java pedidos, cada um na pasta temporária dele (o destino só é trocado quando tudo terminou certo). */
    private suspend fun extract(groups: Set<String>, report: (String, Float) -> Unit) {
        val pack = CryoPack(context, JAVA_PACK); val native = nativePart()
        val parts = pack.parts.filter { !it.name.startsWith("bin-") || it.name == native }
        val jres = Jre.entries.filter { it.packGroup in groups }
        fun size(j: Jre) = parts.sumOf { it.groups[j.packGroup] ?: 0L }
        val folders = jres.associateWith { RuntimesManager.packDir(it.jreName) }
        folders.values.forEach { if (it.exists()) FileUtils.deleteDirectory(it) }
        checkFreeSpace(jres.sumOf { if (it == Jre.JRE_8) (size(it) * JAVA8_RATIO).toLong() else size(it) } + EXTRA_SPACE)
        try {
            pack.extract(parts, folders.entries.associate { (j, folder) ->
                val total = size(j).coerceAtLeast(1L); val done = AtomicLong()
                j.packGroup to CryoPack.Target(folder) { n -> report(j.packGroup, (done.addAndGet(n.toLong()).toFloat() / total).coerceAtMost(1f)) }
            })
        } catch (e: Throwable) {
            folders.values.forEach { runCatching { FileUtils.deleteDirectory(it) } }
            throw e
        }
    }

    /** Confere o espaço livre antes de extrair. */
    private fun checkFreeSpace(needed: Long) {
        val free = PathManager.DIR_MULTIRT.apply { mkdirs() }.usableSpace
        //0 = o sistema não informou; nesse caso segue e o erro de gravação (se houver) é tratado
        if (free in 1 until needed) {
            throw UnpackSpaceException(
                context.getString(
                    R.string.cryo_unpack_no_space,
                    android.text.format.Formatter.formatShortFileSize(context, needed),
                    android.text.format.Formatter.formatShortFileSize(context, free)
                )
            )
        }
    }

    private fun spaceMessage(e: Throwable): String? = generateSequence(e) { it.cause }.filterIsInstance<UnpackSpaceException>().firstOrNull()?.message

    private fun isOutOfSpace(e: Throwable): Boolean {
        var t: Throwable? = e
        while (t != null) {
            if (t is UnpackSpaceException) return true
            val msg = t.message.orEmpty()
            if ("ENOSPC" in msg || "No space left" in msg) return true
            t = t.cause
        }
        return false
    }

    companion object {
        /** o pacote dos Java dentro dos assets */
        const val JAVA_PACK = "runtimes/java"
        private const val EXTRACT_SHARE = 0.96f
        private val shared = SharedExtraction()
    }
}
