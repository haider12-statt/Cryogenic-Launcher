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

package com.russoviller.cryogenic.ui.screens.content.home

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.extras.SavedWallpaper
import com.russoviller.cryogenic.extras.SavedWallpapers
import com.russoviller.cryogenic.extras.WallpaperSlot
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.cryoBackground
import com.russoviller.cryogenic.ui.components.cryoGradient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/** O que um quadro do menu mostra e o que ele faz: tocar usa o wallpaper, segurar mostra a lixeira no canto. */
internal class WallpaperTileState(
    val inUse: Boolean,
    val trash: Boolean,
    val onTap: () -> Unit,
    val onHold: () -> Unit,
    val onDelete: () -> Unit
)

/** Qual wallpaper está com a lixeira à mostra (um por vez). */
internal class Trash {
    private var id by mutableStateOf<String?>(null)

    @Composable
    fun of(item: SavedWallpaper, slot: WallpaperSlot, onUse: (SavedWallpaper) -> Unit): WallpaperTileState {
        val haptic = LocalHapticFeedback.current
        return WallpaperTileState(
            inUse = SavedWallpapers.shown[slot] == item.id,
            trash = id == item.id,
            //com a lixeira à mostra, tocar no wallpaper só esconde ela
            onTap = { if (id == item.id) id = null else onUse(item) },
            onHold = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                id = item.id
            },
            onDelete = {
                id = null
                SavedWallpapers.delete(slot, item)
            }
        )
    }
}

@Composable
internal fun rememberTrash(): Trash = remember { Trash() }

/** Wallpaper 16:9 no menu da tela inicial: ele inteiro à esquerda e, no resto, ele mesmo desfocado com o tipo e o tamanho. */
@Composable
internal fun WideWallpaperTile(item: SavedWallpaper, state: WallpaperTileState, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    val thumb = rememberWallpaperThumb(item, 640)
    Tile(state, shape, modifier) {
        thumb?.let {
            Image(it.soft, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(CryoGlassColors.Deep.copy(alpha = 0.55f)))
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.fillMaxHeight().aspectRatio(16f / 9f).clip(shape)) { ThumbImage(thumb, item) }
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(painterResource(item.kindIcon), null, Modifier.size(18.dp), tint = CryoGlassColors.Ice)
                    Text(
                        text = stringResource(item.kindName),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = remember(item.bytes) { shortSize(item.bytes) },
                    style = MaterialTheme.typography.labelMedium,
                    color = CryoGlassColors.Frost,
                    maxLines = 1
                )
                if (state.inUse) InUsePill()
            }
        }
    }
}

/** Wallpaper que ocupa o quadro inteiro: os 9:16 da tela inicial e os principais. */
@Composable
internal fun TallWallpaperTile(item: SavedWallpaper, state: WallpaperTileState, modifier: Modifier = Modifier) {
    Tile(state, RoundedCornerShape(22.dp), modifier) {
        ThumbImage(rememberWallpaperThumb(item, 1080), item)
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(painterResource(item.kindIcon), null, Modifier.size(14.dp), tint = Color.White)
            Text(
                text = stringResource(item.kindName),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
        }
        if (state.inUse) InUsePill(Modifier.align(Alignment.TopStart).padding(10.dp))
    }
}

