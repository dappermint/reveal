package io.github.dappermint.reveal.sample

import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dappermint.reveal.sdk.Effect
import io.github.dappermint.reveal.sdk.Frame
import io.github.dappermint.reveal.sdk.Reveal.Status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun Status.hint(): String = when (this) {
    Status.NEEDS_ACCESS -> "Allow Reveal Hi to play light patterns in Reveal."
    Status.DISABLED -> "Turn on the Live switch in Reveal to use the LEDs."
    Status.OFFLINE -> "Connect a renderer in Reveal under Setup."
    Status.UNSUPPORTED -> "This renderer does not report an eight-light ring."
    Status.SUPPRESSED -> "Reveal has paused the lights. Check its quiet hours, device conditions and Do Not Disturb."
    Status.BUSY -> "The ring is busy. A higher priority alert or another app has control."
    Status.RATE_LIMITED -> "The last update was too fast. Try again."
    Status.INCOMPATIBLE, Status.INVALID -> "Update both apps to a matching version of the SDK."
    Status.DISCONNECTED, Status.UNAVAILABLE -> "Try the preview here, or install and connect Reveal for physical lights."
    else -> "Ready to send patterns to the ring."
}

@Composable
internal fun Dashboard(hi: Hi, request: () -> Unit, monitor: () -> Unit, open: () -> Unit) {
    val o = hi.options
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Ring(hi, Frame.BLACK.arc(0, 2, o.color).with(7, Frame.fill(o.color).dim(.28).color(0)), 204)
        Text(hi.playing?.cue?.title ?: if (hi.running) "Listening" else "Ready to preview",
            fontSize = 19.sp, fontWeight = FontWeight.Medium)
        Hint(when {
            hi.bedtime -> "Automatic lights are paused"
            hi.silenced -> "Face down · quiet effects requested"
            hi.running -> hi.waitingCount.toString() + " essential sources pending"
            else -> "Monitoring is off"
        })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { hi.preview(o.alerts.effect(o.color, o.score), o.alerts.title) }) { Text("Play pattern") }
            OutlinedButton(onClick = { hi.stop() }) { Text("Stop") }
        }
    }
    if (hi.status != Status.READY) Block("Connect to Reveal") {
        Hint(hi.status.hint())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hi.status == Status.NEEDS_ACCESS) Button(onClick = request) { Text("Allow access") }
            else Button(onClick = open) { Text("Open Reveal") }
            OutlinedButton(onClick = hi::connect) { Text("Refresh") }
        }
    }
    Block("Daily lights") {
        Toggle("Background monitoring", hi.running) { if (it) monitor() else hi.pause() }
        Hint("Runs until you stop it or restart. Turn on notification access under Alerts for calls, messages and progress.")
        Toggle("Charging meter", o.charging) { hi.configure(o.copy(charging = it)) }
        Toggle("Media volume", o.volume) { hi.configure(o.copy(volume = it)) }
        Toggle("Flip to quiet", o.flip) { hi.configure(o.copy(flip = it)) }
        Hint(when {
            !hi.hasSensor -> "No suitable orientation sensor is available."
            o.flip && !hi.listenerReady -> "Allow notification access under Alerts to use quiet mode."
            else -> "While face down and connected, ask Android to silence calls and notifications. Pick up to restore sounds."
        })
    }
    Block("Ring style") {
        Hint("Brightness · " + o.brightness + "%")
        var level by remember(o.brightness) { mutableFloatStateOf(o.brightness.toFloat()) }
        Slider(level, { level = it }, valueRange = 5f..100f,
            onValueChangeFinished = { hi.configure(o.copy(brightness = level.toInt())) })
        Palette(o.color) { hi.configure(o.copy(color = it)) }
        Looks(o.alerts) { hi.configure(o.copy(alerts = it)); hi.preview(it.effect(o.color, o.score), it.title) }
    }
}

