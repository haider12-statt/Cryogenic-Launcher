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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.game.version.export.data.FileSelectionData
import com.russoviller.cryogenic.game.version.export.data.Selected
import com.russoviller.cryogenic.game.version.installed.Version
import com.russoviller.cryogenic.ui.base.BaseScreen
import com.russoviller.cryogenic.ui.components.CryoButton
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.animated
import com.russoviller.cryogenic.ui.components.cryoGlassGem
import com.russoviller.cryogenic.ui.components.cryoGlassTile
import com.russoviller.cryogenic.ui.components.cryoLiquid
import com.russoviller.cryogenic.ui.components.cryoSmokedGlass
import com.russoviller.cryogenic.ui.components.rememberAnimatedContext
import com.russoviller.cryogenic.ui.screens.NestedNavKey
import com.russoviller.cryogenic.ui.screens.NormalNavKey
import com.russoviller.cryogenic.ui.screens.TitledNavKey

/**
 * 选择要导出的文件
 * @param onFinish 完成文件选择
 */
@Composable
fun ExportSelectFilesScreen(
    allFiles: List<FileSelectionData>,
    selectedFiles: Boolean,
    selectedCount: Int,
    onRefreshRootSelect: () -> Unit,
    isSelectingFolder: Boolean,
    isRefreshingFiles: Boolean,
    mainScreenKey: TitledNavKey?,
    exportScreenKey: TitledNavKey?,
    version: Version,
    backToMainScreen: () -> Unit,
    onFinish: () -> Unit
) {
    if (!version.isValid()) {
        backToMainScreen()
        return
    }

    BaseScreen(
        levels1 = listOf(
            Pair(NestedNavKey.VersionExport::class.java, mainScreenKey)
        ),
        Triple(NormalNavKey.VersionExports.SelectFiles, exportScreenKey, false)
    ) { isVisible ->
        ExportFilesPanel(
            files = allFiles,
            count = selectedCount,
            loading = isRefreshingFiles,
            canExport = !isSelectingFolder && selectedFiles,
            onSelect = { items, state ->
                items.forEach { it.updateSelectState(state) }
                onRefreshRootSelect()
            },
            onExport = onFinish,
            modifier = Modifier.animated(rememberAnimatedContext(isVisible = isVisible))
        )
    }
}

private val RowShape = RoundedCornerShape(14.dp)
private val BoxShape = RoundedCornerShape(8.dp)

/** Os arquivos que vão para o pacote. É uma lista para ler em cima de qualquer wallpaper: vidro fumê no Liquid Glass, painel fechado sem ele. */
@Composable
internal fun ExportFilesPanel(
    files: List<FileSelectionData>,
    count: Int,
    loading: Boolean,
    canExport: Boolean,
    onSelect: (List<FileSelectionData>, Selected) -> Unit,
    onExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ice = CryoGlassColors.Ice; val deep = CryoGlassColors.Deep
    var refreshExpand by remember { mutableStateOf(false) }
    val visibleNodes = rememberVisibleNodes(files, refreshExpand)
    Column(
        modifier
            .fillMaxSize()
            .padding(12.dp)
            .cryoSmokedGlass(22.dp, depth = 0.72f)
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp, top = 11.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(36.dp).cryoGlassGem(10.dp), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_package_2_outlined), null, Modifier.size(22.dp), tint = deep)
            }
            Text(stringResource(R.string.versions_export_pack_files), Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (loading) CircularProgressIndicator(Modifier.size(20.dp), color = ice, strokeWidth = 2.5.dp)
            else Row(Modifier.height(32.dp).cryoGlassTile(16.dp, active = true).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp), tint = if (cryoLiquid) Color.White else ice)
                Text("$count", color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black)
            }
            HeaderAction(R.drawable.ic_select_all, stringResource(R.string.fm_select_all), enabled = files.isNotEmpty()) { onSelect(files, Selected.Selected) }
            HeaderAction(R.drawable.ic_deselect, null, enabled = count > 0) { onSelect(files, Selected.Unselected) }
        }
        Spacer(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, (if (cryoLiquid) Color.White else ice).copy(alpha = 0.40f), Color.Transparent))))
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomEnd) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                //sobra embaixo para o último arquivo não ficar atrás do botão
                contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 9.dp, bottom = 72.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                items(items = visibleNodes, key = { it.key }) { node ->
                    FileRow(node, Modifier.animateItem(), onSelect) { refreshExpand = !refreshExpand }
                }
            }
            CryoButton(modifier = Modifier.padding(12.dp), onClick = onExport, enabled = canExport) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_file_export_outlined), null)
                    Text(stringResource(R.string.versions_export_pack_select_output))
                }
            }
        }
    }
}

