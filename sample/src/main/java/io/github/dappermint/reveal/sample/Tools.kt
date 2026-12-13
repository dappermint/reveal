package io.github.dappermint.reveal.sample

import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import io.github.dappermint.reveal.sdk.Effect
import io.github.dappermint.reveal.sdk.Frame
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Calendar
import kotlin.math.roundToInt

@Composable
internal fun Tools(hi: Hi, go: (Detail) -> Unit) {
    Block("Quick actions") {
        ActionRow(Icons.Rounded.Timer, "Focus timer", timerSummary(hi)) { go(Detail.TIMER) }
        HorizontalDivider()
        val lit = hi.playing?.cue?.title == "Ring light"
        ActionRow(if (lit) Icons.Rounded.Stop else Icons.Rounded.FlashlightOn,
            if (lit) "Turn off ring light" else "Ring light", "White light for 10 seconds") {
            if (lit) hi.stop("manual") else hi.preview(Effect.hold(Frame.fill(0xffffff), 10_000), "Ring light")
        }
        if (lit && hi.status != io.github.dappermint.reveal.sdk.Reveal.Status.READY) Hint(lightState(hi.status).hint)
        HorizontalDivider()
        ActionRow(Icons.Rounded.CameraAlt, "Light controls", "Photo countdown and progress") {
            go(Detail.MANUAL)
        }
    }
    Block("Play with lights") {
        ActionRow(Icons.Rounded.GraphicEq, "Create a pattern", "Tap out a beat for alerts and calls") {
            go(Detail.COMPOSE)
        }
        HorizontalDivider()
        ActionRow(Icons.Rounded.MusicNote, "Music visualiser", "See the beat while music plays") {
            go(Detail.MUSIC)
        }
    }
}

internal fun timerSummary(hi: Hi) = when {
    hi.waitingForFlip -> "Turn the phone face down to start"
    hi.timerPaused -> "Paused · " + clock(hi.remaining)
    hi.hasTimer -> clock(hi.remaining) + " remaining"
    else -> "Watch the ring count down"
}

@Composable
internal fun TimerScreen(hi: Hi, notify: () -> Unit) {
    var minutes by rememberSaveable { mutableIntStateOf(25) }
    var onFlip by rememberSaveable { mutableStateOf(false) }
    val progress = hi.timerPercent
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Ring(hi, Frame.progress(progress.coerceIn(0.0, 100.0), hi.options.color, true))
        Text(clock(if (hi.hasTimer) hi.remaining else minutes * 60_000L),
            style = MaterialTheme.typography.displayMedium)
        if (hi.waitingForFlip) Hint(timerSummary(hi))
        if (hi.timerPaused) Hint("Timer paused")
        if (hi.hasTimer) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!hi.waitingForFlip) Button(onClick = hi::toggleFocusPause) {
                Text(if (hi.timerPaused) "Resume" else "Pause")
            }
            OutlinedButton(onClick = hi::cancelFocus) { Text("Cancel timer") }
        }
    }
    if (!hi.hasTimer) Block("Duration") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 15, 25, 45).forEach { m ->
                FilterChip(m == minutes, { minutes = m }, { Text("$m min") })
            }
        }
        Slider(minutes.toFloat(), { minutes = it.roundToInt() }, valueRange = 1f..60f,
            modifier = Modifier.semantics { contentDescription = "Minutes"; stateDescription = "$minutes minutes" })
        if (hi.hasSensor) Toggle("Start when face down", onFlip) { onFlip = it }
        Button(onClick = {
            hi.startFocus(minutes, onFlip && hi.hasSensor)
            if (hi.hasTimer) notify()
        }, modifier = Modifier.fillMaxWidth()) { Text(if (onFlip && hi.hasSensor) "Wait for flip" else "Start timer") }
    }
    Hint(if (hi.bedtime) "Bedtime is on. The timer will run without lights."
        else "The ring shows time left every 15 seconds and counts down the last eight. The timer works with automatic lights off.")
}

@Composable
internal fun MusicScreen(hi: Hi, toggle: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Ring(hi, Frame.of(*colors.toIntArray()), 210)
        Button(onClick = toggle) { Text(if (hi.music) "Stop visualiser" else "Start visualiser") }
    }
    Block("How it works") {
        Hint("Play music on your phone. The lights follow eight frequency bands while this screen is open.")
        Hint("Android requires audio permission to read the playback mix. Reveal Hi saves no audio.")
        if (hi.bedtime) Hint("Bedtime is on. Music lights are paused.")
    }
}

