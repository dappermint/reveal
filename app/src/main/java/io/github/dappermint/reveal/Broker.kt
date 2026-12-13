package io.github.dappermint.reveal

import io.github.dappermint.reveal.sdk.Effect
import io.github.dappermint.reveal.sdk.Reveal
import io.github.dappermint.reveal.sdk.Reveal.Status

/** Serialized on the host main thread. The session key includes both UID and callback binder. */
internal class Broker<K>(
    private val available: () -> Status,
    private val start: (Effect) -> Unit,
    private val stop: () -> Unit,
    private val event: (K, Long, Status) -> Unit,
) {
    private val sessions = mutableMapOf<K, Identity>()
    private var owner: K? = null
    private var playingId = 0L
    private var nextPlayMs = 0L

    fun isOpen(key: K) = key in sessions

    fun request(key: K, identity: Identity?, command: Int, id: Long, data: IntArray?, now: Long) {
        if (identity == null || (isOpen(key) && sessions[key] != identity)) {
            close(key)
            event(key, id, Status.NEEDS_ACCESS)
            return
        }
        if (command == Reveal.OPEN) {
            if (!isOpen(key) && sessions.values.count { it.uid == identity.uid } >= 4) {
                event(key, id, Status.BUSY)
                return
            }
            sessions[key] = identity
            event(key, id, if (owner != null && key != owner) Status.BUSY else available())
            return
        }
        if (!isOpen(key)) {
            event(key, id, Status.NEEDS_ACCESS)
            return
        }
        when (command) {
            Reveal.CLOSE -> close(key)
            Reveal.STOP -> {
                if (key == owner) cancel()
                event(key, id, Status.STOPPED)
            }
            Reveal.PLAY -> {
                val effect = try {
                    Effect.decode(data)
                } catch (_: IllegalArgumentException) {
                    event(key, id, Status.INVALID)
                    return
                }
                val state = when {
                    id <= 0 -> Status.INVALID
                    owner != null && key != owner -> Status.BUSY
                    now < nextPlayMs -> Status.RATE_LIMITED
                    else -> available()
                }
                if (state != Status.READY) {
                    event(key, id, state)
                    return
                }
                // Transports poll as slowly as 100 ms. Animation frames run inside the helper.
                nextPlayMs = now + 100
                ended(false)
                owner = key
                playingId = id
                start(effect)
                event(key, id, Status.ACCEPTED)
            }
            else -> event(key, id, Status.INVALID)
        }
    }

    fun ended(completed: Boolean) {
        val key = owner ?: return
        owner = null
        event(key, playingId, if (completed) Status.COMPLETE else Status.INTERRUPTED)
    }

    private fun cancel() {
        ended(false)
        stop()
    }

    fun close(key: K) {
        sessions.remove(key)
        if (owner == key) cancel()
    }

    fun revoke(name: String?) {
        sessions.filterValues { name == null || it.name == name }.keys.forEach {
            close(it)
            event(it, 0, Status.NEEDS_ACCESS)
        }
    }
}