@Composable
private fun HeaderAction(icon: Int, text: String?, enabled: Boolean, onClick: () -> Unit) {
    val ink = Color.White.copy(alpha = if (enabled) 1f else 0.35f)
    Row(
        Modifier.height(32.dp).cryoGlassTile(16.dp).clickable(enabled = enabled, onClick = onClick).padding(horizontal = if (text == null) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(painterResource(icon), null, Modifier.size(17.dp), tint = ink)
        if (text != null) Text(text, color = ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Uma pasta ou um arquivo. Tocar na pasta abre ela; tocar no arquivo (ou no quadradinho de qualquer um) marca. */
@Composable
private fun FileRow(node: VisibleNode, modifier: Modifier, onSelect: (List<FileSelectionData>, Selected) -> Unit, onExpandChange: () -> Unit) {
    val ice = CryoGlassColors.Ice; val frost = CryoGlassColors.Frost; val step = 18.dp
    //pastas muito fundas param de andar para o lado, para o nome não sumir
    val indent = node.indentation.coerceAtMost(8)
    val guides = Modifier.drawBehind {
        for (i in 0 until indent) { val x = step.toPx() * i + 12.dp.toPx(); drawLine(ice.copy(alpha = 0.28f), Offset(x, -5.dp.toPx()), Offset(x, size.height), 1.5.dp.toPx()) }
    }.padding(start = step * indent)
    when (node) {
        is VisibleNode.EmptyNode -> Text(stringResource(R.string.versions_export_pack_dir_empty), modifier.fillMaxWidth().then(guides).padding(horizontal = 14.dp, vertical = 8.dp), color = frost.copy(alpha = 0.75f), style = MaterialTheme.typography.labelLarge)
        is VisibleNode.FileNode -> {
            val data = node.data; val children = data.child
            val selected by data.selected.collectAsStateWithLifecycle()
            val expand by data.expand.collectAsStateWithLifecycle()
            val on = selected != Selected.Unselected
            val toggle = { onSelect(listOf(data), if (selected == Selected.Selected) Selected.Unselected else Selected.Selected) }
            Row(
                modifier
                    .fillMaxWidth()
                    .then(guides)
                    .cryoGlassTile(14.dp, active = on)
                    .clickable { if (children == null) toggle() else { data.expandDirs(!expand); onExpandChange() } }
                    .heightIn(min = 46.dp)
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CheckTile(selected, data.file.name, toggle)
                Icon(painterResource(iconOf(data)), null, Modifier.size(21.dp), tint = if (children == null) frost.copy(alpha = 0.90f) else if (on && cryoLiquid) lerp(ice, Color.White, 0.55f) else ice)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
                    val alias = data.alias?.let { stringResource(it) }
                    Text(alias ?: data.file.name, color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                    if (alias != null) Text(data.file.name, color = frost.copy(alpha = 0.80f), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                }
                if (children != null) {
                    Text("${children.size}", Modifier.padding(start = 10.dp).clip(CircleShape).background(Color.White.copy(alpha = if (cryoLiquid) 0.20f else 0.10f)).padding(horizontal = 9.dp, vertical = 2.dp), color = Color.White.copy(alpha = 0.90f), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    val turn by animateFloatAsState(if (expand) 90f else 0f, tween(180), label = "expand")
                    Icon(painterResource(R.drawable.ic_keyboard_arrow_right), null, Modifier.padding(start = 6.dp).size(22.dp).rotate(turn), tint = if (cryoLiquid) Color.White else ice)
                }
            }
        }
    }
}

/** O quadradinho: cheio = tudo, traço = só uma parte da pasta. A área de toque é bem maior que ele. */
@Composable
private fun CheckTile(selected: Selected, name: String, onClick: () -> Unit) {
    val deep = CryoGlassColors.Deep; val on = selected != Selected.Unselected
    Box(
        Modifier.size(50.dp, 46.dp).clip(RowShape).clickable(role = Role.Checkbox, onClick = onClick).semantics {
            contentDescription = name
            toggleableState = when (selected) { Selected.Selected -> ToggleableState.On; Selected.Indeterminate -> ToggleableState.Indeterminate; Selected.Unselected -> ToggleableState.Off }
        },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(24.dp).then(if (on) Modifier.cryoGlassGem(8.dp) else Modifier.clip(BoxShape).background(Color.Black.copy(alpha = 0.32f)).border(1.8.dp, Color.White.copy(alpha = 0.80f), BoxShape)),
            contentAlignment = Alignment.Center
        ) {
            when (selected) {
                Selected.Selected -> Icon(painterResource(R.drawable.ic_check), null, Modifier.size(19.dp), tint = deep)
                Selected.Indeterminate -> Box(Modifier.size(12.dp, 3.5.dp).clip(CircleShape).background(deep))
                Selected.Unselected -> Unit
            }
        }
    }
}

private fun iconOf(data: FileSelectionData): Int = if (data.child != null) R.drawable.ic_folder_filled else when (data.file.extension.lowercase()) {
    "jar", "zip", "mrpack", "litemod", "disabled", "gz" -> R.drawable.ic_folder_zip_filled
    "png", "jpg", "jpeg", "gif", "webp" -> R.drawable.ic_image_filled
    "ogg", "mp3", "wav" -> R.drawable.ic_audio_file_filled
    "txt", "json", "json5", "toml", "properties", "cfg", "yml", "yaml", "md", "log" -> R.drawable.ic_text_snippet_filled
    else -> R.drawable.ic_description_outlined
}
