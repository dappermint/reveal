package io.github.dappermint.reveal

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import android.os.Looper
import io.github.dappermint.reveal.sdk.Frame
import io.github.dappermint.reveal.sdk.Reveal
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBinder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class ServiceTest {
    @Test fun clientChecksHostGrantAndMasterSwitchAndReceivesRevocation() {
        val app = RuntimeEnvironment.getApplication() as Application
        val pm = shadowOf(app.packageManager)
        val name = "example.ring"
        val uid = 12345
        val pkg = PackageInfo().apply {
            packageName = name
            applicationInfo = ApplicationInfo().apply { packageName = name; this.uid = uid }
            firstInstallTime = 100
            signingInfo = SigningInfo().also {
                shadowOf(it).setSignatures(arrayOf(Signature(byteArrayOf(1, 2, 3))))
            }
        }
        shadowOf(app).grantPermissions(android.Manifest.permission.HIDE_OVERLAY_WINDOWS)
        pm.installPackage(pkg)
        pm.setPackagesForUid(uid, name)
        ShadowBinder.setCallingUid(uid)
        val controller = Robolectric.buildService(RevealService::class.java).create()
        val service = controller.get()
        shadowOf(app).setComponentNameAndServiceForBindService(
            ComponentName(app, RevealService::class.java), service.onBind(Intent()))
        val events = mutableListOf<Reveal.Status>()
        val client = Reveal.connect(app) { _, status, _ -> events.add(status) }
        val main = shadowOf(Looper.getMainLooper())
        main.idle()
        assertEquals(Reveal.Status.NEEDS_ACCESS, events.last())
        val access = ClientAccess(app)
        val installed = requireNotNull(access.resolve(name))
        val consent = Robolectric.buildActivity(AccessActivity::class.java, Reveal.accessIntent())
        shadowOf(consent.get()).setCallingPackage(name)
        consent.setup()
        assertFalse(consent.get().isFinishing)
        assertNull(access.approved(uid))
        consent.pause().stop().destroy()
        assertTrue(access.allow(installed))
        client.refresh()
        main.idle()
        assertEquals(Reveal.Status.DISABLED, events.last())
        client.show(Frame.fill(0xaaaa00), 200)
        main.idle()
        assertEquals(Reveal.Status.DISABLED, events.last())
        client.stop()
        main.idle()
        assertEquals(Reveal.Status.STOPPED, events.last())
        access.revoke(name)
        main.idle()
        assertEquals(Reveal.Status.NEEDS_ACCESS, events.last())
        pm.setPackagesForUid(uid, name, "shared.uid")
        assertFalse(access.allow(installed))
        client.close()
        main.idle()
        controller.destroy()
    }

    @Test fun startingConsentWithoutCallerCannotGrantAccess() {
        val controller = Robolectric.buildActivity(AccessActivity::class.java, Reveal.accessIntent()).create()
        assertTrue(controller.get().isFinishing)
        controller.destroy()
    }
}
