package com.russoviller.cryogenic.ui.screens.main.control_editor

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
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
import com.russoviller.cryogenic.ui.control.GamepadBindingKeyboard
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
        layers = layout.layers.map { layer ->
            layer.copy(
                buttons = layer.buttons.map { if (it.id == id) it.copy(bounds = bounds) else it },
                joysticks = layer.joysticks.map { if (it.id == id) it.copy(bounds = bounds) else it }
            )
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
        layers = layout.layers.filterNot { it.id == id }.map { layer ->
            layer.copy(
                buttons = layer.buttons.filterNot { it.id == id },
                joysticks = layer.joysticks.filterNot { it.id == id }
            )
        },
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

    val parent = layout.drawers.firstOrNull { drawer -> drawer.buttons.any { it.id == id } }
    if (parent != null) {
        val source = parent.buttons.first { it.id == id }
        val copy = source.copy(id = newId, bounds = moved(source.bounds))
        val updated = layout.copy(drawers = layout.drawers.map { drawer ->
            if (drawer.id == parent.id) drawer.copy(buttons = drawer.buttons + copy) else drawer
        })
        return updated to newId
    }

    val layer = layout.layers.firstOrNull { item -> item.buttons.any { it.id == id } } ?: return null
    val source = layer.buttons.first { it.id == id }
    val copy = source.copy(id = newId, bounds = moved(source.bounds))
    val updated = layout.copy(layers = layout.layers.map { item ->
        if (item.id == layer.id) item.copy(buttons = item.buttons + copy) else item
    })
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
    screenWidthPx: Int,
    screenHeightPx: Int,
    onExit: () -> Unit
) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    var scaleDraft by remember(selectedId) { mutableStateOf(1f) }
    var scaleBaseBounds by remember(selectedId) { mutableStateOf<ZlBounds?>(null) }
    var editingButton by remember { mutableStateOf<ZlButton?>(null) }
    var draftLabel by remember { mutableStateOf("") }
    var draftEvents by remember { mutableStateOf<List<ZlEvent>>(emptyList()) }
    var draftTapSequence by remember { mutableStateOf(false) }
    var showEventKeyboard by remember { mutableStateOf(false) }
    var draftToggle by remember { mutableStateOf(false) }
    var draftSwipe by remember { mutableStateOf(false) }
    var draftPassThrough by remember { mutableStateOf(false) }
    var draftOpacity by remember { mutableStateOf(.72f) }

    var editingJoystick by remember { mutableStateOf<ZlJoystick?>(null) }
    var joystickUp by remember { mutableStateOf("") }
    var joystickDown by remember { mutableStateOf("") }
    var joystickLeft by remember { mutableStateOf("") }
    var joystickRight by remember { mutableStateOf("") }
    var joystickDeadZone by remember { mutableStateOf(.18f) }
    var joystickForwardLock by remember { mutableStateOf(false) }
    var joystickForwardLockThreshold by remember { mutableStateOf(.3f) }
    var joystickAbsolute by remember { mutableStateOf(false) }

    var editingDrawer by remember { mutableStateOf<ZlDrawer?>(null) }
    var drawerLabel by remember { mutableStateOf("") }
    var drawerDirection by remember { mutableStateOf(DrawerDirection.RIGHT) }

    var panelOffset by remember { mutableStateOf(IntOffset.Zero) }
    var toolbarOffset by remember { mutableStateOf(IntOffset.Zero) }

    fun selectButton(button: ZlButton) {
        selectedId = button.id
        editingJoystick = null
        editingDrawer = null
        editingButton = button
        scaleDraft = 1f
        scaleBaseBounds = null
        draftLabel = button.label
        draftEvents = button.events.toList()
        draftTapSequence = button.tapSequence
        draftToggle = button.toggle
        draftSwipe = button.swipe
        draftPassThrough = button.passThrough
        draftOpacity = button.opacity
    }

    fun selectJoystick(joystick: ZlJoystick) {
        selectedId = joystick.id
        editingButton = null
        editingDrawer = null
        editingJoystick = joystick
        joystickUp = joystick.up.joinToString(", ") { it.key }
        joystickDown = joystick.down.joinToString(", ") { it.key }
        joystickLeft = joystick.left.joinToString(", ") { it.key }
        joystickRight = joystick.right.joinToString(", ") { it.key }
        joystickDeadZone = joystick.deadZone
        joystickForwardLock = joystick.forwardLock
        joystickForwardLockThreshold = joystick.forwardLockThreshold
        joystickAbsolute = joystick.absolute
        scaleDraft = 1f
        scaleBaseBounds = null
    }

    fun selectDrawer(drawer: ZlDrawer) {
        selectedId = drawer.id
        editingButton = null
        editingJoystick = null
        editingDrawer = drawer
        drawerLabel = drawer.label
        drawerDirection = drawer.direction
        scaleDraft = 1f
        scaleBaseBounds = null
    }

    val latestLayout by rememberUpdatedState(layout)
    val context = LocalContext.current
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
                        screenWidthPx.coerceAtLeast(1),
                        screenHeightPx.coerceAtLeast(1),
                        density
                    )
                )
            }.onSuccess {
                onLayoutChange(it)
                selectedId = null
                editingButton = null
                editingJoystick = null
                editingDrawer = null
                Toast.makeText(context, "ZL1 controls imported", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Import failed: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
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
                    .combinedClickable(onClick = {}, onLongClick = { selectButton(button) })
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
                    
                    .border(2.dp, if (selectedId == button.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
                color = MaterialTheme.colorScheme.surface.copy(alpha = .68f),
                contentColor = Color.White,
                shape = RoundedCornerShape(12.dp)
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(button.label, style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }

        // Layer controls stay visible in the editor even when their runtime layer is hidden.
        layout.layers.forEach { layer ->
            layer.buttons.forEach { button ->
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
                        .combinedClickable(onClick = {}, onLongClick = { selectButton(button) })
                        .pointerInput("layer:${layer.id}:${button.id}") {
                            detectDragGestures { change, amount ->
                                change.consume()
                                dragX = (dragX + amount.x / screenWidthPx).coerceIn(0f, 1f - controlWidth)
                                dragY = (dragY + amount.y / screenHeightPx).coerceIn(0f, 1f - controlHeight)
                                val current = latestLayout
                                val updatedLayers = current.layers.map { currentLayer ->
                                    if (currentLayer.id != layer.id) currentLayer else currentLayer.copy(
                                        buttons = currentLayer.buttons.map { child ->
                                            if (child.id == button.id) child.copy(bounds = child.bounds.copy(x = dragX, y = dragY)) else child
                                        }
                                    )
                                }
                                onLayoutChange(current.copy(layers = updatedLayers))
                            }
                        }
                        .border(2.dp, if (selectedId == button.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary, RoundedCornerShape(12.dp)),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .68f),
                    contentColor = Color.White,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(button.label, style = MaterialTheme.typography.labelLarge)
                    }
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
                        .combinedClickable(onClick = {}, onLongClick = { selectButton(button) })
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
                        
                        .border(2.dp, if (selectedId == button.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary, RoundedCornerShape(12.dp)),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = .68f),
                    contentColor = Color.White,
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
                    .combinedClickable(onClick = {}, onLongClick = { selectJoystick(joystick) })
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
                    
                    .border(2.dp, if (selectedId == joystick.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
                color = MaterialTheme.colorScheme.surface.copy(alpha = .62f),
                shape = CircleShape
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("MOVE", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        layout.layers.forEach { layer ->
            layer.joysticks.forEach { joystick ->
                val initialX = joystick.bounds.x
                val initialY = joystick.bounds.y
                val controlWidth = joystick.bounds.width
                val controlHeight = joystick.bounds.height
                var dragX = initialX
                var dragY = initialY
                Surface(
                    modifier = Modifier
                        .offset { IntOffset((maxWidth * initialX).roundToPx(), (maxHeight * initialY).roundToPx()) }
                        .size(width = maxWidth * controlWidth, height = maxHeight * controlHeight)
                        .combinedClickable(onClick = {}, onLongClick = { selectJoystick(joystick) })
                        .pointerInput("layer:${layer.id}:${joystick.id}") {
                            detectDragGestures { change, amount ->
                                change.consume()
                                dragX = (dragX + amount.x / screenWidthPx).coerceIn(0f, 1f - controlWidth)
                                dragY = (dragY + amount.y / screenHeightPx).coerceIn(0f, 1f - controlHeight)
                                onLayoutChange(resizedControl(
                                    latestLayout, joystick.id,
                                    joystick.bounds.copy(x = dragX, y = dragY)
                                ))
                            }
                        }
                        .border(2.dp, if (selectedId == joystick.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary, CircleShape),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .55f),
                    shape = CircleShape
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("LAYER MOVE", style = MaterialTheme.typography.labelSmall)
                    }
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
                    .combinedClickable(onClick = {}, onLongClick = { selectDrawer(drawer) })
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
            (layout.buttons + layout.drawers.flatMap { it.buttons } + layout.layers.flatMap { it.buttons })
                .firstOrNull { it.id == selectedId }?.bounds
                ?: (layout.joysticks + layout.layers.flatMap { it.joysticks }).firstOrNull {
                    it.id == selectedId
                }?.bounds
                ?: layout.drawers.firstOrNull {
                    it.id == selectedId
                }?.bounds

        if (selectedId != null && selectedBounds != null) {
            val resizeId = selectedId!!
            // Keep the pointer gesture alive while bounds update on every drag frame.
            // Keying pointerInput by selectedBounds cancels the active drag after its first move.
            val latestSelectedBounds = rememberUpdatedState(selectedBounds)

            Box(
                modifier = Modifier
                    .offset(
                        x = maxWidth * (selectedBounds.x + selectedBounds.width) - 20.dp,
                        y = maxHeight * (selectedBounds.y + selectedBounds.height) - 20.dp
                    )
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                    .border(2.dp, MaterialTheme.colorScheme.onPrimary, CircleShape)
                    .pointerInput(resizeId) {
                        var width = latestSelectedBounds.value.width
                        var height = latestSelectedBounds.value.height

                        detectDragGestures { change, amount ->
                            change.consume()
                            val currentBounds = latestSelectedBounds.value
                            width = (width + amount.x / screenWidthPx)
                                .coerceIn(.04f, 1f - currentBounds.x)
                            height = (height + amount.y / screenHeightPx)
                                .coerceIn(.04f, 1f - currentBounds.y)

                            onLayoutChange(
                                resizedControl(
                                    latestLayout,
                                    resizeId,
                                    currentBounds.copy(width = width, height = height)
                                )
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("↘", color = MaterialTheme.colorScheme.onPrimary)
            }
        }


        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset { toolbarOffset }
                .padding(6.dp)
                .widthIn(max = 360.dp)
                .fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface.copy(alpha = .96f),
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 8.dp
        ) {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.fillMaxWidth().padding(5.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ZL Controls", modifier = Modifier.pointerInput(Unit) { detectDragGestures { change, amount -> change.consume(); toolbarOffset = IntOffset(toolbarOffset.x + amount.x.roundToInt(), toolbarOffset.y + amount.y.roundToInt()) } }, style = MaterialTheme.typography.titleSmall)
                    OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) }) { Text("Import ZL1") }
                    Button(onClick = onSave) { Text("Save") }
                    TextButton(onClick = onExit) { Text("Exit") }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        val id = "custom_${java.util.UUID.randomUUID().toString().take(8)}"
                        val added = ZlButton(id, "KEY", ZlBounds(.42f, .36f, .10f, .14f), listOf(ZlEvent(key = "GLFW_KEY_Q")))
                        onLayoutChange(latestLayout.copy(buttons = latestLayout.buttons + added))
                        selectButton(added)
                    }) { Text("Add button") }
                    OutlinedButton(onClick = {
                        val id = "joystick_${java.util.UUID.randomUUID().toString().take(8)}"
                        val added = ZlJoystick(
                            id, ZlBounds(.04f, .52f, .26f, .42f),
                            up = listOf(ZlEvent(key = "GLFW_KEY_W")), down = listOf(ZlEvent(key = "GLFW_KEY_S")),
                            left = listOf(ZlEvent(key = "GLFW_KEY_A")), right = listOf(ZlEvent(key = "GLFW_KEY_D")),
                            forwardLock = true
                        )
                        onLayoutChange(latestLayout.copy(joysticks = latestLayout.joysticks + added))
                        selectJoystick(added)
                    }) { Text("Add joystick") }
                    OutlinedButton(onClick = {
                        val layerId = "layer_${java.util.UUID.randomUUID().toString().take(8)}"
                        val buttonId = "${layerId}_button"
                        val layerButton = ZlButton(
                            buttonId, "KEY", ZlBounds(.52f, .38f, .10f, .14f),
                            listOf(ZlEvent(key = "GLFW_KEY_Q"))
                        )
                        val opener = ZlButton(
                            "${layerId}_open", "LAYER", ZlBounds(.34f, .04f, .10f, .09f),
                            listOf(ZlEvent(com.russoviller.layer_controller.event.ClickEvent.Type.SwitchLayer, layerId))
                        )
                        val layer = com.russoviller.cryogenic.game.control.zl.ZlLayer(
                            layerId, buttons = listOf(layerButton)
                        )
                        onLayoutChange(latestLayout.copy(
                            buttons = latestLayout.buttons + opener,
                            layers = latestLayout.layers + layer
                        ))
                        selectButton(layerButton)
                    }) { Text("Add layer") }
                    OutlinedButton(
                        enabled = latestLayout.layers.any { layer ->
                            layer.buttons.any { it.id == selectedId } ||
                                layer.joysticks.any { it.id == selectedId }
                        },
                        onClick = {
                            val selected = selectedId ?: return@OutlinedButton
                            val parent = latestLayout.layers.firstOrNull { layer ->
                                layer.buttons.any { it.id == selected } ||
                                    layer.joysticks.any { it.id == selected }
                            } ?: return@OutlinedButton
                            val id = "${parent.id}_button_${java.util.UUID.randomUUID().toString().take(6)}"
                            val added = ZlButton(
                                id, "KEY", ZlBounds(.52f, .56f, .10f, .14f),
                                listOf(ZlEvent(key = "GLFW_KEY_Q"))
                            )
                            onLayoutChange(latestLayout.copy(layers = latestLayout.layers.map { layer ->
                                if (layer.id == parent.id) layer.copy(buttons = layer.buttons + added) else layer
                            }))
                            selectButton(added)
                        }
                    ) { Text("Add layer button") }
                    OutlinedButton(
                        enabled = latestLayout.layers.any { layer ->
                            layer.buttons.any { it.id == selectedId } ||
                                layer.joysticks.any { it.id == selectedId }
                        },
                        onClick = {
                            val selected = selectedId ?: return@OutlinedButton
                            val parent = latestLayout.layers.firstOrNull { layer ->
                                layer.buttons.any { it.id == selected } ||
                                    layer.joysticks.any { it.id == selected }
                            } ?: return@OutlinedButton
                            val id = "${parent.id}_move_${java.util.UUID.randomUUID().toString().take(6)}"
                            val added = ZlJoystick(
                                id, ZlBounds(.04f, .52f, .26f, .42f),
                                up = listOf(ZlEvent(key = "GLFW_KEY_W")),
                                down = listOf(ZlEvent(key = "GLFW_KEY_S")),
                                left = listOf(ZlEvent(key = "GLFW_KEY_A")),
                                right = listOf(ZlEvent(key = "GLFW_KEY_D")),
                                forwardLock = true
                            )
                            onLayoutChange(latestLayout.copy(layers = latestLayout.layers.map { layer ->
                                if (layer.id == parent.id) layer.copy(joysticks = layer.joysticks + added) else layer
                            }))
                            selectJoystick(added)
                        }
                    ) { Text("Add layer joystick") }
                    OutlinedButton(
                        enabled = latestLayout.layers.any { layer ->
                            layer.buttons.any { it.id == selectedId } ||
                                layer.joysticks.any { it.id == selectedId }
                        },
                        onClick = {
                            val selected = selectedId ?: return@OutlinedButton
                            val parent = latestLayout.layers.firstOrNull { layer ->
                                layer.buttons.any { it.id == selected } ||
                                    layer.joysticks.any { it.id == selected }
                            } ?: return@OutlinedButton
                            val updated = latestLayout.copy(
                                layers = latestLayout.layers.filterNot { it.id == parent.id },
                                buttons = latestLayout.buttons.filterNot { button ->
                                    button.events.any { event ->
                                        event.type.isAboutLayers() && event.key == parent.id
                                    }
                                }
                            )
                            onLayoutChange(updated)
                            selectedId = null
                            editingButton = null
                            editingJoystick = null
                        }
                    ) { Text("Remove selected layer") }
                    OutlinedButton(
                        enabled = selectedId != null,
                        onClick = {
                            val id = selectedId ?: return@OutlinedButton
                            onLayoutChange(
                                deleteControl(latestLayout, id)
                            )
                            selectedId = null
                            editingButton = null
                            editingJoystick = null
                            editingDrawer = null
                        }
                    ) {
                        Text("Delete")
                    }
                }
            }
        }
    }

        if (selectedId != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset { panelOffset }
                    .padding(8.dp)
                    .widthIn(max = 190.dp)
                    .heightIn(max = 420.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = .90f),
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 12.dp
            ) {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(9.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .pointerInput(Unit) {
                                detectDragGestures { change, amount ->
                                    change.consume()
                                    panelOffset = IntOffset(
                                        panelOffset.x + amount.x.roundToInt(),
                                        panelOffset.y + amount.y.roundToInt()
                                    )
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "CONTROL EDITOR",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall
                        )
                        TextButton(onClick = {
                            selectedId = null
                            editingButton = null
                            editingJoystick = null
                            editingDrawer = null
                            panelOffset = IntOffset.Zero
                        }) {
                            Text("✕")
                        }
                    }

                    Text(
                        editingButton?.let { it.label.ifBlank { it.id } }
                            ?: "Selected: ${selectedId}",
                        style = MaterialTheme.typography.bodySmall
                    )

                    val selectedBoundsForPanel =
                        (latestLayout.buttons + latestLayout.drawers.flatMap { it.buttons } + latestLayout.layers.flatMap { it.buttons })
                            .firstOrNull { it.id == selectedId }?.bounds
                            ?: (latestLayout.joysticks + latestLayout.layers.flatMap { it.joysticks }).firstOrNull { it.id == selectedId }?.bounds
                            ?: latestLayout.drawers.firstOrNull { it.id == selectedId }?.bounds

                    selectedBoundsForPanel?.let { bounds ->
                        Text("SIZE & SCALE", style = MaterialTheme.typography.labelLarge)

                        Text("X · Width ${(bounds.width * 100).toInt()}%")
                        Slider(
                            value = bounds.width.coerceIn(.04f, (1f - bounds.x).coerceAtLeast(.04f)),
                            onValueChange = { value ->
                                onLayoutChange(
                                    resizedControl(
                                        latestLayout,
                                        selectedId ?: return@Slider,
                                        bounds.copy(width = value)
                                    )
                                )
                            },
                            valueRange = .04f..(1f - bounds.x).coerceAtLeast(.04f)
                        )

                        Text("Y · Height ${(bounds.height * 100).toInt()}%")
                        Slider(
                            value = bounds.height.coerceIn(.04f, (1f - bounds.y).coerceAtLeast(.04f)),
                            onValueChange = { value ->
                                onLayoutChange(
                                    resizedControl(
                                        latestLayout,
                                        selectedId ?: return@Slider,
                                        bounds.copy(height = value)
                                    )
                                )
                            },
                            valueRange = .04f..(1f - bounds.y).coerceAtLeast(.04f)
                        )

                        Text("Z · Scale ${"%.2f".format(scaleDraft)}×")
                        Slider(
                            value = scaleDraft,
                            onValueChange = { factor ->
                                val id = selectedId ?: return@Slider
                                val base = scaleBaseBounds ?: bounds.also {
                                    scaleBaseBounds = it
                                }
                                val width = (base.width * factor).coerceIn(.04f, 1f - base.x)
                                val height = (base.height * factor).coerceIn(.04f, 1f - base.y)
                                val centerX = base.x + base.width / 2f
                                val centerY = base.y + base.height / 2f
                                val newBounds = ZlBounds(
                                    (centerX - width / 2f).coerceIn(0f, 1f - width),
                                    (centerY - height / 2f).coerceIn(0f, 1f - height),
                                    width,
                                    height
                                )
                                scaleDraft = factor
                                onLayoutChange(resizedControl(latestLayout, id, newBounds))
                            },
                            valueRange = .5f..2f
                        )
                    }

                    editingButton?.let { original ->
                        TextField(
                            value = draftLabel,
                            onValueChange = { draftLabel = it },
                            label = { Text("Label") },
                            singleLine = true
                        )

                        Text("EVENT SEQUENCE", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = draftTapSequence,
                                onCheckedChange = {
                                    draftTapSequence = it
                                    if (it) {
                                        draftToggle = false
                                        draftSwipe = false
                                    }
                                }
                            )
                            Text("Run combo on one tap")
                        }
                        Text(
                            if (draftTapSequence)
                                "Each event is tapped in order. The sequence finishes even after you lift your finger."
                            else
                                "Events use normal hold behavior while the control is pressed.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (draftEvents.isEmpty()) {
                            Text("No events assigned", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            draftEvents.forEachIndexed { index, event ->
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            "${index + 1}. ${event.key.removePrefix("GLFW_KEY_").removePrefix("GLFW_MOUSE_BUTTON_")}",
                                            modifier = Modifier.weight(1f),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        TextButton(
                                            enabled = index > 0,
                                            onClick = {
                                                draftEvents = draftEvents.toMutableList().also {
                                                    val item = it.removeAt(index)
                                                    it.add(index - 1, item)
                                                }
                                            }
                                        ) { Text("↑") }
                                        TextButton(
                                            enabled = index < draftEvents.lastIndex,
                                            onClick = {
                                                draftEvents = draftEvents.toMutableList().also {
                                                    val item = it.removeAt(index)
                                                    it.add(index + 1, item)
                                                }
                                            }
                                        ) { Text("↓") }
                                        TextButton(onClick = {
                                            draftEvents = draftEvents.filterIndexed { i, _ -> i != index }
                                        }) { Text("Remove") }
                                    }
                                    if (draftTapSequence) {
                                        Text("Press: ${event.pressMs} ms", style = MaterialTheme.typography.bodySmall)
                                        Slider(
                                            value = event.pressMs.toFloat(),
                                            onValueChange = { value ->
                                                draftEvents = draftEvents.mapIndexed { i, item ->
                                                    if (i == index) item.copy(pressMs = value.toInt().coerceIn(10, 300)) else item
                                                }
                                            },
                                            valueRange = 10f..300f
                                        )
                                        Text("Gap after: ${event.gapMs} ms", style = MaterialTheme.typography.bodySmall)
                                        Slider(
                                            value = event.gapMs.toFloat(),
                                            onValueChange = { value ->
                                                draftEvents = draftEvents.mapIndexed { i, item ->
                                                    if (i == index) item.copy(gapMs = value.toInt().coerceIn(0, 300)) else item
                                                }
                                            },
                                            valueRange = 0f..300f
                                        )
                                    }
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { showEventKeyboard = true },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Add event") }

                        if (showEventKeyboard) {
                            GamepadBindingKeyboard(
                                selectedKeys = emptyList(),
                                onKeyAdd = { key ->
                                    draftEvents = draftEvents + ZlEvent(key = key)
                                    showEventKeyboard = false
                                },
                                onKeyRemove = {},
                                onDismissRequest = { showEventKeyboard = false }
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = draftToggle,
                                enabled = !draftTapSequence,
                                onCheckedChange = { draftToggle = it }
                            )
                            Text("Toggle / sticky")
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = draftSwipe,
                                enabled = !draftTapSequence,
                                onCheckedChange = { draftSwipe = it }
                            )
                            Text("Swipe between buttons")
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = draftPassThrough,
                                onCheckedChange = { draftPassThrough = it }
                            )
                            Text("Pass touch through")
                        }

                        Text(
                            "Opacity ${(draftOpacity * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall
                        )

                        Slider(
                            value = draftOpacity,
                            onValueChange = { draftOpacity = it },
                            valueRange = 0f..1f
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(onClick = {
                                val updated = original.copy(
                                    label = draftLabel,
                                    events = draftEvents.map { event ->
                                        val eventType = original.events.firstOrNull { it.key == event.key }?.type
                                            ?: event.type
                                        event.copy(type = eventType)
                                    },
                                    toggle = if (draftTapSequence) false else draftToggle,
                                    swipe = if (draftTapSequence) false else draftSwipe,
                                    tapSequence = draftTapSequence,
                                    passThrough = draftPassThrough,
                                    opacity = draftOpacity
                                )

                                onLayoutChange(
                                    latestLayout.copy(
                                        buttons = latestLayout.buttons.map {
                                            if (it.id == original.id) updated else it
                                        },
                                        drawers = latestLayout.drawers.map { drawer ->
                                            drawer.copy(
                                                buttons = drawer.buttons.map {
                                                    if (it.id == original.id) updated else it
                                                }
                                            )
                                        },
                                        layers = latestLayout.layers.map { layer ->
                                            layer.copy(buttons = layer.buttons.map {
                                                if (it.id == original.id) updated else it
                                            })
                                        }
                                    )
                                )
                                editingButton = updated
                            }) {
                                Text("Apply")
                            }

                            TextButton(onClick = {
                                editingButton = null
                                editingJoystick = null
                                editingDrawer = null
                                selectedId = null
                                panelOffset = IntOffset.Zero
                            }) {
                                Text("Close")
                            }
                        }
                    } ?: editingJoystick?.let { original ->
                        Text("JOYSTICK SETTINGS", style = MaterialTheme.typography.labelLarge)

                        TextField(
                            value = joystickUp,
                            onValueChange = { joystickUp = it },
                            label = { Text("Up · GLFW events") },
                            singleLine = true
                        )
                        TextField(
                            value = joystickDown,
                            onValueChange = { joystickDown = it },
                            label = { Text("Down · GLFW events") },
                            singleLine = true
                        )
                        TextField(
                            value = joystickLeft,
                            onValueChange = { joystickLeft = it },
                            label = { Text("Left · GLFW events") },
                            singleLine = true
                        )
                        TextField(
                            value = joystickRight,
                            onValueChange = { joystickRight = it },
                            label = { Text("Right · GLFW events") },
                            singleLine = true
                        )

                        Text("Dead Zone ${(joystickDeadZone * 100).toInt()}%")
                        Slider(
                            value = joystickDeadZone,
                            onValueChange = { joystickDeadZone = it },
                            valueRange = 0f..0.9f
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = joystickForwardLock,
                                onCheckedChange = { joystickForwardLock = it }
                            )
                            Text("Forward Lock")
                        }

                        if (joystickForwardLock) {
                            Text("Forward Lock Threshold ${(joystickForwardLockThreshold * 100).toInt()}%")
                            Slider(
                                value = joystickForwardLockThreshold,
                                onValueChange = { joystickForwardLockThreshold = it },
                                valueRange = 0f..1f
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = joystickAbsolute,
                                onCheckedChange = { joystickAbsolute = it }
                            )
                            Text("Fixed center")
                        }

                        Button(onClick = {
                            fun parseEvents(value: String) = value.split(',')
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                                .map { ZlEvent(key = it) }

                            val updated = original.copy(
                                up = parseEvents(joystickUp),
                                down = parseEvents(joystickDown),
                                left = parseEvents(joystickLeft),
                                right = parseEvents(joystickRight),
                                deadZone = joystickDeadZone,
                                forwardLock = joystickForwardLock,
                                forwardLockThreshold = joystickForwardLockThreshold,
                                absolute = joystickAbsolute
                            )
                            onLayoutChange(
                                latestLayout.copy(
                                    joysticks = latestLayout.joysticks.map {
                                        if (it.id == original.id) updated else it
                                    },
                                    layers = latestLayout.layers.map { layer ->
                                        layer.copy(joysticks = layer.joysticks.map {
                                            if (it.id == original.id) updated else it
                                        })
                                    }
                                )
                            )
                            editingJoystick = updated
                        }) {
                            Text("Apply joystick")
                        }

                    } ?: editingDrawer?.let { original ->
                        Text("DRAWER SETTINGS", style = MaterialTheme.typography.labelLarge)

                        TextField(
                            value = drawerLabel,
                            onValueChange = { drawerLabel = it },
                            label = { Text("Drawer name") },
                            singleLine = true
                        )

                        Text("Direction: ${drawerDirection.name}")
                        OutlinedButton(onClick = {
                            val directions = listOf(
                                DrawerDirection.RIGHT,
                                DrawerDirection.LEFT,
                                DrawerDirection.UP,
                                DrawerDirection.DOWN,
                                DrawerDirection.FREE
                            )
                            val index = directions.indexOf(drawerDirection)
                            drawerDirection = directions[(index + 1) % directions.size]
                        }) {
                            Text("Change direction")
                        }

                        Button(onClick = {
                            val updated = original.copy(
                                label = drawerLabel,
                                direction = drawerDirection
                            )
                            onLayoutChange(
                                latestLayout.copy(
                                    drawers = latestLayout.drawers.map {
                                        if (it.id == original.id) updated else it
                                    }
                                )
                            )
                            editingDrawer = updated
                        }) {
                            Text("Apply drawer")
                        }

                    } ?: Text(
                        "Select a control to edit its properties. Drag this title bar to move the panel.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

    }
}
