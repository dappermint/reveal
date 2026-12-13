package io.github.dappermint.reveal.sample

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import io.github.dappermint.reveal.sdk.Frame
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "w360dp-h740dp")
class ComposerTest {
    @get:Rule val screen = createAndroidComposeRule<MainActivity>()

    private fun tap(label: String) = screen.onNodeWithText(label).performScrollTo().performClick()

    private fun open(): Hi {
        screen.onNodeWithText("Tools").performClick()
        tap("Create a pattern")
        return Hi.get(screen.activity)
    }

    @Test fun padsAdvanceWrapAndUndoWithoutChangingAlertsOrStartingTheLights() {
        val hi = open()
        val original = hi.options
        screen.onNodeWithContentDescription("Sky").performScrollTo().performClick()
        for (pad in listOf("Dot", "Pair", "Rest", "Ring", "Rest", "Rest", "Rest", "Rest")) tap(pad)
        screen.onNodeWithContentDescription("Beat 1").assertIsSelected()
        screen.runOnIdle {
            val steps = hi.options.score.steps
            assertEquals(Frame.BLACK.with(0, colors[2]), steps[0])
            assertEquals(Frame.BLACK.with(1, colors[2]).with(5, colors[2]), steps[1])
            assertEquals(Frame.BLACK, steps[2])
            assertEquals(Frame.fill(colors[2]), steps[3])
            assertNull(hi.playing)
            assertFalse(hi.running)
        }
        repeat(8) { tap("Undo") }
        screen.runOnIdle { assertEquals(original, hi.options) }
        screen.onNodeWithText("Undo").assertIsNotEnabled()
    }

    @Test fun clearingRequiresConfirmationAndUndoRestoresTheWholeScore() {
        val hi = open()
        tap("Fade between beats")
        val original = screen.runOnIdle { hi.options.score }
        assertTrue(original.smooth)
        tap("Clear all")
        screen.onNodeWithText("Cancel").performClick()
        screen.runOnIdle { assertEquals(original, hi.options.score) }
        tap("Clear all")
        screen.onNodeWithText("Clear").performClick()
        screen.onNodeWithText("Play pattern").assertIsNotEnabled()
        screen.onNodeWithText("Use for calls").assertIsNotEnabled()
        screen.runOnIdle { assertTrue(hi.options.score.steps.all { it == Frame.BLACK }) }
        tap("Undo")
        tap("Use for calls")
        screen.runOnIdle {
            assertEquals(original, hi.options.score)
            assertEquals(Look.COMPOSED, hi.options.ringing)
            assertEquals(Look.DOUBLE, hi.options.alerts)
        }
    }

    @Test fun eachLightHasAnIndependentAccessibleTarget() {
        val hi = open()
        tap("Edit lights")
        screen.onNodeWithContentDescription("Beat 1, LED 2, off")
            .performScrollTo().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        screen.runOnIdle {
            assertEquals(hi.options.color, hi.options.score.steps[0].color(1))
            assertEquals(Score().steps[1], hi.options.score.steps[1])
        }
        tap("Undo")
        screen.runOnIdle { assertEquals(Score(), hi.options.score) }
    }

    @Test
    @Config(fontScale = 2f, qualifiers = "w320dp-h740dp")
    fun narrowScreenWithLargeTextKeepsEditingActionsAccessible() {
        val hi = open()
        screen.onNodeWithContentDescription("Beat 8").performScrollTo().assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        tap("Ring")
        screen.runOnIdle { assertEquals(Frame.fill(hi.options.color), hi.options.score.steps.last()) }
        tap("Edit lights")
        screen.onNodeWithContentDescription("Beat 1, LED 2, off").performScrollTo().assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        tap("Use for alerts")
        tap("Use for calls")
        screen.runOnIdle {
            assertEquals(Look.COMPOSED, hi.options.alerts)
            assertEquals(Look.COMPOSED, hi.options.ringing)
        }
    }

    @Test fun importsWaitForConfirmationAndExportsContainOnlyTheScore() {
        val hi = open()
        val original = hi.options
        val imported = Score(ms = 350, smooth = true)
        val input = Uri.parse("content://test/import.json")
        val output = Uri.parse("content://test/export.json")
        val bytes = ByteArrayOutputStream()
        fun pick(action: String, uri: Uri) = screen.runOnIdle {
            val activity = shadowOf(screen.activity)
            val intent = activity.nextStartedActivityForResult.intent
            assertEquals(action, intent.action)
            activity.receiveResult(intent, Activity.RESULT_OK, Intent().setData(uri))
        }
        shadowOf(screen.activity.contentResolver).apply {
            registerInputStream(input, imported.export().inputStream())
            registerOutputStream(output, bytes)
        }
        tap("Import")
        pick(Intent.ACTION_OPEN_DOCUMENT, input)
        screen.waitUntil(5000) {
            screen.onAllNodesWithText("Replace your pattern?").fetchSemanticsNodes().isNotEmpty()
        }
        screen.runOnIdle { assertEquals(original, hi.options) }
        screen.onNodeWithText("Replace").performClick()
        screen.runOnIdle { assertEquals(original.copy(score = imported), hi.options) }
        tap("Export")
        pick(Intent.ACTION_CREATE_DOCUMENT, output)
        screen.waitUntil(5000) { bytes.size() > 0 }
        assertArrayEquals(imported.export(), bytes.toByteArray())
        tap("Undo")
        screen.runOnIdle { assertEquals(original, hi.options) }
    }
}