@Composable
internal fun AlertSettings(hi: Hi, permissions: () -> Unit) {
    val o = hi.options
    var draft by remember { mutableStateOf<Rule?>(null) }
    var choosing by remember { mutableStateOf(false) }
    Block("Notifications") {
        Hint(if (hi.listenerReady) "Access granted. Rules use app, channel or conversation identifiers."
            else "Android notification access is optional. Hi uses it locally to match incoming events and clear dismissed alerts.")
        OutlinedButton(onClick = permissions) { Text(if (hi.listenerReady) "Manage access" else "Grant access") }
        if (!hi.running) Hint("Start background monitoring on Ring to enable automatic lights.")
        Toggle("Notification patterns", o.notifications) { hi.configure(o.copy(notifications = it)) }
        Toggle("Live progress", o.progress) { hi.configure(o.copy(progress = it)) }
        Hint("Downloads and other apps that report a percentage fill the ring.")
        Toggle("Incoming calls", o.calls) { hi.configure(o.copy(calls = it)) }
        if (o.calls) Looks(o.ringing) { hi.configure(o.copy(ringing = it)); hi.preview(it.effect(o.color, o.score), "Incoming call") }
    }
    Block("Essential alerts") {
        Hint("Pin a source to repeat its color every 15 seconds until the notification is cleared. Up to eight sources share the ring.")
        o.rules.forEach { r ->
            OutlinedButton(onClick = { draft = r }, modifier = Modifier.fillMaxWidth()) {
                Text(r.label.ifBlank { r.pkg }, Modifier.weight(1f), color = rgb(r.color))
                Text(when { r.muted -> "Muted"; r.essential -> "Essential"; else -> r.look.title })
            }
        }
        Button(onClick = { choosing = true }) { Text("Add an app") }
        if (hi.recent.isNotEmpty()) {
            Hint("Recent sources · choose a channel or conversation")
            hi.recent.take(10).forEach { source ->
                Text(source.pkg, style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    fun choose(scope: String, label: String) {
                        draft = o.rules.find { it.pkg == source.pkg && it.scope == scope }
                            ?: Rule(source.pkg, scope, label, o.color, o.alerts)
                    }
                    if (source.channel.isNotEmpty()) {
                        val label = source.channel.removePrefix("channel:")
                        OutlinedButton(onClick = { choose(source.channel, label) }) { Text(label.take(36)) }
                    }
                    if (source.person.isNotEmpty()) {
                        val label = source.label.ifBlank { "Conversation" }
                        OutlinedButton(onClick = { choose(source.person, label) }) { Text(label.take(36)) }
                    }
                }
            }
        } else Hint("Recent conversations and channels appear here while monitoring. Only saved rules persist.")
    }
    if (choosing) AppPicker({ choosing = false }) { pkg, name ->
        choosing = false
        draft = o.rules.find { it.pkg == pkg && it.scope.isEmpty() } ?: Rule(pkg, label = name, color = o.color, look = o.alerts)
    }
    draft?.let { r ->
        AlertDialog(onDismissRequest = { draft = null }, title = { Text(r.label.ifBlank { r.pkg }) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Hint(r.pkg)
                    if (r.scope.isNotEmpty()) Hint(if (r.scope.startsWith("channel:")) "Channel" else "Conversation")
                    Toggle("Essential", r.essential) { draft = r.copy(essential = it, muted = false) }
                    Toggle("Mute lights", r.muted) { draft = r.copy(muted = it, essential = false) }
                    Palette(r.color) { draft = r.copy(color = it) }
                    Looks(r.look) { draft = r.copy(look = it) }
                    TextButton(onClick = { hi.preview(r.look.effect(r.color, o.score)) }) { Text("Test on ring") }
                    TextButton(onClick = { hi.configure(o.withRule(r, remove = true)); draft = null }) { Text("Remove rule") }
                }
            }, confirmButton = { Button(onClick = { hi.configure(o.withRule(r)); draft = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { draft = null }) { Text("Cancel") } })
    }
}

