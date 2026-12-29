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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.ui.components.CryoDialog as Dialog
import androidx.compose.ui.window.DialogProperties
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.extras.SavedWallpaper
import com.russoviller.cryogenic.extras.SavedWallpapers
import com.russoviller.cryogenic.extras.WallpaperSlot
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.CryoIconOrb
import com.russoviller.cryogenic.ui.components.CryoRoundAction
import com.russoviller.cryogenic.ui.components.IconTextButton
import com.russoviller.cryogenic.ui.components.cryoSolidPanel
import com.russoviller.cryogenic.ui.screens.content.home.CountPill
import com.russoviller.cryogenic.ui.screens.content.home.EmptyNote
import com.russoviller.cryogenic.ui.screens.content.home.SavedWallpaperGrid
import com.russoviller.cryogenic.ui.screens.content.home.SavingMark
import com.russoviller.cryogenic.ui.screens.content.home.TallWallpaperTile
import com.russoviller.cryogenic.ui.screens.content.home.rememberWallpaperThumb
import com.russoviller.cryogenic.viewmodel.LocalBackgroundViewModel

/**
 * O cartão "Plano de fundo do Launcher" em duas metades: a da esquerda abre a galeria (com o botão de resetar nela)
 * e a da direita abre o menu dos wallpapers principais salvos.
 */
@Composable
internal fun MainWallpaperCard(
    canReset: Boolean,
    onPick: () -> Unit,
    onReset: () -> Unit,
    onOpenSaved: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) { SavedWallpapers.refresh() }
    val saved = SavedWallpapers.lists[WallpaperSlot.MAIN].orEmpty()
    val pick = @Composable { half: Modifier ->
        Half(onClick = onPick, modifier = half) {
            HalfText(
                title = stringResource(R.string.settings_launcher_background_title),
                summary = stringResource(R.string.cryo_background_pick),
                modifier = Modifier.weight(1f)
            )
            AnimatedVisibility(visible = canReset) {
                IconTextButton(
                    painter = painterResource(R.drawable.ic_restart_alt),
                    text = stringResource(R.string.generic_reset),
                    onClick = onReset
                )
            }
        }
    }
    val open = @Composable { half: Modifier ->
        Half(onClick = onOpenSaved, modifier = half) {
            SavedStack(saved)
            HalfText(
                title = stringResource(R.string.cryo_saved_wallpapers),
                summary = stringResource(R.string.cryo_saved_wallpapers_open),
                modifier = Modifier.weight(1f)
            )
            Icon(painterResource(R.drawable.ic_keyboard_arrow_right), null, Modifier.size(22.dp), tint = CryoGlassColors.Ice)
        }
    }
    val space = Arrangement.spacedBy(10.dp)
    //em tela estreita as metades ficam uma embaixo da outra
    if (LocalConfiguration.current.screenWidthDp >= 560) {
        Row(modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(10.dp), horizontalArrangement = space) {
            pick(Modifier.weight(1f).fillMaxHeight())
            open(Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        Column(modifier.fillMaxWidth().padding(10.dp), verticalArrangement = space) {
            pick(Modifier.fillMaxWidth())
            open(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Half(onClick: () -> Unit, modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(CryoGlassColors.Ice.copy(alpha = 0.08f))
            .border(1.dp, Brush.linearGradient(listOf(CryoGlassColors.Ice.copy(alpha = 0.6f), CryoGlassColors.Ice.copy(alpha = 0.2f))), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
private fun HalfText(title: String, summary: String, modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall, color = Color.White)
        Text(
            text = summary,
            style = MaterialTheme.typography.labelSmall,
            color = CryoGlassColors.Frost.copy(alpha = 0.85f),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Os últimos wallpapers salvos, um por cima do outro. */
@Composable
private fun SavedStack(items: List<SavedWallpaper>) {
    if (items.isEmpty()) {
        CryoIconOrb(R.drawable.ic_image_filled, size = 42)
        return
    }
    val shape = RoundedCornerShape(9.dp)
    val top = items.take(3)
    Box(Modifier.width((64 + 9 * (top.size - 1)).dp)) {
        top.withIndex().reversed().forEach { (i, item) ->
            val thumb = rememberWallpaperThumb(item, 320)
            Box(
                Modifier
                    .offset(x = (9 * i).dp)
                    .graphicsLayer { val k = 1f - 0.12f * i; scaleX = k; scaleY = k }
                    .size(64.dp, 36.dp)
                    .clip(shape)
                    .background(CryoGlassColors.Deep)
                    .border(1.dp, Color.White.copy(alpha = 0.55f), shape)
            ) { thumb?.let { Image(it.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
        }
    }
}

/** O menu dos wallpapers principais salvos: 2 por linha, tocar usa e fecha, segurar mostra a lixeira. */
@Composable
internal fun SavedMainWallpapersDialog(onDismiss: () -> Unit) {
    val background = LocalBackgroundViewModel.current
    LaunchedEffect(Unit) { SavedWallpapers.refresh() }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        SavedMainWallpapersPanel(
            onUse = {
                SavedWallpapers.use(WallpaperSlot.MAIN, it, background)
                onDismiss()
            },
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun SavedMainWallpapersPanel(onUse: (SavedWallpaper) -> Unit, onDismiss: () -> Unit) {
    val items = SavedWallpapers.lists[WallpaperSlot.MAIN].orEmpty()
    val accent = CryoGlassColors.Ice
    Column(
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .fillMaxHeight(0.94f)
            .cryoSolidPanel(accent, corner = 26.dp)
            .padding(top = 14.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CryoIconOrb(R.drawable.ic_image_filled, size = 40, accent = accent)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.cryo_saved_wallpapers_main),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black, brush = Brush.horizontalGradient(listOf(Color.White, accent)))
                    )
                    SavingMark()
                    CountPill(items.size)
                }
                Text(
                    text = stringResource(if (SavedWallpapers.noSpace) R.string.cryo_saved_wallpapers_no_space else R.string.cryo_saved_wallpapers_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (SavedWallpapers.noSpace) Color(0xFFFFB4C0) else CryoGlassColors.Frost.copy(alpha = 0.88f)
                )
            }
            CryoRoundAction(R.drawable.ic_close, stringResource(R.string.generic_close), accent, onDismiss)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (items.isEmpty()) EmptyNote(Modifier.align(Alignment.Center))
            else SavedWallpaperGrid(
                slot = WallpaperSlot.MAIN,
                items = items,
                padding = PaddingValues(16.dp),
                gap = 14.dp,
                onUse = onUse
            ) { item, state -> TallWallpaperTile(item, state, Modifier.fillMaxWidth().aspectRatio(16f / 9f)) }
        }
    }
}
