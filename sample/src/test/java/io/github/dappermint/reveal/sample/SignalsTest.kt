package io.github.dappermint.reveal.sample

import io.github.dappermint.reveal.sdk.Frame
import org.junit.Assert.*
import org.junit.Test

class SignalsTest {
    private val source = Source("chat", "channel:general", "chat:13", "Sam")
    private val app = Rule("chat", color = 0xff0000, essential = true)
    private val group = app.copy(scope = source.channel, muted = true)
    private val sam = app.copy(scope = source.person, label = "Sam", look = Look.SPLIT, color = 0x00ff00)
    private val options = Options(rules = listOf(app, group, sam))

    @Test fun scopePrecedenceAndDuplicateUpdates() {
        val inbox = Signals()
        val msg = Notice("msg", source, 100)
        assertEquals(sam, source.match(options))
        assertEquals(group, source.copy(person = "").match(options))
        assertNull(inbox.post(msg.copy(source = source.copy(person = "")), options))
        assertNotNull(inbox.post(msg.copy(stamp = 101), options))
        assertNull(inbox.post(msg.copy(stamp = 101), options))
        assertNotNull(inbox.post(msg.copy(stamp = 102), options))
        assertTrue(inbox.essential(options.copy(notifications = false)).isEmpty())
    }

    @Test fun restorePinsWithoutReplayingAndClearOnlyTheRelevantSegment() {
        val inbox = Signals()
        assertNull(inbox.post(Notice("a", source, 1), options, replay = true))
        inbox.post(Notice("b", Source("chat"), 2), options)
        inbox.post(Notice("c", Source("chat"), 3), options)
        assertEquals(2, inbox.essential(options).size)
        val expected = Frame.BLACK.arc(0, 4, sam.color).arc(4, 4, app.color)
        assertEquals(expected, inbox.reminder(options)!!.effect.sample(900))
        inbox.active.remove("a")
        assertEquals(Frame.fill(app.color), inbox.reminder(options)!!.effect.sample(900))
        inbox.active.clear()
        assertNull(inbox.reminder(options))
    }

    @Test fun ringingAndProgressNeverBecomeReminders() {
        val inbox = Signals()
        val call = Notice("call", source, 0, incoming = true)
        assertEquals(90, inbox.post(call, options)?.priority)
        assertNotNull(inbox.ringing(options))
        assertNull(inbox.ringing(options.copy(calls = false)))
        val download = Notice("progress", Source("chat"), 2, ongoing = true, percent = 50)
        assertEquals(Frame.BLACK.arc(0, 4, app.color), inbox.post(download, options)!!.effect.sample(0))
        assertNull(inbox.post(download, options))
        assertNull(inbox.reminder(options))
        inbox.active.remove("call")
        assertNull(inbox.ringing(options))
    }

    @Test fun timerStartsOnFlipAndCompletesOnceAfterSleep() {
        val timer = Focus()
        timer.start(0, 60_000, onFlip = true)
        assertNull(timer.tick(85_000, false, 0xff))
        assertTrue(timer.waiting)
        assertEquals("timer", timer.tick(90_000, true, 0xff)?.owner)
        assertEquals(150_000, timer.deadline)
        assertNull(timer.tick(91_000, false, 0xff))
        assertEquals(8_000, timer.tick(142_000, false, 0xff)?.effect?.durationMs())
        assertEquals("finished", timer.tick(200_000, false, 0xff)?.owner)
        assertNull(timer.tick(201_000, false, 0xff))
    }

    @Test fun pausedTimerFreezesAcrossSleepAndFinishesOnce() {
        val timer = Focus()
        timer.start(1_000, 10_000, false)
        timer.togglePause(5_000)
        assertTrue(timer.paused)
        assertEquals(6_000, timer.left(100_000))
        assertNull(timer.tick(100_000, false, 1))
        timer.togglePause(100_000)
        assertEquals(6_000, timer.tick(100_000, false, 1)?.effect?.durationMs())
        assertEquals("finished", timer.tick(106_000, false, 1)?.owner)
        assertNull(timer.tick(107_000, false, 1))
    }

    @Test fun essentialOnlyKeepsCallAndProgressPreferencesIndependent() {
        val selected = options.copy(onlyEssential = true, ringing = Look.STEADY, callColor = colors[6])
        val signals = Signals()
        val ordinary = Notice("a", Source("news"), 1)
        assertNull(signals.post(ordinary, selected))
        assertEquals(70, signals.post(ordinary.copy(source = source, stamp = 2), selected)?.priority)
        val call = signals.post(Notice("b", Source("dialer"), 2, incoming = true), selected)
        assertEquals(Frame.fill(colors[6]), call!!.effect.sample(0))
        assertEquals(40, signals.post(Notice("c", Source("ride"), 3, percent = 40), selected)?.priority)
        assertEquals(selected, Options.load(selected.encode()))
    }

    @Test fun olderSavedColorsKeepTheirMeaningWhenNewFieldsAreMissing() {
        val existing = options.copy(color = colors[5], brightness = 43)
        val json = org.json.JSONObject(existing.encode())
        listOf("onlyEssential", "callColor", "followSystem").forEach { json.remove(it) }
        assertEquals(existing, Options.load(json.toString()))
        val singleColor = existing.copy(alerts = Look.STEADY)
        assertEquals(Frame.fill(colors[5]).dim(.43), singleColor.previewFrame())
        assertEquals(Frame.BLACK, existing.copy(alerts = Look.COMPOSED, score =
            Score(steps = List(8) { Frame.BLACK })).previewFrame())
    }

    @Test fun sundayNightExtendsIntoMonday() {
        val quiet = Bedtime(1 shl 6)
        assertTrue(quiet.includes(6, 23 * 60))
        assertTrue(quiet.includes(0, 6 * 60))
        assertFalse(quiet.includes(0, 7 * 60))
        assertFalse(quiet.includes(0, 23 * 60))
        assertFalse(Bedtime().includes(6, 23 * 60))
    }

    @Test fun composerAndRulesSurviveRoundTrip() {
        val painted = Score().paint(2, 4, 0x1244ff).copy(smooth = true)
        val custom = options.copy(score = painted, brightness = 25, alerts = Look.COMPOSED, bedtime = Bedtime(64))
        assertEquals(custom, Options.load(custom.encode()))
        assertEquals(0x1244ff, custom.score.effect().sample(400).color(4))
        assertEquals(0, painted.paint(2, 4, 0x1244ff).steps[2].color(4))
        assertEquals(Options(), Options.load("{bad"))
        Look.entries.forEach { assertTrue(it.effect(0xffff00, painted).durationMs() in 1..60_000) }
    }

    @Test fun beatFilesRoundTripAndRejectOversizedOrInvalidPayloads() {
        val score = Score(ms = 300, smooth = true)
        val bytes = score.export()
        assertEquals(score, Score.importBeat(bytes.inputStream()))
        assertFalse(String(bytes).contains("rules"))
        for (bad in listOf(ByteArray(4097), ("[".repeat(4000)).toByteArray(),
            String(bytes).replace("reveal-hi/1", "other").toByteArray(),
            String(bytes).replace("300", "9999").toByteArray())) {
            assertTrue(runCatching { Score.importBeat(bad.inputStream()) }.isFailure)
        }
    }

    @Test fun silentMixStaysDarkAndSingleFrequencyLightsOneBand() {
        val samples = ByteArray(1024)
        assertEquals(Frame.BLACK, spectrum(samples))
        samples[16] = 64
        assertEquals(Frame.BLACK.with(3, colors[3]), spectrum(samples))
    }
}
