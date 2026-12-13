package io.github.dappermint.reveal.sample

import io.github.dappermint.reveal.sdk.Effect
import io.github.dappermint.reveal.sdk.Frame

internal data class Source(val pkg: String, val channel: String = "", val person: String = "", val label: String = "",
    val channelLabel: String = "", val incoming: Boolean = false,
) {
    fun match(options: Options): Rule? {
        val rules = options.rules.filter { it.pkg == pkg }
        return rules.firstOrNull { person.isNotEmpty() && it.scope == person }
            ?: rules.firstOrNull { channel.isNotEmpty() && it.scope == channel }
            ?: rules.firstOrNull { it.scope.isEmpty() }
    }
}

internal data class Notice(
    val key: String, val source: Source, val stamp: Long, val incoming: Boolean = false,
    val ongoing: Boolean = false, val percent: Int? = null, val audible: Boolean = true,
)

internal data class Cue(val owner: String, val title: String, val priority: Int, val effect: Effect)

/** Notifications are represented only by routing fields and live progress, never message bodies. */
internal class Signals {
    val active = linkedMapOf<String, Notice>()

    fun post(n: Notice, o: Options, replay: Boolean = false): Cue? {
        val previous = active.put(n.key, n)
        val rule = n.source.match(o)
        if (rule?.muted == true || replay) return null
        val rgb = rule?.color ?: o.color
        if (n.incoming) return if (o.calls && previous?.incoming != true) call(n, o) else null
        if (n.percent != null) {
            if (!o.progress || previous?.percent == n.percent || n.percent == 0) return null
            return Cue(n.key, "Live progress", 40, Effect.hold(Frame.progress(n.percent.toDouble(), rgb, false), 3500))
        }
        if (!o.notifications || (o.onlyEssential && rule?.essential != true) || n.ongoing || (!n.audible && rule == null) ||
            previous != null && n.stamp <= previous.stamp) return null
        return Cue(n.key, "Notification", 70, (rule?.look ?: o.alerts).effect(rgb, o.score))
    }

    private fun call(n: Notice, o: Options): Cue {
        val rule = n.source.match(o)
        return Cue(n.key, "Incoming call", 90, (rule?.look ?: o.ringing).effect(rule?.color ?: o.callColor ?: o.color, o.score))
    }

    fun ringing(o: Options): Cue? = if (!o.calls) null else active.values.lastOrNull {
        it.incoming && it.source.match(o)?.muted != true
    }?.let { call(it, o) }

    fun essential(o: Options): List<Rule> = if (!o.notifications) emptyList() else active.values
        .filterNot { it.incoming || it.ongoing || it.percent != null }
        .mapNotNull { it.source.match(o) }
        .filter { it.essential && !it.muted }.distinct().takeLast(Frame.CHANNELS)

    /** Share the eight LEDs between pending sources. Recheck them on every reminder. */
    fun reminder(o: Options): Cue? {
        val rules = essential(o)
        if (rules.isEmpty()) return null
        var frame = Frame.BLACK
        for ((i, rule) in rules.withIndex()) {
            val start = i * Frame.CHANNELS / rules.size
            val end = (i + 1) * Frame.CHANNELS / rules.size
            frame = frame.arc(start, end - start, rule.color)
        }
        return Cue("essential", "Essential", 30, Effect.breathe(frame, 1800, 0, 1))
    }
}

/** Focus is measured in elapsed time. A late tick skips missed pulses instead of replaying them. */
internal class Focus {
    var total = 0L
        private set
    var deadline = 0L
        private set
    var waiting = false
        private set
    private var pausedLeft = 0L
    val paused get() = pausedLeft > 0
    private var next = 0L
    val running get() = total > 0

    fun start(now: Long, ms: Long, onFlip: Boolean) {
        require(ms in 1000..86_400_000)
        pausedLeft = 0
        waiting = onFlip
        total = ms
        deadline = if (waiting) 0L else now + ms
        next = now
    }
    fun left(now: Long): Long = when {
        waiting -> total
        paused -> pausedLeft
        else -> (deadline - now).coerceAtLeast(0)
    }

    fun togglePause(now: Long) {
        if (!running || waiting) return
        if (paused) {
            deadline = now + pausedLeft
            pausedLeft = 0
            next = now
        } else pausedLeft = left(now)
    }

    fun cancel() { waiting = false; total = 0; deadline = 0; pausedLeft = 0 }

    fun tick(now: Long, down: Boolean, rgb: Int): Cue? {
        if (!running || paused || waiting && !down) return null
        if (waiting) { waiting = false; deadline = now + total }
        val left = deadline - now
        if (left <= 0) {
            cancel()
            return Cue("finished", "Time’s up", 80, Effect.blink(Frame.fill(rgb), 420, 380, 5))
        }
        if (now < next) return null
        if (left <= 8000) {
            next = deadline
            val step = (left / 8).toInt().coerceAtLeast(Effect.MIN_STEP_MS)
            return Cue("timer", "Final seconds", 55, Effect.countdown(rgb, step, true))
        }
        next = minOf(now + 15_000, deadline - 8000)
        val gauge = Frame.progress(left * 100.0 / total, rgb, true)
        return Cue("timer", "Focus timer", 25, Effect.hold(gauge, 2500))
    }
}
