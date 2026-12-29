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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.util.fastMap
import androidx.compose.ui.util.fastMaxOfOrDefault
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * A janela de todos os menus e diálogos do Launcher.
 *
 * O Android mede essa janela mais de uma vez: primeiro com a altura da tela e, logo depois, com a altura que o próprio menu
 * pediu. Um menu de 94% da altura respondia 94% de 94% na segunda, então a lista de dentro dele era montada com duas alturas
 * diferentes: ao puxar para cima ela voltava para trás a cada cartão novo, e tudo era medido em dobro. Aqui o menu responde às
 * duas com a mesma altura, e na segunda não sobra nada para refazer.
 */
@Composable
fun CryoDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit
) = Dialog(onDismissRequest = onDismissRequest, properties = properties) { SteadyHeight(content) }

private class WindowRoom {
    /** a maior altura que a janela já ofereceu */
    var tallest = 0
    /** a altura do menu medido com ela */
    var menu = 0
}

@Composable
private fun SteadyHeight(content: @Composable () -> Unit) {
    val configuration = LocalConfiguration.current
    val room = remember(configuration.screenWidthDp, configuration.screenHeightDp, configuration.densityDpi) { WindowRoom() }
    Layout(content = content) { measurables, constraints ->
        val offered = constraints.maxHeight
        val height = when {
            !constraints.hasBoundedHeight || offered >= room.tallest -> offered.also { if (constraints.hasBoundedHeight) room.tallest = it }
            //a janela só encolheu até o tamanho do próprio menu
            offered >= room.menu -> room.tallest
            //espaço menor de verdade (teclado, tela dividida)
            else -> offered
        }
        val placeables = measurables.fastMap { it.measure(constraints.copy(maxHeight = height)) }
        val tall = placeables.fastMaxOfOrDefault(0) { it.height }
        if (height == room.tallest) room.menu = tall
        layout(placeables.fastMaxOfOrDefault(constraints.minWidth) { it.width }, tall) {
            placeables.forEach { it.place(0, 0) }
        }
    }
}