@Composable
internal fun ManualLights(hi: Hi) {
    var seconds by rememberSaveable { mutableIntStateOf(5) }
    var level by rememberSaveable { mutableFloatStateOf(65f) }
    var reverse by rememberSaveable { mutableStateOf(false) }
    val color = hi.options.color
    val active = hi.playing?.cue?.owner == "manual"
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Ring(hi, Frame.progress(level.toDouble(), color, reverse), 144)
        if (active) Button(onClick = { hi.stop("manual") }) { Text("Stop") }
    }
    Block("Countdown") {
        Hint("A visual cue for photos. You control the shutter.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(3, 5, 10).forEach { s -> FilterChip(s == seconds, { seconds = s }, { Text("$s sec") }) }
        }
        Button(onClick = { hi.preview(Effect.countdown(color, seconds * 125, reverse), "Countdown") }) {
            Text("Start countdown")
        }
    }
    Block("Progress demo") {
        Text("Progress · ${level.roundToInt()}%")
        Slider(level, { level = it }, valueRange = 0f..100f,
            modifier = Modifier.semantics { contentDescription = "Progress" },
            onValueChangeFinished = {
                hi.preview(Effect.hold(Frame.progress(level.toDouble(), color, reverse), 4000), "Progress")
            })
        Toggle("Reverse direction", reverse) { reverse = it }
        OutlinedButton(onClick = {
            val frame = Frame.BLACK.arc(0, 2, colors[4]).progress(2, 6, level.toDouble(), color, reverse)
            hi.preview(Effect.hold(frame, 4000), "Split progress")
        }) { Text("Split progress") }
    }
}

private fun Context.timeLabel(minutes: Int) = DateFormat.getTimeFormat(this).format(Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, minutes / 60)
    set(Calendar.MINUTE, minutes % 60)
}.time)

@Composable
internal fun scheduleSummary(b: Bedtime): String {
    val context = LocalContext.current
    if (b.days == 0) return "Off"
    val days = when (b.days) {
        127 -> "Every day"
        31 -> "Weeknights"
        else -> if (b.days.countOneBits() == 1) "1 day" else "${b.days.countOneBits()} days"
    }
    return "$days · " + context.timeLabel(b.from) + " – " + context.timeLabel(b.to)
}

@Composable
internal fun Schedule(hi: Hi) {
    val b = hi.options.bedtime
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val first = WeekFields.of(locale).firstDayOfWeek
    fun change(next: Bedtime) = hi.configure(hi.options.copy(bedtime = next))
    Block("Pause automatic lights") {
        Text(scheduleSummary(b), style = MaterialTheme.typography.titleLarge)
        Hint("Select the evenings you want the ring to stay dark. Clear all days to turn bedtime off.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(7) { i ->
                val day = first.plus(i.toLong())
                val mask = 1 shl (day.value - 1)
                FilterChip(b.days and mask != 0, { change(b.copy(days = b.days xor mask)) },
                    { Text(day.getDisplayName(TextStyle.SHORT, locale)) },
                    modifier = Modifier.widthIn(min = 60.dp).semantics {
                        contentDescription = day.getDisplayName(TextStyle.FULL, locale)
                    })
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { change(b.copy(days = 127)) }) { Text("Every day") }
            TextButton(onClick = { change(b.copy(days = 31)) }) { Text("Weeknights") }
            TextButton(onClick = { change(b.copy(days = 0)) }) { Text("Clear days") }
        }
    }
    Block("Quiet hours") {
        listOf(b.from, b.to).forEachIndexed { i, value ->
            ActionRow(if (i == 0) Icons.Rounded.Bedtime else Icons.Rounded.WbSunny,
                if (i == 0) "Start" else "End", context.timeLabel(value)) {
                TimePickerDialog(context, { _, hour, minute ->
                    val chosen = hour * 60 + minute
                    change(if (i == 0) b.copy(from = chosen) else b.copy(to = chosen))
                }, value / 60, value % 60, DateFormat.is24HourFormat(context)).show()
            }
        }
        if (b.from == b.to) Hint("Matching times pause lights for 24 hours on each selected day.")
    }
}
