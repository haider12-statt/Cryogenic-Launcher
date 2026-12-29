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

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Menus de fundo fechado e escuro, sem depender da opacidade escolhida para a interface: o texto claro aparece com qualquer
 * wallpaper atrás, até os bem claros. Com o Liquid Glass eles são de vidro, só que de um vidro mais escuro que o dos cartões.
 */
private fun dark(color: Color): Color = if (color.luminance() > 0.05f) lerp(color, Color.Black, 0.65f) else color

/** O fundo: o tom escuro do tema com um pouco de [accent] em cima. */
internal fun cryoSolid(accent: Color, tint: Float = 0.12f): Brush =
    Brush.verticalGradient(listOf(lerp(dark(CryoGlassColors.Navy), accent, tint), dark(CryoGlassColors.Deep)))

/** A borda desses menus. */
internal fun cryoSolidRim(accent: Color): Brush =
    Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.28f), CryoGlassColors.Aurora.copy(alpha = 0.65f)))

private val solidLiquid: Boolean get() = cryoLiquid && !CryoTheme.inGame

/**
 * O painel desses menus e botões. No Liquid Glass: aro claro, brilhos e aros de dentro como os outros vidros. [lens] = ele está direto
 * em cima do wallpaper, que aparece refratado nas bordas (nas janelas e por cima do escuro o vidro é só translúcido).
 */
internal fun Modifier.cryoSolidPanel(accent: Color, corner: Dp, tint: Float = 0.12f, border: Dp = 1.5.dp, lens: Boolean = false): Modifier {
    val shape = RoundedCornerShape(corner)
    if (!solidLiquid) return this.clip(shape).background(cryoSolid(accent, tint)).border(border, cryoSolidRim(accent), shape)
    val open = lens && CryoBackdrop.supported && CryoBackdrop.layer != null
    val look = GlassLook(
        top = lerp(dark(CryoGlassColors.Navy), accent, tint).copy(alpha = if (open) 0.70f else 0.90f),
        bottom = dark(CryoGlassColors.Deep).copy(alpha = if (open) 0.80f else 0.94f),
        frostTop = 0.10f, frostMiddle = 0.03f, frostBottom = 0.07f,
        sheenTop = 0.28f, sheenMiddle = 0.05f, sheenBottom = 0.22f,
        corner = 0.18f, ring = 0.20f, innerRing = 0.08f,
        ice = accent,
        rim = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.95f), accent.copy(alpha = 0.35f), accent.copy(alpha = 0.55f), Color.White.copy(alpha = 0.8f))),
        refracts = lens && CryoBackdrop.supported
    )
    return this.glassShadow(corner).clip(shape).glassPane(look, shape)
}

/** Um cartão dentro desses menus: no Liquid Glass, uma placa clara com aro. */
internal fun Modifier.cryoSolidTile(accent: Color, shape: Shape, fill: Brush = SolidColor(Color.White.copy(alpha = 0.05f))): Modifier =
    if (solidLiquid) this.ultraInset(shape, accent)
    else this.clip(shape).background(fill).border(1.dp, accent.copy(alpha = 0.30f), shape)

/** Botão redondo desses menus (fechar, abrir link). */
@Composable
internal fun CryoRoundAction(@DrawableRes icon: Int, label: String, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (solidLiquid) Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), accent.copy(alpha = 0.16f))) else SolidColor(accent.copy(alpha = 0.14f)))
            .border(1.dp, if (solidLiquid) cryoLiquidRim(0.75f) else SolidColor(accent.copy(alpha = 0.5f)), CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(painterResource(icon), label, Modifier.size(18.dp), tint = accent) }
}
