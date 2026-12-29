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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily

class CryoTab(
    val icon: @Composable () -> Unit,
    val label: String,
    val selected: Boolean,
    val onClick: () -> Unit,
    /** Contador opcional ao lado do nome (ex.: quantidade de mods na pasta). */
    val badge: String? = null
)

val CryoShardShape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)

@Composable
fun CryoTabStrip(
    tabs: List<CryoTab>,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        val blob = if (cryoLiquid) remember { LiquidBlob(vertical = false) } else null
        blob?.Animate()
        val blobColors = CryoTheme.spec.gradient ?: listOf(CryoGlassColors.IceSoft, CryoGlassColors.Ice, CryoGlassColors.Aurora)
        val blobGlow = CryoGlassColors.Ice
        Row(
            modifier = Modifier
                .cryoGlass(shape = CircleShape, glow = false, cornerRadius = 24.dp)
                .horizontalScroll(rememberScrollState())
                .padding(4.dp)
                .then(if (blob != null) Modifier.liquidBlob(blob, blobColors, blobGlow) else Modifier),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, tab -> CryoDockTab(index, tab, blob) }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CryoDockTab(index: Int, tab: CryoTab, blob: LiquidBlob? = null) {
    val fill by animateFloatAsState(if (tab.selected) 1f else 0f, label = "tab_fill")
    val interaction = remember { MutableInteractionSource() }
    val liquid = blob != null
    //A aba escolhida sempre fica visível na faixa (rola sozinha até ela)
    val bring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    LaunchedEffect(tab.selected) { if (tab.selected) runCatching { bring.bringIntoView() } }
    Row(
        modifier = Modifier
            .then(Modifier.bringIntoViewRequester(bring))
            .liquidBlobTarget(blob, tab.selected)
            .height(36.dp)
            .cryoLiquidPress(interaction)
            .then(if (tab.selected && !liquid) Modifier.cryoGlow(18.dp, selected = true, strength = 0.8f) else Modifier)
            .clip(CircleShape)
            .then(if (fill > 0f && !liquid) Modifier.cryoBackground(cryoGradient(), alpha = fill) else Modifier)
            .border(
                1.dp,
                if (tab.selected && !liquid) Brush.linearGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.12f)))
                else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)),
                CircleShape
            )
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = tab.onClick)
            .padding(start = 4.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    if (tab.selected) CryoGlassColors.Deep.copy(alpha = 0.85f)
                    else CryoGlassColors.Ice.copy(alpha = 0.10f)
                )
                .border(1.dp, CryoGlassColors.Ice.copy(alpha = if (tab.selected) 0.9f else 0.25f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            CompositionLocalProvider(
                LocalContentColor provides if (tab.selected) CryoGlassColors.Ice else CryoGlassColors.Frost.copy(alpha = 0.85f)
            ) {
                Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                    tab.icon()
                }
            }
        }
        Column(verticalArrangement = Arrangement.Center) {
            Text(
                text = "%02d".format(index + 1),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.sp,
                    lineHeight = 9.sp,
                    letterSpacing = 1.5.sp,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    shadow = null
                ),
                color = if (tab.selected) CryoGlassColors.Deep.copy(alpha = 0.7f) else CryoGlassColors.Ice.copy(alpha = 0.7f),
                maxLines = 1
            )
            Text(
                text = tab.label,
                maxLines = 1,
                style = if (tab.selected) MaterialTheme.typography.labelLarge.copy(shadow = null, lineHeight = 15.sp) else MaterialTheme.typography.labelLarge.copy(lineHeight = 15.sp),
                fontWeight = if (tab.selected) FontWeight.Black else FontWeight.SemiBold,
                color = if (tab.selected) CryoGlassColors.Deep else CryoGlassColors.Frost
            )
        }
        tab.badge?.let { badge ->
            Text(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (tab.selected) CryoGlassColors.Deep.copy(alpha = 0.85f)
                        else CryoGlassColors.Ice.copy(alpha = 0.16f)
                    )
                    .padding(horizontal = 7.dp, vertical = 1.dp),
                text = badge,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    shadow = null
                ),
                fontWeight = FontWeight.Black,
                color = CryoGlassColors.Ice,
                maxLines = 1
            )
        }
    }
}

@Composable
fun CryoSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 4.dp, height = 18.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(CryoGlassColors.Ice, CryoGlassColors.Aurora)))
        )
        Spacer(Modifier.width(10.dp))
        Text(
            modifier = Modifier.weight(1f),
            text = title.uppercase(),
            style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 2.sp),
            fontWeight = FontWeight.Black,
            color = Color.White
        )
        action?.invoke()
    }
}
