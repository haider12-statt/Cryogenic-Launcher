package com.russoviller.cryogenic.ui.screens.main.control_editor

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Slider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.border
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.game.control.zl.ZlBounds
import com.russoviller.cryogenic.game.control.zl.ZlButton
import com.russoviller.cryogenic.game.control.zl.ZlControlLayout
import com.russoviller.cryogenic.game.control.zl.ZlEvent
import com.russoviller.cryogenic.game.control.zl.ZlJoystick
import com.russoviller.cryogenic.game.control.zl.ZlDrawer
import com.russoviller.cryogenic.game.control.zl.DrawerDirection
import com.russoviller.cryogenic.hud.PojavConverter
import com.russoviller.cryogenic.hud.Zl1ControlImporter
import kotlin.math.roundToInt


private fun resizedControl(
    layout: ZlControlLayout,
    id: String,
    bounds: ZlBounds
): ZlControlLayout {
    return layout.copy(
        buttons = layout.buttons.map {
            if (it.id == id) it.copy(bounds = bounds) else it
        },
        joysticks = layout.joysticks.map {
            if (it.id == id) it.copy(bounds = bounds) else it
        },
        drawers = layout.drawers.map { drawer ->
            drawer.copy(
                bounds = if (drawer.id == id) bounds else drawer.bounds,
                buttons = drawer.buttons.map {
                    if (it.id == id) it.copy(bounds = bounds) else it
                }
            )
        }
    )
}

private fun deleteControl(
    layout: ZlControlLayout,
    id: String
): ZlControlLayout {
    return layout.copy(
        buttons = layout.buttons.filterNot { it.id == id },
        joysticks = layout.joysticks.filterNot { it.id == id },
        drawers = layout.drawers
            .filterNot { it.id == id }
            .map { drawer ->
                drawer.copy(
                    buttons = drawer.buttons.filterNot { it.id == id }
                )
            }
    )
}

private fun cloneButton(
    layout: ZlControlLayout,
    id: String
): Pair<ZlControlLayout, String>? {
    val newId = "clone_${java.util.UUID.randomUUID().toString().take(8)}"

    fun moved(bounds: ZlBounds) = bounds.copy(
        x = (bounds.x + .025f).coerceAtMost(1f - bounds.width),
        y = (bounds.y + .025f).coerceAtMost(1f - bounds.height)
    )

    val top = layout.buttons.firstOrNull { it.id == id }

    if (top != null) {
        val copy = top.copy(
            id = newId,
            bounds = moved(top.bounds)
        )
        return layout.copy(buttons = layout.buttons + copy) to newId
    }

    val parent = layout.drawers.firstOrNull { drawer ->
        drawer.buttons.any { it.id == id }
    } ?: return null

    val source = parent.buttons.first { it.id == id }
    val copy = source.copy(
        id = newId,
        bounds = moved(source.bounds)
    )

    val updated = layout.copy(
        drawers = layout.drawers.map { drawer ->
            if (drawer.id == parent.id) {
                drawer.copy(buttons = drawer.buttons + copy)
            } else {
                drawer
            }
        }
    )

    return updated to newId
}

private fun addDrawerButton(
    layout: ZlControlLayout,
    drawerId: String
): ZlControlLayout? {
    val drawer = layout.drawers.firstOrNull {
        it.id == drawerId
    } ?: return null

    val width = .09f
    val height = .12f

    val rightX = drawer.bounds.x + drawer.bounds.width + .015f
    val leftX = drawer.bounds.x - width - .015f

    val x = if (rightX + width <= 1f) {
        rightX
    } else {
        leftX.coerceAtLeast(0f)
    }

    val y = drawer.bounds.y.coerceIn(0f, 1f - height)
    val id = "sub_${java.util.UUID.randomUUID().toString().take(8)}"

    val child = ZlButton(
        id,
        "KEY",
        ZlBounds(x, y, width, height),
        listOf(ZlEvent(key = "GLFW_KEY_Q"))
    )

    return layout.copy(
        drawers = layout.drawers.map {
            if (it.id == drawerId) {
                it.copy(buttons = it.buttons + child)
            } else {
                it
            }
        }
    )
}

