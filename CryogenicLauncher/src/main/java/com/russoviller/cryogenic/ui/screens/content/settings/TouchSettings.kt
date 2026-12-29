/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * Modified by RussoViller for Cryogenic Launcher (unofficial modified version), 2026.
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

package com.russoviller.cryogenic.ui.screens.content.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.setting.enums.GestureActionType
import com.russoviller.cryogenic.setting.enums.MouseControlMode
import com.russoviller.cryogenic.setting.enums.MouseTouchBlockMode
import com.russoviller.cryogenic.setting.unit.BooleanSettingUnit
import com.russoviller.cryogenic.setting.unit.floatRange
import com.russoviller.cryogenic.ui.components.CryoGlassColors
import com.russoviller.cryogenic.ui.components.DefaultSwitch
import com.russoviller.cryogenic.ui.components.TooltipIconButton
import com.russoviller.cryogenic.ui.components.cryoBackground
import com.russoviller.cryogenic.ui.components.cryoGlass
import com.russoviller.cryogenic.ui.components.cryoGradient
import com.russoviller.cryogenic.ui.control.gyroscope.isGyroscopeAvailable
import com.russoviller.cryogenic.ui.screens.content.settings.layouts.CardPosition
import com.russoviller.cryogenic.ui.screens.content.settings.layouts.IntSliderSettingsCard
import com.russoviller.cryogenic.ui.screens.content.settings.layouts.ListSettingsCard
import com.russoviller.cryogenic.ui.screens.content.settings.layouts.SettingsCard
import com.russoviller.cryogenic.ui.screens.content.settings.layouts.SettingsCardColumn
import com.russoviller.cryogenic.ui.screens.content.settings.layouts.SwitchSettingsCard
import com.russoviller.cryogenic.viewmodel.ErrorViewModel
import com.russoviller.cryogenic.viewmodel.EventViewModel

/*
 * Aba "Toque na tela": seis cartões, cada um com o seu menu. O que é só ligar e desligar tem a chave no próprio cartão; o resto fica
 * dentro do menu dele, então a página cabe inteira na tela.
 */

private enum class TouchMenu { PLAY, STYLE, POINTER, SENSE, GYRO, EXTERNAL }

