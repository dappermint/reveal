package io.github.dappermint.reveal

import android.app.Service
import android.content.Intent
import android.content.SharedPreferences
import android.os.*
import com.hilight.studio.Store
import io.github.dappermint.reveal.sdk.*
import io.github.dappermint.reveal.sdk.Reveal.Status
import java.util.concurrent.atomic.AtomicInteger

class RevealService : Service() {
    private data class Client(val uid: Int, val token: IBinder)

    private val main = Handler(Looper.getMainLooper())
    private val queued = AtomicInteger()
    private val access by lazy { ClientAccess(this) }
    private val store by lazy { Store.get(this) }
    private val watchers = mutableMapOf<Client, IBinder.DeathRecipient>()
    private var destroyed = false
    private val broker: Broker<Client> = Broker(
        available = { store.sdkStatus() },
        start = { store.playSdk(it, ::onPlaybackEnded) },
        stop = { store.stopSdk() },
        event = { client, id, status ->
            val channels = if (status == Status.NEEDS_ACCESS || !watchers.containsKey(client)) 0
                else store.status.value.ledCount
            respond(client, id, status, channels)
        },
    )

    private fun onPlaybackEnded(completed: Boolean) = broker.ended(completed)

    private fun respond(client: Client, id: Long, status: Status, channels: Int = 0) {
        try {
            IRevealListener.Stub.asInterface(client.token).onEvent(id, status.code, channels)
        } catch (_: RemoteException) {
            main.post { drop(client) }
        }
    }

    private val endpoint = object : IRevealService.Stub() {
        override fun request(version: Int, command: Int, id: Long, sequence: IntArray?, listener: IRevealListener?) {
            // Capture before dispatch. Package visibility and grant checks run under the host UID.
            val client = Client(Binder.getCallingUid(), listener?.asBinder() ?: return)
            if (version != Reveal.VERSION) return respond(client, id, Status.INCOMPATIBLE)
            if ((sequence?.size ?: 0) > Effect.MAX_WORDS) return respond(client, id, Status.INVALID)
            if (queued.incrementAndGet() > 32) {
                queued.decrementAndGet()
                return respond(client, id, Status.RATE_LIMITED)
            }
            main.post {
                queued.decrementAndGet()
                if (!destroyed) handle(client, command, id, sequence)
            }
        }
    }

    private fun handle(client: Client, command: Int, id: Long, sequence: IntArray?) {
        if (command == Reveal.CLOSE) return drop(client)
        val identity = access.approved(client.uid)
        if (identity != null && command == Reveal.OPEN && !watchers.containsKey(client)) {
            val death = IBinder.DeathRecipient { main.post { drop(client) } }
            try {
                client.token.linkToDeath(death, 0)
            } catch (_: RemoteException) {
                return
            }
            watchers[client] = death
        }
        broker.request(client, identity, command, id, sequence, SystemClock.elapsedRealtime())
        if (!broker.isOpen(client)) unwatch(client)
    }

    private fun unwatch(client: Client) {
        watchers.remove(client)?.let { client.token.unlinkToDeath(it, 0) }
    }

    private fun drop(client: Client) {
        broker.close(client)
        unwatch(client)
    }

    private val changes = SharedPreferences.OnSharedPreferenceChangeListener { _, name ->
        broker.revoke(name)
        watchers.keys.toList().filterNot(broker::isOpen).forEach(::unwatch)
    }

    override fun onCreate() {
        super.onCreate()
        access.grants.registerOnSharedPreferenceChangeListener(changes)
    }

    override fun onBind(intent: Intent): IBinder = endpoint

    override fun onDestroy() {
        destroyed = true
        access.grants.unregisterOnSharedPreferenceChangeListener(changes)
        watchers.keys.toList().forEach(::drop)
        super.onDestroy()
    }
}
