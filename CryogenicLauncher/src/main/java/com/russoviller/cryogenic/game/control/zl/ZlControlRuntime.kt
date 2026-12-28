package com.russoviller.cryogenic.game.control.zl

import android.os.Handler
import android.os.Looper
import com.russoviller.layer_controller.event.ClickEvent
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.atan2
import kotlin.math.sqrt

/** Normalized, resolution-independent ZL1-style touch layout. */
@Serializable
data class ZlControlLayout(
    val version: Int = 1,
    val name: String = "Survival",
    val buttons: List<ZlButton> = emptyList(),
    val joysticks: List<ZlJoystick> = emptyList(),
    val drawers: List<ZlDrawer> = emptyList(),
    val layers: List<ZlLayer> = emptyList()
) {
    companion object {
        fun survival() = ZlControlLayout(
            buttons = listOf(
                ZlButton("attack", "ATK", ZlBounds(.755f, .38f, .105f, .19f), listOf(ZlEvent(key = "GLFW_MOUSE_BUTTON_LEFT")), swipe = true),
                ZlButton("use", "USE", ZlBounds(.875f, .48f, .095f, .17f), listOf(ZlEvent(key = "GLFW_MOUSE_BUTTON_RIGHT")), swipe = true),
                ZlButton("jump", "JUMP", ZlBounds(.86f, .72f, .11f, .18f), listOf(ZlEvent(key = "GLFW_KEY_SPACE")), swipe = true),
                ZlButton("sneak", "SNEAK", ZlBounds(.72f, .76f, .11f, .14f), listOf(ZlEvent(key = "GLFW_KEY_LEFT_SHIFT")), toggle = true),
                ZlButton("inventory", "INV", ZlBounds(.58f, .83f, .09f, .12f), listOf(ZlEvent(key = "GLFW_KEY_E"))),
                ZlButton("chat", "CHAT", ZlBounds(.42f, .86f, .09f, .11f), listOf(ZlEvent(key = "GLFW_KEY_T"))),
                ZlButton("menu", "MENU", ZlBounds(.02f, .03f, .10f, .10f), listOf(ZlEvent(ClickEvent.Type.LauncherEvent, "launcher.event.switch_menu")))
            ),
            joysticks = listOf(
                ZlJoystick(
                    id = "movement", bounds = ZlBounds(.035f, .53f, .27f, .42f),
                    up = listOf(ZlEvent(key = "GLFW_KEY_W")), down = listOf(ZlEvent(key = "GLFW_KEY_S")),
                    left = listOf(ZlEvent(key = "GLFW_KEY_A")), right = listOf(ZlEvent(key = "GLFW_KEY_D")),
                    deadZone = .18f, forwardLock = true
                )
            )
        )
    }
    fun validate() {
        val ids = (buttons.map { it.id } + joysticks.map { it.id } + drawers.map { it.id } + drawers.flatMap { it.buttons }.map { it.id } + layers.map { it.id } + layers.flatMap { it.buttons }.map { it.id } + layers.flatMap { it.joysticks }.map { it.id }).toList()
        require(ids.size == ids.toSet().size) { "Control IDs must be unique" }
        (buttons + drawers.flatMap { it.buttons } + layers.flatMap { it.buttons }).forEach { button ->
            button.bounds.validate()
            require(button.opacity in 0f..1f) { "Button opacity must be between 0 and 1" }
            require(button.borderWidth in 0f..0.25f && button.cornerRadius in 0f..0.5f) { "Invalid button styling" }
            require(button.events.all { it.key.isNotBlank() }) { "Button events cannot have blank keys" }
            require(button.events.all { it.pressMs in 10..300 && it.gapMs in 0..300 }) {
                "Sequence event timing must be press 10..300ms and gap 0..300ms"
            }
        }
        (joysticks + layers.flatMap { it.joysticks }).forEach {
            it.bounds.validate()
            require(it.deadZone in 0f..0.9f) { "Joystick dead zone must be between 0 and 0.9" }
            require(it.forwardLockThreshold in 0f..1f) { "Joystick forward-lock threshold must be between 0 and 1" }
            require((it.up + it.down + it.left + it.right + it.forwardLockEvents).all { event ->
                event.key.isNotBlank()
            }) {
                "Joystick direction and forward-lock events cannot have blank keys"
            }
        }
        layers.forEach { layer -> require(layer.id.isNotBlank()) { "Layer ID cannot be blank" } }
        drawers.forEach { drawer ->
            drawer.bounds.validate()
            require(drawer.buttons.none { it.id == drawer.id }) { "Drawer cannot contain itself" }
        }
    }
}

