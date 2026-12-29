/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.russoviller.cryogenic.ui.screens.content.versions.export

import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.russoviller.cryogenic.BuildKeys
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.game.download.assets.platform.Platform
import com.russoviller.cryogenic.game.version.export.PackType
import com.russoviller.cryogenic.ui.base.BaseScreen
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.animated
import com.russoviller.cryogenic.ui.components.cryoGlassGem
import com.russoviller.cryogenic.ui.components.cryoGlassTile
import com.russoviller.cryogenic.ui.components.cryoLiquidPress
import com.russoviller.cryogenic.ui.components.cryoSmokedGlass
import com.russoviller.cryogenic.ui.components.rememberAnimatedContext
import com.russoviller.cryogenic.ui.components.safeRadialGradient
import com.russoviller.cryogenic.ui.screens.NestedNavKey
import com.russoviller.cryogenic.ui.screens.NormalNavKey
import com.russoviller.cryogenic.ui.screens.TitledNavKey

/**
 * 整合包导出类型选择页
 */
@Composable
fun ExportTypeSelectScreen(
    mainScreenKey: TitledNavKey?,
    exportScreenKey: TitledNavKey?,
    onTypeSelect: (PackType) -> Unit
) {
    BaseScreen(
        levels1 = listOf(
            Pair(NestedNavKey.VersionExport::class.java, mainScreenKey)
        ),
        Triple(NormalNavKey.VersionExports.SelectType, exportScreenKey, false)
    ) { isVisible ->
        ExportTypeContent(onTypeSelect, Modifier.animated(rememberAnimatedContext(isVisible = isVisible)))
    }
}

/** A luz de cada formato, vinda da logo dele. */
private val ChestLight = Color(0xFFFFB95E)
private val ModrinthLight = Color(0xFF1BD96A)
private val CurseForgeLight = Color(0xFFFF7A3D)

/** À esquerda, o que conferir antes; à direita, um cartão de vidro para cada formato. */
@Composable
internal fun ExportTypeContent(onTypeSelect: (PackType) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.width(244.dp).fillMaxHeight().cryoSmokedGlass(22.dp, depth = 0.95f).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(Modifier.padding(bottom = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(42.dp).cryoGlassGem(13.dp), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_folder_zip_filled), null, Modifier.size(24.dp), tint = CryoGlassColors.Deep)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.cryo_export_title), color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.cryo_export_before), color = lerp(CryoGlassColors.Ice, Color.White, 0.25f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            listOf(R.string.versions_export_tip_1, R.string.versions_export_tip_2, R.string.versions_export_tip_3, R.string.versions_export_tip_4, R.string.versions_export_tip_5).forEach { tip ->
                Row(Modifier.fillMaxWidth().cryoGlassTile(14.dp).padding(horizontal = 10.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Icon(painterResource(R.drawable.ic_cryo_snowflake), null, Modifier.padding(top = 1.dp).size(14.dp), tint = CryoGlassColors.Ice)
                    Text(stringResource(tip), Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.height(36.dp).cryoSmokedGlass(18.dp, depth = 1.10f, glow = false).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(Modifier.size(28.dp).cryoGlassGem(14.dp), contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_file_export_outlined), null, Modifier.size(17.dp), tint = CryoGlassColors.Deep) }
                //o texto antigo terminava em "// EXPORT", do visual que saiu
                Text(stringResource(R.string.cryo_export_choose).substringBefore("//").trim(), color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val common = stringResource(R.string.versions_export_type_summary_common)
                FormatCard(painterResource(R.drawable.img_chest), ChestLight, ".zip", stringResource(R.string.versions_export_type_mcbbs), stringResource(R.string.versions_export_type_mcbbs_summary, BuildKeys.LAUNCHER_SHORT_NAME)) { onTypeSelect(PackType.MCBBS) }
                FormatCard(painterResource(R.drawable.img_platform_modrinth), ModrinthLight, ".mrpack", stringResource(R.string.versions_export_type_modrinth), common) { onTypeSelect(PackType.Modrinth) }
                if (Platform.CURSEFORGE.isEnabled) {
                    FormatCard(painterResource(R.drawable.img_platform_curseforge), CurseForgeLight, ".zip", stringResource(R.string.versions_export_type_curseforge), common) { onTypeSelect(PackType.CurseForge) }
                }
            }
        }
    }
}

/** Um formato: a logo acesa, o nome, quem consegue abrir e, embaixo, o botão com o tipo do arquivo. O cartão inteiro é o botão. */
@Composable
private fun RowScope.FormatCard(icon: Painter, light: Color, extension: String, title: String, summary: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .cryoLiquidPress(interaction)
            .cryoSmokedGlass(22.dp, depth = 1.05f)
            .drawWithCache {
                val glow = safeRadialGradient(listOf(light.copy(alpha = 0.42f), light.copy(alpha = 0.10f), Color.Transparent), Offset(size.width / 2f, 0f), size.width * 1.05f)
                onDrawBehind { drawRect(glow) }
            }
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(Modifier.padding(top = 4.dp).size(68.dp).cryoGlassTile(20.dp, accent = light), contentAlignment = Alignment.Center) {
            Image(icon, null, Modifier.size(42.dp), contentScale = ContentScale.Fit)
        }
        Text(title, Modifier.fillMaxWidth(), color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(summary, Modifier.fillMaxWidth().weight(1f), color = Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = TextOverflow.Ellipsis)
        Row(
            Modifier.fillMaxWidth().height(40.dp).cryoGlassGem(20.dp, lerp(light, Color.White, 0.22f), light).padding(start = 15.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(extension, Modifier.weight(1f), color = Color(0xFF0B0F14), style = MaterialTheme.typography.titleSmall.copy(shadow = null), fontWeight = FontWeight.Black, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 15.sp, stepSize = 0.5.sp))
            Icon(painterResource(R.drawable.ic_keyboard_arrow_right), null, Modifier.size(22.dp), tint = Color(0xFF0B0F14))
        }
        Spacer(Modifier.height(0.dp))
    }
}
