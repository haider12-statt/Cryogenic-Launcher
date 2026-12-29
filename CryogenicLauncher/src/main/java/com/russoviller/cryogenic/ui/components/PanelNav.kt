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

package com.russoviller.cryogenic.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.R

/**
 * O "voltar" das telas de dentro do menu flutuante. A tela aberta avisa com [PanelBack] e o cabeçalho do painel mostra um botão
 * grande, sempre no mesmo lugar, com o nome da tela ao lado. Fora do painel (no launcher), o botão aparece na própria tela.
 */
class PanelNav {
    internal class Entry(val title: () -> String, val enabled: () -> Boolean, val wide: () -> Boolean, val onBack: () -> Unit)
    internal val entries = mutableStateListOf<Entry>()
}

val LocalPanelNav = staticCompositionLocalOf<PanelNav?> { null }

/** Esta tela tem para onde voltar: [title] = o nome dela. O voltar do Android faz a mesma coisa. [wide] = precisa do painel largo. */
@Composable
fun PanelBack(title: String, modifier: Modifier = Modifier, enabled: Boolean = true, wide: Boolean = false, onBack: () -> Unit) {
    val nav = LocalPanelNav.current
    val name by rememberUpdatedState(title); val can by rememberUpdatedState(enabled); val large by rememberUpdatedState(wide); val back by rememberUpdatedState(onBack)
    BackHandler { if (can) back() }
    if (nav == null) {
        Row(modifier.padding(start = 8.dp, top = 6.dp, end = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CryoBackButton(enabled = enabled, onClick = onBack)
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = Color.White, maxLines = 2)
        }
        return
    }
    DisposableEffect(nav) {
        val entry = PanelNav.Entry({ name }, { can }, { large }, { back() })
        nav.entries += entry
        onDispose { nav.entries -= entry }
    }
}

/** O botão de voltar: cheio de cor, com a seta grande e a palavra escrita. */
@Composable
fun CryoBackButton(modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    Row(
        modifier = modifier
            .graphicsLayer { val s = if (pressed) 0.94f else 1f; scaleX = s; scaleY = s }
            .alpha(if (enabled) 1f else 0.45f)
            .height(42.dp)
            .clip(CircleShape)
            .cryoBackground(cryoGradient())
            .border(1.5.dp, Color.White.copy(alpha = 0.75f), CircleShape)
            .clickable(interactionSource = touch, indication = null, enabled = enabled, onClick = onClick)
            .padding(start = 12.dp, end = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(painterResource(R.drawable.ic_arrow_back), null, Modifier.size(24.dp), tint = CryoGlassColors.Deep)
        Text(stringResource(R.string.generic_back), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, color = CryoGlassColors.Deep, maxLines = 1)
    }
}