@Composable
internal fun TouchSettings(
    modifier: Modifier = Modifier,
    eventViewModel: EventViewModel,
    submitError: (ErrorViewModel.ThrowableMessage) -> Unit
) {
    var open by remember { mutableStateOf<TouchMenu?>(null) }
    val context = LocalContext.current
    val gyro = remember(context) { isGyroscopeAvailable(context) }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val cards = listOf<@Composable (Modifier) -> Unit>(
            { TouchCard(it, R.drawable.ic_touch_app_filled, stringResource(R.string.cryo_touch_play_title), stringResource(R.string.cryo_touch_play_summary), AllSettings.gestureControl) { open = TouchMenu.PLAY } },
            {
                TouchCard(
                    it, R.drawable.ic_mobile_rotate_filled, stringResource(R.string.settings_control_gyroscope_title),
                    stringResource(if (gyro) R.string.settings_control_gyroscope_summary else R.string.settings_control_gyroscope_unsupported), AllSettings.gyroscopeControl, enabled = gyro
                ) { open = TouchMenu.GYRO }
            },
            { TouchCard(it, R.drawable.ic_highlight_mouse_cursor, stringResource(R.string.cryo_mouse_studio_title), stringResource(R.string.cryo_touch_style_summary)) { open = TouchMenu.STYLE } },
            { TouchCard(it, R.drawable.ic_swipe, stringResource(R.string.cryo_touch_pointer_title), stringResource(R.string.cryo_touch_pointer_summary)) { open = TouchMenu.POINTER } },
            { TouchCard(it, R.drawable.ic_cmenu_speed, stringResource(R.string.cryo_touch_sense_title), stringResource(R.string.cryo_touch_sense_summary)) { open = TouchMenu.SENSE } },
            { TouchCard(it, R.drawable.ic_mouse_filled, stringResource(R.string.cryo_touch_external_title), stringResource(R.string.cryo_touch_external_summary)) { open = TouchMenu.EXTERNAL } }
        )
        val columns = if (maxWidth >= 520.dp) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            cards.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { card -> card(Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
    }

    val close = { open = null }
    when (open) {
        null -> {}
        TouchMenu.PLAY -> PlayDialog(close)
        TouchMenu.STYLE -> MouseStyleStudioDialog(mouseSize = AllSettings.mouseSize.state, onDismiss = close, submitError = submitError)
        TouchMenu.POINTER -> PointerDialog(close)
        TouchMenu.SENSE -> SenseDialog(close)
        TouchMenu.GYRO -> GyroDialog(gyro, close)
        TouchMenu.EXTERNAL -> ExternalDialog(eventViewModel, close)
    }
}

/** Um assunto da página: ícone, nome, uma linha do que é e, quando dá para ligar e desligar, a chave. O toque abre o menu. */
@Composable
private fun TouchCard(
    modifier: Modifier,
    icon: Int,
    title: String,
    summary: String,
    switch: BooleanSettingUnit? = null,
    enabled: Boolean = true,
    onOpen: () -> Unit
) {
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.55f)
            .cryoGlass(shape = RoundedCornerShape(22.dp), cornerRadius = 22.dp)
            .clickable(enabled = enabled, onClick = onOpen)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).cryoBackground(cryoGradient()),
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(icon), null, Modifier.size(25.dp), tint = CryoGlassColors.Deep)
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Black, brush = Brush.horizontalGradient(listOf(Color.White, CryoGlassColors.Ice))),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(text = summary, style = MaterialTheme.typography.labelSmall, color = CryoGlassColors.Frost.copy(alpha = 0.8f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (switch != null) DefaultSwitch(checked = switch.state, enabled = enabled, onCheckedChange = { switch.save(it) })
        Icon(painterResource(R.drawable.ic_keyboard_arrow_right), null, Modifier.size(20.dp), tint = CryoGlassColors.Frost)
    }
}

/** Os cartões de um menu, com o espaço de sempre. */
@Composable
private fun TouchDialog(icon: Int, title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) = CryoSettingsDialog(iconRes = icon, title = title, onDismiss = onDismiss) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
}

@Composable
private fun PlayDialog(onDismiss: () -> Unit) = TouchDialog(R.drawable.ic_touch_app_filled, stringResource(R.string.cryo_touch_play_title), onDismiss) {
    val on = AllSettings.gestureControl.state
    SwitchSettingsCard(
        modifier = Modifier.fillMaxWidth(),
        position = CardPosition.Single,
        unit = AllSettings.gestureControl,
        title = stringResource(R.string.cryo_touch_enable),
        summary = stringResource(R.string.cryo_touch_auto_note)
    )
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).alpha(if (on) 1f else 0.6f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val tile = Modifier.weight(1f).fillMaxHeight()
        TouchTip(tile, R.drawable.ic_touch_app_outlined, stringResource(R.string.cryo_touch_tap), stringResource(R.string.cryo_touch_tap_text))
        TouchTip(tile, R.drawable.ic_touch_app_filled, stringResource(R.string.cryo_touch_hold), stringResource(R.string.cryo_touch_hold_text))
        TouchTip(tile, R.drawable.ic_swipe, stringResource(R.string.cryo_touch_scroll), stringResource(R.string.cryo_touch_scroll_text))
    }
    SettingsCardColumn(Modifier.fillMaxWidth()) {
        ListSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Top,
            unit = AllSettings.gestureTapMouseAction,
            items = GestureActionType.entries,
            title = stringResource(R.string.cryo_touch_tap),
            getItemText = { stringResource(it.nameRes) },
            enabled = on
        )
        ListSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = AllSettings.gestureLongPressMouseAction,
            items = GestureActionType.entries,
            title = stringResource(R.string.cryo_touch_hold),
            getItemText = { stringResource(it.nameRes) },
            enabled = on
        )
        IntSliderSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Bottom,
            unit = AllSettings.gestureLongPressDelay,
            title = stringResource(R.string.cryo_touch_hold_time),
            valueRange = AllSettings.gestureLongPressDelay.floatRange,
            suffix = "ms",
            enabled = on,
            fineTuningControl = true
        )
    }
}

