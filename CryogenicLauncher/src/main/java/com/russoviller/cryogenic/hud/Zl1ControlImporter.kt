package com.russoviller.cryogenic.hud

import com.russoviller.cryogenic.game.control.zl.DrawerDirection
import com.russoviller.cryogenic.game.control.zl.ZlBounds
import com.russoviller.cryogenic.game.control.zl.ZlButton
import com.russoviller.cryogenic.game.control.zl.ZlControlLayout
import com.russoviller.cryogenic.game.control.zl.ZlDrawer
import com.russoviller.cryogenic.game.control.zl.ZlEvent
import com.russoviller.cryogenic.game.control.zl.ZlJoystick
import com.russoviller.cryogenic.game.control.zl.ZlLayer
import com.russoviller.layer_controller.event.ClickEvent
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/** Imports ZL1/Pojav controls while preserving button events, toggles, swipe and drawers. */
object Zl1ControlImporter {
    fun convert(text: String, fallbackName: String, screen: PojavConverter.Screen): ZlControlLayout {
        val converted = PojavConverter.convert(text, fallbackName, screen)
        val root = HudJson.parseObject(converted.json)
        val layers = root.objects("layers")
        val main = layers.firstOrNull { !it.bool("hide", false) }
            ?: throw IllegalArgumentException("Imported layout has no main layer")
        val hiddenLayers = layers.filter { it.bool("hide", false) }.associateBy { it.str("uuid") }
        val styles = root.objects("styles").associateBy { it.str("uuid") }
        val drawers = ArrayList<ZlDrawer>()
        val buttons = ArrayList<ZlButton>()

        main.objects("normalButtons").forEach { source ->
            val bounds = bounds(source, screen)
            val drawerEvent = source.objects("clickEvents").firstOrNull { it.str("type") == "switch_layer" }
            if (drawerEvent != null) {
                val layer = hiddenLayers[drawerEvent.str("key")]
                if (layer != null) {
                    drawers += ZlDrawer(
                        id = drawerEvent.str("key"),
                        label = source.obj("text")?.str("default").orEmpty(),
                        bounds = bounds,
                        buttons = layer.objects("normalButtons").mapNotNull { button(it, screen, styles) },
                        direction = DrawerDirection.FREE
                    )
                } else {
                    buttons += button(source, screen, styles) ?: return@forEach
                }
            } else {
                buttons += button(source, screen, styles) ?: return@forEach
            }
        }

        val joysticks = main.objects("joystickButtons").mapIndexedNotNull { index, source ->
            val size = source.float("sizeDp") * screen.density
            val position = source.obj("position") ?: return@mapIndexedNotNull null
            val freeX = (screen.width - size).coerceAtLeast(0f)
            val freeY = (screen.height - size).coerceAtLeast(0f)
            val x = position.int("x") / 10000f * freeX
            val y = position.int("y") / 10000f * freeY
            ZlJoystick(
                id = source.str("uuid").ifBlank { "joystick_${index + 1}_${joysticksSafeId(source)}" },
                bounds = ZlBounds(
                    (x / screen.width).coerceIn(0f, 1f),
                    (y / screen.height).coerceIn(0f, 1f),
                    (size / screen.width).coerceIn(.02f, 1f),
                    (size / screen.height).coerceIn(.02f, 1f)
                ),
                up = listOf(ZlEvent(key = "GLFW_KEY_W")),
                down = listOf(ZlEvent(key = "GLFW_KEY_S")),
                left = listOf(ZlEvent(key = "GLFW_KEY_A")),
                right = listOf(ZlEvent(key = "GLFW_KEY_D")),
                deadZone = source.float("deadZoneRatio", .15f).coerceIn(0f, .9f),
                forwardLock = source.bool("canLock", false),
                absolute = source.bool("absolute", false)
            )
        }

        val importedLayers = hiddenLayers.values.mapNotNull { layer ->
            val id = layer.str("uuid").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            ZlLayer(
                id = id,
                buttons = layer.objects("normalButtons").mapNotNull { button(it, screen, styles) },
                initiallyVisible = false
            )
        }

        return ZlControlLayout(
            name = root.obj("info")?.obj("name")?.str("default")?.ifBlank { converted.name } ?: converted.name,
            buttons = buttons,
            joysticks = joysticks,
            drawers = drawers,
            layers = importedLayers
        ).also { it.validate() }
    }

