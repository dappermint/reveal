package io.github.dappermint.reveal

import android.content.Context
import android.content.pm.PackageManager
import android.util.Base64
import io.github.dappermint.reveal.sdk.Reveal
import java.security.MessageDigest

/** A grant is for one installation. New signers, shared UIDs and reinstalls need fresh approval. */
internal data class Identity(val uid: Int, val name: String, val installed: Long, val signer: String) {
    val fingerprint get() = "$uid/$installed/$signer"
}

internal class ClientAccess(private val context: Context) {
    companion object {
        const val COMPANION = Reveal.HOST + ".hi"
        const val CONTROL_LIGHTS = Reveal.HOST + ".permission.CONTROL_LIGHTS"
    }

    val grants = context.getSharedPreferences("reveal_clients", Context.MODE_PRIVATE)
    private val pm = context.packageManager

    fun resolve(name: String): Identity? = try {
        val info = pm.getPackageInfo(name, PackageManager.PackageInfoFlags.of(
            PackageManager.GET_SIGNING_CERTIFICATES.toLong()
        ))
        val uid = info.applicationInfo?.uid
        val signers = info.signingInfo?.apkContentsSigners
        if (uid == null || signers.isNullOrEmpty() || pm.getPackagesForUid(uid)?.singleOrNull() != name) {
            null
        } else {
            val digest = MessageDigest.getInstance("SHA-256")
            val signer = signers.map {
                Base64.encodeToString(digest.digest(it.toByteArray()), Base64.NO_WRAP)
            }.sorted().joinToString(",")
            Identity(uid, name, info.firstInstallTime, signer)
        }
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    // Only this app's signing certificate is stable for the lifetime of this process.
    private val ownSigner by lazy { resolve(context.packageName)?.signer }

    fun hasAndroidGrant(client: Identity): Boolean =
        client.name == COMPANION && client.signer == ownSigner &&
            pm.checkPermission(CONTROL_LIGHTS, client.name) == PackageManager.PERMISSION_GRANTED

    fun companionGranted(): Boolean = resolve(COMPANION)?.let(::hasAndroidGrant) == true

    fun approved(uid: Int): Identity? {
        val name = pm.getPackagesForUid(uid)?.singleOrNull() ?: return null
        val saved = grants.getString(name, null)
        if (saved == null && name != COMPANION) return null
        val client = resolve(name)?.takeIf { it.uid == uid } ?: return null
        return client.takeIf { it.fingerprint == saved || hasAndroidGrant(it) }
    }

    fun allow(client: Identity): Boolean {
        if (resolve(client.name) != client) return false
        // A managed grant must never turn into permanent in-app consent.
        if (!hasAndroidGrant(client)) grants.edit().putString(client.name, client.fingerprint).apply()
        return true
    }

    fun revoke(name: String) = grants.edit().remove(name).apply()
}
