package dev.tiltcontroller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerTest {
    @Test
    fun `older saved sizes and the new phone and tablet extremes load intact`() {
        fun size(control: Control) = controlSize(control, 1000f, 650f, 1f)
        val initial = mapOf(Control.A to size(Control.A).atCenter(500f, 325f))
        val small = requireNotNull(initial.resize(Control.A, MIN_CONTROL_SCALE, ::size))
        val large = requireNotNull(small.resize(Control.A, MAX_CONTROL_SCALE, ::size))

        assertEquals(.4f, requireNotNull(small[Control.A]).scale, 0f)
        assertEquals(2.6f, requireNotNull(large[Control.A]).scale, 0f)
        assertEquals(small, decodeLayout(encodeLayout(small)))
        assertEquals(large, decodeLayout(encodeLayout(large)))
        assertEquals(ControlPosition(.2f, .3f, .7f), decodeLayout("A:0.2:0.3:0.7")[Control.A])
    }

    @Test
    fun `a neighboring button can occupy the D-pad's former margin`() {
        fun size(control: Control) = controlSize(control, 820f, 360f, 1f)
        val pad = size(Control.DPAD)
        val stick = size(Control.LS)
        val center = pad.atCenter(410f, 180f)
        val layout = mapOf(Control.DPAD to center)
        val button = size(Control.A).atCenter(479f, 180f)

        assertEquals(stick.width * .76f, pad.width, .01f)
        assertTrue(layout.canPlace(Control.A, button, ::size))
        assertTrue(stick.bounds(stick.atCenter(410f, 180f)).overlaps(size(Control.A).bounds(button)))
    }

    @Test
    fun `both stick axes work and releasing one input leaves the others active`() {
        val state = ControllerState().withInput(Control.LS, stickInput(.54f, .72f))
            .withInput(Control.RS, stickInput(-.6f, -.8f))
            .withInput(Control.RT_ANALOG, GamepadInput(.5f))
            .withInput(Control.A, GamepadInput(1f))

        assertTrue(state[Control.LS].let { it.x > 0 && it.y > 0 })
        assertTrue(state[Control.RS].let { it.x < 0 && it.y < 0 })
        assertEquals(Neutral, state.withInput(Control.LS, Neutral)[Control.LS])
        assertEquals(GamepadInput(.5f), state.withInput(Control.LS, Neutral)[Control.RT_ANALOG])
        assertEquals(ControllerState(), state.releaseAll())
    }

    @Test
    fun `sticks center, dpad supports diagonals, and triggers clamp`() {
        assertEquals(Neutral, stickInput(.02f, .02f))
        assertEquals(GamepadInput(.6f, .8f), stickInput(3f, 4f))
        assertEquals(GamepadInput(-1f, 1f), dpadInput(-.5f, .5f))
        assertEquals(Neutral, dpadInput(.2f, .2f))
        assertEquals(1f, pedalAt(-.4f), 0f)
        assertEquals(.5f, pedalAt(.5f), 0f)
        assertEquals(0f, pedalAt(1.4f), 0f)
    }

    @Test
    fun `replacing a trigger preserves the other controls and layout round trips`() {
        val position = ControlPosition(.3f, .2f)
        val layout = (XboxLayout - Control.B).place(Control.LT_BUTTON, position)
        assertFalse(Control.LT_ANALOG in layout)
        assertFalse(Control.B in layout)
        assertTrue(Control.RT_ANALOG in layout)
        assertEquals(position, layout[Control.LT_BUTTON])
        assertEquals(layout, decodeLayout(encodeLayout(layout)))
        assertTrue(decodeLayout(encodeLayout(emptyMap())).isEmpty())
    }

    @Test
    fun `the full default layout fits different device shapes without collisions`() {
        for ((width, height) in listOf(820f to 300f, 900f to 510f, 326f to 572f)) {
            fun size(control: Control) = controlSize(control, width, height, 1f)
            for (control in XboxLayout.keys) {
                assertTrue("$control overlaps at ${width}x$height", XboxLayout.canPlace(control, size(control).default(control), ::size))
            }
        }
    }

    @Test
    fun `a saved control can use the top center and the edit label moves around it`() {
        fun size(control: Control) = controlSize(control, 820f, 360f, 1f)
        val anchor = size(Control.GUIDE).atCenter(410f, 8f)
        assertEquals(0f, anchor.y, 0f)
        assertTrue(XboxLayout.canPlace(Control.GUIDE, anchor, ::size))
        val layout = decodeLayout(encodeLayout(XboxLayout.place(Control.GUIDE, anchor)))
        val controlBounds = size(Control.GUIDE).bounds(requireNotNull(layout[Control.GUIDE]))
        val edit = requireNotNull(editButtonBounds(layout, ControlSize(112f, 48f, 820f, 360f), ::size))
        assertFalse(edit == ControlBounds(354f, 0f, 112f, 48f))
        assertFalse(edit.overlaps(controlBounds))
        assertEquals(anchor, layout[Control.GUIDE])
    }

    @Test
    fun `the edit label prefers top center and can yield to a full canvas`() {
        fun size(control: Control) = controlSize(control, 820f, 360f, 1f)
        val button = ControlSize(112f, 48f, 820f, 360f)
        val edit = requireNotNull(editButtonBounds(XboxLayout, button, ::size))
        assertEquals(ControlBounds(354f, 0f, 112f, 48f), edit)
        for (control in XboxLayout.keys) {
            assertFalse(edit.overlaps(size(control).bounds(size(control).default(control))))
        }
        val full = ControlSize(820f, 360f, 820f, 360f)
        assertEquals(null, editButtonBounds(mapOf(Control.A to null), button) { full })
    }

    @Test
    fun `drops clamp to canvas and cannot land on other controls`() {
        val size = controlSize(Control.A, 800f, 320f, 1f)
        assertEquals(ControlPosition(0f, 1f), size.atCenter(-300f, 999f))
        fun controlViewport(control: Control) = controlSize(control, 800f, 320f, 1f)
        val occupied = ControlPosition(0f, 0f)
        assertFalse(mapOf(Control.B to occupied).canPlace(Control.A, occupied, ::controlViewport))
        assertTrue(mapOf(Control.LT_ANALOG to occupied).canPlace(Control.LT_BUTTON, occupied, ::controlViewport))
    }

    @Test
    fun `resize keeps the control centered, rejects collisions, and persists the new scale`() {
        fun size(control: Control) = controlSize(control, 800f, 300f, 1f)
        val original = size(Control.A).atCenter(250f, 150f)
        val layout = mapOf(Control.A to original)
        val resized = requireNotNull(layout.resize(Control.A, 1.4f, ::size))
        val position = requireNotNull(resized[Control.A])
        val bounds = size(Control.A).scaled(position.scale).bounds(position)
        assertEquals(250f, bounds.x + bounds.width / 2, .01f)
        assertEquals(150f, bounds.y + bounds.height / 2, .01f)
        assertEquals(1.4f, position.scale, 0f)
        assertEquals(resized, decodeLayout(encodeLayout(resized)))
        assertEquals(1f, decodeLayout("A:0.1:0.5")[Control.A]?.scale)

        val occupied = layout + (Control.B to size(Control.B).atCenter(302f, 150f))
        assertEquals(null, occupied.resize(Control.A, 1.6f, ::size))
    }

    @Test
    fun `tilt drives the target analog stick while manual touch overrides it cleanly`() {
        val tilted = ControllerState(calibrated = true, tiltTarget = Control.LS)
            .withInput(Control.TILT, GamepadInput(.6f))
        assertEquals(GamepadInput(.6f, 0f), tilted[Control.LS])
        assertTrue(tilted.isTiltControlling(Control.LS))
        assertEquals(Neutral, tilted[Control.RS])

        val heldCenter = tilted.withInput(Control.LS, Neutral, touching = true)
        assertEquals(Neutral, heldCenter[Control.LS])
        assertFalse(heldCenter.isTiltControlling(Control.LS))

        val manual = heldCenter.withInput(Control.LS, stickInput(-.6f, .8f), touching = true)
        assertEquals(stickInput(-.6f, .8f), manual[Control.LS])
        assertFalse(manual.isTiltControlling(Control.LS))

        val released = manual.withInput(Control.LS, Neutral, touching = false)
        assertEquals(GamepadInput(.6f, 0f), released[Control.LS])
        assertTrue(released.isTiltControlling(Control.LS))

        val rightTarget = released.copy(tiltTarget = Control.RS)
        assertEquals(Neutral, rightTarget[Control.LS])
        assertEquals(GamepadInput(.6f, 0f), rightTarget[Control.RS])
        assertTrue(rightTarget.isTiltControlling(Control.RS))

        assertEquals(ControllerState(tiltTarget = Control.RS), rightTarget.copy(calibrated = false).releaseAll())
    }

    @Test
    fun `compact tilt control fits the xbox layout without colliding with controls or edit label`() {
        for ((width, height) in listOf(820f to 300f, 900f to 510f, 326f to 572f)) {
            fun size(control: Control) = controlSize(control, width, height, 1f)
            val tiltSize = size(Control.TILT)
            assertTrue(tiltSize.width <= 70f && tiltSize.height <= 54f)
            assertTrue("TILT overlaps XboxLayout at ${width}x$height", XboxLayout.canPlace(Control.TILT, tiltSize.default(Control.TILT), ::size))

            val withTilt = XboxLayout + (Control.TILT to null)
            val edit = requireNotNull(editButtonBounds(withTilt, ControlSize(112f, 48f, width, height), ::size))
            assertFalse(edit.overlaps(tiltSize.bounds(tiltSize.default(Control.TILT))))
        }
    }
}
