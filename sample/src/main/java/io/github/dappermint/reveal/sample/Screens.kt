package io.github.dappermint.reveal.sample

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import io.github.dappermint.reveal.sdk.Frame
import io.github.dappermint.reveal.sdk.Reveal.Status
import kotlin.math.roundToInt

internal data class LightState(val title: String, val hint: String)

internal fun lightState(status: Status) = when (status) {
    Status.NEEDS_ACCESS -> LightState("Allow light control", "Let Reveal Hi play patterns on your phone.")
    Status.DISABLED -> LightState("Lights are off", "Turn on “Use HiLight” in Reveal.")
    Status.OFFLINE -> LightState("Connect your lights", "Open Setup in Reveal to connect your phone.")
    Status.UNSUPPORTED -> LightState("Preview only", "This phone doesn’t report eight lights.")
    Status.SUPPRESSED -> LightState("Lights paused", "Check Do Not Disturb and when lights can show in Reveal.")
    Status.BUSY -> LightState("Lights in use", "Wait for the other alert to finish, then try again.")
    Status.RATE_LIMITED -> LightState("Please wait", "Try the pattern again in a moment.")
    Status.INCOMPATIBLE, Status.INVALID -> LightState("Update Reveal", "Use matching versions of both apps.")
    Status.DISCONNECTED, Status.UNAVAILABLE -> LightState("Preview only", "Connect Reveal on a supported Pixel to light up its camera ring.")
    else -> LightState("Lights connected", "Turn the phone over to see the pattern.")
}

@Composable
private fun Play(hi: Hi) {
    val active = hi.playing?.cue?.owner == "manual"
    Button(onClick = {
        if (active) hi.stop("manual") else {
            val o = hi.options
            hi.preview(o.alerts.effect(o.color, o.score), o.alerts.title)
        }
    }) {
        Icon(if (active) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (active) "Stop" else "Play pattern")
    }
}

@Composable
private fun Preview(hi: Hi, request: () -> Unit, open: () -> Unit) {
    val state = lightState(hi.status)
    val o = hi.options
    val idle = remember(o.alerts, o.score, o.color, o.brightness) { o.previewFrame() }
    Surface(color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(32.dp), modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.padding(16.dp)) {
            val stacked = maxWidth < 285.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.4f
            val description: @Composable ColumnScope.() -> Unit = {
                Text(state.title, style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() })
                Text(state.hint, style = MaterialTheme.typography.bodyMedium)
                when (hi.status) {
                    Status.NEEDS_ACCESS -> Button(onClick = request) { Text("Allow access") }
                    Status.DISABLED, Status.OFFLINE, Status.SUPPRESSED -> Button(onClick = open) { Text("Open Reveal") }
                    else -> Play(hi)
                }
            }
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Ring(hi, idle, 128)
                    description()
                }
            } else {
                val diameter = (maxWidth.value * .412f).roundToInt().coerceIn(112, 176)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), content = description)
                    Ring(hi, idle, diameter)
                }
            }
        }
    }
}

