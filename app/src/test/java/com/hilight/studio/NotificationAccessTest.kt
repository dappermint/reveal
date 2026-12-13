package com.hilight.studio

import android.app.NotificationManager
import android.content.ComponentName
import io.github.dappermint.reveal.ClientAccess
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class NotificationAccessTest {
    @Test fun companionListenerDoesNotAuthorizeHostRules() {
        val app = RuntimeEnvironment.getApplication()
        val manager = shadowOf(app.getSystemService(NotificationManager::class.java))
        manager.setNotificationListenerAccessGranted(
            ComponentName(ClientAccess.COMPANION, "io.github.dappermint.reveal.sample.Alerts"), true)
        assertFalse(hasNotificationAccess(app))
        val host = ComponentName(app, NotificationTrigger::class.java)
        manager.setNotificationListenerAccessGranted(host, true)
        assertTrue(hasNotificationAccess(app))
        manager.setNotificationListenerAccessGranted(host, false)
        assertFalse(hasNotificationAccess(app))
    }
}
