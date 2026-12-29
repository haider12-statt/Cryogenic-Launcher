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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.assistant.AssistantBrain
import com.russoviller.cryogenic.assistant.VersionMenu
import com.russoviller.cryogenic.game.version.installed.Version
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.screens.content.elements.VersionIconImage

/** O menu das versões ([AssistantBrain.versionMenu]): sai das mãos dela e fica flutuando do lado, atrás do braço. */
@Composable
internal fun VersionMenuPanel(modifier: Modifier, finger: MenuFinger?, stage: () -> LayoutCoordinates?) {
    val menu = AssistantBrain.versionMenu
    //sumindo, ainda mostra o que estava aberto
    var last by remember { mutableStateOf<VersionMenu?>(null) }
    if (menu != null && menu !== last) last = menu
    AnimatedVisibility(visible = menu != null, modifier = modifier, enter = herMenuIn, exit = herMenuOut) { last?.let { VersionMenuContent(it, finger, stage) } }
}
internal val herMenuIn = fadeIn(tween(220)) + scaleIn(spring(dampingRatio = 0.72f, stiffness = 260f), initialScale = 0.18f, transformOrigin = TransformOrigin(0f, 0.36f))
internal val herMenuOut = fadeOut(tween(200)) + scaleOut(tween(260), targetScale = 0.60f, transformOrigin = TransformOrigin(0f, 0.36f))

@Composable
internal fun VersionMenuContent(menu: VersionMenu, finger: MenuFinger? = null, stage: () -> LayoutCoordinates? = { null }) {
    //onde está o botão Instalar: é para lá que o dedo dela vai
    val button = remember(menu) { arrayOfNulls<LayoutCoordinates>(1) }
    HerMenuPanel(menu, if (menu.kind == VersionMenu.Kind.PACK) "Zalith Optimized" else stringResource(R.string.cryo_home_versions), finger, stage, { menu.rows[it].id }, { button[0] }) { i, m, h ->
        VersionRow(menu, menu.rows[i], i == menu.target, m, h) { button[0] = it }
    }
}

@Composable
private fun VersionRow(menu: VersionMenu, row: VersionMenu.Row, chosen: Boolean, modifier: Modifier, height: Dp, onButton: (LayoutCoordinates) -> Unit) {
    val picked = chosen && menu.state != VersionMenu.State.LOOKING
    val button = picked && (menu.kind == VersionMenu.Kind.PACK || menu.state == VersionMenu.State.WORKING); val big = height > 64.dp
    GlassRow(
        name = row.name, height = height, modifier = modifier, lit = picked, dim = menu.state != VersionMenu.State.LOOKING && !chosen,
        icon = {
            when (val icon = row.icon ?: menu.icon) {
                is Version -> VersionIconImage(icon, Modifier.fillMaxSize(), fill = true)
                null -> Icon(painterResource(R.drawable.ic_bolt), null, Modifier.size(height * 0.38f), tint = CryoGlassColors.Ice)
                else -> AsyncImage(model = icon, contentDescription = null, modifier = Modifier.fillMaxSize())
            }
        }
    ) {
        //o botão nasce no lugar da nota, logo embaixo do nome: a mão dela alcança
        val under = animateFloatAsState(if (button) 0f else 1f, tween(140), label = "note")
        GlassNote(row.note, picked, Modifier.graphicsLayer { alpha = under.value })
        androidx.compose.animation.AnimatedVisibility(visible = button, enter = fadeIn(tween(160)) + scaleIn(spring(dampingRatio = 0.5f, stiffness = 420f), initialScale = 0.4f, transformOrigin = TransformOrigin(0f, 0.5f))) { RowButton(menu, big, Modifier.onPlaced(onButton)) }
    }
}

/** "Instalar" e, depois do toque dela, "Instalando…"; abrindo o jogo ele já nasce como "Abrindo…". */
@Composable
private fun RowButton(menu: VersionMenu, big: Boolean, modifier: Modifier) {
    val working = menu.state == VersionMenu.State.WORKING
    Row(
        modifier = modifier.height(if (big) 34.dp else 22.dp).clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(CryoGlassColors.IceSoft, CryoGlassColors.Aurora))).padding(horizontal = if (big) 14.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (big) 7.dp else 4.dp)
    ) {
        if (working) {
            val turn = rememberInfiniteTransition(label = "spin").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "turn")
            Canvas(Modifier.size(if (big) 15.dp else 11.dp).graphicsLayer { rotationZ = turn.value }) { drawArc(CryoGlassColors.Deep, 0f, 270f, false, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round)) }
        } else Icon(painterResource(R.drawable.ic_download), null, Modifier.size(if (big) 17.dp else 13.dp), tint = CryoGlassColors.Deep)
        Text(
            text = stringResource(if (!working) R.string.cryo_install else if (menu.kind == VersionMenu.Kind.PACK) R.string.cryo_menu_installing else R.string.cryo_menu_opening),
            style = if (big) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black, color = CryoGlassColors.Deep, maxLines = 1
        )
    }
}
