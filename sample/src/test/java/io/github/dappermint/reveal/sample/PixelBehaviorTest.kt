package io.github.dappermint.reveal.sample

import android.app.Application
import android.app.Notification
import android.content.Intent
import android.os.Looper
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
class PixelBehaviorTest {
    private val app: Application = RuntimeEnvironment.getApplication()

    @Test fun standardAndSegmentedLiveUpdatesUsePublishedProgressOnly() {
        fun builder() = Notification.Builder(app, "trip").setSmallIcon(R.drawable.hi_mono)
        assertNull(notificationProgress(app, builder().setContentText("Almost there 80%").build()))
        assertNull(notificationProgress(app, builder().setProgress(50, 25, true).build()))
        assertEquals(50, notificationProgress(app, builder().setProgress(200, 100, false).build()))
        val trip = Notification.ProgressStyle()
            .addProgressSegment(Notification.ProgressStyle.Segment(150))
            .addProgressSegment(Notification.ProgressStyle.Segment(50))
            .setProgress(150)
        assertEquals(75, notificationProgress(app, builder().setStyle(trip).build()))
    }

    @Test fun timerAloneRunsToCompletionWithoutObservingNotifications() {
        val hi = Hi.get(app)
        val main = shadowOf(Looper.getMainLooper())
        hi.visible(true)
        hi.startFocus(1, false)
        val controller = Robolectric.buildService(HiService::class.java).create()
        controller.get().onStartCommand(Intent(HiService.TIMER), 0, 1)
        main.idleFor(Duration.ofSeconds(3))
        val notice = Notice("message", Source("chat"), 100)
        hi.posted(notice, replay = false)
        assertTrue(hi.recent.isEmpty())
        assertFalse(hi.running)
        assertTrue(hi.hasTimer)
        assertEquals(95.0, hi.timerPercent, 1.0)
        hi.toggleFocusPause()
        val left = hi.remaining
        main.idleFor(Duration.ofSeconds(80))
        assertEquals(left, hi.remaining)
        hi.toggleFocusPause()
        hi.visible(false)
        assertTrue(hi.connected)
        main.idleFor(Duration.ofSeconds(59))
        assertFalse(hi.hasTimer)
        assertEquals("finished", hi.playing?.cue?.owner)
        main.idleFor(Duration.ofSeconds(5))
        assertFalse(hi.needsService)
        controller.destroy()
        assertFalse(hi.connected)
    }

    @Test fun stoppingAutomaticLightsDoesNotCancelASeparateTimer() {
        val hi = Hi.get(app)
        hi.serviceChanged(true)
        hi.startFocus(5, true)
        hi.tick {}
        assertTrue(hi.waitingForFlip)
        hi.pause()
        hi.updateOrientation(true)
        hi.tick {}
        assertFalse(hi.waitingForFlip)
        assertFalse(hi.running)
        assertTrue(hi.hasTimer)
        assertTrue(hi.recent.isEmpty())
        hi.cancelFocus()
        assertFalse(hi.needsService)
    }

    @Test fun automaticColorFollowsAccentAndExplicitColorsSurviveRestart() {
        val hi = Hi.get(app)
        assertTrue(hi.options.followSystem)
        assertEquals(hi.accent, hi.options.color)
        hi.configure(hi.options.copy(color = colors[5], followSystem = false))
        val reloaded = Hi(app)
        reloaded.syncColor()
        assertEquals(colors[5], reloaded.options.color)
        assertFalse(reloaded.options.followSystem)
    }
}
