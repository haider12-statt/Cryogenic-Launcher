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

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.ui.components.CryoDialog as Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.CryoTonalButton
import com.russoviller.cryogenic.ui.components.LocalCryoGlassFixed
import com.russoviller.cryogenic.ui.components.MarqueeText
import com.russoviller.cryogenic.ui.components.SimpleAlertDialog
import com.russoviller.cryogenic.ui.components.SimpleEditDialog
import com.russoviller.cryogenic.ui.components.cryoGlass
import kotlinx.coroutines.launch

internal val PACK_CARD_HEIGHT = 60.dp

/** Um pack de setas: a seta principal dele, o nome e quantas tem. [picked] = acabou de ser escolhido. */
@Composable
internal fun PackCard(pack: CursorPacks.Pack, inUse: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)?, actions: @Composable () -> Unit = {}) {
    val context = LocalContext.current; val shape = RoundedCornerShape(18.dp)
    val line by animateColorAsState(if (inUse) CryoGlassColors.Aurora else CryoGlassColors.Ice.copy(alpha = 0.25f), label = "line")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(PACK_CARD_HEIGHT)
            .clip(shape)
            .background(
                if (inUse) Brush.verticalGradient(listOf(CryoGlassColors.IceSoft.copy(alpha = 0.5f), CryoGlassColors.Aurora.copy(alpha = 0.18f)))
                else Brush.verticalGradient(listOf(CryoGlassColors.Deep.copy(alpha = 0.75f), CryoGlassColors.Navy.copy(alpha = 0.75f)))
            )
            .border(if (inUse) 2.dp else 1.dp, line, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Color.Black.copy(alpha = 0.28f)), contentAlignment = Alignment.Center) {
            AsyncImage(
                modifier = Modifier.size(32.dp),
                model = remember(pack.id) { ImageRequest.Builder(context).data(pack.cover).memoryCacheKey("cursorpack:${pack.id}").build() },
                contentDescription = null,
                filterQuality = FilterQuality.None
            )
        }
        Column(Modifier.weight(1f)) {
            Text(text = pack.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = if (inUse) stringResource(R.string.cryo_packs_in_use) else stringResource(R.string.cryo_packs_count, pack.images.size),
                style = MaterialTheme.typography.labelSmall, color = if (inUse) CryoGlassColors.Aurora else CryoGlassColors.Ice, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        actions()
    }
}

@Composable
private fun PackAction(icon: Int, label: String, onClick: () -> Unit) {
    Box(Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), label, Modifier.size(17.dp), tint = CryoGlassColors.Ice)
    }
}

/** Todos os packs de setas guardados: tocar põe o tema inteiro no mouse; dá para trocar o nome, apagar e voltar às setas do Launcher. */
@Composable
internal fun SavedPacksDialog(onApplied: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { CursorPacks.load(context.applicationContext) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        CompositionLocalProvider(LocalCryoGlassFixed provides true) { SavedPacksPanel(onApplied, onDismiss) }
    }
}

@Composable
internal fun SavedPacksPanel(onApplied: () -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var renaming by remember { mutableStateOf<CursorPacks.Pack?>(null) }
    var deleting by remember { mutableStateOf<CursorPacks.Pack?>(null) }
    val packs = CursorPacks.packs
    Column(
        modifier = Modifier.padding(16.dp).fillMaxWidth(0.78f).cryoGlass(shape = RoundedCornerShape(24.dp), cornerRadius = 24.dp, window = true).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.cryo_packs_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black, brush = Brush.horizontalGradient(listOf(Color.White, CryoGlassColors.Ice)))
        )
        Text(
            text = stringResource(if (packs.isEmpty()) R.string.cryo_packs_empty else R.string.cryo_packs_hint),
            style = MaterialTheme.typography.labelSmall, color = CryoGlassColors.Frost.copy(alpha = 0.85f)
        )
        if (packs.isNotEmpty()) LazyVerticalGrid(
            columns = GridCells.Adaptive(230.dp), modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(packs, key = { it.id }) { pack ->
                PackCard(pack, inUse = pack.id == CursorPacks.inUse, onClick = { scope.launch { CursorPacks.apply(pack); onApplied() } }) {
                    PackAction(R.drawable.ic_edit_filled, stringResource(R.string.cryo_packs_rename)) { renaming = pack }
                    PackAction(R.drawable.ic_delete_outlined, stringResource(R.string.generic_delete)) { deleting = pack }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CryoTonalButton(modifier = Modifier.weight(1f), onClick = { scope.launch { CursorPacks.reset(); onApplied() } }) { MarqueeText(text = stringResource(R.string.cryo_packs_reset)) }
            CryoTonalButton(modifier = Modifier.weight(1f), onClick = onDismiss) { MarqueeText(text = stringResource(R.string.generic_close)) }
        }
    }
    renaming?.let { pack ->
        var name by remember(pack.id) { mutableStateOf(pack.name) }
        SimpleEditDialog(
            title = stringResource(R.string.cryo_packs_rename), value = name, onValueChange = { name = it.take(40) }, singleLine = true, isError = name.isBlank(),
            onDismissRequest = { renaming = null }, onConfirm = { if (name.isNotBlank()) { renaming = null; scope.launch { CursorPacks.rename(pack, name) } } }
        )
    }
    deleting?.let { pack ->
        SimpleAlertDialog(
            title = stringResource(R.string.cryo_packs_delete), text = stringResource(R.string.cryo_packs_delete_text, pack.name), confirmText = stringResource(R.string.generic_delete),
            onConfirm = { deleting = null; scope.launch { CursorPacks.delete(pack) } }, onDismiss = { deleting = null }
        )
    }
}