    private fun button(source: JsonObject, screen: PojavConverter.Screen, styles: Map<String, JsonObject>): ZlButton? {
        val bounds = bounds(source, screen)
        val events = source.objects("clickEvents").mapNotNull(::event)
        if (events.isEmpty()) return null
        val style = styles[source.str("buttonStyle")]?.obj("lightStyle")
        val buttonSize = source.obj("buttonSize")
        val minSidePx = minOf(
            (buttonSize?.float("widthDp", 50f) ?: 50f) * screen.density,
            (buttonSize?.float("heightDp", 50f) ?: 50f) * screen.density
        ).coerceAtLeast(1f)
        val radius = style?.obj("borderRadius")?.let { shape ->
            listOf("topStart", "topEnd", "bottomStart", "bottomEnd").maxOfOrNull { shape.float(it, 0f) } ?: 0f
        } ?: 0f
        return ZlButton(
            id = source.str("uuid").ifBlank { "button_${source.hashCode().toUInt().toString(16)}" },
            label = source.obj("text")?.str("default").orEmpty(),
            bounds = bounds,
            events = events,
            toggle = source.bool("isToggleable", false),
            swipe = source.bool("isSwipple", false),
            passThrough = source.bool("isPenetrable", false),
            opacity = style?.float("alpha", .72f)?.coerceIn(0f, 1f) ?: .72f,
            backgroundColor = style?.argb("backgroundColor", 0xFF17212B.toInt()) ?: 0xFF17212B.toInt(),
            contentColor = style?.argb("contentColor", -1) ?: -1,
            borderColor = style?.argb("borderColor", 0x99FFFFFF.toInt()) ?: 0x99FFFFFF.toInt(),
            borderWidth = ((style?.float("borderWidth", 1f) ?: 1f) * screen.density / minSidePx).coerceIn(0f, .25f),
            cornerRadius = (radius * screen.density / minSidePx).coerceIn(0f, .5f)
        )
    }

    private fun bounds(source: JsonObject, screen: PojavConverter.Screen): ZlBounds {
        val pos = source.obj("position") ?: throw IllegalArgumentException("Button has no position")
        val size = source.obj("buttonSize") ?: throw IllegalArgumentException("Button has no size")
        val width = size.float("widthDp") * screen.density
        val height = size.float("heightDp") * screen.density
        val x = pos.int("x") / 10000f * (screen.width - width).coerceAtLeast(0f)
        val y = pos.int("y") / 10000f * (screen.height - height).coerceAtLeast(0f)
        return ZlBounds(
            (x / screen.width).coerceIn(0f, 1f),
            (y / screen.height).coerceIn(0f, 1f),
            (width / screen.width).coerceIn(.01f, 1f),
            (height / screen.height).coerceIn(.01f, 1f)
        )
    }

    private fun event(source: JsonObject): ZlEvent? {
        val type = when (source.str("type")) {
            "key" -> ClickEvent.Type.Key
            "launcher_event" -> ClickEvent.Type.LauncherEvent
            "switch_layer" -> ClickEvent.Type.SwitchLayer
            "show_layer" -> ClickEvent.Type.ShowLayer
            "hide_layer" -> ClickEvent.Type.HideLayer
            "send_text" -> ClickEvent.Type.SendText
            else -> return null
        }
        return ZlEvent(type, source.str("key"))
    }

    private fun joysticksSafeId(source: JsonObject) = source.str("uuid").hashCode().toUInt().toString(16)
}

private fun JsonObject.argb(key: String, default: Int): Int {
    val primitive = this[key] as? JsonPrimitive ?: return default
    return primitive.longOrNull?.toInt() ?: primitive.intOrNull ?: default
}