/** O que cada gesto faz, num relance. */
@Composable
private fun TouchTip(modifier: Modifier, icon: Int, title: String, text: String) = Column(
    modifier = modifier
        .clip(RoundedCornerShape(20.dp))
        .background(CryoGlassColors.Ice.copy(alpha = 0.10f))
        .border(1.dp, CryoGlassColors.Ice.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
        .padding(12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp)
) {
    Box(Modifier.size(36.dp).clip(CircleShape).cryoBackground(cryoGradient()), contentAlignment = Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(20.dp), tint = CryoGlassColors.Deep) }
    Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Black, color = Color.White, textAlign = TextAlign.Center)
    Text(text, style = MaterialTheme.typography.labelSmall, color = CryoGlassColors.Frost.copy(alpha = 0.85f), textAlign = TextAlign.Center)
}

@Composable
private fun PointerDialog(onDismiss: () -> Unit) = TouchDialog(R.drawable.ic_swipe, stringResource(R.string.cryo_touch_pointer_title), onDismiss) {
    val slide = AllSettings.mouseControlMode.state == MouseControlMode.SLIDE
    SettingsCardColumn(Modifier.fillMaxWidth()) {
        ListSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Top,
            unit = AllSettings.mouseControlMode,
            items = MouseControlMode.entries,
            title = stringResource(R.string.settings_control_mouse_control_mode_title),
            getItemText = { stringResource(it.nameRes) }
        )
        //cada modo só mostra o que vale nele
        if (slide) SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = AllSettings.enableMouseClick,
            title = stringResource(R.string.settings_control_mouse_enable_click_title),
            summary = stringResource(R.string.settings_control_mouse_enable_click_summary)
        ) else SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = AllSettings.hideMouse,
            title = stringResource(R.string.settings_control_mouse_hide_title),
            summary = stringResource(R.string.settings_control_mouse_hide_summary)
        )
        IntSliderSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = AllSettings.mouseSize,
            title = stringResource(R.string.settings_control_mouse_size_title),
            valueRange = AllSettings.mouseSize.floatRange,
            suffix = "Dp",
            fineTuningControl = true
        )
        IntSliderSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = AllSettings.mouseLongPressDelay,
            title = stringResource(R.string.cryo_touch_hold_time),
            valueRange = AllSettings.mouseLongPressDelay.floatRange,
            suffix = "ms",
            fineTuningControl = true
        )
        ListSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Bottom,
            unit = AllSettings.mouseTouchBlockMode,
            items = MouseTouchBlockMode.entries,
            title = stringResource(R.string.settings_control_mouse_block_touch_title),
            summary = stringResource(R.string.settings_control_mouse_block_touch_summary),
            getItemText = { stringResource(it.nameRes) }
        )
    }
}

@Composable
private fun SenseDialog(onDismiss: () -> Unit) = TouchDialog(R.drawable.ic_cmenu_speed, stringResource(R.string.cryo_touch_sense_title), onDismiss) {
    SettingsCardColumn(Modifier.fillMaxWidth()) {
        IntSliderSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Top,
            unit = AllSettings.mouseCaptureSensitivity,
            title = stringResource(R.string.cryo_touch_camera),
            summary = stringResource(R.string.cryo_touch_camera_summary),
            valueRange = AllSettings.mouseCaptureSensitivity.floatRange,
            suffix = "%",
            fineTuningControl = true
        )
        IntSliderSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Bottom,
            unit = AllSettings.cursorSensitivity,
            title = stringResource(R.string.settings_control_mouse_sensitivity_title),
            summary = stringResource(R.string.settings_control_mouse_sensitivity_summary),
            valueRange = AllSettings.cursorSensitivity.floatRange,
            suffix = "%",
            fineTuningControl = true
        )
    }
}

