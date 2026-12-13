package io.github.dappermint.reveal.sample

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.core.content.edit
import io.github.dappermint.reveal.sdk.Effect
import io.github.dappermint.reveal.sdk.Frame
import io.github.dappermint.reveal.sdk.Reveal
import io.github.dappermint.reveal.sdk.Reveal.Status
import java.time.LocalDateTime

internal data class Playing(val cue: Cue, val start: Long, val id: Long) {
    val end get() = start + cue.effect.durationMs()
}

class HiApplication : Application() {
    internal val controller by lazy { Hi(this) }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        controller.syncColor()
    }
}

/** One SDK session, shared by the activity and the user-started monitoring service. */
internal class Hi(private val app: Application) {
    private val main = Handler(Looper.getMainLooper())
    private val prefs = app.getSharedPreferences("hi", Context.MODE_PRIVATE)
    private var client by mutableStateOf<Reveal?>(null)
    private var visible = false
    private var nextSend = 0L
    private var nextReminder = 0L
    private var nextConnect = 0L
    private val signals = Signals()
    private val focus = Focus()
    private var pending: Cue? = null
    private val submitPending = Runnable { pending?.let { pending = null; offer(it) } }
    private val expire = Runnable { playing = null }
    var listener: Alerts? = null
    // The same bright accent tone works on the LEDs in both light and dark mode.
    private fun systemColor(): Int? = if (Build.VERSION.SDK_INT >= 31)
        app.getColor(android.R.color.system_accent1_200) and 0xffffff else null
    var accent by mutableStateOf(systemColor())
        private set
    var options by mutableStateOf(prefs.getString("options", null)?.let(Options::load) ?:
        Options(color = accent ?: colors.first(), followSystem = accent != null))
        private set
    var running by mutableStateOf(false)
        private set
    var down by mutableStateOf(false)
        private set
    var silenced by mutableStateOf(false)
        private set
    var listenerReady by mutableStateOf(false)
        private set
    var status by mutableStateOf(Status.DISCONNECTED)
        private set
    var channels by mutableIntStateOf(0)
        private set
    var playing by mutableStateOf<Playing?>(null)
        private set
    var recent by mutableStateOf(emptyList<Source>())
        private set
    var waitingCount by mutableIntStateOf(0)
        private set
    var remaining by mutableLongStateOf(0)
        private set
    var waitingForFlip by mutableStateOf(false)
        private set
    var timerPaused by mutableStateOf(false)
        private set
    val hasTimer get() = remaining > 0
    val timerDeadline get() = focus.deadline
    val timerPercent get() = if (focus.running) remaining * 100.0 / focus.total else 100.0
    val needsService get() = running || hasTimer || playing?.cue?.owner == "finished" || pending?.owner == "finished"
    var bedtime by mutableStateOf(false)
        private set
    var battery by mutableIntStateOf(-1)
    var hasSensor by mutableStateOf(true)
    var music by mutableStateOf(false)
    var message by mutableStateOf("")
    val connected get() = client != null

    init { syncColor() }

    fun syncColor() {
        val current = systemColor()
        accent = current
        if (options.followSystem && current != null && options.color != current)
            configure(options.copy(color = current))
    }

    fun configure(next: Options) {
        options = next
        prefs.edit { putString("options", next.encode()) }
        waitingCount = signals.essential(options).size
        if (running && playing?.cue?.priority != 100 && playing?.cue?.owner !in timerOwners) stop()
        checkConditions()
    }

    fun visible(show: Boolean) {
        visible = show
        if (show) {
            syncColor()
            checkConditions()
            connect()
        } else if (!needsService) disconnect()
    }

    fun connect() {
        val existing = client
        if (existing != null) { existing.refresh(); return }
        client = Reveal.connect(app) { id, result, count ->
            if (id == 0L || count > 0) channels = count
            when (result) {
                Status.ACCEPTED -> status = Status.READY
                Status.COMPLETE, Status.STOPPED -> Unit
                Status.INTERRUPTED -> if (playing?.id == id) {
                    playing = null
                    main.removeCallbacks(expire)
                }
                else -> status = result
            }
            updateSilence()
        }
    }

    fun disconnect() {
        stop()
        client?.close()
        client = null
        channels = 0
        status = Status.DISCONNECTED
        updateSilence()
    }

    private fun startService(action: String): Boolean = try {
        app.startForegroundService(Intent(app, HiService::class.java).setAction(action))
        true
    } catch (_: IllegalStateException) {
        message = "Keep Reveal Hi open and try again."
        false
    }

    fun start() {
        if (!running) startService(HiService.MONITOR)
    }

    fun pause() {
        serviceChanged(false)
        if (!needsService) app.stopService(Intent(app, HiService::class.java))
    }

    fun serviceChanged(enabled: Boolean) {
        running = enabled
        if (enabled) {
            connect()
            listener?.loadCurrent()
            checkConditions()
        } else {
            if (!waitingForFlip) down = false
            updateSilence()
            clearNotices()
            if (playing?.cue?.owner !in timerOwners && pending?.owner !in timerOwners) stop()
            if (!visible && !needsService) disconnect()
        }
    }

    fun updateOrientation(value: Boolean) {
        if (value == down) return
        down = value
        if (down) nextReminder = 0
        updateSilence()
        if (silenced && running) {
            offer(Cue("flip", "Flip to quiet", 35, Effect.breathe(Frame.fill(options.color), 550, 0, 1)))
        } else if (!down) stop("flip")
    }