@Composable
fun ZlControlEditor(
    layout: ZlControlLayout,
    onLayoutChange: (ZlControlLayout) -> Unit,
    onSave: () -> Unit,
    onExit: () -> Unit
) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    var editingButton by remember { mutableStateOf<ZlButton?>(null) }
    var draftLabel by remember { mutableStateOf("") }
    var draftKey by remember { mutableStateOf("") }
    var draftToggle by remember { mutableStateOf(false) }
    var draftSwipe by remember { mutableStateOf(false) }
    var draftPassThrough by remember { mutableStateOf(false) }
    var draftOpacity by remember { mutableStateOf(.72f) }
    val latestLayout by rememberUpdatedState(layout)
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current.density
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Cannot read selected file")
                Zl1ControlImporter.convert(
                    text,
                    "Imported ZL1",
                    PojavConverter.Screen(
                        (configuration.screenWidthDp * density).roundToInt().coerceAtLeast(1),
                        (configuration.screenHeightDp * density).roundToInt().coerceAtLeast(1),
                        density
                    )
                )
            }.onSuccess {
                onLayoutChange(it)
                selectedId = null
                Toast.makeText(context, "ZL1 controls imported", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Import failed: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = .30f))) {
        val screenWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val screenHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        layout.buttons.forEach { button ->
            val initialX = button.bounds.x
            val initialY = button.bounds.y
            val controlWidth = button.bounds.width
            val controlHeight = button.bounds.height
            var dragX = initialX
            var dragY = initialY
            Surface(
                modifier = Modifier
                    .offset { IntOffset((maxWidth * initialX).roundToPx(), (maxHeight * initialY).roundToPx()) }
                    .size(width = maxWidth * controlWidth, height = maxHeight * controlHeight)
                    .pointerInput(button.id) {
                        detectDragGestures(onDrag = { change, amount ->
                            change.consume()
                            dragX = (dragX + amount.x / screenWidthPx).coerceIn(0f, 1f - controlWidth)
                            dragY = (dragY + amount.y / screenHeightPx).coerceIn(0f, 1f - controlHeight)
                            val current = latestLayout
                            val base = current.buttons.firstOrNull { it.id == button.id } ?: button
                            val updated = base.copy(bounds = base.bounds.copy(x = dragX, y = dragY))
                            onLayoutChange(current.copy(buttons = current.buttons.map { if (it.id == button.id) updated else it }))
                        })
                    }
                    .clickable {
                        selectedId = button.id
                        editingButton = button
                        draftLabel = button.label
                        draftKey = button.events.joinToString(", ") { it.key }
                        draftToggle = button.toggle
                        draftSwipe = button.swipe
                        draftPassThrough = button.passThrough
                        draftOpacity = button.opacity
                    }
                    .border(2.dp, if (selectedId == button.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
                color = MaterialTheme.colorScheme.surface.copy(alpha = .82f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(button.label, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        layout.drawers.forEach { drawer ->
            drawer.buttons.forEach { button ->
                val initialX = button.bounds.x
                val initialY = button.bounds.y
                val controlWidth = button.bounds.width
                val controlHeight = button.bounds.height
                var dragX = initialX
                var dragY = initialY
                Surface(
                    modifier = Modifier
                        .offset { IntOffset((maxWidth * initialX).roundToPx(), (maxHeight * initialY).roundToPx()) }
                        .size(width = maxWidth * controlWidth, height = maxHeight * controlHeight)
                        .pointerInput("${drawer.id}:${button.id}") {
                            detectDragGestures(onDrag = { change, amount ->
                                change.consume()
                                dragX = (dragX + amount.x / screenWidthPx).coerceIn(0f, 1f - controlWidth)
                                dragY = (dragY + amount.y / screenHeightPx).coerceIn(0f, 1f - controlHeight)
                                val current = latestLayout
                                val updatedDrawers = current.drawers.map { currentDrawer ->
                                    if (currentDrawer.id != drawer.id) currentDrawer else currentDrawer.copy(
                                        buttons = currentDrawer.buttons.map { child ->
                                            if (child.id == button.id) child.copy(bounds = child.bounds.copy(x = dragX, y = dragY)) else child
                                        }
                                    )
                                }
                                onLayoutChange(current.copy(drawers = updatedDrawers))
                            })
                        }
                        .clickable {
                            selectedId = button.id
                            editingButton = button
                            draftLabel = button.label
                            draftKey = button.events.joinToString(", ") { it.key }
                            draftToggle = button.toggle
                            draftSwipe = button.swipe
                            draftPassThrough = button.passThrough
                            draftOpacity = button.opacity
                        }
                        .border(2.dp, if (selectedId == button.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary, RoundedCornerShape(12.dp)),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = .82f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(button.label, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        layout.joysticks.forEach { joystick ->
            val initialX = joystick.bounds.x
            val initialY = joystick.bounds.y
            val joystickWidth = joystick.bounds.width
            val joystickHeight = joystick.bounds.height
            var dragX = initialX
            var dragY = initialY
            Surface(
                modifier = Modifier
                    .offset { IntOffset((maxWidth * initialX).roundToPx(), (maxHeight * initialY).roundToPx()) }
                    .size(width = maxWidth * joystickWidth, height = maxHeight * joystickHeight)
                    .pointerInput(joystick.id) {
                        detectDragGestures(onDrag = { change, amount ->
                            change.consume()
                            dragX = (dragX + amount.x / screenWidthPx).coerceIn(0f, 1f - joystickWidth)
                            dragY = (dragY + amount.y / screenHeightPx).coerceIn(0f, 1f - joystickHeight)
                            val current = latestLayout
                            val base = current.joysticks.firstOrNull { it.id == joystick.id } ?: joystick
                            val updated = base.copy(bounds = base.bounds.copy(x = dragX, y = dragY))
                            onLayoutChange(current.copy(joysticks = current.joysticks.map { if (it.id == joystick.id) updated else it }))
                        })
                    }
                    .clickable { selectedId = joystick.id }
                    .border(2.dp, if (selectedId == joystick.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
                color = MaterialTheme.colorScheme.surface.copy(alpha = .62f),
                shape = CircleShape
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("MOVE", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        layout.drawers.forEach { drawer ->
            val initialX = drawer.bounds.x
            val initialY = drawer.bounds.y
            val drawerWidth = drawer.bounds.width
            val drawerHeight = drawer.bounds.height
            var dragX = initialX
            var dragY = initialY
            Surface(
                modifier = Modifier
                    .offset { IntOffset((maxWidth * initialX).roundToPx(), (maxHeight * initialY).roundToPx()) }
                    .size(width = maxWidth * drawerWidth, height = maxHeight * drawerHeight)
                    .pointerInput(drawer.id) {
                        detectDragGestures(onDrag = { change, amount ->
                            change.consume()
                            dragX = (dragX + amount.x / screenWidthPx).coerceIn(0f, 1f - drawerWidth)
                            dragY = (dragY + amount.y / screenHeightPx).coerceIn(0f, 1f - drawerHeight)
                            val current = latestLayout
                            val base = current.drawers.firstOrNull { it.id == drawer.id } ?: drawer
                            val updated = base.copy(bounds = base.bounds.copy(x = dragX, y = dragY))
                            onLayoutChange(current.copy(drawers = current.drawers.map { if (it.id == drawer.id) updated else it }))
                        })
                    }
                    .clickable { selectedId = drawer.id }
                    .border(2.dp, if (selectedId == drawer.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary, RoundedCornerShape(12.dp)),
                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = .75f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(drawer.label, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        val selectedBounds =
            (layout.buttons + layout.drawers.flatMap { it.buttons })
                .firstOrNull { it.id == selectedId }?.bounds
                ?: layout.joysticks.firstOrNull {
                    it.id == selectedId
                }?.bounds
                ?: layout.drawers.firstOrNull {
                    it.id == selectedId
                }?.bounds

        if (selectedId != null && selectedBounds != null) {
            val resizeId = selectedId!!

            Box(
                modifier = Modifier
                    .offset(
                        x = maxWidth * (
                            selectedBounds.x + selectedBounds.width
                        ) - 12.dp,
                        y = maxHeight * (
                            selectedBounds.y + selectedBounds.height
                        ) - 12.dp
                    )
                    .size(24.dp)
                    .background(
                        MaterialTheme.colorScheme.primary,
                        CircleShape
                    )
                    .border(
                        2.dp,
                        MaterialTheme.colorScheme.onPrimary,
                        CircleShape
                    )
                    .pointerInput(resizeId, selectedBounds) {
                        var width = selectedBounds.width
                        var height = selectedBounds.height

                        detectDragGestures { change, amount ->
                            change.consume()

                            width = (
                                width + amount.x / screenWidthPx
                            ).coerceIn(
                                .04f,
                                1f - selectedBounds.x
                            )

                            height = (
                                height + amount.y / screenHeightPx
                            ).coerceIn(
                                .04f,
                                1f - selectedBounds.y
                            )

                            onLayoutChange(
                                resizedControl(
                                    latestLayout,
                                    resizeId,
                                    selectedBounds.copy(
                                        width = width,
                                        height = height
                                    )
                                )
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "↘",
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }


        Surface(
            modifier = Modifier.align(Alignment.TopCenter).padding(10.dp).widthIn(max = 760.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = .96f),
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 8.dp
        ) {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("ZL Controls", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) }) { Text("Import ZL1") }
                    Button(onClick = onSave) { Text("Save") }
                    TextButton(onClick = onExit) { Text("Exit") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        val id = "custom_${java.util.UUID.randomUUID().toString().take(8)}"
                        val added = ZlButton(id, "KEY", ZlBounds(.42f, .36f, .10f, .14f), listOf(ZlEvent(key = "GLFW_KEY_Q")))
                        onLayoutChange(latestLayout.copy(buttons = latestLayout.buttons + added))
                        selectedId = id
                        editingButton = added
                        draftLabel = added.label
                        draftKey = "GLFW_KEY_Q"
                    }) { Text("Add button") }
                    OutlinedButton(onClick = {
                        val id = "joystick_${java.util.UUID.randomUUID().toString().take(8)}"
                        onLayoutChange(latestLayout.copy(joysticks = latestLayout.joysticks + ZlJoystick(
                            id, ZlBounds(.04f, .52f, .26f, .42f),
                            up = listOf(ZlEvent(key = "GLFW_KEY_W")), down = listOf(ZlEvent(key = "GLFW_KEY_S")),
                            left = listOf(ZlEvent(key = "GLFW_KEY_A")), right = listOf(ZlEvent(key = "GLFW_KEY_D")),
                            forwardLock = true
                        )))
                        selectedId = id
                    }) { Text("Add joystick") }
                    OutlinedButton(onClick = {
                        val id = "drawer_${java.util.UUID.randomUUID().toString().take(8)}"
                        val drawer = ZlDrawer(
                            id, "TOOLS", ZlBounds(.03f, .30f, .10f, .12f),
                            listOf(
                                ZlButton("${id}_inv", "INV", ZlBounds(.15f, .30f, .09f, .12f), listOf(ZlEvent(key = "GLFW_KEY_E"))),
                                ZlButton("${id}_drop", "DROP", ZlBounds(.25f, .30f, .09f, .12f), listOf(ZlEvent(key = "GLFW_KEY_Q")))
                            ), DrawerDirection.RIGHT
                        )
                        onLayoutChange(latestLayout.copy(drawers = latestLayout.drawers + drawer))
                        selectedId = id
                    }) { Text("Add drawer") }
                    OutlinedButton(
                        enabled = latestLayout.buttons.any {
                            it.id == selectedId
                        } || latestLayout.drawers.any { drawer ->
                            drawer.buttons.any { it.id == selectedId }
                        },
                        onClick = {
                            val id = selectedId ?: return@OutlinedButton

                            cloneButton(latestLayout, id)?.let {
                                (updated, newId) ->
                                onLayoutChange(updated)
                                selectedId = newId
                            }
                        }
                    ) {
                        Text("Clone")
                    }

                    OutlinedButton(
                        enabled = latestLayout.drawers.any {
                            it.id == selectedId
                        },
                        onClick = {
                            val id = selectedId ?: return@OutlinedButton
                            addDrawerButton(
                                latestLayout,
                                id
                            )?.let(onLayoutChange)
                        }
                    ) {
                        Text("Add sub-button")
                    }

                    OutlinedButton(
                        enabled = selectedId != null,
                        onClick = {
                            val id = selectedId ?: return@OutlinedButton
                            onLayoutChange(
                                deleteControl(latestLayout, id)
                            )
                            selectedId = null
                            editingButton = null
                        }
                    ) {
                        Text("Delete")
                    }
                }
            }
        }
    }

    editingButton?.let { original ->
        AlertDialog(
            onDismissRequest = { editingButton = null },
            title = { Text("Edit control") },
            text = {
                androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextField(value = draftLabel, onValueChange = { draftLabel = it }, label = { Text("Label") }, singleLine = true)
                    TextField(value = draftKey, onValueChange = { draftKey = it }, label = { Text("GLFW keys / events") }, singleLine = true)
                    Text("Separate multiple events with commas.", style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = draftToggle, onCheckedChange = { draftToggle = it })
                        Text("Toggle / sticky")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = draftSwipe, onCheckedChange = { draftSwipe = it })
                        Text("Swipe between buttons")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = draftPassThrough, onCheckedChange = { draftPassThrough = it })
                        Text("Pass touch through to mouse")
                    }
                    Text("Opacity ${(draftOpacity * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                    Slider(value = draftOpacity, onValueChange = { draftOpacity = it }, valueRange = .1f..1f)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val updated = original.copy(
                        label = draftLabel,
                        events = draftKey.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { ZlEvent(key = it) },
                        toggle = draftToggle,
                        swipe = draftSwipe,
                        passThrough = draftPassThrough,
                        opacity = draftOpacity
                    )
                    onLayoutChange(latestLayout.copy(
                        buttons = latestLayout.buttons.map { if (it.id == original.id) updated else it },
                        drawers = latestLayout.drawers.map { drawer ->
                            drawer.copy(buttons = drawer.buttons.map { if (it.id == original.id) updated else it })
                        }
                    ))
                    editingButton = null
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { editingButton = null }) { Text("Cancel") } }
        )
    }
}
