package com.russoviller.cryogenic.game.control.zl

import com.russoviller.layer_controller.event.ClickEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZlControlRuntimeTest {
    private val jump = ZlEvent(key = "GLFW_KEY_SPACE")
    private val forward = ZlEvent(key = "GLFW_KEY_W")

    @Test fun sharedKeyIsReleasedOnlyAfterLastPointer() {
        val events = mutableListOf<Pair<String, Boolean>>()
        val runtime = ZlControlRuntime { event, down -> events += event.key to down }
        runtime.setLayout(ZlControlLayout(buttons = listOf(
            ZlButton("a", "A", ZlBounds(0f, 0f, .3f, .3f), listOf(jump)),
            ZlButton("b", "B", ZlBounds(.4f, 0f, .3f, .3f), listOf(jump))
        )))
        assertTrue(runtime.pointerDown(1, .1f, .1f))
        assertTrue(runtime.pointerDown(2, .5f, .1f))
        runtime.pointerUp(1)
        assertEquals(listOf("GLFW_KEY_SPACE" to true), events)
        runtime.pointerUp(2)
        assertEquals(listOf("GLFW_KEY_SPACE" to true, "GLFW_KEY_SPACE" to false), events)
    }

    @Test fun toggleStaysPressedUntilTappedAgain() {
        val events = mutableListOf<Boolean>()
        val runtime = ZlControlRuntime { _, down -> events += down }
        runtime.setLayout(ZlControlLayout(buttons = listOf(
            ZlButton("sprint", "Sprint", ZlBounds(0f, 0f, .4f, .4f), listOf(forward), toggle = true)
        )))
        runtime.pointerDown(1, .2f, .2f)
        assertEquals(emptyList<Boolean>(), events) // ZL1 toggles on ACTION_UP.
        runtime.pointerUp(1)
        assertEquals(listOf(true), events)
        runtime.pointerDown(2, .2f, .2f)
        assertEquals(listOf(true), events)
        runtime.pointerUp(2)
        assertEquals(listOf(true, false), events)
    }

    @Test fun tapMacroRunsEachEventAsAnOrderedIndependentTap() {
        val events = mutableListOf<Pair<String, Boolean>>()
        val scheduled = mutableListOf<Pair<Long, () -> Unit>>()
        val runtime = ZlControlRuntime(
            emit = { event, down -> events += event.key to down },
            scheduleMacroTask = { delay, task -> scheduled += delay to task }
        )
        val steps = listOf(
            ZlEvent(key = "GLFW_KEY_1"),
            ZlEvent(key = "GLFW_KEY_2"),
            ZlEvent(key = "GLFW_MOUSE_BUTTON_LEFT"),
            ZlEvent(key = "GLFW_KEY_1")
        )
        runtime.setLayout(ZlControlLayout(buttons = listOf(
            ZlButton(
                "combo", "COMBO", ZlBounds(0f, 0f, .4f, .4f),
                steps, macroEnabled = true, macroIntervalMs = 55L
            )
        )))

        runtime.pointerDown(91, .2f, .2f)
        assertTrue(events.isEmpty()) // A macro is not a held chord on finger-down.
        runtime.pointerUp(91)
        assertEquals(listOf("GLFW_KEY_1" to true), events)

        fun runTask(expectedDelay: Long) {
            val (delay, task) = scheduled.removeAt(0)
            assertEquals(expectedDelay, delay)
            task()
        }

        runTask(45L)
        assertEquals(listOf("GLFW_KEY_1" to true, "GLFW_KEY_1" to false), events)
        runTask(55L)
        assertEquals("GLFW_KEY_2" to true, events.last())
        runTask(45L)
        assertEquals("GLFW_KEY_2" to false, events.last())
        runTask(55L)
        assertEquals("GLFW_MOUSE_BUTTON_LEFT" to true, events.last())
        runTask(45L)
        assertEquals("GLFW_MOUSE_BUTTON_LEFT" to false, events.last())
        runTask(55L)
        assertEquals("GLFW_KEY_1" to true, events.last())
        runTask(45L)
        assertEquals(
            listOf(
                "GLFW_KEY_1" to true, "GLFW_KEY_1" to false,
                "GLFW_KEY_2" to true, "GLFW_KEY_2" to false,
                "GLFW_MOUSE_BUTTON_LEFT" to true, "GLFW_MOUSE_BUTTON_LEFT" to false,
                "GLFW_KEY_1" to true, "GLFW_KEY_1" to false
            ),
            events
        )
        assertTrue(scheduled.isEmpty())
    }

    @Test fun releaseAllCancelsPendingMacroSteps() {
        val events = mutableListOf<Pair<String, Boolean>>()
        val scheduled = mutableListOf<() -> Unit>()
        val runtime = ZlControlRuntime(
            emit = { event, down -> events += event.key to down },
            scheduleMacroTask = { _, task -> scheduled += task }
        )
        runtime.setLayout(ZlControlLayout(buttons = listOf(
            ZlButton(
                "cancel_combo", "COMBO", ZlBounds(0f, 0f, .4f, .4f),
                listOf(ZlEvent(key = "GLFW_KEY_1"), ZlEvent(key = "GLFW_KEY_2")),
                macroEnabled = true
            )
        )))
        runtime.pointerDown(92, .2f, .2f)
        runtime.pointerUp(92)
        assertEquals(listOf("GLFW_KEY_1" to true), events)
        runtime.releaseAll()
        assertEquals(listOf("GLFW_KEY_1" to true, "GLFW_KEY_1" to false), events)
        scheduled.removeAt(0).invoke()
        assertEquals(listOf("GLFW_KEY_1" to true, "GLFW_KEY_1" to false), events)
    }

    @Test fun swipeBetweenButtonsWithSameKeyReleasesAndRepressesLikeZl1() {
        val events = mutableListOf<Boolean>()
        val runtime = ZlControlRuntime { _, down -> events += down }
        runtime.setLayout(ZlControlLayout(buttons = listOf(
            ZlButton("one", "1", ZlBounds(0f, 0f, .3f, .4f), listOf(jump), swipe = true),
            ZlButton("two", "2", ZlBounds(.3f, 0f, .3f, .4f), listOf(jump), swipe = true)
        )))
        runtime.pointerDown(7, .1f, .2f)
        runtime.pointerMove(7, .4f, .2f)
        runtime.pointerUp(7)
        // ZL1 explicitly releases the old view before pressing the newly hit target.
        assertEquals(listOf(true, false, true, false), events)
    }

    @Test fun swipeTargetDoesNotOverrideOriginPassThrough() {
        val runtime = ZlControlRuntime { _, _ -> }
        runtime.setLayout(ZlControlLayout(buttons = listOf(
            ZlButton("source", "Source", ZlBounds(0f, 0f, .2f, .4f), listOf(jump), swipe = true, passThrough = true),
            ZlButton("target", "Target", ZlBounds(.6f, 0f, .2f, .4f), listOf(forward), swipe = true, passThrough = false)
        )))
        runtime.pointerDown(41, .1f, .2f)
        assertFalse(runtime.consumesPointer(41))
        runtime.pointerMove(41, .7f, .2f)
        assertFalse(runtime.consumesPointer(41))
        runtime.pointerUp(41)
    }

    @Test fun swipeTargetCannotEnablePassThroughWhenOriginDisablesIt() {
        val runtime = ZlControlRuntime { _, _ -> }
        runtime.setLayout(ZlControlLayout(buttons = listOf(
            ZlButton("source", "Source", ZlBounds(0f, 0f, .2f, .4f), listOf(jump), swipe = true, passThrough = false),
            ZlButton("target", "Target", ZlBounds(.6f, 0f, .2f, .4f), listOf(forward), swipe = true, passThrough = true)
        )))
        runtime.pointerDown(42, .1f, .2f)
        assertTrue(runtime.consumesPointer(42))
        runtime.pointerMove(42, .7f, .2f)
        assertTrue(runtime.consumesPointer(42))
        runtime.pointerUp(42)
    }

    @Test fun nonSwipeableOriginRemainsHeldDuringSwipeTarget() {
        val events = mutableListOf<Pair<String, Boolean>>()
        val runtime = ZlControlRuntime { event, down -> events += event.key to down }
        runtime.setLayout(ZlControlLayout(buttons = listOf(
            ZlButton("source", "Source", ZlBounds(0f, 0f, .2f, .4f), listOf(jump)),
            ZlButton("target", "Target", ZlBounds(.6f, 0f, .2f, .4f), listOf(jump), swipe = true)
        )))

        runtime.pointerDown(18, .1f, .2f)
        runtime.pointerMove(18, .7f, .2f)
        assertEquals(listOf("GLFW_KEY_SPACE" to true), events)
        runtime.pointerUp(18)
        assertEquals(listOf("GLFW_KEY_SPACE" to true, "GLFW_KEY_SPACE" to false), events)
    }

    @Test fun swipeReleasesWhenPointerLeavesButtonAndRepressesOnNextTarget() {
        val events = mutableListOf<Pair<String, Boolean>>()
        val runtime = ZlControlRuntime { event, down -> events += event.key to down }
        runtime.setLayout(ZlControlLayout(buttons = listOf(
            ZlButton("source", "Source", ZlBounds(0f, 0f, .2f, .4f), listOf(jump), swipe = true),
            ZlButton("target", "Target", ZlBounds(.6f, 0f, .2f, .4f), listOf(forward), swipe = true)
        )))

        runtime.pointerDown(17, .1f, .2f)
        runtime.pointerMove(17, .4f, .2f) // Empty space: swipeable source is released.
        assertEquals(listOf("GLFW_KEY_SPACE" to true, "GLFW_KEY_SPACE" to false), events)
        runtime.pointerMove(17, .7f, .2f) // Reacquire the target after crossing empty space.
        assertEquals(
            listOf("GLFW_KEY_SPACE" to true, "GLFW_KEY_SPACE" to false, "GLFW_KEY_W" to true),
            events
        )
        runtime.pointerUp(17)
        assertEquals(
            listOf("GLFW_KEY_SPACE" to true, "GLFW_KEY_SPACE" to false, "GLFW_KEY_W" to true, "GLFW_KEY_W" to false),
            events
        )
    }

    @Test fun joystickDiagonalMatchesZl1EightDirectionSectors() {
        val events = mutableListOf<Pair<String, Boolean>>()
        val runtime = ZlControlRuntime { event, down -> events += event.key to down }
        runtime.setLayout(ZlControlLayout(joysticks = listOf(
            ZlJoystick(
                "eight_way", ZlBounds(.1f, .1f, .8f, .8f),
                up = listOf(ZlEvent(key = "W")),
                down = listOf(ZlEvent(key = "S")),
                left = listOf(ZlEvent(key = "A")),
                right = listOf(ZlEvent(key = "D")),
                deadZone = .05f
            )
        )))

        // North-east: ZL1's 45-degree sector presses both vertical and horizontal.
        runtime.pointerDown(81, .75f, .25f)
        assertEquals(listOf("W" to true, "D" to true), events)
        // East: release W but keep D without a duplicate press.
        runtime.pointerMove(81, .85f, .5f)
        assertEquals(listOf("W" to true, "D" to true, "W" to false), events)
        runtime.pointerUp(81)
        assertEquals(listOf("W" to true, "D" to true, "W" to false, "D" to false), events)
    }

    @Test fun joystickChangesDirectionAndReleasesOnCancel() {
        val events = mutableListOf<Pair<String, Boolean>>()
        val runtime = ZlControlRuntime { event, down -> events += event.key to down }
        runtime.setLayout(ZlControlLayout(joysticks = listOf(
            ZlJoystick("move", ZlBounds(.1f, .1f, .8f, .8f), up = listOf(forward), deadZone = .1f)
        )))
        runtime.pointerDown(4, .5f, .15f)
        runtime.pointerMove(4, .5f, .5f)
        runtime.pointerUp(4)
        assertEquals(listOf("GLFW_KEY_W" to true, "GLFW_KEY_W" to false), events)
    }

    @Test fun drawerVisibilityChangesOnlyOnPointerRelease() {
        val runtime = ZlControlRuntime { _, _ -> }
        runtime.setLayout(ZlControlLayout(drawers = listOf(
            ZlDrawer(
                "tools", "Tools", ZlBounds(.1f, .1f, .2f, .2f),
                listOf(ZlButton("tool_child", "Child", ZlBounds(.4f, .1f, .2f, .2f), listOf(jump)))
            )
        )))
        runtime.pointerDown(26, .2f, .2f)
        assertFalse(runtime.isDrawerOpen("tools"))
        runtime.pointerUp(26)
        assertTrue(runtime.isDrawerOpen("tools"))
        runtime.pointerDown(27, .5f, .2f)
        runtime.pointerUp(27)
    }

    @Test fun showLayerEventMakesItsControlsTouchable() {
        val runtime = ZlControlRuntime { _, _ -> }
        val layerButton = ZlButton("layer_jump", "Layer jump", ZlBounds(.5f, .5f, .2f, .2f), listOf(jump))
        val showLayer = ZlEvent(ClickEvent.Type.ShowLayer, "extra")
        runtime.setLayout(ZlControlLayout(
            buttons = listOf(ZlButton("show", "Show", ZlBounds(0f, 0f, .2f, .2f), listOf(showLayer))),
            layers = listOf(com.russoviller.cryogenic.game.control.zl.ZlLayer("extra", listOf(layerButton)))
        ))
        assertEquals(listOf("show"), runtime.visibleButtons().map { it.id })
        runtime.pointerDown(21, .1f, .1f)
        // Zalith 1 drawer contents become visible on touch release, not touch down.
        assertEquals(listOf("show"), runtime.visibleButtons().map { it.id })
        runtime.pointerUp(21)
        assertEquals(listOf("show", "layer_jump"), runtime.visibleButtons().map { it.id })
        runtime.pointerDown(22, .55f, .55f)
        runtime.pointerUp(22)
    }

    @Test fun hideLayerEventWaitsForPointerRelease() {
        val runtime = ZlControlRuntime { _, _ -> }
        val hideLayer = ZlEvent(ClickEvent.Type.HideLayer, "extra")
        val layerButton = ZlButton("layer_button", "Hide", ZlBounds(0f, 0f, .2f, .2f), listOf(hideLayer))
        val extraButton = ZlButton("extra_button", "Extra", ZlBounds(.5f, .5f, .2f, .2f), listOf(jump))
        runtime.setLayout(ZlControlLayout(
            buttons = listOf(layerButton),
            layers = listOf(ZlLayer("extra", buttons = listOf(extraButton), initiallyVisible = true))
        ))

        assertTrue(runtime.pointerDown(72, .1f, .1f))
        assertTrue(runtime.visibleButtons().any { it.id == "extra_button" })
        assertTrue(runtime.pointerUp(72))
        assertFalse(runtime.visibleButtons().any { it.id == "extra_button" })
    }

    @Test fun switchLayerTogglesLayerButtonsAndJoystickTogether() {
        val events = mutableListOf<Pair<String, Boolean>>()
        val runtime = ZlControlRuntime { event, down -> events += event.key to down }
        val hiddenJoystick = ZlJoystick("layer_move", ZlBounds(.5f, .5f, .4f, .4f), right = listOf(ZlEvent(key = "GLFW_KEY_D")))
        runtime.setLayout(ZlControlLayout(
            buttons = listOf(ZlButton("open", "Open", ZlBounds(0f, 0f, .2f, .2f), listOf(ZlEvent(ClickEvent.Type.SwitchLayer, "extras")))),
            layers = listOf(ZlLayer("extras", joysticks = listOf(hiddenJoystick)))
        ))
        assertTrue(runtime.visibleJoysticks().isEmpty())
        runtime.pointerDown(31, .1f, .1f)
        runtime.pointerUp(31)
        assertEquals(listOf("layer_move"), runtime.visibleJoysticks().map { it.id })
        runtime.pointerDown(32, .55f, .7f)
        runtime.pointerMove(32, .8f, .7f)
        runtime.pointerUp(32)
        assertEquals(listOf("GLFW_KEY_D" to true, "GLFW_KEY_D" to false), events)
        runtime.pointerDown(33, .1f, .1f)
        runtime.pointerUp(33)
        assertTrue(runtime.visibleJoysticks().isEmpty())
    }

    @Test fun hideLayerRemovesItsButtonsFromHitTesting() {
        val runtime = ZlControlRuntime { _, _ -> }
        val layerButton = ZlButton("extra_button", "Extra", ZlBounds(.5f, .5f, .2f, .2f), listOf(jump))
        runtime.setLayout(ZlControlLayout(
            buttons = listOf(ZlButton("hide", "Hide", ZlBounds(0f, 0f, .2f, .2f), listOf(ZlEvent(ClickEvent.Type.HideLayer, "extras")))),
            layers = listOf(ZlLayer("extras", buttons = listOf(layerButton), initiallyVisible = true))
        ))
        assertTrue(runtime.visibleButtons().any { it.id == "extra_button" })
        runtime.pointerDown(34, .1f, .1f)
        runtime.pointerUp(34)
        assertFalse(runtime.visibleButtons().any { it.id == "extra_button" })
        assertFalse(runtime.pointerDown(35, .55f, .55f))
    }

    @Test fun autoCenterJoystickUsesInitialTouchAsItsOrigin() {
        val events = mutableListOf<Pair<String, Boolean>>()
        val runtime = ZlControlRuntime { event, down -> events += event.key to down }
        runtime.setLayout(ZlControlLayout(joysticks = listOf(
            ZlJoystick("auto_center", ZlBounds(.1f, .1f, .8f, .8f), right = listOf(ZlEvent(key = "GLFW_KEY_D")), left = listOf(ZlEvent(key = "GLFW_KEY_A")), absolute = false)
        )))
        runtime.pointerDown(3, .2f, .5f)
        assertEquals(.2f to .5f, runtime.joystickCenter("auto_center"))
        runtime.pointerMove(3, .3f, .5f)
        runtime.pointerUp(3)
        assertEquals(null, runtime.joystickCenter("auto_center"))
        assertEquals(listOf("GLFW_KEY_D" to true, "GLFW_KEY_D" to false), events)
    }

    @Test fun fixedCenterJoystickKeepsItsLayoutCenter() {
        val runtime = ZlControlRuntime { _, _ -> }
        runtime.setLayout(ZlControlLayout(joysticks = listOf(
            ZlJoystick("fixed_center", ZlBounds(.1f, .1f, .8f, .8f), absolute = true)
        )))
        runtime.pointerDown(34, .2f, .5f)
        assertEquals(null, runtime.joystickCenter("fixed_center"))
        runtime.pointerUp(34)
    }

    @Test fun forwardLockKeepsForwardWhileTurning() {
        val events = mutableListOf<Pair<String, Boolean>>()
        val runtime = ZlControlRuntime { event, down -> events += event.key to down }
        runtime.setLayout(ZlControlLayout(joysticks = listOf(
            ZlJoystick(
                "move", ZlBounds(.1f, .1f, .8f, .8f),
                up = listOf(forward), right = listOf(ZlEvent(key = "GLFW_KEY_D")),
                deadZone = .1f, forwardLock = true
            )
        )))
        runtime.pointerDown(9, .5f, .1f)
        runtime.pointerMove(9, .9f, .5f)
        runtime.pointerUp(9)
        assertEquals(
            listOf(
                "GLFW_KEY_W" to true,
                "GLFW_KEY_LEFT_CONTROL" to true,
                "GLFW_KEY_W" to false,
                "GLFW_KEY_D" to true,
                "GLFW_KEY_D" to false,
                "GLFW_KEY_LEFT_CONTROL" to false
            ),
            events
        )
    }

    @Test fun forwardLockWaitsForTravelThresholdAndStaysWhileTurning() {
        val events = mutableListOf<Pair<String, Boolean>>()
        val runtime = ZlControlRuntime { event, down -> events += event.key to down }
        runtime.setLayout(ZlControlLayout(joysticks = listOf(
            ZlJoystick(
                "threshold_move",
                ZlBounds(.1f, .1f, .8f, .8f),
                up = listOf(forward),
                right = listOf(ZlEvent(key = "GLFW_KEY_D")),
                deadZone = .1f,
                forwardLock = true,
                forwardLockThreshold = .6f,
                absolute = true
            )
        )))

        // Touch-down can already point forward, but it only arms the lock.
        runtime.pointerDown(70, .5f, .35f)
        assertEquals(listOf("GLFW_KEY_W" to true), events)

        // A short drag from the initial touch point must not engage the modifier.
        runtime.pointerMove(70, .5f, .25f)
        assertEquals(listOf("GLFW_KEY_W" to true), events)

        // Crossing the travel threshold from touch-down engages the modifier.
        runtime.pointerMove(70, .5f, .1f)
        assertEquals(
            listOf("GLFW_KEY_W" to true, "GLFW_KEY_LEFT_CONTROL" to true),
            events
        )

        // Turning does not drop the forward-lock modifier.
        runtime.pointerMove(70, .9f, .5f)
        runtime.pointerUp(70)
        assertEquals(
            listOf(
                "GLFW_KEY_W" to true,
                "GLFW_KEY_LEFT_CONTROL" to true,
                "GLFW_KEY_W" to false,
                "GLFW_KEY_D" to true,
                "GLFW_KEY_D" to false,
                "GLFW_KEY_LEFT_CONTROL" to false
            ),
            events
        )
    }

    @Test fun layoutRejectsInvalidForwardLockThreshold() {
        val runtime = ZlControlRuntime { _, _ -> }
        val invalid = ZlControlLayout(joysticks = listOf(
            ZlJoystick(
                "invalid_threshold",
                ZlBounds(.1f, .1f, .8f, .8f),
                forwardLockThreshold = 1.1f
            )
        ))
        assertTrue(runCatching { runtime.setLayout(invalid) }.isFailure)
    }

    @Test fun layoutRejectsBlankJoystickDirectionEvents() {
        val runtime = ZlControlRuntime { _, _ -> }
        val invalid = ZlControlLayout(joysticks = listOf(
            ZlJoystick("invalid_move", ZlBounds(.1f, .1f, .8f, .8f), up = listOf(ZlEvent(key = " ")))
        ))
        assertTrue(runCatching { runtime.setLayout(invalid) }.isFailure)
    }

    @Test fun passThroughButtonLeavesPointerAvailableToMouseLayer() {
        val runtime = ZlControlRuntime { _, _ -> }
        runtime.setLayout(ZlControlLayout(buttons = listOf(
            ZlButton("transparent", "T", ZlBounds(0f, 0f, .5f, .5f), listOf(jump), passThrough = true)
        )))
        assertTrue(runtime.pointerDown(12, .2f, .2f))
        assertFalse(runtime.consumesPointer(12))
        runtime.pointerUp(12)
        assertTrue(runtime.consumesPointer(12))
    }

    @Test fun releaseAllClearsEveryHeldKey() {
        val events = mutableListOf<Boolean>()
        val runtime = ZlControlRuntime { _, down -> events += down }
        runtime.setLayout(ZlControlLayout(buttons = listOf(
            ZlButton("jump", "Jump", ZlBounds(0f, 0f, .5f, .5f), listOf(jump))
        )))
        runtime.pointerDown(1, .2f, .2f)
        runtime.releaseAll()
        assertEquals(listOf(true, false), events)
        assertFalse(runtime.pointerUp(1))
    }

    @Test fun hidingLayerReleasesItsHeldButtonsAndJoystickPointers() {
        val events = mutableListOf<Pair<String, Boolean>>()
        val runtime = ZlControlRuntime { event, down -> events += event.key to down }
        val hiddenButton = ZlButton("hidden_jump", "Jump", ZlBounds(.5f, .5f, .2f, .2f), listOf(jump))
        runtime.setLayout(ZlControlLayout(
            buttons = listOf(
                ZlButton("hide", "Hide", ZlBounds(0f, 0f, .2f, .2f), listOf(ZlEvent(ClickEvent.Type.HideLayer, "extras")))
            ),
            layers = listOf(ZlLayer("extras", buttons = listOf(hiddenButton), initiallyVisible = true))
        ))
        assertTrue(runtime.pointerDown(40, .55f, .55f))
        assertEquals(listOf("GLFW_KEY_SPACE" to true), events)
        runtime.pointerDown(41, .1f, .1f)
        assertEquals(listOf("GLFW_KEY_SPACE" to true, "GLFW_KEY_SPACE" to false), events)
        assertFalse(runtime.pointerUp(40))
        assertFalse(runtime.visibleButtons().any { it.id == "hidden_jump" })
    }
    
    @Test fun hidingLayerReleasesItsActiveJoystickDirection() {
        val events = mutableListOf<Pair<String, Boolean>>()
        val runtime = ZlControlRuntime { event, down -> events += event.key to down }
        val joystick = ZlJoystick(
            "hidden_move", ZlBounds(.4f, .4f, .5f, .5f),
            right = listOf(ZlEvent(key = "GLFW_KEY_D")), deadZone = .1f
        )
        runtime.setLayout(ZlControlLayout(
            buttons = listOf(
                ZlButton("hide_move", "Hide", ZlBounds(0f, 0f, .2f, .2f), listOf(ZlEvent(ClickEvent.Type.HideLayer, "movement")))
            ),
            layers = listOf(ZlLayer("movement", joysticks = listOf(joystick), initiallyVisible = true))
        ))
        assertTrue(runtime.pointerDown(50, .5f, .65f))
        runtime.pointerMove(50, .85f, .65f)
        assertEquals(listOf("GLFW_KEY_D" to true), events)
        runtime.pointerDown(51, .1f, .1f)
        assertEquals(listOf("GLFW_KEY_D" to true, "GLFW_KEY_D" to false), events)
        assertFalse(runtime.pointerUp(50))
    }

    @Test fun staleLayerActionIsConsumedInsteadOfSentToMinecraft() {
        val events = mutableListOf<Pair<ClickEvent, Boolean>>()
        val runtime = ZlControlRuntime { event, down -> events += event to down }
        runtime.setLayout(ZlControlLayout(buttons = listOf(
            ZlButton(
                "stale_layer",
                "Stale",
                ZlBounds(0f, 0f, .3f, .3f),
                listOf(ZlEvent(ClickEvent.Type.SwitchLayer, "deleted_layer"))
            )
        )))
        runtime.pointerDown(60, .1f, .1f)
        runtime.pointerUp(60)
        assertTrue(events.isEmpty())
    }

}
