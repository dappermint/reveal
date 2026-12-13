package io.github.dappermint.reveal.sample

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule as TestRule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class AlertChoicesTest {
    @Test fun recentAlertOffersEachScopeOnceAndPreservesParentStyle() {
        val group = Rule("messages", "channel:private_id", "Messages", colors[3], Look.PULSE)
        val source = Source(group.pkg, group.scope, "chat:42", "Kai", "Messages")
        val choices = Options(rules = listOf(group)).recentChoices(
            listOf(source, source, source.copy(person = "chat:22", label = "Maya")),
            mapOf("messages" to "Chat"))
        assertEquals(listOf("Kai", "Chat", "Maya"), choices.map { it.label })
        assertEquals(listOf("chat:42", "", "chat:22"), choices.map { it.scope })
        assertEquals(group.look, choices.first().look)
        assertEquals(group.color, choices.first().color)
        assertEquals(Options().alerts, choices[1].look)
    }

    @Test fun callersInheritTheCallStyleAndFriendlyChannelName() {
        val caller = Source("phone", "channel:opaque1234", "person:Kai", "Kai", "Calls", incoming = true)
        val options = Options(callColor = colors[6], ringing = Look.BREATHE)
        val choices = options.recentChoices(listOf(caller), mapOf("phone" to "Phone"))
        assertEquals(listOf("Kai", "Calls", "Phone"), choices.map { it.label })
        assertEquals(options.callColor, choices.first().color)
        assertEquals(options.ringing, choices.first().look)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class AlertSettingsTest {
    @get:TestRule val screen = createAndroidComposeRule<MainActivity>()

    @Test fun callStyleEditsDoNotChangeNotificationDefaultsOrStartMonitoring() {
        val hi = Hi.get(screen.activity)
        val defaults = hi.options
        screen.onNodeWithText("Alerts").performClick()
        screen.onNodeWithText("Allow notification access").assertExists()
        screen.onNodeWithText("Call pattern").performScrollTo().performClick()
        screen.onNodeWithText("Breathe").performScrollTo().performClick()
        screen.onNodeWithContentDescription("Mint").performScrollTo().performClick()
        screen.onNodeWithText("Save").performClick()
        screen.runOnIdle {
            assertEquals(defaults.copy(ringing = Look.BREATHE, callColor = colors[1]), hi.options)
            assertFalse(hi.running)
        }
        screen.onNodeWithText("Call pattern").performScrollTo().performClick()
        screen.onNodeWithText("Match notification colour").performScrollTo().performClick()
        screen.onNodeWithText("Cancel").performClick()
        screen.runOnIdle { assertEquals(colors[1], hi.options.callColor) }
    }

    @Test
    @Config(fontScale = 2f, qualifiers = "w320dp-h740dp")
    fun largeTextAndRotationPreserveAnUncommittedCustomAlert() {
        val hi = Hi.get(screen.activity)
        val rule = Rule("app.chat", label = "Work messages", look = Look.STEADY)
        screen.runOnIdle { hi.configure(hi.options.withRule(rule)) }
        screen.onNodeWithText("Alerts").performClick()
        screen.onNodeWithText(rule.label).performScrollTo().performClick()
        screen.onNodeWithText("Essential").performScrollTo().performClick()
        screen.onNodeWithText("Breathe").performScrollTo().performClick()
        screen.activityRule.scenario.recreate()
        screen.runOnIdle { assertEquals(rule, hi.options.rules.single()) }
        screen.onNodeWithText("Save").assertIsDisplayed().performClick()
        screen.runOnIdle { assertEquals(rule.copy(essential = true, look = Look.BREATHE), hi.options.rules.single()) }
    }

    @Test fun starMuteAndRemoveARecentConversation() {
        val hi = Hi.get(screen.activity)
        val source = Source("example.chat", "channel:001", "chat:7024", "Kai", "Direct messages")
        screen.runOnIdle {
            hi.serviceChanged(true)
            hi.posted(Notice("key", source, 123), replay = true)
        }
        screen.onNodeWithText("Alerts").performClick()
        screen.onNodeWithText("Direct messages").assertExists()
        screen.onNodeWithText("chat:7024").assertDoesNotExist()
        screen.onNodeWithText("Essential only").performScrollTo().performClick()
        screen.onNodeWithContentDescription("Star Kai").performScrollTo().performClick()
        screen.runOnIdle {
            assertTrue(hi.options.onlyEssential)
            assertTrue(hi.options.rules.single().essential)
            assertEquals(source.person, hi.options.rules.single().scope)
            assertEquals(1, hi.waitingCount)
        }
        screen.onNodeWithText("Kai").performScrollTo().performClick()
        screen.onNodeWithText("Mute lights").performScrollTo().performClick()
        screen.onNodeWithText("Save").performClick()
        screen.runOnIdle {
            assertTrue(hi.options.rules.single().muted)
            assertFalse(hi.options.rules.single().essential)
            assertEquals(0, hi.waitingCount)
        }
        screen.onNodeWithText("Kai").performScrollTo().performClick()
        screen.onNodeWithText("Remove custom alert").performScrollTo().performClick()
        screen.runOnIdle {
            assertTrue(hi.options.rules.isEmpty())
            hi.serviceChanged(false)
        }
    }
}
