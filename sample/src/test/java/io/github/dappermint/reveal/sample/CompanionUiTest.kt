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

    @Test fun previewRuleComposerAndToolsUseTheSameController() {
        val hi = Hi.get(screen.activity)
        screen.onNodeWithText("Reveal Hi").assertIsDisplayed()
        screen.onNodeWithText("Alerts").performClick()
        screen.onNodeWithText("Live progress").performClick()
        screen.runOnIdle { assertFalse(hi.options.progress) }
        screen.onNodeWithText("Compose").performClick()
        screen.onNodeWithContentDescription("Beat 1, LED 2, off").performScrollTo().performClick()
        screen.onNodeWithText("Use for alerts").performScrollTo().performClick()
        screen.runOnIdle {
            assertEquals(colors[0], hi.options.score.steps[0].color(1))
            assertEquals(Look.COMPOSED, hi.options.alerts)
        }
        screen.onNodeWithText("Tools").performClick()
        screen.onNodeWithText("Reverse direction").performScrollTo().performClick()
        screen.onNodeWithText("Split progress").performScrollTo().assertIsDisplayed()
        screen.onNodeWithText("Ring").performClick()
        screen.onNodeWithText("Play pattern").performScrollTo().assertIsDisplayed()
        screen.runOnIdle { assertFalse(hi.running) }
    }
}