@Serializable
data class ZlBounds(val x: Float, val y: Float, val width: Float, val height: Float) {
    fun validate() {
        require(x in 0f..1f && y in 0f..1f && width > 0f && height > 0f)
        require(x + width <= 1.001f && y + height <= 1.001f)
    }
    fun contains(px: Float, py: Float) = px >= x && py >= y && px <= x + width && py <= y + height
}

@Serializable
data class ZlButton(
    val id: String,
    val label: String,
    val bounds: ZlBounds,
    val events: List<ZlEvent>,
    val toggle: Boolean = false,
    val swipe: Boolean = false,
    val passThrough: Boolean = false,
    val opacity: Float = 0.72f,
    val backgroundColor: Int = 0xFF17212B.toInt(),
    val contentColor: Int = -1,
    val borderColor: Int = 0x99FFFFFF.toInt(),
    val borderWidth: Float = .035f,
    val cornerRadius: Float = .22f,
    val drawerId: String? = null,
    /** A single tap runs each event as a short press in list order. */
    val tapSequence: Boolean = false
)

@Serializable
data class ZlJoystick(
    val id: String,
    val bounds: ZlBounds,
    val up: List<ZlEvent> = emptyList(),
    val down: List<ZlEvent> = emptyList(),
    val left: List<ZlEvent> = emptyList(),
    val right: List<ZlEvent> = emptyList(),
    val deadZone: Float = 0.18f,
    val forwardLock: Boolean = false,
    /** Radial travel required to engage ZL1's forward-lock modifier. */
    val forwardLockThreshold: Float = 0.3f,
    /** ZL1 absolute mode fixes the center; non-absolute mode defines it on touch-down. */
    val absolute: Boolean = false,
    /** ZL1 sends a separate modifier while forward-lock is active. */
    val forwardLockEvents: List<ZlEvent> = listOf(ZlEvent(key = "GLFW_KEY_LEFT_CONTROL"))
)

@Serializable
data class ZlLayer(val id: String, val buttons: List<ZlButton> = emptyList(), val joysticks: List<ZlJoystick> = emptyList(), val initiallyVisible: Boolean = false)

@Serializable
data class ZlDrawer(
    val id: String,
    val label: String,
    val bounds: ZlBounds,
    val buttons: List<ZlButton>,
    val direction: DrawerDirection = DrawerDirection.RIGHT
)

@Serializable
enum class DrawerDirection { RIGHT, LEFT, UP, DOWN, FREE }

@Serializable
data class ZlEvent(
    @SerialName("type") val type: ClickEvent.Type = ClickEvent.Type.Key,
    @SerialName("key") val key: String,
    /** Key/mouse down duration for tap-sequence buttons. */
    val pressMs: Int = 50,
    /** Quiet time after releasing this event before the next event. */
    val gapMs: Int = 20
) {
    fun asClickEvent() = ClickEvent(type, key)
}

/**
 * Multi-pointer input owner. A key is emitted down only for its first owner and up only
 * after its last owner releases it; this prevents stuck keys and cross-button flicker.
 */
