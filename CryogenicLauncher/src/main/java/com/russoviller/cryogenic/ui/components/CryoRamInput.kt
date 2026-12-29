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

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.russoviller.cryogenic.R

/**
 * Caixa para digitar a memória (em MB) em vez de arrastar a barra.
 * Aceita só números; mostra o limite quando o valor fica fora de [min]..[max].
 */
@Composable
fun CryoRamInputDialog(
    current: Int,
    min: Int,
    max: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(current.takeIf { it > 0 }?.toString().orEmpty()) }
    val parsed = text.toIntOrNull()
    val valid = parsed != null && parsed in min..max
    SimpleEditDialog(
        title = stringResource(R.string.cryo_ram_type_title),
        value = text,
        onValueChange = { v -> text = v.filter { it.isDigit() }.take(6) },
        label = { Text(text = "MB") },
        isError = text.isNotEmpty() && !valid,
        supportingText = { Text(text = stringResource(R.string.cryo_ram_type_range, min, max)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        onDismissRequest = onDismiss,
        onConfirm = {
            if (valid) {
                onConfirm(parsed!!)
                onDismiss()
            }
        }
    )
}