@Composable
private fun GyroDialog(available: Boolean, onDismiss: () -> Unit) = TouchDialog(R.drawable.ic_mobile_rotate_filled, stringResource(R.string.settings_control_gyroscope_title), onDismiss) {
    val on = available && AllSettings.gyroscopeControl.state
    SettingsCardColumn(Modifier.fillMaxWidth()) {
        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Top,
            unit = AllSettings.gyroscopeControl,
            title = stringResource(R.string.settings_control_gyroscope_title),
            summary = stringResource(R.string.settings_control_gyroscope_summary),
            enabled = available
        )
        IntSliderSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = AllSettings.gyroscopeSensitivity,
            title = stringResource(R.string.settings_control_gyroscope_sensitivity_title),
            valueRange = AllSettings.gyroscopeSensitivity.floatRange,
            suffix = "%",
            enabled = on,
            fineTuningControl = true
        )
        IntSliderSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = AllSettings.gyroscopeSampleRate,
            title = stringResource(R.string.settings_control_gyroscope_sample_rate_title),
            summary = stringResource(R.string.settings_control_gyroscope_sample_rate_summary),
            valueRange = AllSettings.gyroscopeSampleRate.floatRange,
            suffix = "ms",
            enabled = on,
            fineTuningControl = true
        )
        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = AllSettings.gyroscopeSmoothing,
            title = stringResource(R.string.settings_control_gyroscope_smoothing_title),
            summary = stringResource(R.string.settings_control_gyroscope_smoothing_summary),
            enabled = on
        )
        if (AllSettings.gyroscopeSmoothing.state) IntSliderSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = AllSettings.gyroscopeSmoothingWindow,
            title = stringResource(R.string.settings_control_gyroscope_smoothing_window_title),
            summary = stringResource(R.string.settings_control_gyroscope_smoothing_window_summary),
            valueRange = AllSettings.gyroscopeSmoothingWindow.floatRange,
            enabled = on
        )
        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = AllSettings.gyroscopeInvertX,
            title = stringResource(R.string.settings_control_gyroscope_invert_x_title),
            summary = stringResource(R.string.settings_control_gyroscope_invert_x_summary),
            enabled = on
        )
        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Bottom,
            unit = AllSettings.gyroscopeInvertY,
            title = stringResource(R.string.settings_control_gyroscope_invert_y_title),
            summary = stringResource(R.string.settings_control_gyroscope_invert_y_summary),
            enabled = on
        )
    }
}

@Composable
private fun ExternalDialog(eventViewModel: EventViewModel, onDismiss: () -> Unit) = TouchDialog(R.drawable.ic_mouse_filled, stringResource(R.string.cryo_touch_external_title), onDismiss) {
    SettingsCardColumn(Modifier.fillMaxWidth()) {
        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Top,
            unit = AllSettings.physicalMouseMode,
            title = stringResource(R.string.settings_control_mouse_physical_mouse_mode_title),
            summary = stringResource(R.string.settings_control_mouse_physical_mouse_mode_summary),
            trailingIcon = {
                TooltipIconButton(
                    modifier = Modifier.align(Alignment.CenterVertically).padding(horizontal = 8.dp),
                    tooltipTitle = stringResource(R.string.generic_warning),
                    tooltipMessage = stringResource(R.string.settings_control_mouse_physical_mouse_warning)
                ) {
                    Icon(painterResource(R.drawable.ic_warning_filled), stringResource(R.string.generic_warning), tint = CryoGlassColors.Aurora)
                }
            }
        )
        var operation by remember { mutableStateOf<PhysicalKeyOperation>(PhysicalKeyOperation.None) }
        SettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Bottom,
            onClick = { operation = PhysicalKeyOperation.Bind }
        ) {
            PhysicalKeyImeTrigger(
                modifier = Modifier.fillMaxWidth().padding(all = 16.dp),
                operation = operation,
                changeOperation = { operation = it },
                eventViewModel = eventViewModel
            )
        }
    }
}
