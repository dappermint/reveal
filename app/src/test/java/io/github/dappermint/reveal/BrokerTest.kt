package io.github.dappermint.reveal

import io.github.dappermint.reveal.sdk.*
import io.github.dappermint.reveal.sdk.Reveal.Status
import org.junit.Assert.*
import org.junit.Test

class BrokerTest {
    private val alice = Identity(1, "a", 10, "abc")
    private val bob = Identity(2, "b", 12, "def")
    private val effect = Effect.hold(Frame.fill(0xff), 2000).encode()
    private val events = mutableListOf<Triple<String, Long, Status>>()
    private var active = false
    private var availability = Status.READY
    private val broker = Broker<String>({ availability }, { active = true }, { active = false }) {
        client, id, status -> events.add(Triple(client, id, status))
    }
    private fun send(key: String, identity: Identity?, cmd: Int, id: Long = 1, time: Long = 1000,
                     data: IntArray? = effect) {
        broker.request(key, identity, cmd, id, data, time)
    }

    @Test fun rejectsMissingAccessAndSignerChanges() {
        send("a", null, Reveal.OPEN)
        send("a", alice, Reveal.PLAY)
        assertTrue(events.all { it.third == Status.NEEDS_ACCESS })
        send("a", alice, Reveal.OPEN)
        send("a", alice.copy(signer = "other"), Reveal.PLAY)
        assertFalse(active)
        assertFalse(broker.isOpen("a"))
    }

    @Test fun onlyOwnerCanStopAndRevocationDropsPlayback() {
        send("a", alice, Reveal.OPEN)
        send("b", bob, Reveal.OPEN)
        send("a", alice, Reveal.PLAY)
        send("b", bob, Reveal.PLAY)
        assertEquals(Status.BUSY, events.last().third)
        send("b", bob, Reveal.STOP)
        assertTrue(active)
        broker.revoke("a")
        assertFalse(active)
        assertEquals(Triple("a", 0L, Status.NEEDS_ACCESS), events.last())
        assertTrue(broker.isOpen("b"))
    }

    @Test fun guardsAndRateLimitDoNotReplaceOwner() {
        send("a", alice, Reveal.OPEN)
        availability = Status.SUPPRESSED
        send("a", alice, Reveal.PLAY)
        assertFalse(active)
        availability = Status.READY
        send("a", alice, Reveal.PLAY, data = intArrayOf(1))
        assertEquals(Status.INVALID, events.last().third)
        send("a", alice, Reveal.PLAY)
        send("a", alice, Reveal.PLAY, 2, 1099)
        assertEquals(Status.RATE_LIMITED, events.last().third)
        send("a", alice, Reveal.PLAY, 3, 1100)
        assertEquals(Triple("a", 1L, Status.INTERRUPTED), events[events.lastIndex - 1])
        broker.ended(true)
        assertEquals(Triple("a", 3L, Status.COMPLETE), events.last())
    }

    @Test fun closingOrLosingClientStopsItsLight() {
        send("a", alice, Reveal.OPEN)
        send("a", alice, Reveal.PLAY)
        broker.close("a")
        assertFalse(active)
        assertEquals(Status.INTERRUPTED, events.last().third)
    }
}