/** Moldura de todos os quadros: toque, segurar, borda e a lixeira no canto. */
@Composable
private fun Tile(state: WallpaperTileState, shape: Shape, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val onHold by rememberUpdatedState(state.onHold)
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val scale by animateFloatAsState(
        if (pressed || state.trash) 0.97f else 1f,
        spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "wallpaperTile"
    )
    val rim = if (state.inUse) cryoGradient() else Brush.linearGradient(listOf(CryoGlassColors.Ice.copy(alpha = 0.55f), CryoGlassColors.Ice.copy(alpha = 0.18f)))
    Box(modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(CryoGlassColors.Deep)
                .combinedClickable(
                    interactionSource = touch,
                    indication = null,
                    role = Role.Button,
                    onLongClickLabel = stringResource(R.string.generic_delete),
                    onLongClick = state.onHold,
                    onClick = state.onTap
                )
                //segurar logo depois de arrastar: o toque que para a lista não chega ao clique acima
                .onGloballyPositioned { place[0] = it }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val first = awaitTouch()
                        if (first.stoppedPage && heldStill(first, viewConfiguration.longPressTimeoutMillis) { place[0] }) {
                            onHold()
                            swallowUntilUp()
                        }
                    }
                },
            content = content
        )
        Box(Modifier.matchParentSize().border(if (state.inUse) 2.5.dp else 1.5.dp, rim, shape))
        AnimatedVisibility(
            visible = state.trash,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
            enter = fadeIn(tween(120)) + scaleIn(spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), initialScale = 0.3f),
            exit = fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.4f)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(Color(0xFFFF6B81), Color(0xFFE0314F))))
                    .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                    .clickable(role = Role.Button, onClick = state.onDelete),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(R.drawable.ic_delete_filled), stringResource(R.string.generic_delete), Modifier.size(24.dp), tint = Color.White)
            }
        }
    }
}

@Composable
private fun InUsePill(modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(50)).cryoBackground(cryoGradient()).padding(horizontal = 9.dp, vertical = 2.dp)) {
        Text(
            text = stringResource(R.string.cryo_versions_in_use),
            style = MaterialTheme.typography.labelSmall.copy(shadow = null),
            fontWeight = FontWeight.Black,
            color = CryoGlassColors.Deep,
            maxLines = 1
        )
    }
}

@Composable
private fun BoxScope.ThumbImage(thumb: WallpaperThumb?, item: SavedWallpaper) {
    if (thumb == null) {
        Icon(painterResource(item.kindIcon), null, Modifier.align(Alignment.Center).size(28.dp), tint = CryoGlassColors.Ice.copy(alpha = 0.6f))
        return
    }
    Image(thumb.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
}

private val SavedWallpaper.kindIcon: Int
    get() = if (video) R.drawable.ic_movie_filled else R.drawable.ic_image_filled
private val SavedWallpaper.kindName: Int
    get() = when {
        video -> R.string.cryo_presets_slot_video
        gif -> R.string.cryo_saved_wallpapers_gif
        else -> R.string.cryo_presets_slot_image
    }

private fun shortSize(bytes: Long): String {
    val mb = bytes / (1024f * 1024f)
    return if (mb >= 1f) "%.1f MB".format(mb) else "${max(1L, bytes / 1024L)} KB"
}

/** Miniatura de um wallpaper salvo e a versão desfocada dela. */
internal class WallpaperThumb(val image: ImageBitmap, val soft: ImageBitmap, val kb: Int)

/** As miniaturas dos menus ficam na memória só até este limite. */
private object WallpaperThumbs : LruCache<String, WallpaperThumb>(28 * 1024) {
    override fun sizeOf(key: String, value: WallpaperThumb): Int = value.kb

    fun load(file: File, side: Int): WallpaperThumb? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= side) sample *= 2
        val image = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        //desfoque barato, igual em qualquer Android: quase sem pontos e esticado de volta com suavização
        val tiny = Bitmap.createScaledBitmap(image, 14, max(1, 14 * image.height / image.width), true)
        val soft = Bitmap.createScaledBitmap(tiny, 140, 10 * tiny.height, true)
        WallpaperThumb(image.asImageBitmap(), soft.asImageBitmap(), (image.allocationByteCount + soft.allocationByteCount) / 1024)
    }.getOrNull()
}

/** Launcher fora da tela: as miniaturas saem da memória. */
internal fun clearWallpaperThumbs() = WallpaperThumbs.evictAll()

@Composable
internal fun rememberWallpaperThumb(item: SavedWallpaper, side: Int): WallpaperThumb? {
    val key = "${item.id}:$side"
    return produceState(WallpaperThumbs.get(key), key) {
        if (value == null) value = withContext(Dispatchers.IO) {
            WallpaperThumbs.load(SavedWallpapers.thumb(item), side)?.also { WallpaperThumbs.put(key, it) }
        }
    }.value
}
