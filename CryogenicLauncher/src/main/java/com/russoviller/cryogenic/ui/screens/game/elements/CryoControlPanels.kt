package com.russoviller.cryogenic.ui.screens.game.elements

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.ui.components.CryoActionTile
import com.russoviller.cryogenic.ui.components.CryoChipButton
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.CryoIconOrb
import com.russoviller.cryogenic.ui.components.CryoSectionHeader
import com.russoviller.cryogenic.ui.components.CryoTag
import com.russoviller.cryogenic.ui.components.cryoTile
import com.russoviller.cryogenic.ui.components.lazyScrollWithBar
import androidx.compose.ui.res.stringResource

/** Overview for the independent ZL1-style control profile. */
@Composable
fun ZlControlOverview(
    modifier: Modifier = Modifier,
    layout: com.russoviller.cryogenic.game.control.zl.ZlControlLayout,
    closeScreen: () -> Unit,
    onInputMethod: () -> Unit,
    onSendKeycode: () -> Unit,
    onEditLayout: () -> Unit,
    onSwitchHud: () -> Unit
) {
    val listState = rememberLazyListState()
    LazyColumn(
        modifier = modifier.lazyScrollWithBar(listState),
        state = listState,
        contentPadding = PaddingValues(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().cryoTile(active = true).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CryoIconOrb(R.drawable.ic_dashboard_filled, size = 46)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("ZL1 TOUCH PROFILE", style = MaterialTheme.typography.labelSmall, color = CryoGlassColors.Ice, fontWeight = FontWeight.Bold)
                    Text(layout.name, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CryoTag("${layout.buttons.size} buttons")
                        CryoTag("${layout.joysticks.size} joysticks")
                        CryoTag("${layout.drawers.size} drawers")
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CryoChipButton(text = stringResource(R.string.cryo_ctrl_edit), iconRes = R.drawable.ic_edit_filled, onClick = { onEditLayout(); closeScreen() })
                    CryoChipButton(text = "HUD", iconRes = R.drawable.ic_cryo_swap, onClick = { onSwitchHud(); closeScreen() })
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CryoActionTile(
                    modifier = Modifier.weight(1f), iconRes = R.drawable.ic_keyboard_filled,
                    title = stringResource(R.string.game_menu_option_input_method),
                    subtitle = stringResource(R.string.cryo_ctrl_keyboard_sub),
                    onClick = { onInputMethod(); closeScreen() }
                )
                CryoActionTile(
                    modifier = Modifier.weight(1f), iconRes = R.drawable.ic_cryo_send,
                    title = stringResource(R.string.game_menu_option_send_keycode),
                    subtitle = stringResource(R.string.cryo_ctrl_sendkey_sub),
                    onClick = { onSendKeycode(); closeScreen() }
                )
            }
        }
        item { CryoSectionHeader("Touch buttons") }
        items(layout.buttons, key = { it.id }) { button ->
            Row(
                modifier = Modifier.fillMaxWidth().cryoTile().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(button.label, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(button.events.joinToString { it.key }, color = CryoGlassColors.Frost, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                if (button.toggle) CryoTag("TOGGLE")
                if (button.swipe) CryoTag("SWIPE")
                if (button.passThrough) CryoTag("PASS")
            }
        }
        if (layout.joysticks.isNotEmpty()) {
            item { CryoSectionHeader("Movement") }
            items(layout.joysticks, key = { it.id }) { joystick ->
                Row(Modifier.fillMaxWidth().cryoTile().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(joystick.id, color = Color.White)
                    Text(if (joystick.forwardLock) "FORWARD LOCK" else "STANDARD", color = CryoGlassColors.Frost, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
fun ZlControlDrawersPanel(
    modifier: Modifier = Modifier,
    layout: com.russoviller.cryogenic.game.control.zl.ZlControlLayout,
    onEditLayout: () -> Unit
) {
    LazyColumn(modifier = modifier, contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { CryoSectionHeader("ZL1 drawers") }
        if (layout.drawers.isEmpty()) {
            item { Text("No drawers in this profile.", color = CryoGlassColors.Frost, modifier = Modifier.padding(12.dp)) }
        }
        items(layout.drawers, key = { it.id }) { drawer ->
            Row(Modifier.fillMaxWidth().cryoTile().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(drawer.label, color = Color.White, fontWeight = FontWeight.Bold)
                    Text("${drawer.buttons.size} buttons · ${drawer.direction.name}", color = CryoGlassColors.Frost, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        item { CryoChipButton(text = "Edit controls", iconRes = R.drawable.ic_edit_filled, onClick = onEditLayout) }
    }
}