class ZlControlRuntime(
    private val emit: (ClickEvent, Boolean) -> Unit
) {
    private val pointerOwners = LinkedHashMap<Int, String>()
    private val pointerButtonIds = LinkedHashMap<Int, String>()
    /** Original hit target is retained while swipe routing moves to another control. */
    private val pointerDownButtonIds = LinkedHashMap<Int, String>()
    /** Separate owner for the swipe target; the original button may remain held. */
    private val pointerSwipeOwners = LinkedHashMap<Int, String>()
    private val pointerPassThrough = LinkedHashMap<Int, Boolean>()
    /** ZL1 drawer switches are committed on ACTION_UP, not ACTION_DOWN. */
    private val pendingLayerEvents = LinkedHashMap<Int, List<ZlEvent>>()
    /** Native ZL1 drawers switch their child visibility on ACTION_UP. */
    private val pendingDrawerToggles = LinkedHashMap<Int, String>()
    private val keyOwners = LinkedHashMap<ClickEvent, MutableSet<String>>()
    private val toggled = LinkedHashSet<String>()
    private val openDrawers = LinkedHashSet<String>()
    private val visibleLayers = LinkedHashSet<String>()
    private val activeJoystickEvents = LinkedHashMap<String, Set<ClickEvent>>()
    private val activeJoystickCenters = LinkedHashMap<String, Pair<Float, Float>>()
    private val activeJoystickPositions = LinkedHashMap<String, Pair<Float, Float>>()
    private val forwardLockedOwners = LinkedHashSet<String>()
    /** Forward-lock survives finger-up, like continuous-walk mode. */
    private val persistentForwardEvents = LinkedHashMap<String, Set<ClickEvent>>()
    private data class SequenceRun(
        val owner: String,
        var index: Int = 0,
        var activeEvent: ClickEvent? = null,
        var pending: Runnable? = null
    )
    private val sequenceHandler = Handler(Looper.getMainLooper())
    private val runningSequences = LinkedHashMap<String, SequenceRun>()
    private var layout: ZlControlLayout = ZlControlLayout()

    fun setLayout(value: ZlControlLayout) {
        value.validate()
        releaseAll()
        layout = value
        visibleLayers.clear()
        visibleLayers.addAll(value.layers.filter { it.initiallyVisible }.map { it.id })
    }

    fun isDrawerOpen(id: String) = id in openDrawers
    fun visibleButtons(): List<ZlButton> = layout.buttons + layout.layers.filter { it.id in visibleLayers }.flatMap { it.buttons }
    fun visibleJoysticks(): List<ZlJoystick> = layout.joysticks + layout.layers.filter { it.id in visibleLayers }.flatMap { it.joysticks }
    fun joystickPosition(id: String): Pair<Float, Float>? =
        activeJoystickPositions.entries.lastOrNull { it.key.substringAfterLast(":") == id }?.value
    fun joystickCenter(id: String): Pair<Float, Float>? =
        activeJoystickCenters.entries.lastOrNull { it.key.substringAfterLast(":") == id }?.value
    fun consumesPointer(pointerId: Int) = pointerPassThrough[pointerId] != true

    fun pointerDown(pointerId: Int, x: Float, y: Float): Boolean {
        if (pointerId in pointerOwners) pointerUp(pointerId)
        val normalizedX = x.coerceIn(0f, 1f)
        val normalizedY = y.coerceIn(0f, 1f)
        // ZL1 adds joystick views first, ordinary buttons next, and drawer
        // headers/sub-buttons last. Match that reverse child hit-test order.
        val openDrawerButtons = layout.drawers.filter { it.id in openDrawers }.flatMap { it.buttons }
        val drawerChild = openDrawerButtons.asReversed()
            .firstOrNull { it.bounds.contains(normalizedX, normalizedY) }
        val drawer = if (drawerChild == null) {
            layout.drawers.asReversed().firstOrNull { it.bounds.contains(normalizedX, normalizedY) }
        } else null
        val button = drawerChild ?: if (drawer == null) {
            visibleButtons().asReversed().firstOrNull { it.bounds.contains(normalizedX, normalizedY) }
        } else null
        if (button != null) {
            val owner = "pointer:" + pointerId + ":" + button.id
            pointerOwners[pointerId] = owner
            pointerButtonIds[pointerId] = button.id
            pointerDownButtonIds[pointerId] = button.id
            pointerPassThrough[pointerId] = button.passThrough
            if (button.tapSequence) {
                // A tap starts the complete combo immediately; finger-up does not
                // truncate it. Re-tapping the same control restarts its sequence.
                startSequence(button)
            } else {
                // ZL1 treats layer visibility changes as click actions: commit them
                // on pointer-up, while ordinary key events remain held from pointer-down.
                val deferredLayerEvents = button.events.filter { it.type.isAboutLayers() }
                if (deferredLayerEvents.isNotEmpty()) pendingLayerEvents[pointerId] = deferredLayerEvents
                val immediateEvents = button.events.filterNot { it.type.isAboutLayers() }
                // Zalith 1 toggles on ACTION_UP, not ACTION_DOWN.
                if (!button.toggle) pressOwner(owner, immediateEvents)
            }
            return true
        }
        if (drawer != null) {
            pointerOwners[pointerId] = "drawer:" + pointerId + ":" + drawer.id
            pendingDrawerToggles[pointerId] = drawer.id
            pointerPassThrough[pointerId] = false
            return true
        }
        val joystick = visibleJoysticks().asReversed().firstOrNull { it.bounds.contains(normalizedX, normalizedY) }
        if (joystick != null) {
            val owner = "joystick:$pointerId:${joystick.id}"
            pointerOwners[pointerId] = owner
            if (!joystick.absolute) activeJoystickCenters[owner] = normalizedX to normalizedY
            updateJoystick(joystick, owner, normalizedX, normalizedY)
            return true
        }
        return false
    }

    fun pointerMove(pointerId: Int, x: Float, y: Float): Boolean {
        val owner = pointerOwners[pointerId] ?: return false
        val nx = x.coerceIn(0f, 1f)
        val ny = y.coerceIn(0f, 1f)
        val joystickId = owner.takeIf { it.startsWith("joystick:") }?.substringAfterLast(":")
        val joystick = joystickId?.let { id -> (layout.joysticks + layout.layers.flatMap { it.joysticks }).firstOrNull { it.id == id } }
        if (joystick != null) {
            updateJoystick(joystick, owner, nx, ny)
            return true
        }
        val buttonId = pointerButtonIds[pointerId] ?: return true
        val button = buttonId.takeIf { it.isNotBlank() }?.let(::findButton)
        val originButton = pointerDownButtonIds[pointerId]?.let(::findButton)
        // Combo controls are tap-triggered, never swipe-routed or held by the finger.
        if (originButton?.tapSequence == true) return true

        // Zalith 1 keeps a non-swipeable origin pressed until ACTION_UP. A
        // swipeable origin is released on exit; each discovered target gets
        // its own owner so shared keys cannot be released prematurely.
        if (button != null && button.bounds.contains(nx, ny)) return true
        if (button != null) {
            val swipeOwner = pointerSwipeOwners.remove(pointerId)
            if (swipeOwner != null) {
                releaseOwner(swipeOwner, button.events)
            } else if (button.id == pointerDownButtonIds[pointerId] && button.swipe && !button.toggle) {
                releaseOwner(owner, button.events)
            }
        }
        pointerButtonIds[pointerId] = ""

        val target = (visibleButtons() + layout.drawers.filter { it.id in openDrawers }.flatMap { it.buttons })
            .asReversed().firstOrNull { it.bounds.contains(nx, ny) && it.swipe }
        if (target != null) {
            val targetOwner = "pointer:" + pointerId + ":swipe:" + target.id
            pointerSwipeOwners[pointerId] = targetOwner
            pointerButtonIds[pointerId] = target.id
            // ZL1 forwards the original touched ControlButton's MotionEvent
            // stream; moving across swipe targets never changes pass-through.
            pressOwner(targetOwner, target.events)
        }
        return true
    }

    fun pointerUp(pointerId: Int): Boolean {
        val owner = pointerOwners.remove(pointerId) ?: return false
        val buttonId = pointerButtonIds.remove(pointerId)
        val downButtonId = pointerDownButtonIds.remove(pointerId)
        val swipeOwner = pointerSwipeOwners.remove(pointerId)
        val pendingDrawerId = pendingDrawerToggles.remove(pointerId)
        pointerPassThrough.remove(pointerId)
        pendingLayerEvents.remove(pointerId).orEmpty().forEach { event ->
            applyLayerEvent(event.asClickEvent())
        }
        if (pendingDrawerId != null) {
            if (!openDrawers.add(pendingDrawerId)) openDrawers.remove(pendingDrawerId)
            return true
        }
        val joystickId = owner.takeIf { it.startsWith("joystick:") }?.substringAfterLast(":")
        if (joystickId != null) {
            val old = activeJoystickEvents.remove(owner).orEmpty()
            if (owner in forwardLockedOwners) {
                val joystick = (layout.joysticks + layout.layers.flatMap { it.joysticks })
                    .firstOrNull { it.id == joystickId }
                if (joystick != null) {
                    val persistentOwner = "joystick-forward-lock:$joystickId"
                    val persistent = (joystick.up + joystick.forwardLockEvents).map { it.asClickEvent() }.toSet()
                    // Transfer ownership before releasing the finger owner to avoid a key-up/key-down flicker.
                    persistent.forEach { event ->
                        val owners = keyOwners.getOrPut(event) { LinkedHashSet() }
                        if (owners.add(persistentOwner) && owners.size == 1) emit(event, true)
                    }
                    persistentForwardEvents[joystickId] = persistent
                }
            }
            forwardLockedOwners.remove(owner)
            activeJoystickCenters.remove(owner)
            activeJoystickPositions.remove(owner)
            releaseClickOwner(owner, old)
        } else {
            val currentButton = buttonId?.takeIf { it.isNotBlank() }?.let(::findButton)
            if (swipeOwner != null && currentButton != null) {
                releaseOwner(swipeOwner, currentButton.events)
            }

            val downButton = downButtonId?.let(::findButton)
            if (downButton?.tapSequence == true) {
                // The sequence owns and releases its own timed key presses.
            } else if (downButton?.toggle == true) {
                val toggleEvents = downButton.events.filterNot { it.type.isAboutLayers() }
                if (downButton.id in toggled) {
                    toggled.remove(downButton.id)
                    releaseOwner(downButton.id, toggleEvents)
                } else {
                    toggled.add(downButton.id)
                    pressOwner(downButton.id, toggleEvents)
                }
            } else if (downButton != null) {
                // A non-swipeable origin remains held even while a swipe target
                // is active. A swipeable origin may already have been released.
                releaseOwner(owner, downButton.events)
            }
        }
        return true
    }

    fun releaseAll() {
        runningSequences.keys.toList().forEach(::cancelSequence)
        keyOwners.keys.toList().forEach { emit(it, false) }
        keyOwners.clear()
        pointerOwners.clear()
        pointerButtonIds.clear()
        pointerDownButtonIds.clear()
        pointerSwipeOwners.clear()
        pointerPassThrough.clear()
        pendingLayerEvents.clear()
        pendingDrawerToggles.clear()
        activeJoystickEvents.clear()
        activeJoystickCenters.clear()
        activeJoystickPositions.clear()
        forwardLockedOwners.clear()
        persistentForwardEvents.clear()
        toggled.clear()
        openDrawers.clear()
    }

    /**
     * Runs a tap-combo independently of the pointer lifetime. Each event gets its
     * own DOWN/UP pair, so repeated keys are real repeated taps rather than one hold.
     */
    private fun startSequence(button: ZlButton) {
        cancelSequence(button.id)
        if (button.events.isEmpty()) return
        val run = SequenceRun(owner = "sequence:${button.id}")
        runningSequences[button.id] = run

        fun dispatchNext() {
            if (runningSequences[button.id] !== run) return
            if (run.index >= button.events.size) {
                runningSequences.remove(button.id)
                run.pending = null
                return
            }

            val event = button.events[run.index++]
            val clickEvent = event.asClickEvent()
            pressOwner(run.owner, listOf(event))
            run.activeEvent = clickEvent

            val releaseTask = Runnable {
                if (runningSequences[button.id] !== run) return@Runnable
                releaseClickOwner(run.owner, listOf(clickEvent))
                run.activeEvent = null
                val nextTask = Runnable { dispatchNext() }
                run.pending = nextTask
                sequenceHandler.postDelayed(nextTask, event.gapMs.toLong())
            }
            run.pending = releaseTask
            sequenceHandler.postDelayed(releaseTask, event.pressMs.toLong())
        }

        dispatchNext()
    }

    private fun cancelSequence(buttonId: String) {
        val run = runningSequences.remove(buttonId) ?: return
        run.pending?.let(sequenceHandler::removeCallbacks)
        run.activeEvent?.let { releaseClickOwner(run.owner, listOf(it)) }
        run.activeEvent = null
        run.pending = null
    }

    private fun findButton(id: String): ZlButton? =
        (layout.buttons + layout.drawers.flatMap { it.buttons } + layout.layers.flatMap { it.buttons }).firstOrNull { it.id == id }

    private fun pressOwner(owner: String, events: List<ZlEvent>) {
        events.map { it.asClickEvent() }.forEach { event ->
            if (applyLayerEvent(event)) return@forEach
            val owners = keyOwners.getOrPut(event) { LinkedHashSet() }
            if (owners.add(owner) && owners.size == 1) emit(event, true)
        }
    }

    private fun releaseOwner(owner: String, events: List<ZlEvent>) = releaseClickOwner(owner, events.map { it.asClickEvent() })

    private fun releaseClickOwner(owner: String, events: Set<ClickEvent>) = releaseClickOwner(owner, events.toList())

    private fun releaseClickOwner(owner: String, events: List<ClickEvent>) {
        events.forEach { event ->
            if (event.type == ClickEvent.Type.SwitchLayer || event.type == ClickEvent.Type.ShowLayer || event.type == ClickEvent.Type.HideLayer) return@forEach
            val owners = keyOwners[event] ?: return@forEach
            owners.remove(owner)
            if (owners.isEmpty()) {
                keyOwners.remove(event)
                emit(event, false)
            }
        }
    }

    private fun applyLayerEvent(event: ClickEvent): Boolean {
        if (!event.type.isAboutLayers()) return false

        // Layer actions are launcher-side commands. Even a stale/missing layer ID
        // must never be forwarded as a keyboard event to Minecraft.
        val layer = layout.layers.firstOrNull { it.id == event.key } ?: return true
        val wasVisible = layer.id in visibleLayers
        when (event.type) {
            ClickEvent.Type.SwitchLayer -> if (!visibleLayers.add(layer.id)) visibleLayers.remove(layer.id)
            ClickEvent.Type.ShowLayer -> visibleLayers.add(layer.id)
            ClickEvent.Type.HideLayer -> visibleLayers.remove(layer.id)
            else -> return true
        }
        if (wasVisible && layer.id !in visibleLayers) releaseLayerControls(layer)
        return true
    }

    /**
     * Hiding a layer must also relinquish every pointer/key it owns. Otherwise a
     * joystick or held button can keep moving the player after its controls vanish.
     */
    private fun releaseLayerControls(layer: ZlLayer) {
        val hiddenButtonIds = layer.buttons.mapTo(HashSet()) { it.id }
        hiddenButtonIds.forEach(::cancelSequence)

        (pointerButtonIds.filterValues { it in hiddenButtonIds }.keys +
            pointerDownButtonIds.filterValues { it in hiddenButtonIds }.keys).toSet().forEach { pointerId ->
            val owner = pointerOwners.remove(pointerId)
            val buttonId = pointerButtonIds.remove(pointerId)
            val downButtonId = pointerDownButtonIds.remove(pointerId)
            val swipeOwner = pointerSwipeOwners.remove(pointerId)
            pointerPassThrough.remove(pointerId)
            pendingLayerEvents.remove(pointerId)
            val currentButton = buttonId?.takeIf { it.isNotBlank() }?.let(::findButton)
            if (swipeOwner != null && currentButton != null) {
                releaseOwner(swipeOwner, currentButton.events)
            }
            val downButton = downButtonId?.let(::findButton)
            if (owner != null && downButton != null && !downButton.toggle) {
                releaseOwner(owner, downButton.events)
            }
        }

        layer.buttons.filter { it.toggle && it.id in toggled }.forEach { button ->
            toggled.remove(button.id)
            releaseOwner(button.id, button.events)
        }

        val joystickIds = layer.joysticks.mapTo(HashSet()) { it.id }
        pointerOwners.filterValues { owner ->
            owner.startsWith("joystick:") && owner.substringAfterLast(":") in joystickIds
        }.keys.toList().forEach { pointerId ->
            val owner = pointerOwners.remove(pointerId) ?: return@forEach
            val oldEvents = activeJoystickEvents.remove(owner).orEmpty()
            activeJoystickCenters.remove(owner)
            activeJoystickPositions.remove(owner)
            forwardLockedOwners.remove(owner)
            releaseClickOwner(owner, oldEvents)
        }
    }

    private fun updateJoystick(joystick: ZlJoystick, owner: String, x: Float, y: Float) {
        activeJoystickPositions[owner] = x to y
        val b = joystick.bounds
        val center = activeJoystickCenters[owner]
        val cx = center?.first ?: (b.x + b.width / 2f)
        val cy = center?.second ?: (b.y + b.height / 2f)
        val dx = (x - cx) / (b.width / 2f)
        val dy = (y - cy) / (b.height / 2f)
        val magnitude = sqrt(dx * dx + dy * dy).coerceAtMost(1f)
        val baseNext = if (magnitude < joystick.deadZone.coerceIn(0f, 0.9f)) emptySet() else {
            val angle = Math.toDegrees(atan2((-dy).toDouble(), dx.toDouble())).toFloat()
            val verticalAxis = when {
                angle in 22.5f..157.5f -> joystick.up
                angle in -157.5f..-22.5f -> joystick.down
                else -> emptyList()
            }
            val horizontalAxis = when {
                angle in -67.5f..67.5f -> joystick.right
                angle >= 112.5f || angle <= -112.5f -> joystick.left
                else -> emptyList()
            }
            (verticalAxis + horizontalAxis).map { it.asClickEvent() }.toSet()
        }
        val forwardEvents = joystick.up.map { it.asClickEvent() }.toSet()
        val backwardEvents = joystick.down.map { it.asClickEvent() }.toSet()
        if (joystick.forwardLock) {
            if (baseNext.any { it in backwardEvents }) {
                forwardLockedOwners.remove(owner)
                persistentForwardEvents.remove(joystick.id)?.let { persistent ->
                    releaseClickOwner("joystick-forward-lock:" + joystick.id, persistent)
                }
            } else if (
                magnitude >= joystick.forwardLockThreshold &&
                baseNext.any { it in forwardEvents }
            ) {
                // ZL1 engages forward-lock only after the stick crosses its travel threshold.
                // Once engaged, keep it while the player turns; release on neutral/backward.
                forwardLockedOwners.add(owner)
            }
        } else forwardLockedOwners.remove(owner)
        // Match ZL1: forward-lock is a separate modifier press (Ctrl by default),
        // not a second press of the forward movement key.
        val lockEvents = joystick.forwardLockEvents.map { it.asClickEvent() }.toSet()
        val next = if (joystick.forwardLock && owner in forwardLockedOwners) {
            baseNext + lockEvents
        } else baseNext
        val old = activeJoystickEvents[owner].orEmpty()
        (old - next).forEach { releaseClickOwner(owner, listOf(it)) }
        (next - old).forEach { event ->
            val owners = keyOwners.getOrPut(event) { LinkedHashSet() }
            if (owners.add(owner) && owners.size == 1) emit(event, true)
        }
        activeJoystickEvents[owner] = next
    }
}
