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

package com.russoviller.cryogenic.streamer

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.russoviller.colorpicker.rememberColorPickerController
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.ui.components.ColorPickerDialog
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import kotlinx.coroutines.launch

/** Cores rápidas para texto e fundo (a última bolinha abre o seletor completo). */
private val quickColors = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFF7FE7FF, 0xFF3D8BFF, 0xFFB57BFF, 0xFFFF5CA8,
    0xFFFF4D4D, 0xFFFF9F1C, 0xFFFFE14D, 0xFF4DFF88, 0xFF0A1A2E
).map { Color(it) }

/** Seletor da galeria (fica fora da lista para não ser desmontado ao rolar). */
class StreamImagePicker internal constructor() {
    var loading by mutableIntStateOf(-1)
        internal set
    internal var launch: (Int) -> Unit = {}
    fun pick(slot: Int) = launch(slot)
}

@Composable
fun rememberStreamImagePicker(onImported: (Int) -> Unit): StreamImagePicker {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val holder = remember { StreamImagePicker() }
    var pending by remember { mutableIntStateOf(-1) }
    val failed = stringResource(R.string.cryo_stream_image_failed)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val slot = pending
        pending = -1
        if (uri != null && slot >= 0) {
            holder.loading = slot
            scope.launch {
                val ok = StreamExtrasStore.importImage(context, slot, uri)
                holder.loading = -1
                if (ok) onImported(slot) else com.russoviller.cryogenic.utils.CryoToast.makeText(context, failed, Toast.LENGTH_SHORT).show()
            }
        }
    }
    holder.launch = { slot ->
        pending = slot
        runCatching {
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }.onFailure {
            pending = -1
            com.russoviller.cryogenic.utils.CryoToast.makeText(context, failed, Toast.LENGTH_SHORT).show()
        }
    }
    return holder
}

@Composable
internal fun ColorRow(title: String, current: Color, onPick: (Color) -> Unit) {
    val ice = CryoGlassColors.Ice
    var showPicker by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            modifier = Modifier.padding(horizontal = 6.dp),
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            quickColors.forEach { c ->
                val active = c.toArgb() == current.copy(alpha = 1f).toArgb()
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(if (active) 3.dp else 1.dp, if (active) ice else Color.White.copy(alpha = 0.35f), CircleShape)
                        .clickable { onPick(c) }
                )
            }
            // seletor completo
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(
                        androidx.compose.ui.graphics.Brush.sweepGradient(
                            listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                    .clickable { showPicker = true },
                contentAlignment = Alignment.Center
            ) {
                Text(text = "+", color = Color.White, fontWeight = FontWeight.Black)
            }
        }
    }
    if (showPicker) {
        val controller = rememberColorPickerController(initialColor = current.copy(alpha = 1f))
        ColorPickerDialog(
            colorController = controller,
            onCancel = { showPicker = false },
            onConfirm = { c ->
                showPicker = false
                onPick(c.copy(alpha = 1f))
            },
            showAlpha = false
        )
    }
}
