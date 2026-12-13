package com.hilight.studio

import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LightStateTest {
    private fun state(
        ambient: Pattern = Pattern.BREATHE,
        supported: Boolean = true,
        connected: Boolean = true,
        enabled: Boolean = true,
        testing: Boolean = false,
        suppression: Suppression? = null,
        remaining: Long = 5000,
        resting: Boolean = false,
        held: Boolean = false,
    ): LightState = lightState(supported, connected, enabled, HelperStatus(
        alive = connected, resting = resting, ambientRemainingMs = remaining, ambientHeld = held
    ), suppression, testing, ambient)

    @Test fun setupAndDisabledStatesPrecedeAStalePreview() {
        assertEquals(LightState.UNAVAILABLE, state(supported = false, connected = false))
        assertEquals(LightState.DISCONNECTED, state(connected = false, testing = true))
        assertEquals(LightState.OFF, state(enabled = false, testing = true))
    }

    @Test fun defaultOffPatternWaitsForAlertsWithoutATimer() {
        assertEquals(LightState.READY, state(Pattern.OFF, held = true, remaining = 0))
        assertEquals(LightState.READY, state(Pattern.OFF))
        assertEquals(LightState.GLOWING, state())
        assertEquals(LightState.TIMED_OUT, state(remaining = 0))
        assertEquals(LightState.TIMED_OUT, state(held = true))
    }

    @Test fun testsRespectPowerAndQuietHoursEvenWhenAPreviewWasAlreadyActive() {
        assertEquals(LightState.RESTING, state(testing = true, resting = true))
        for (guard in Suppression.entries) {
            assertEquals(LightState.PAUSED, state(suppression = guard))
            val expected = when (guard) {
                Suppression.SCREEN_ON, Suppression.NOT_FACE_DOWN -> LightState.TESTING
                else -> LightState.PAUSED
            }
            assertEquals(expected, state(testing = true, suppression = guard))
        }
    }

    @Test fun completePhoneAndLightDiagramFitInsideThePreview() {
        for (profile in DeviceProfile.entries) {
            for (size in listOf(Size(220f, 152f), Size(344f, 237f), Size(572f, 264f))) {
                val layout = phonePreview(size, profile)
                val body = layout.body
                assertTrue(body.top > 0 && body.bottom < size.height)
                assertTrue(body.left > 0 && body.right < size.width)
                assertTrue(body.contains(layout.flash))
                if (profile.hasHiLight) {
                    assertTrue(layout.detail.x - layout.radius > body.right)
                    assertTrue(layout.detail.x + layout.radius < size.width)
                    assertTrue(layout.detail.y - layout.radius > 0)
                    assertTrue(layout.detail.y + layout.radius < size.height)
                }
            }
        }
    }

    @Test fun proXlUsesTheSmallRightHandFlashWhileTheFoldUsesTheUpperLeft() {
        val xl = DeviceProfile.detect("Pixel 11 Pro XL")
        assertEquals(DeviceProfile.PRO_XL, xl)
        assertEquals(311f, 166f + 180 * xl.flash.x, 1f)
        assertEquals(126f, 65f + 180 * xl.flash.y, 1f)
        assertEquals(15f, 360 * xl.flash.radius, 1f)
        assertEquals(DeviceProfile.FOLD, DeviceProfile.detect("Pixel 11 Pro Fold"))
        assertEquals(200f, 165f + 185 * DeviceProfile.FOLD.flash.x, 1f)
        assertEquals(DeviceProfile.GENERIC, DeviceProfile.detect("Pixel 9 Pro"))
    }
}
