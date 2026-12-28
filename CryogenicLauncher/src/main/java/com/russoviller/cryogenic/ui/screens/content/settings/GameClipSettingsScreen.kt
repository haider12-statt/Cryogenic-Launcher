package com.russoviller.cryogenic.ui.screens.content.settings

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.gameclip.GameClipLibrary
import com.russoviller.cryogenic.ui.base.BaseScreen
import com.russoviller.cryogenic.ui.screens.NestedNavKey
import com.russoviller.cryogenic.ui.screens.NormalNavKey
import com.russoviller.cryogenic.ui.screens.TitledNavKey
import java.util.Locale

@Composable
fun GameClipSettingsScreen(
    key: NestedNavKey.Settings,
    settingsScreenKey: TitledNavKey?,
    mainScreenKey: TitledNavKey?
) {
    val context = LocalContext.current
    val library = remember(context) { GameClipLibrary(context) }
    var settings by remember { mutableStateOf(library.settings()) }
    var clips by remember { mutableStateOf(library.clips()) }
    var audioCaptureEnabled by remember {
        mutableStateOf(context.getSharedPreferences("gameclip_settings", android.content.Context.MODE_PRIVATE)
            .getBoolean("audio_capture_enabled", true))
    }
    fun refresh() { clips = library.clips() }

    BaseScreen(
        Triple(key, mainScreenKey, false),
        Triple(NormalNavKey.Settings.GameClip, settingsScreenKey, false)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.cryo_gameclip_quality), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.cryo_gameclip_resolution))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("720p", "1080p").forEach { value ->
                            if (settings.resolution == value) Button(onClick = {}) { Text(value) }
                            else OutlinedButton(onClick = {
                                settings = settings.copy(resolution = value)
                                library.saveSettings(settings.resolution, settings.fps, settings.replaySeconds)
                            }) { Text(value) }
                        }
                    }
                    Text(stringResource(R.string.cryo_gameclip_fps) + ": ${settings.fps}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15, 30, 45, 60).forEach { value ->
                            if (settings.fps == value) Button(onClick = {}) { Text(value.toString()) }
                            else OutlinedButton(onClick = {
                                settings = settings.copy(fps = value)
                                library.saveSettings(settings.resolution, settings.fps, settings.replaySeconds)
                            }) { Text(value.toString()) }
                        }
                    }
                    Text(stringResource(R.string.cryo_gameclip_replay) + ": ${settings.replaySeconds}s")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(30, 60, 120).forEach { value ->
                            if (settings.replaySeconds == value) Button(onClick = {}) { Text("${value}s") }
                            else OutlinedButton(onClick = {
                                settings = settings.copy(replaySeconds = value)
                                library.saveSettings(settings.resolution, settings.fps, settings.replaySeconds)
                            }) { Text("${value}s") }
                        }
                    }
                    Text(stringResource(R.string.cryo_gameclip_capture_note), style = MaterialTheme.typography.bodySmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.cryo_gameclip_audio_toggle))
                            Text(
                                stringResource(R.string.cryo_gameclip_audio_note),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = audioCaptureEnabled,
                            onCheckedChange = { enabled ->
                                audioCaptureEnabled = enabled
                                context.getSharedPreferences("gameclip_settings", android.content.Context.MODE_PRIVATE)
                                    .edit().putBoolean("audio_capture_enabled", enabled).apply()
                            }
                        )
                    }
                    Text(stringResource(R.string.cryo_gameclip_controls), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text(stringResource(R.string.cryo_gameclip_library), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.cryo_gameclip_save_path), style = MaterialTheme.typography.bodySmall)
            if (clips.isEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.cryo_gameclip_empty), Modifier.padding(16.dp))
                }
            } else {
                clips.forEach { clip ->
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(clip.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                String.format(Locale.US, "%.1f MB · %s", clip.sizeBytes / 1048576.0,
                                    java.text.DateFormat.getDateTimeInstance().format(java.util.Date(clip.modifiedAt))),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    runCatching {
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", clip.file)
                                        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")
                                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }.onFailure {
                                        Toast.makeText(context, it.message ?: "Cannot open clip", Toast.LENGTH_LONG).show()
                                    }
                                }) { Text(stringResource(R.string.cryo_gameclip_open)) }
                                OutlinedButton(onClick = {
                                    if (library.delete(clip)) refresh()
                                    else Toast.makeText(context, "Could not delete clip", Toast.LENGTH_SHORT).show()
                                }) { Text(stringResource(R.string.cryo_gameclip_delete)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
