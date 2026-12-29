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

package com.russoviller.cryogenic.ui.screens.content.companion

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.assistant.AssistantBrain
import com.russoviller.cryogenic.assistant.PackMenu
import com.russoviller.cryogenic.ui.screens.content.settings.CursorPacks

/** quantos aparecem de uma vez para a pessoa escolher, um embaixo do outro */
private const val THIN_ROWS = 6

/**
 * O menu dos packs de setas ([AssistantBrain.packMenu]), que flutua do lado dela. [hers] = este é o lugar atrás dela, onde ficam os que ela mesma mexe;
 * o da pessoa escolher fica na frente, para dar para tocar.
 */
@Composable
internal fun PackMenuPanel(modifier: Modifier, hers: Boolean, finger: MenuFinger?, stage: () -> LayoutCoordinates?) {
    val menu = AssistantBrain.packMenu?.takeIf { (it.wanted != null) == hers }
    //sumindo, ainda mostra o que estava aberto
    var last by remember { mutableStateOf<PackMenu?>(null) }
    if (menu != null && menu !== last) last = menu
    AnimatedVisibility(visible = menu != null, modifier = modifier, enter = herMenuIn, exit = herMenuOut) { last?.let { PackMenuContent(it, finger, stage) } }
}

@Composable
internal fun PackMenuContent(menu: PackMenu, finger: MenuFinger? = null, stage: () -> LayoutCoordinates? = { null }) {
    if (menu.wanted == null) { PackChoice(menu); return }
    HerMenuPanel(menu, stringResource(R.string.cryo_packs_title), finger, stage, { menu.packs[it].id }) { i, m, h -> PackRow(menu, menu.packs[i], m, h, null) }
}

/** Quem escolhe é a pessoa: mais cartões de uma vez, e eles rolam com o dedo dela. */
@Composable
private fun PackChoice(menu: PackMenu) = BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = BiasAlignment(0f, -0.30f)) {
    val thin = maxWidth < 340.dp; val gap = if (thin) 6.dp else 8.dp; val rows = if (thin) menu.packs.size.coerceIn(3, THIN_ROWS) else 3
    val card = if (thin) ((maxHeight - 72.dp) / THIN_ROWS - gap).coerceIn(32.dp, 42.dp) else 58.dp
    Column(Modifier.fillMaxWidth().floating().herGlass(HerRadius, shade = 0.48f, halo = 1f, rim = 2.dp).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassTitle(stringResource(R.string.cryo_packs_title), null, Modifier.weight(1f))
            RoundIcon(R.drawable.ic_close) { AssistantBrain.closePacks() }
        }
        Box(Modifier.fillMaxWidth().height((card + gap) * rows - gap + 6.dp).clip(RoundedCornerShape(card / 2))) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (thin) 1 else 2), modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap), contentPadding = PaddingValues(vertical = 3.dp)
            ) { items(menu.packs, key = { it.id }) { pack -> PackRow(menu, pack, Modifier, card) { AssistantBrain.packPicked(pack) } } }
        }
    }
}

@Composable
private fun PackRow(menu: PackMenu, pack: CursorPacks.Pack, modifier: Modifier, height: Dp, onClick: (() -> Unit)?) {
    val context = LocalContext.current; val picked = menu.picked == pack.id; val using = menu.picked == null && pack.id == CursorPacks.inUse
    GlassRow(
        name = pack.name, height = height, modifier = modifier, lit = picked || using, dim = menu.picked != null && !picked, onClick = onClick,
        icon = {
            AsyncImage(
                modifier = Modifier.size(height * 0.52f), model = remember(pack.id) { ImageRequest.Builder(context).data(pack.cover).memoryCacheKey("cursorpack:${pack.id}").build() },
                contentDescription = null, filterQuality = FilterQuality.None
            )
        }
    ) {
        val slim = height < 44.dp
        GlassNote(if (using) (if (slim) "✓" else stringResource(R.string.cryo_packs_in_use)) else if (slim) pack.images.size.toString() else stringResource(R.string.cryo_packs_count, pack.images.size), picked || using)
    }
}
