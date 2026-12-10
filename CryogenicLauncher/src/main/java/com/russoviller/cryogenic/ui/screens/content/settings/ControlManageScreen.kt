package com.russoviller.cryogenic.ui.screens.content.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.game.control.zl.ZlControlLayout
import com.russoviller.cryogenic.game.control.zl.ZlControlStore
import com.russoviller.cryogenic.hud.PojavConverter
import com.russoviller.cryogenic.hud.Zl1ControlImporter
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.ui.base.BaseScreen
import com.russoviller.cryogenic.ui.screens.NestedNavKey
import com.russoviller.cryogenic.ui.screens.TitledNavKey
import com.russoviller.cryogenic.viewmodel.ErrorViewModel
import com.russoviller.cryogenic.viewmodel.EventViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ControlManageScreen(
    key: NestedNavKey.Settings,
    settingsScreenKey: TitledNavKey?,
    mainScreenKey: TitledNavKey?,
    eventViewModel: EventViewModel,
    submitError: (ErrorViewModel.ThrowableMessage) -> Unit
) {
    val context = LocalContext.current
    val profile = remember { File(PathManager.DIR_CONTROL_LAYOUTS, "zl1-controls/primary.json") }
    var layout by remember { mutableStateOf(ZlControlLayout.survival()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(profile) {
        layout = withContext(Dispatchers.IO) { ZlControlStore.loadOrCreate(profile) }
        loaded = true
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Cannot read selected file")
                val metrics = context.resources.displayMetrics
                val screen = PojavConverter.Screen(
                    maxOf(metrics.widthPixels, metrics.heightPixels),
                    minOf(metrics.widthPixels, metrics.heightPixels),
                    metrics.density
                )
                Zl1ControlImporter.convert(text, "Imported ZL1", screen)
            }.onSuccess { imported ->
                runCatching { ZlControlStore.save(profile, imported) }
                    .onSuccess {
                        layout = imported
                        Toast.makeText(context, "ZL1 controls imported", Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { Toast.makeText(context, "Save failed: ${it.message}", Toast.LENGTH_LONG).show() }
            }.onFailure {
                Toast.makeText(context, "Import failed: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    BaseScreen(
        Triple(key, mainScreenKey, false),
        Triple(com.russoviller.cryogenic.ui.screens.NormalNavKey.Settings.ControlManager, settingsScreenKey, false)
    ) { isVisible ->
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("ZL1 TOUCH CONTROLS", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Cryogenic now uses the independent ZL1-style touch runtime. Import a Zalith Launcher 1 / Pojav JSON layout here, then edit its positions and buttons from the in-game Controls editor.",
                style = MaterialTheme.typography.bodyMedium
            )
            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.large) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (loaded) layout.name else "Loading profile…", style = MaterialTheme.typography.titleLarge)
                    Text("${layout.buttons.size} buttons · ${layout.joysticks.size} joysticks · ${layout.drawers.size} drawers")
                    Text("Profile: ${profile.name}", style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) }, enabled = loaded) {
                    Text("Import ZL1 / Pojav")
                }
                OutlinedButton(onClick = {
                    val defaults = ZlControlLayout.survival()
                    runCatching { ZlControlStore.save(profile, defaults) }
                        .onSuccess { layout = defaults; Toast.makeText(context, "Default controls restored", Toast.LENGTH_SHORT).show() }
                        .onFailure { Toast.makeText(context, "Restore failed: ${it.message}", Toast.LENGTH_LONG).show() }
                }, enabled = loaded) { Text("Restore default") }
            }
            Spacer(Modifier.height(4.dp))
            Text("To edit: start Minecraft → open the in-game menu → Controls → Edit layout. Drag controls to reposition them, tap a button to change its label/key, then Save.", style = MaterialTheme.typography.bodyMedium)
        }
    }
}
