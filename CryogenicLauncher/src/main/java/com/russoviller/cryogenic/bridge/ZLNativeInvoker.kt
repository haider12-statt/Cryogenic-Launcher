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

package com.russoviller.cryogenic.bridge

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context.CLIPBOARD_SERVICE
import android.os.Looper
import androidx.annotation.Keep
import androidx.core.net.toUri
import com.russoviller.cryogenic.BuildKeys
import com.russoviller.cryogenic.context.GlobalContext
import com.russoviller.cryogenic.game.launch.Launcher
import com.russoviller.cryogenic.utils.file.shareFile
import com.russoviller.cryogenic.utils.killProgress
import com.russoviller.cryogenic.utils.logging.Logger
import com.russoviller.cryogenic.utils.network.openLink
import java.io.File

private const val TAG = "ZLNativeInvoker"

@Keep
object ZLNativeInvoker {
    @JvmStatic
    var staticLauncher: Launcher? = null

    @Keep
    @JvmStatic
    fun openLink(link: String) {
        (GlobalContext as? Activity)?.let { activity ->
            Logger.info(TAG, "collect link: $link")
            activity.runOnUiThread {
                if (link.startsWith("file:")) {
                    val newLink = formatFilePath(link) ?: return@runOnUiThread
                    Logger.info(TAG, "open link: $newLink")

                    val file = File(newLink)
                    if (link.endsWith('/')) {
                        //可能是一个目录，创建并发起浏览目录请求
                        file.mkdirs()
                        staticLauncher?.openPath(file)
                    } else {
                        shareFile(activity, file)
                        Logger.info(TAG, "In-game Share File: ${file.absolutePath}")
                    }
                } else {
                    activity.openLink(link, "*/*")
                }
            }
        }
    }

    /**
     * 格式化文件路径
     */
    private fun formatFilePath(input: String): String? {
        return try {
            val uri = input.toUri()
            if (uri.scheme == "file") {
                uri.path
            } else {
                null
            }
        } catch (_: Exception) {
            when {
                input.startsWith("file:") -> {
                    input
                        .replace(Regex("^file:/+"), "/")
                        .replace("%20", " ")
                }
                else -> null
            }
        }
    }

    @Keep
    @JvmStatic
    fun querySystemClipboard() {
        (GlobalContext as? Activity)?.let { activity ->
            activity.runOnUiThread {
                val clipData = (activity.getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager)?.primaryClip ?: run {
                    ZLBridge.clipboardReceived(null, null)
                    return@runOnUiThread
                }
                val clipItemText = clipData.getItemAt(0).text ?: run {
                    ZLBridge.clipboardReceived(null, null)
                    return@runOnUiThread
                }
                ZLBridge.clipboardReceived(clipItemText.toString(), "plain")
            }
        }
    }

    @Keep
    @JvmStatic
    fun putClipboardData(data: String, mimeType: String) {
        (GlobalContext as? Activity)?.let { activity ->
            activity.runOnUiThread {
                val clipData = when (mimeType) {
                    "text/plain" -> ClipData.newPlainText(BuildKeys.LAUNCHER_IDENTIFIER, data)
                    "text/html" -> ClipData.newHtmlText(BuildKeys.LAUNCHER_IDENTIFIER, data, data)
                    else -> null
                }
                clipData?.let {
                    (activity.getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager)?.setPrimaryClip(it)
                }
            }
        }
    }

    @Keep
    @JvmStatic
    fun jvmExit(exitCode: Int, isSignal: Boolean) {
        val launcher = staticLauncher
        staticLauncher = null
        //parar os servidores locais espera as conexões acabarem (segundos): não pode segurar a tela
        launcher?.let { Thread({ runCatching { it.exit() } }, "CryoGameServers").apply { isDaemon = true }.start() }
        launcher?.onExit?.invoke(exitCode, isSignal)
        if (!returning) {
            killProgress()
            return
        }
        //quem encerra este processo é o Launcher, assim que aparece; isto é só para o caso de ele não conseguir
        Thread({ Thread.sleep(RETURN_TIMEOUT_MS); killProgress() }, "CryoGameExit").apply { isDaemon = true }.start()
        //se quem chamou foi o Java do jogo, ele não pode seguir em frente; se foi um botão, a tela precisa continuar viva
        if (Looper.myLooper() != Looper.getMainLooper()) holdUntilClosed()
    }

    /** Para a thread aqui até o processo acabar. */
    fun holdUntilClosed(): Nothing { while (true) Thread.sleep(1_000L) }

    /** A tela do jogo está fechando e o Launcher está aparecendo no lugar dela. */
    @JvmStatic
    @Volatile
    var returning = false

    private const val RETURN_TIMEOUT_MS = 5_000L
}
