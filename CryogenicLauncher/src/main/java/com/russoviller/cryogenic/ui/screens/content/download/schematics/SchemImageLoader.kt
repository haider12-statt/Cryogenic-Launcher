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

package com.russoviller.cryogenic.ui.screens.content.download.schematics

import android.content.Context
import android.graphics.Bitmap
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import com.russoviller.cryogenic.path.IMAGE_LOADER_CLIENT
import com.russoviller.cryogenic.path.PathManager
import kotlinx.coroutines.Dispatchers
import okio.Path.Companion.toOkioPath

/**
 * Loader só das fotos dos schematics.
 *
 * Dentro do jogo o Minecraft ocupa quase toda a memória. Rolando rápido, o loader comum baixava e
 * decodificava dezenas de fotos grandes (algumas animadas) ao mesmo tempo, com um cache de até 160 MB,
 * e o Android matava o processo por falta de memória (o jogo fechava e voltava para a tela inicial).
 * Aqui: cache pequeno, poucos downloads e uma decodificação por vez, só o 1º quadro de imagens
 * animadas e, no jogo, bitmaps RGB_565 (metade da memória).
 */
object SchemImageLoader {
    @Volatile private var loader: ImageLoader? = null

    fun get(context: Context): ImageLoader = loader ?: synchronized(this) {
        loader ?: ImageLoader.Builder(context.applicationContext)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizeBytes(16L * 1024 * 1024)
                    .strongReferencesEnabled(true)
                    .weakReferencesEnabled(false)
                    .build()
            }
            .diskCachePolicy(CachePolicy.ENABLED)
            .diskCache {
                DiskCache.Builder()
                    .maxSizeBytes(96L * 1024 * 1024)
                    .directory(PathManager.DIR_IMAGE_CACHE.resolve("schematics").toOkioPath())
                    .build()
            }
            //sem decodificador animado: GIF/WebP animado vira só o 1º quadro (BitmapFactory)
            .components { add(KtorNetworkFetcherFactory(IMAGE_LOADER_CLIENT)) }
            .fetcherCoroutineContext(Dispatchers.IO.limitedParallelism(3))
            .decoderCoroutineContext(Dispatchers.Default.limitedParallelism(1))
            .build()
            .also { loader = it }
    }

    /** Pedido do tamanho certo; no jogo usa RGB_565 e bitmaps comuns (a GPU já está com o Minecraft). */
    fun request(context: Context, url: String, w: Int, h: Int, inGame: Boolean): coil3.request.ImageRequest =
        coil3.request.ImageRequest.Builder(context)
            .data(url)
            .size(w, h)
            .apply { if (inGame) { bitmapConfig(Bitmap.Config.RGB_565); allowHardware(false) } }
            .build()

    fun clearMemory() { loader?.memoryCache?.clear() }
}
