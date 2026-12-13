package io.github.dappermint.reveal.sample

import android.os.Looper
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class LaunchTest {
    @Test fun opensInPreviewWithoutPermissionsAndClosesSessionWithActivity() {
        val screen = Robolectric.buildActivity(MainActivity::class.java).setup()
        val hi = Hi.get(screen.get())
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(hi.running)
        assertTrue(hi.connected)
        hi.preview(Look.ORBIT.effect(colors[0], Score()))
        assertNotNull(hi.playing)
        hi.stop()
        assertNull(hi.playing)
        screen.pause().stop().destroy()
        assertFalse(hi.connected)
    }
}