@Composable
internal fun Dashboard(
    hi: Hi, request: () -> Unit, monitor: () -> Unit, open: () -> Unit,
    permissions: () -> Unit, go: (Detail) -> Unit,
) {
    val o = hi.options
    Preview(hi, request, open)
    Block("") {
        SettingSwitch("Automatic lights", when {
            !hi.running -> "Show alerts and meters until you stop them or restart."
            hi.bedtime -> "Paused for bedtime"
            hi.silenced -> "Face down · quiet alerts requested"
            hi.waitingCount == 1 -> "1 essential reminder"
            hi.waitingCount > 1 -> "${hi.waitingCount} essential reminders"
            hi.status != Status.READY -> "Waiting for the phone lights"
            else -> "On until you stop them or restart"
        }, hi.running) { if (it) monitor() else hi.pause() }
        if (hi.running && !hi.listenerReady && (o.calls || o.notifications || o.progress || o.flip)) {
            HorizontalDivider()
            ActionRow(Icons.Rounded.Notifications, "Set up alerts",
                "Allow notification access for calls, messages and progress.") { permissions() }
        }
        if (hi.hasTimer) {
            HorizontalDivider()
            ActionRow(Icons.Rounded.Timer, "Focus timer", timerSummary(hi)) { go(Detail.TIMER) }
        }
    }
    Block("Light style") {
        var level by remember(o.brightness) { mutableFloatStateOf(o.brightness.toFloat()) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Brightness", Modifier.weight(1f))
            Text("${level.roundToInt()}%", style = MaterialTheme.typography.labelLarge)
        }
        Slider(level, { level = it }, modifier = Modifier.semantics {
            contentDescription = "Brightness"
            stateDescription = "${level.roundToInt()} percent"
        }, valueRange = 5f..100f,
            onValueChangeFinished = { hi.configure(hi.options.copy(brightness = level.roundToInt())) })
        ActionRow(Icons.Rounded.Palette, "Pattern and colour",
            o.alerts.title + when {
                o.alerts == Look.COMPOSED || o.alerts == Look.RAINBOW -> " · Multiple colours"
                o.followSystem -> " · System accent"
                else -> " · Custom colour"
            }) { go(Detail.STYLE) }
    }
    Block("Everyday lights") {
        SettingSwitch("Charging meter", "Show the level on plug-in, at full charge or when turned face down while charging.", o.charging) {
            hi.configure(o.copy(charging = it))
        }
        SettingSwitch("Media volume", "Show the level when it changes.", o.volume) { hi.configure(o.copy(volume = it)) }
        SettingSwitch("Flip to quiet", when {
            !hi.hasSensor -> "Face-down detection is unavailable."
            o.flip && !hi.running -> "Turn on automatic lights to use this."
            o.flip && !hi.listenerReady -> "Allow notification access for quiet alerts."
            else -> "Ask Android to silence alerts while the phone is face down and connected."
        }, o.flip, enabled = hi.hasSensor || o.flip) { hi.configure(o.copy(flip = it)) }
        HorizontalDivider()
        ActionRow(Icons.Rounded.Bedtime, "Bedtime", scheduleSummary(o.bedtime)) { go(Detail.SCHEDULE) }
    }
}

@Composable
internal fun StyleScreen(hi: Hi) {
    val o = hi.options
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Ring(hi, remember(o.alerts, o.score, o.color, o.brightness) { o.previewFrame() })
        Play(hi)
    }
    Block("Notification pattern") {
        Looks(o.alerts) {
            hi.configure(o.copy(alerts = it))
            hi.preview(it.effect(o.color, o.score), it.title)
        }
        if (o.alerts == Look.COMPOSED) Hint("Edit My beat in Tools under Create a pattern.")
    }
    Block("Light colour") {
        hi.accent?.let { accent ->
            SettingSwitch("Match system accent", "Use your Android theme colour for the lights.", o.followSystem) {
                hi.configure(o.copy(followSystem = it, color = if (it) accent else o.color))
            }
        }
        Palette(if (o.followSystem) -1 else o.color) {
            hi.configure(o.copy(color = it, followSystem = false))
        }
        Hint("Rainbow, My beat and custom alerts keep their own colours.")
    }
}

@Composable
internal fun Connection(hi: Hi, request: () -> Unit, open: () -> Unit) {
    val state = lightState(hi.status)
    Block(state.title) {
        Hint(state.hint)
        if (hi.channels > 0) Text("${hi.channels} lights detected")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hi.status == Status.NEEDS_ACCESS) Button(onClick = request) { Text("Allow access") }
            Button(onClick = open) { Text("Open Reveal") }
            OutlinedButton(onClick = hi::connect) { Text("Refresh") }
        }
    }
    Block("How to connect") {
        Text("1. Install Reveal on a Pixel 11 Pro, Pro XL or Pro Fold.")
        Text("2. Open Setup in Reveal and connect Shizuku or another light controller.")
        Text("3. Turn on “Use HiLight” in Live, then return here and allow access if asked.")
        Hint("Use either app to set up each alert. Duplicate rules can interrupt each other.")
    }
    if (hi.connected) {
        TextButton(onClick = hi::disconnect, enabled = !hi.needsService) { Text("Disconnect until next visit") }
        if (hi.needsService) Hint("Stop automatic lights and the timer before disconnecting.")
    }
}
