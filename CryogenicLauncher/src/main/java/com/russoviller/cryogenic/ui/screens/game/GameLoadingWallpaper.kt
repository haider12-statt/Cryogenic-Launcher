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

package com.russoviller.cryogenic.ui.screens.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.ui.components.VideoPlayer
import com.russoviller.cryogenic.ui.components.cryoArtPainter
import com.russoviller.cryogenic.ui.screens.content.elements.BackgroundImage
import com.russoviller.cryogenic.utils.image.isImageFile
import com.russoviller.cryogenic.utils.video.isVideoFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Arquivo com a posição do vídeo do wallpaper principal, lido pelo Launcher e pelo jogo. */
fun mainWallpaperSyncFile(): java.io.File = java.io.File(PathManager.DIR_CACHE, "main_wallpaper_sync")

/** O quadro do vídeo em que a tela inicial parou. */
private fun stillOf(file: java.io.File): androidx.compose.ui.graphics.ImageBitmap? = runCatching {
    val at = mainWallpaperSyncFile().takeIf { it.isFile }?.readLines()?.getOrNull(1)?.toLongOrNull() ?: 0L
    val m = android.media.MediaMetadataRetriever()
    try {
        m.setDataSource(file.path); val sync = android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        (if (android.os.Build.VERSION.SDK_INT >= 27) m.getScaledFrameAtTime(at * 1000L, sync, 1280, 1280) else m.getFrameAtTime(at * 1000L, sync))?.asImageBitmap()
    } finally { m.release() }
}.getOrNull()

private enum class LoadingWallpaperKind { Unknown, Image, Video, Default }

/**
 * Tela de carregamento do jogo: mostra o wallpaper principal da tela inicial (imagem, GIF ou
 * vídeo com som, continuando do ponto em que parou na tela inicial; sem wallpaper próprio, o
 * padrão do Launcher) até o jogo desenhar o primeiro quadro, em vez da tela preta. Some com um fade e sai da composição (não pesa durante o jogo).
 */
@Composable
fun GameLoadingWallpaper(
    gameRendering: Boolean,
    modifier: Modifier = Modifier
) {
    var kind by remember { mutableStateOf(LoadingWallpaperKind.Unknown) }
    val file = PathManager.FILE_LAUNCHER_BACKGROUND
    LaunchedEffect(Unit) {
        kind = withContext(Dispatchers.IO) {
            runCatching {
                when {
                    !file.isFile -> LoadingWallpaperKind.Default
                    file.isImageFile() -> LoadingWallpaperKind.Image
                    file.isVideoFile() -> LoadingWallpaperKind.Video
                    else -> LoadingWallpaperKind.Default
                }
            }.getOrDefault(LoadingWallpaperKind.Default)
        }
    }
    val stamp = remember { file.lastModified() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val modest = remember { com.russoviller.cryogenic.utils.platform.modestDevice(context) }
    var still by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(kind) { if (modest && kind == LoadingWallpaperKind.Video) still = withContext(Dispatchers.IO) { stillOf(file) } }
    //segurança: se o aviso de "primeiro quadro" não vier (ex.: tela recriada com o jogo já
    //rodando), o contador de FPS do jogo também tira o wallpaper
    var framesSeen by remember { mutableStateOf(false) }
    LaunchedEffect(gameRendering) {
        while (!gameRendering && !framesSeen) {
            if (runCatching { org.lwjgl.glfw.CallbackBridge.getCurrentFps() }.getOrDefault(0) > 0) framesSeen = true
            else kotlinx.coroutines.delay(300L)
        }
    }

    AnimatedVisibility(
        modifier = modifier,
        visible = !gameRendering && !framesSeen && kind != LoadingWallpaperKind.Unknown,
        enter = fadeIn(tween(250)),
        exit = fadeOut(tween(700))
    ) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            when (kind) {
                LoadingWallpaperKind.Image -> BackgroundImage(
                    modifier = Modifier.fillMaxSize(),
                    imageFile = file,
                    refreshTrigger = stamp
                )
                //aparelho simples: decodificar o vídeo disputava com o Java justo na hora mais pesada; fica a imagem de onde ele parou
                LoadingWallpaperKind.Video -> if (modest) still?.let {
                    Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else VideoPlayer(
                    videoUri = android.net.Uri.fromFile(file),
                    modifier = Modifier.fillMaxSize(),
                    muted = false,
                    //mesmo volume e mesma posição do wallpaper da tela inicial
                    volume = com.russoviller.cryogenic.setting.AllSettings.videoBackgroundVolume.state / 100f,
                    syncFile = mainWallpaperSyncFile()
                )
                else -> Image(
                    modifier = Modifier.fillMaxSize(),
                    painter = cryoArtPainter(R.drawable.img_cryo_wallpaper),
                    contentDescription = null,
                    contentScale = ContentScale.Crop
                )
            }
            //escurece um pouco para o cartão de carregamento e os botões ficarem legíveis
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.45f))
                        )
                    )
            )
        }
    }
}