    fun listenerChanged(service: Alerts?) {
        if (listener != service) listener?.quiet(false)
        listener = service
        listenerReady = service != null
        silenced = false
        clearNotices()
        if (running) service?.loadCurrent()
        updateSilence()
    }

    private fun updateSilence() {
        // Only ask Android for quiet effects while a working light route is available.
        val should = running && options.flip && down && !bedtime && listenerReady && status == Status.READY
        if (silenced != should) silenced = listener?.quiet(should) == true && should
    }

    private fun clearNotices() {
        signals.active.keys.toList().forEach { stop(it) }
        signals.active.clear()
        waitingCount = 0
        recent = emptyList()
        stop("essential")
    }

    fun posted(n: Notice, replay: Boolean) {
        if (!running) return
        val prior = signals.active[n.key]
        if (prior?.incoming == true && !n.incoming ||
            prior?.percent != null && (n.percent == null || n.percent == 0)) stop(n.key)
        if (!n.ongoing || n.incoming) recent = (listOf(n.source) + recent).distinct().take(32)
        val cue = signals.post(n, options, replay)
        waitingCount = signals.essential(options).size
        if (!replay && cue != null) {
            if (cue.priority == 70 && n.source.match(options)?.essential == true)
                nextReminder = now() + 15_000
            offer(cue)
        }
    }

    fun removed(key: String) {
        val before = signals.essential(options)
        if (signals.active.remove(key) == null) return
        stop(key)
        val after = signals.essential(options)
        waitingCount = after.size
        if (before != after) stop("essential")
    }

    fun preview(effect: Effect, title: String = "Preview") = offer(Cue("manual", title, 100, effect))

    fun gauge(owner: String, title: String, percent: Int, priority: Int = 45) {
        val rgb = if (owner == "charge" && percent >= 100) 0x64ff8a else options.color
        offer(Cue(owner, title, priority, Effect.hold(Frame.progress(percent.toDouble(), rgb, false), 2400)))
    }

    fun offer(cue: Cue) {
        val time = now()
        if (cue.priority != 100 && (bedtime || !running && cue.owner != "music" && cue.owner !in timerOwners)) return
        val active = playing
        if (active != null && time < active.end && active.cue.priority > cue.priority) return
        if (time < nextSend) {
            if ((pending?.priority ?: -1) <= cue.priority) {
                pending = cue
                main.removeCallbacks(submitPending)
                main.postDelayed(submitPending, nextSend - time)
            }
            return
        }
        pending = null
        main.removeCallbacks(submitPending)
        val effect = cue.effect.dim(options.brightness / 100.0)
        val id = client?.let {
            if (cue.owner == "charge" || cue.owner == "volume") {
                it.show(effect.sample(0), effect.durationMs())
            } else it.play(effect)
        } ?: -1
        playing = Playing(cue.copy(effect = effect), time, id)
        nextSend = time + 130
        main.removeCallbacks(expire)
        main.postDelayed(expire, effect.durationMs().toLong())
    }

    fun stop(owner: String? = null) {
        if (owner == null || pending?.owner == owner) {
            main.removeCallbacks(submitPending)
            pending = null
        }
        if (owner != null && playing?.cue?.owner != owner) return
        main.removeCallbacks(expire)
        playing = null
        client?.stop()
    }

    fun startFocus(minutes: Int, onFlip: Boolean) {
        stop("timer")
        if (!running && !hasTimer && !startService(HiService.TIMER)) return
        stop("finished")
        timerPaused = false
        focus.start(now(), minutes * 60_000L, onFlip)
        waitingForFlip = onFlip
        remaining = focus.total
    }

    fun toggleFocusPause() {
        focus.togglePause(now())
        timerPaused = focus.paused
        remaining = focus.left(now())
        if (timerPaused) stop("timer")
    }

    fun cancelFocus() {
        focus.cancel()
        timerPaused = false
        remaining = 0
        waitingForFlip = false
        stop("timer")
        stop("finished")
    }

    private fun checkConditions() {
        val date = LocalDateTime.now()
        val quiet = options.bedtime.includes(date.dayOfWeek.value - 1, date.hour * 60 + date.minute)
        if (quiet && !bedtime) stop()
        bedtime = quiet
        updateSilence()
    }

    fun tick(onFinish: () -> Unit) {
        if (!needsService) return
        val time = now()
        checkConditions()
        if (time >= nextConnect) {
            // Refresh when the user changes host settings or brings a renderer back online.
            client?.refresh()
            nextConnect = time + if (down && options.flip) 3500 else 15_000
        }
        if (focus.running) {
            val cue = focus.tick(time, down, options.color)
            waitingForFlip = focus.waiting
            remaining = focus.left(time)
            if (cue != null) offer(cue)
            if (!focus.running) onFinish()
        }
        if (bedtime || !running) return
        val call = signals.ringing(options)
        if (call != null && playing?.cue?.owner != call.owner) offer(call)
        if (time >= nextReminder && waitingCount > 0 && playing == null) {
            signals.reminder(options)?.let(::offer)
            nextReminder = time + 15_000
        }
    }

    companion object {
        private val timerOwners = setOf("timer", "finished")
        fun get(context: Context) = (context.applicationContext as HiApplication).controller
        fun now() = SystemClock.elapsedRealtime()
    }
}
