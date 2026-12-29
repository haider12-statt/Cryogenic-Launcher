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

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.extras.CryoWallpaperLibrary
import com.russoviller.cryogenic.streamer.StreamExtrasStore
import java.io.File

/** Configuração da live em Compose state (um por processo), sempre gravada no arquivo compartilhado. */
object LiveConfigStore {
    var config by mutableStateOf(LiveConfig())
        private set
    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        reload(context)
    }

    fun reload(context: Context) {
        config = LiveConfig.load(context)
        loaded = true
    }

    /** Lê o arquivo de novo antes de mudar (o serviço também grava mic/volumes/bloqueio). */
    fun update(context: Context, change: (LiveConfig) -> LiveConfig) {
        val next = change(LiveConfig.load(context))
        config = next
        loaded = true
        LiveConfig.save(context, next)
        LiveClient.configChanged()
    }

    /**
     * Copia a imagem (PNG, JPG ou GIF) ou o vídeo escolhido para a pasta privada da live. O GIF e o vídeo ficam como vieram; o resto vira
     * PNG de até 1920 px. null = não deu para abrir.
     */
    fun importLockImage(context: Context, uri: Uri): String? {
        val dir = File(context.filesDir, "live").apply { mkdirs() }
        val name = "$LOCK_FILE${System.currentTimeMillis()}"
        return runCatching {
            if (isVideo(context, uri)) File(dir, "$name.mp4").takeIf { copyVideo(context, uri, it) }
            else if (StreamExtrasStore.isGif(context, uri)) File(dir, "$name.gif").takeIf { StreamExtrasStore.copyGif(context, uri, it) }
            else StreamExtrasStore.decodeScaled(context, uri, MAX_LOCK_SIDE)?.let { bitmap ->
                File(dir, "$name.png").takeIf { out -> out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }.also { bitmap.recycle() }
            }
        }.getOrNull()?.absolutePath
    }

    /** Pelo tipo que o Android informa ou pelo começo do arquivo (MP4 mandado por um gerenciador sem tipo). */
    private fun isVideo(context: Context, uri: Uri): Boolean {
        if (context.contentResolver.getType(uri)?.startsWith("video/", ignoreCase = true) == true) return true
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val head = ByteArray(8)
                input.read(head) == 8 && String(head, 4, 4, Charsets.US_ASCII) == "ftyp"
            }
        }.getOrNull() == true
    }

    /** false = grande demais, sem espaço, ou um arquivo sem imagem que dê para abrir. */
    private fun copyVideo(context: Context, uri: Uri, file: File): Boolean {
        val ok = runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(256 * 1024); var total = 0L
                    while (true) {
                        val n = input.read(buffer); if (n < 0) break
                        total += n
                        if (total > MAX_VIDEO_BYTES) throw java.io.IOException("Video too large")
                        out.write(buffer, 0, n)
                    }
                }
                lockFrame(file.absolutePath, 64) != null
            } ?: false
        }.getOrDefault(false)
        if (!ok) file.delete()
        return ok
    }

    /** Um quadro do vídeo, para mostrar nos cartões. */
    fun lockFrame(path: String, side: Int): Bitmap? = CryoWallpaperLibrary.decodeThumb(File(path), video = true, maxSide = side)

    /** Troca (ou tira, com vazio) a imagem de uma tela de bloqueio e apaga os arquivos que nenhuma delas usa mais. */
    fun setLockImage(context: Context, screen: LiveLock, path: String) {
        update(context) { it.withLockImage(screen, path) }
        val used = LiveLock.entries.map { config.lockImage(it) }
        File(context.filesDir, "live").listFiles()?.filter { it.name.startsWith(LOCK_FILE) && it.absolutePath !in used }?.forEach { it.delete() }
    }
    private const val LOCK_FILE = "privacy_"
    private const val MAX_LOCK_SIDE = 1920
    private const val MAX_VIDEO_BYTES = 500L * 1024 * 1024

    fun canDrawOverlays(context: Context): Boolean = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(context)

    fun overlayPermissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/**
 * Fluxo para começar a live: permissões (microfone/notificação) -> autorização de captura da tela
 * (tela inteira) -> serviço em primeiro plano.
 */
@Composable
fun rememberLiveStarter(): () -> Unit {
    val context = LocalContext.current
    val projectionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val intent = Intent(context, LiveService::class.java)
                .setAction(LiveService.ACTION_START)
                .putExtra(LiveService.EXTRA_RESULT_CODE, result.resultCode)
                .putExtra(LiveService.EXTRA_RESULT_DATA, result.data)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
                LiveClient.reconnect(context)
            }.onFailure {
                com.russoviller.cryogenic.utils.CryoToast.makeText(context, context.getString(R.string.cryo_live_error_start, it.message ?: ""), Toast.LENGTH_LONG).show()
            }
        } else {
            com.russoviller.cryogenic.utils.CryoToast.makeText(context, R.string.cryo_live_error_permission, Toast.LENGTH_SHORT).show()
        }
    }
    val requestProjection = remember(context) {
        {
            val pm = context.getSystemService(MediaProjectionManager::class.java)
            // Android 14+: pede a tela inteira (a live continua mostrando o celular quando o usuário sai do app)
            val intent = if (Build.VERSION.SDK_INT >= 34) {
                pm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            } else {
                pm.createScreenCaptureIntent()
            }
            runCatching { projectionLauncher.launch(intent) }.onFailure {
                com.russoviller.cryogenic.utils.CryoToast.makeText(context, R.string.cryo_live_error_permission, Toast.LENGTH_SHORT).show()
            }
            Unit
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // segue mesmo sem o microfone (só som interno) ou sem notificação
        requestProjection()
    }
    return remember(context) {
        {
            val config = LiveConfig.load(context)
            if (!config.isReady) {
                com.russoviller.cryogenic.utils.CryoToast.makeText(context, R.string.cryo_live_error_config, Toast.LENGTH_LONG).show()
            } else {
                val needed = buildList {
                    if (config.micEnabled && !granted(context, Manifest.permission.RECORD_AUDIO)) add(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= 33 && !granted(context, Manifest.permission.POST_NOTIFICATIONS)) add(Manifest.permission.POST_NOTIFICATIONS)
                }
                if (needed.isEmpty()) requestProjection() else permissionLauncher.launch(needed.toTypedArray())
            }
        }
    }
}

private fun granted(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
