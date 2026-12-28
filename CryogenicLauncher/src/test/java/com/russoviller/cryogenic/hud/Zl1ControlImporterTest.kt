package com.russoviller.cryogenic.hud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class Zl1ControlImporterTest {
    @Test fun importsButtonsDrawerJoystickAndLegacyMouseKeys() {
        val source = """
            {
              "name":"My ZL1 HUD",
              "mControlDataList":[
                {"name":"Jump","keycodes":[32,0,0,0],"width":50,"height":50,"x":20,"y":20,"isToggle":true,"isSwipeable":true},
                {"name":"Attack","keycodes":[-3,0,0,0],"width":50,"height":50,"x":100,"y":20,"passThruEnabled":true,"opacity":0.45},
                {"name":"Mouse mode","keycodes":[-5,0,0,0],"width":50,"height":50,"x":160,"y":20},
                {"name":"Toggle controls","keycodes":[-2,0,0,0],"width":50,"height":50,"x":220,"y":20}
              ],
              "mDrawerDataList":[
                {"properties":{"name":"Tools","keycodes":[0,0,0,0],"width":50,"height":50,"x":200,"y":20},
                 "buttonProperties":[{"name":"Inventory","keycodes":[18,0,0,0],"width":50,"height":50,"x":250,"y":20}],"orientation":"RIGHT"}
              ],
              "mJoystickDataList":[{"name":"Move","width":140,"height":140,"x":10,"y":500,"forwardLock":true,"absolute":true,"lockThreshold":0.42,"deadZoneRatio":0.2}],
              "scaledAt":100,"version":7
            }
        """.trimIndent()
        val layout = Zl1ControlImporter.convert(source, "Imported", PojavConverter.Screen(2400, 1080, 2.75f))
        assertEquals("My ZL1 HUD", layout.name)
        assertTrue(layout.buttons.any { it.label == "Jump" && it.toggle && it.swipe })
        assertTrue(layout.buttons.any { it.label == "Attack" && it.events.single().key == "GLFW_MOUSE_BUTTON_LEFT" && it.passThrough && it.opacity in 0.44f..0.46f })
        assertTrue(layout.buttons.any { it.label == "Mouse mode" && it.events.single().key == "launcher.event.toggle_mouse_mode" })
        assertTrue(layout.buttons.any { it.label == "Toggle controls" && it.events.single().key == "launcher.event.toggle_controls" })
        assertEquals(1, layout.layers.size)
        assertEquals("Inventory", layout.layers.single().buttons.single().label)
        val drawerOpener = layout.buttons.first { button ->
            button.events.any { event -> event.type == com.russoviller.layer_controller.event.ClickEvent.Type.SwitchLayer }
        }
        val drawerChild = layout.layers.single().buttons.single()
        val childGapPx = (drawerChild.bounds.x - drawerOpener.bounds.x) * 2400f -
            drawerOpener.bounds.width * 2400f
        assertEquals(2f * 2.75f, childGapPx, 0.5f)
        assertTrue(layout.buttons.any { it.events.any { event -> event.type == com.russoviller.layer_controller.event.ClickEvent.Type.SwitchLayer } })
        assertEquals(1, layout.joysticks.size)
        assertTrue(layout.joysticks.single().forwardLock)
        assertTrue(layout.joysticks.single().absolute)
        // ZL1 uses a fixed 60dp forward-lock travel distance and a 35% dead zone.
        // For a 140dp joystick, the normalized lock threshold is 60 / 70.
        assertEquals(120f / 140f, layout.joysticks.single().forwardLockThreshold, 0.0001f)
        assertEquals(0.35f, layout.joysticks.single().deadZone, 0.0001f)
    }
}
