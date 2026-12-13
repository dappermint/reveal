package io.github.dappermint.reveal

import android.app.Activity
import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import io.github.dappermint.reveal.sdk.Reveal
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class ManagedAccessTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val pm = shadowOf(app.packageManager)
    private val access = ClientAccess(app)
    private val uid = 12345

    private fun signingInfo(key: Byte) = SigningInfo().also {
        shadowOf(it).setSignatures(arrayOf(Signature(byteArrayOf(key))))
    }

    @Before fun signHost() {
        val host = pm.getInternalMutablePackageInfo(app.packageName)
        host.signingInfo = signingInfo(1)
        pm.setPackagesForUid(requireNotNull(host.applicationInfo).uid, app.packageName)
    }

    private fun install(name: String = ClientAccess.COMPANION, key: Byte = 1) {
        pm.installPackage(PackageInfo().apply {
            packageName = name
            applicationInfo = ApplicationInfo().apply {
                packageName = name
                uid = this@ManagedAccessTest.uid
            }
            firstInstallTime = 100
            signingInfo = signingInfo(key)
            requestedPermissions = arrayOf(ClientAccess.CONTROL_LIGHTS)
            requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED)
        })
        pm.setPackagesForUid(uid, name)
    }

    @Test fun approvalTracksAndroidWithoutWritingAnInAppGrant() {
        install()
        val flags = requireNotNull(pm.getInternalMutablePackageInfo(ClientAccess.COMPANION).requestedPermissionsFlags)
        flags[0] = 0
        assertFalse(access.companionGranted())
        assertNull(access.approved(uid))
        flags[0] = PackageInfo.REQUESTED_PERMISSION_GRANTED
        assertTrue(access.companionGranted())
        val client = requireNotNull(access.approved(uid))
        val consent = Robolectric.buildActivity(AccessActivity::class.java, Reveal.accessIntent())
        shadowOf(consent.get()).setCallingPackage(client.name)
        consent.create()
        assertTrue(consent.get().isFinishing)
        assertEquals(Activity.RESULT_OK, shadowOf(consent.get()).resultCode)
        consent.destroy()
        assertTrue(access.allow(client))
        assertFalse(access.grants.contains(client.name))
        flags[0] = 0
        assertNull(access.approved(uid))
    }

    @Test fun wrongSignerCannotUseAndroidGrant() {
        install(key = 2)
        assertFalse(access.companionGranted())
        assertNull(access.approved(uid))
    }

    @Test fun anotherAppSignedByTheSameKeyStillNeedsConsent() {
        install("example.other")
        assertNull(access.approved(uid))
    }

    @Test fun sharedUidIsRejectedEvenForSignedCompanion() {
        install()
        pm.setPackagesForUid(uid, ClientAccess.COMPANION, "example.shared")
        assertFalse(access.companionGranted())
        assertNull(access.approved(uid))
    }
}