@Composable
private fun AppPicker(close: () -> Unit, choose: (String, String) -> Unit) {
    val pm = LocalContext.current.packageManager
    var query by remember { mutableStateOf("") }
    val apps by produceState<List<Pair<String, String>>>(emptyList(), pm) {
        value = withContext(Dispatchers.IO) {
            val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(launch, PackageManager.MATCH_ALL)
                .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                .distinctBy { it.first }.sortedBy { it.second.lowercase() }
        }
    }
    AlertDialog(onDismissRequest = close, title = { Text("Choose an app") }, text = {
        Column {
            OutlinedTextField(query, { query = it }, singleLine = true, label = { Text("Search") })
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(apps.filter { (pkg, title) -> title.contains(query, true) || pkg.contains(query, true) }) { (pkg, title) ->
                    Column(Modifier.fillMaxWidth().clickable { choose(pkg, title) }.padding(vertical = 12.dp)) {
                        Text(title)
                        Hint(pkg)
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = close) { Text("Cancel") } })
}

@Composable
internal fun Composer(hi: Hi) {
    val o = hi.options
    val score = o.score
    val files = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { checkNotNull(files.openOutputStream(uri, "wt")).use { it.write(score.export()) } }.isSuccess
            }
            hi.message = if (ok) "Beat exported." else "Could not write the beat."
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val beat = withContext(Dispatchers.IO) {
                runCatching { checkNotNull(files.openInputStream(uri)).use(Score::importBeat) }.getOrNull()
            }
            if (beat != null) {
                hi.stop("manual")
                hi.configure(hi.options.copy(score = beat))
                hi.message = "Beat loaded. Tap Play twice to preview."
            } else hi.message = "Choose a Reveal Hi beat in JSON format."
        }
    }
    var paint by rememberSaveable { mutableIntStateOf(colors[0]) }
    var sound by rememberSaveable { mutableStateOf(false) }
    var step by remember { mutableIntStateOf(-1) }
    val playing = hi.playing?.takeIf { it.cue.title == "My beat" }
    LaunchedEffect(playing, sound) {
        step = -1
        if (playing == null) return@LaunchedEffect
        val generator = if (sound) runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 30) }.getOrNull() else null
        try {
            while (Hi.now() < playing.end) {
                val elapsed = Hi.now() - playing.start
                val current = ((elapsed / score.ms) % 8).toInt()
                if (step != current) {
                    step = current
                    val voice = score.steps[step].colors().indexOfFirst { it != 0 }
                    if (voice >= 0) generator?.startTone(ToneGenerator.TONE_DTMF_1 + voice, score.ms * 2 / 3)
                }
                delay(30)
            }
        } finally {
            generator?.release()
            step = -1
        }
    }
    fun save(next: Score) {
        if (playing != null) hi.stop("manual")
        hi.configure(o.copy(score = next))
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Ring(hi, score.steps.first(), 164)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { if (playing == null) hi.preview(score.effect(), "My beat") else hi.stop() }) {
                Text(if (playing == null) "Play twice" else "Stop")
            }
            OutlinedButton(onClick = { hi.configure(o.copy(alerts = Look.COMPOSED)) }) {
                Text(if (o.alerts == Look.COMPOSED) "Default alert ✓" else "Use for alerts")
            }
        }
    }
    Block("My beat") {
        Hint("Each column is a beat. Each row is an LED. Paint with a color, then tap it again to clear.")
        Palette(paint) { paint = it }
        Row(Modifier.fillMaxWidth()) {
            repeat(8) { index ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text((index + 1).toString(), color = if (step == index) Lime else Muted)
                }
            }
        }
        Column {
            repeat(8) { led ->
                Row(Modifier.fillMaxWidth()) {
                    score.steps.forEachIndexed { i, frame ->
                        val c = frame.color(led)
                        val shape = RoundedCornerShape(9.dp)
                        Box(Modifier.weight(1f).aspectRatio(1f)
                            .semantics { contentDescription = "Beat " + (i + 1) + ", LED " + (led + 1) +
                                if (c == 0) ", off" else ", color #%06X".format(c) }
                            .clickable { save(score.paint(i, led, paint)) }.padding(2.dp)
                            .background(if (c == 0) Color(0xff2b3034) else rgb(c), shape)
                            .then(if (step == i) Modifier.border(2.dp, Color.White, shape) else Modifier))
                    }
                }
            }
        }
        Hint(score.ms.toString() + " ms per beat")
        Slider(score.ms.toFloat(), { save(score.copy(ms = it.toInt())) }, steps = 9, valueRange = 100f..600f)
        Toggle("Fade between steps", score.smooth) { save(score.copy(smooth = it)) }
        Toggle("Preview tones", sound) { sound = it }
        Hint("Changes save automatically. Select My beat for calls or individual app rules.")
        Hint("Export saves only this beat. Import replaces it.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { export.launch("reveal-hi.json") }) { Text("Export") }
            OutlinedButton(onClick = { load.launch(arrayOf("application/json", "text/plain")) }) { Text("Import") }
            TextButton(onClick = { save(score.copy(steps = List(8) { Frame.BLACK })) }) { Text("Clear") }
            TextButton(onClick = { save(Score()) }) { Text("Reset") }
        }
    }
}

