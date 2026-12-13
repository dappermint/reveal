package io.github.dappermint.reveal.sample

import android.app.Application
import android.app.Notification
import android.content.ComponentName
import android.os.Looper
import android.os.Process
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.NotificationListenerService.RankingMap
import android.service.notification.StatusBarNotification
import io.github.dappermint.reveal.sdk.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class NotificationPlaybackTest {
    private class Host : IRevealService.Stub() {
        val plays = mutableListOf<Effect>()
        var stops = 0
        var closed = false

        override fun request(version: Int, command: Int, id: Long, sequence: IntArray?, listener: IRevealListener) {
            assertEquals(1, version)
            val status = when (command) {
                Reveal.OPEN -> Reveal.Status.READY
                Reveal.STOP -> { stops++; Reveal.Status.STOPPED }
                Reveal.PLAY -> { plays += Effect.decode(sequence); Reveal.Status.ACCEPTED }
                Reveal.CLOSE -> { closed = true; return }
                else -> error("Unexpected command")
            }
            listener.onEvent(id, status.code, Frame.CHANNELS)
        }
    }

    @Suppress("DEPRECATION")
    @Test fun incomingNotificationPlaysThroughSdkAndDismissalStopsIt() {
        val app = RuntimeEnvironment.getApplication() as Application
        val host = Host()
        shadowOf(app).setComponentNameAndServiceForBindService(
            ComponentName(Reveal.HOST, Reveal.HOST + ".RevealService"), host)
        val main = shadowOf(Looper.getMainLooper())
        val hi = Hi.get(app)
        val controller = Robolectric.buildService(Alerts::class.java).create()
        val listener = controller.get()
        val pkg = "example.mail"
        val rule = Rule(pkg, color = 0xbb2244, look = Look.STEADY, essential = true)
        hi.configure(Options(brightness = 100, rules = listOf(rule)))
        val notification = Notification.Builder(app, "work").setWhen(10L)
            .setContentTitle("Private").setContentText("Message body").build()
        val posted = StatusBarNotification(pkg, pkg, 7, null, 12345, 1, 0, notification,
            Process.myUserHandle(), 10L)
        val ranks = RankingMap::class.java.getConstructor(Array<Ranking>::class.java)
            .newInstance(emptyArray<Ranking>())
        listener.onNotificationPosted(posted, ranks)
        assertTrue(hi.recent.isEmpty())
        hi.serviceChanged(true)
        main.idle()
        assertEquals(Reveal.Status.READY, hi.status)
        listener.onNotificationPosted(posted, ranks)
        listener.onNotificationPosted(posted, ranks)
        main.idleFor(Duration.ofMillis(150))
        assertTrue(hi.running)
        assertFalse(hi.bedtime)
        assertEquals(1, hi.recent.size)
        assertNotNull(hi.playing)
        assertEquals(Frame.fill(rule.color), host.plays.single().sample(0))
        assertEquals(1, hi.waitingCount)
        assertEquals("", hi.recent.single().label)
        listener.onNotificationRemoved(posted)
        main.idle()
        assertEquals(0, hi.waitingCount)
        assertEquals(1, host.stops)
        assertNull(hi.playing)
        hi.gauge("volume", "Media volume", 50)
        assertEquals(Frame.BLACK.arc(0, 4, hi.options.color), host.plays.last().sample(0))
        hi.serviceChanged(false)
        assertTrue(host.closed)
        assertTrue(hi.recent.isEmpty())
        controller.destroy()
    }
}
