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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.ui.components.CryoDialog as Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.bridge.CursorShape
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.setting.unit.ParcelableSettingUnit
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.CryoTonalButton
import com.russoviller.cryogenic.ui.components.LocalCryoGlassFixed
import com.russoviller.cryogenic.ui.components.cryoGlass
import com.russoviller.cryogenic.ui.control.mouse.CursorHotspot
import com.russoviller.cryogenic.utils.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.snapshots.Snapshot
import java.io.File
import java.security.MessageDigest

/**
 * Biblioteca de setas salvas, uma pasta por tipo de setinha (Padrão, Mão, Digitar...).
 * Toda imagem colocada num tipo (escolhida à mão ou vinda de um pacote .zip) fica guardada aqui,
 * junto com a ponta (hotspot) que ela usava, para poder ser equipada de novo depois.
 */
object CursorLibrary {
    private const val TAG = "CursorLibrary"

    /** sobe quando as setas em uso mudam fora do Estúdio do Mouse (pack baixado pelo site): quem mostra uma seta relê o arquivo */
    var revision by mutableIntStateOf(0); private set
    fun changed() { Snapshot.withMutableSnapshot { revision++ } }

    private fun dir(shape: CursorShape): File =
        File(PathManager.DIR_MOUSE_POINTER, "library/${shape.name}").apply { mkdirs() }

    private fun idOf(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }.take(20)

    private fun hotspotFile(item: File) = File(item.parentFile, item.nameWithoutExtension + ".hotspot")

    /** setas salvas de um tipo, da mais recente para a mais antiga */
    fun list(shape: CursorShape): List<File> =
        dir(shape).listFiles { f -> f.isFile && f.extension == "image" }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()

    fun hotspotOf(item: File): CursorHotspot? = runCatching {
        val p = hotspotFile(item).readText().trim().split(",")
        CursorHotspot(p[0].trim().toInt().coerceIn(0, 100), p[1].trim().toInt().coerceIn(0, 100))
    }.getOrNull()

    /** guarda uma imagem no tipo (sem repetir a mesma imagem) e lembra a ponta dela */
    fun save(shape: CursorShape, bytes: ByteArray, hotspot: CursorHotspot?): File? = runCatching {
        if (bytes.isEmpty()) return null
        val item = File(dir(shape), idOf(bytes) + ".image")
        if (!item.exists()) item.writeBytes(bytes)
        if (hotspot != null) hotspotFile(item).writeText("${hotspot.xPercent},${hotspot.yPercent}")
        item
    }.onFailure { Logger.warning(TAG, "Failed to save cursor", it) }.getOrNull()

    /** guarda a seta que está equipada agora (arquivo do tipo) */
    fun saveCurrent(shape: CursorShape, current: File, hotspot: CursorHotspot?): File? =
        if (current.isFile) runCatching { save(shape, current.readBytes(), hotspot) }.getOrNull() else null

    /** id da seta equipada agora (para destacar na lista); null se estiver usando a do launcher */
    fun equippedId(current: File): String? =
        if (current.isFile) runCatching { idOf(current.readBytes()) }.getOrNull() else null

    fun idOfItem(item: File): String = item.nameWithoutExtension

    /** equipa uma seta salva: vira a seta do tipo e volta a ponta que ela usava */
    fun equip(item: File, target: File, hotspot: ParcelableSettingUnit<CursorHotspot>) {
        target.parentFile?.mkdirs()
        item.copyTo(target, overwrite = true)
        hotspotOf(item)?.let { hotspot.save(it) }
    }

    fun delete(item: File) {
        item.delete()
        hotspotFile(item).delete()
    }
}

/**
 * Setas salvas de um tipo: tocar equipa na hora; segurar mostra a lixeira para apagar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SavedCursorsDialog(
    shape: CursorShape,
    title: String,
    target: File,
    hotspot: ParcelableSettingUnit<CursorHotspot>,
    onEquipped: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf<List<File>?>(null) }
    var equipped by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(reload) {
        val (list, eq) = withContext(Dispatchers.IO) { CursorLibrary.list(shape) to CursorLibrary.equippedId(target) }
        items = list; equipped = eq
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalCryoGlassFixed provides true) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .fillMaxWidth(0.7f)
                    .cryoGlass(shape = RoundedCornerShape(24.dp), cornerRadius = 24.dp, window = true)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.cryo_mouse_saved_title, title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Black,
                        brush = Brush.horizontalGradient(listOf(Color.White, CryoGlassColors.Ice))
                    )
                )
                Text(
                    text = stringResource(R.string.cryo_mouse_saved_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = CryoGlassColors.Frost.copy(alpha = 0.8f)
                )
                val list = items
                if (list != null && list.isEmpty()) {
                    Text(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .padding(14.dp),
                        text = stringResource(R.string.cryo_mouse_saved_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = CryoGlassColors.Frost
                    )
                }
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    list.orEmpty().forEach { item ->
                        val id = CursorLibrary.idOfItem(item)
                        val isEquipped = id == equipped
                        val inDelete = id == deleting
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isEquipped) Brush.verticalGradient(listOf(CryoGlassColors.IceSoft.copy(alpha = 0.5f), CryoGlassColors.Aurora.copy(alpha = 0.18f)))
                                    else Brush.verticalGradient(listOf(CryoGlassColors.Deep.copy(alpha = 0.75f), CryoGlassColors.Navy.copy(alpha = 0.75f)))
                                )
                                .border(
                                    if (isEquipped) 2.dp else 1.dp,
                                    if (isEquipped) CryoGlassColors.Aurora else CryoGlassColors.Ice.copy(alpha = 0.25f),
                                    RoundedCornerShape(16.dp)
                                )
                                .combinedClickable(
                                    onClick = {
                                        if (deleting != null) { deleting = null; return@combinedClickable }
                                        scope.launch {
                                            withContext(Dispatchers.IO) { runCatching { CursorLibrary.equip(item, target, hotspot) } }
                                            equipped = id
                                            onEquipped()
                                        }
                                    },
                                    onLongClick = { deleting = if (inDelete) null else id }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            val model = remember(item) {
                                ImageRequest.Builder(context)
                                    .data(item)
                                    .memoryCacheKey("cursorlib:${item.name}")
                                    .build()
                            }
                            AsyncImage(
                                modifier = Modifier.size(48.dp),
                                model = model,
                                contentDescription = null,
                                filterQuality = FilterQuality.None
                            )
                            if (inDelete) {
                                Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .background(Color.Black.copy(alpha = 0.45f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFE5484D))
                                            .clickable {
                                                deleting = null
                                                scope.launch {
                                                    withContext(Dispatchers.IO) { CursorLibrary.delete(item) }
                                                    reload++
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            modifier = Modifier.size(22.dp),
                                            painter = painterResource(R.drawable.ic_delete_filled),
                                            contentDescription = stringResource(R.string.generic_delete),
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                CryoTonalButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onDismiss
                ) {
                    Text(text = stringResource(R.string.generic_close))
                }
            }
        }
    }
}
