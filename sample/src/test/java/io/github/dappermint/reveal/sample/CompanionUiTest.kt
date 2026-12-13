package io.github.dappermint.reveal.sample

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class CompanionUiTest {
    @get:Rule val screen = createAndroidComposeRule<MainActivity>()

    @Test fun manualColoursAndDynamicAccentWorkWithoutPermission() {
        val hi = Hi.get(screen.activity)
        screen.onNodeWithText("Pattern and colour").performScrollTo().performClick()
        screen.onNodeWithText("Match system accent").assertIsOn()
        screen.onNodeWithContentDescription("Iris").performScrollTo().performClick()
        screen.onNodeWithText("Match system accent").assertIsOff()
        screen.runOnIdle { assertEquals(colors[3], hi.options.color) }
        screen.onNodeWithText("Match system accent").performScrollTo().performClick()
        screen.runOnIdle {
            assertEquals(hi.accent, hi.options.color)
            assertFalse(hi.running)
        }
    }

    @Test @Config(qualifiers = "w840dp-h560dp-night")
    fun wideWindowNavigationAndBedtimePresets() {
        val hi = Hi.get(screen.activity)
        screen.onNodeWithText("Lights").assertIsSelected()
        screen.onNodeWithText("Bedtime").performScrollTo().performClick()
        screen.onNodeWithText("Weeknights").performScrollTo().performClick()
        screen.runOnIdle { assertEquals(31, hi.options.bedtime.days) }
        screen.onNodeWithText("Clear days").performScrollTo().performClick()
        screen.onNodeWithContentDescription("Back").performClick()
        screen.onNodeWithText("Tools").performClick()
        screen.onNodeWithText("Focus timer").performScrollTo().performClick()
        screen.onNodeWithText("Start timer").performScrollTo().assertIsDisplayed()
        screen.runOnIdle { assertEquals(0, hi.options.bedtime.days) }
    }

    @Test fun previewRuleComposerAndToolsUseTheSameController() {
        val hi = Hi.get(screen.activity)
        screen.onNodeWithText("Reveal Hi").assertIsDisplayed()
        screen.onNodeWithText("Alerts").performClick()
        screen.onNodeWithText("Live progress").performScrollTo().performClick()
        screen.runOnIdle { assertFalse(hi.options.progress) }
        screen.onNodeWithText("Tools").performClick()
        screen.onNodeWithText("Create a pattern").performScrollTo().performClick()
        screen.onNodeWithText("Edit lights").performScrollTo().performClick()
        screen.onNodeWithContentDescription("Beat 1, LED 2, off").performScrollTo().performClick()
        screen.onNodeWithText("Use for alerts").performScrollTo().performClick()
        screen.runOnIdle {
            assertEquals(hi.options.color, hi.options.score.steps[0].color(1))
            assertEquals(Look.COMPOSED, hi.options.alerts)
        }
        screen.onNodeWithContentDescription("Back").performClick()
        screen.onNodeWithText("Light controls").performScrollTo().performClick()
        screen.onNodeWithText("Reverse direction").performScrollTo().performClick()
        screen.onNodeWithText("Split progress").performScrollTo().assertIsDisplayed()
        screen.onNodeWithContentDescription("Back").performClick()
        screen.onNodeWithText("Lights").performClick()
        screen.onNodeWithText("Play pattern").performScrollTo().assertIsDisplayed()
        screen.runOnIdle { assertFalse(hi.running) }
    }
}
