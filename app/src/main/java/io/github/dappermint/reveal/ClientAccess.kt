package io.github.dappermint.reveal

import android.content.Context
import android.content.pm.PackageManager
import android.util.Base64
import java.security.MessageDigest

/** A grant is for one installation. New signers, shared UIDs and reinstalls need fresh approval. */
internal data class Identity(val uid: Int, val name: String, val installed: Long, val signer: String) {
    val fingerprint get() = "$uid/$installed/$signer"
}

internal class ClientAccess(private val context: Context) {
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

    fun approved(uid: Int): Identity? {
        val name = pm.getPackagesForUid(uid)?.singleOrNull() ?: return null
        val saved = grants.getString(name, null) ?: return null
        return resolve(name)?.takeIf { it.uid == uid && it.fingerprint == saved }
    }

    fun allow(client: Identity): Boolean {
        if (resolve(client.name) != client) return false
        grants.edit().putString(client.name, client.fingerprint).apply()
        return true
    }

    fun revoke(name: String) = grants.edit().remove(name).apply()
}