@Composable
internal fun Tools(hi: Hi, monitor: () -> Unit, toggleMusic: () -> Unit) {
    val o = hi.options
    var minutes by rememberSaveable { mutableIntStateOf(5) }
    var onFlip by rememberSaveable { mutableStateOf(false) }
    var level by rememberSaveable { mutableFloatStateOf(65f) }
    var reverse by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Ring(hi, Frame.progress(level.toDouble(), o.color, reverse), 166)
        Text(hi.playing?.cue?.title ?: "Ring tools", fontSize = 18.sp)
    }
    Block("Focus timer") {
        if (hi.remaining > 0) {
            Hint(if (hi.waitingForFlip) "Place the phone face down to begin." else clock(hi.remaining) + " remaining")
            OutlinedButton(onClick = hi::cancelFocus) { Text("Cancel timer") }
        } else {
            Hint("$minutes min · the ring shows the time left every 15 seconds and counts down the last eight.")
            Slider(minutes.toFloat(), { minutes = it.toInt() }, valueRange = 1f..60f, steps = 58)
            Toggle("Start when face down", onFlip) { onFlip = it }
            Button(onClick = {
                if (!hi.running) monitor()
                hi.startFocus(minutes, onFlip)
            }, enabled = !onFlip || hi.hasSensor) { Text("Start timer") }
            Hint("Starts background monitoring. Stop monitoring from the ongoing notification.")
        }
    }
    Block("Live music") {
        Hint("Show eight frequency bands while the app is visible. Android requires audio permission for its playback visualizer. Hi saves no audio.")
        Button(onClick = toggleMusic) { Text(if (hi.music) "Stop visualizer" else "Start visualizer") }
    }
    Block("Manual lights") {
        Palette(o.color) { hi.configure(o.copy(color = it)) }
        Hint("Progress · " + level.toInt() + "%")
        Slider(level, { level = it }, valueRange = 0f..100f,
            onValueChangeFinished = { hi.preview(Effect.hold(Frame.progress(level.toDouble(), o.color, reverse), 4000), "Progress") })
        Toggle("Reverse direction", reverse) { reverse = it }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { hi.preview(Effect.hold(Frame.fill(0xffffff), 10_000), "Ring light") }) { Text("White light · 10s") }
            OutlinedButton(onClick = {
                val frame = Frame.BLACK.arc(0, 2, colors[4]).progress(2, 6, level.toDouble(), o.color, reverse)
                hi.preview(Effect.hold(frame, 4000), "Split progress")
            }) { Text("Split progress") }
            OutlinedButton(onClick = { hi.preview(Effect.countdown(o.color, 1000, reverse), "Countdown") }) { Text("Countdown") }
            OutlinedButton(onClick = { hi.stop() }) { Text("Stop") }
        }
    }
    Block("Bedtime") {
        val b = o.bedtime
        Hint("Select the nights you want automatic lights to stay dark. Leave all days off to disable.")
        Row(Modifier.fillMaxWidth()) {
            "MTWTFSS".forEachIndexed { i, letter ->
                val mask = 1 shl i
                val enabled = b.days and mask != 0
                Box(Modifier.weight(1f).padding(2.dp).height(44.dp)
                    .background(if (enabled) Lime else Ink, RoundedCornerShape(16.dp))
                    .semantics { contentDescription = java.time.DayOfWeek.of(i + 1).name }
                    .clickable { hi.configure(o.copy(bedtime = b.copy(days = b.days xor mask))) },
                    contentAlignment = Alignment.Center) {
                    Text(letter.toString(), color = if (enabled) Ink else Color.White)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(b.from, b.to).forEachIndexed { i, value ->
                OutlinedButton(onClick = {
                    TimePickerDialog(context, { _, hour, minute ->
                        val chosen = hour * 60 + minute
                        hi.configure(o.copy(bedtime = if (i == 0) b.copy(from = chosen) else b.copy(to = chosen)))
                    }, value / 60, value % 60, true).show()
                }) {
                    Text((if (i == 0) "From " else "Until ") + "%02d:%02d".format(value / 60, value % 60))
                }
            }
        }
    }
    Block("SDK connection") {
        Hint("Protocol v1 · " + hi.status.name.lowercase().replace('_', ' ') + " · " + hi.channels + " LEDs")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = hi::connect) { Text(if (hi.connected) "Refresh" else "Connect") }
            OutlinedButton(onClick = hi::disconnect) { Text("Disconnect") }
        }
        Hint("Reopen this app to reconnect. Only Reveal needs a privileged renderer.")
    }
}
