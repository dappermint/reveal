package io.github.dappermint.reveal.sample

import android.animation.ValueAnimator
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import io.github.dappermint.reveal.sdk.Frame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class BeatPad(val label: String) {
    DOT("Dot"), PAIR("Pair"), RING("Ring"), REST("Rest");

    fun frame(beat: Int, color: Int): Frame = when (this) {
        DOT -> Frame.BLACK.with(beat, color)
        PAIR -> Frame.BLACK.with(beat, color).with((beat + 4) % 8, color)
        RING -> Frame.fill(color)
        REST -> Frame.BLACK
    }
}

private data class Edit(val score: Score, val beat: Int)

// Keep enough undo history to play a complete rhythm twice, including across rotation.
private val editHistory = listSaver<List<Edit>, String>(
    save = { edits -> edits.map { it.score.json().put("beat", it.beat).toString() } },
    restore = { entries -> entries.map { val data = JSONObject(it); Edit(Score.read(data), data.getInt("beat")) } },
)

private const val PATTERN = "My beat"

@Composable
internal fun Composer(hi: Hi) {
    val score = hi.options.score
    var beat by rememberSaveable { mutableIntStateOf(0) }
    var paint by rememberSaveable { mutableIntStateOf(hi.options.color) }
    var history by rememberSaveable(stateSaver = editHistory) { mutableStateOf(emptyList<Edit>()) }
    var detailed by rememberSaveable { mutableStateOf(false) }
    var sound by rememberSaveable { mutableStateOf(false) }
    var audition by remember { mutableStateOf<Edit?>(null) }
    val playing = hi.playing?.takeIf { it.cue.owner == "manual" && it.cue.title == PATTERN }
    var step by remember { mutableIntStateOf(-1) }
    val silent = score.steps.all { it == Frame.BLACK }

    fun change(next: Score, select: Int = beat, undo: Boolean = false) {
        if (playing != null) hi.stop("manual")
        audition = null
        if (undo) history = history.dropLast(1)
        else if (score != next) history = history.takeLast(15) + Edit(score, beat)
        if (score != next) hi.configure(hi.options.copy(score = next))
        beat = select
    }

    // Audition pads locally. Only the explicit Play button sends a sequence to the phone.
    val lifecycle = (LocalContext.current as? LifecycleOwner)?.lifecycle
    var player by remember { mutableStateOf<ToneGenerator?>(null) }
    DisposableEffect(sound) {
        val generator = if (sound) runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 22) }.getOrNull() else null
        player = generator
        onDispose { generator?.release() }
    }
    DisposableEffect(hi, lifecycle) {
        fun stopPreview() {
            if (hi.playing?.cue?.title == PATTERN) hi.stop("manual")
            audition = null
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) stopPreview()
        }
        lifecycle?.addObserver(observer)
        onDispose {
            lifecycle?.removeObserver(observer)
            stopPreview()
        }
    }
    val animate = ValueAnimator.areAnimatorsEnabled()
    LaunchedEffect(playing, audition, player) {
        step = -1
        if (playing == null) {
            audition?.let {
                player?.playBeat(it.score.steps[it.beat], 120)
                delay(350)
                audition = null
            }
        } else {
            while (true) {
                val elapsed = Hi.now() - playing.start
                if (elapsed >= playing.cue.effect.durationMs()) break
                val current = (elapsed / score.ms % score.steps.size).toInt()
                if (animate) step = current
                player?.playBeat(score.steps[current], score.ms * 2 / 3)
                delay(score.ms - elapsed % score.ms)
            }
        }
    }

    Block(PATTERN) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Ring(hi, score.steps[audition?.beat ?: beat], 132)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Button(onClick = {
                    audition = null
                    if (playing == null) hi.preview(score.effect(), PATTERN) else hi.stop("manual")
                }, enabled = !silent) {
                    Icon(if (playing == null) Icons.Rounded.PlayArrow else Icons.Rounded.Stop, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (playing == null) "Play pattern" else "Stop")
                }
                TextButton(onClick = {
                    val last = history.last()
                    change(last.score, last.beat, undo = true)
                }, enabled = history.isNotEmpty()) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Undo")
                }
            }
        }
        Hint("Tap a pad to fill the next beat. Select any beat to change it.")
        BeatStrip(score, beat, step) { audition = null; beat = it }
        if (detailed) {
            Text("Beat " + (beat + 1), style = MaterialTheme.typography.titleMedium)
            Hint("Tap a light to paint it. Tap the same colour again to clear it.")
            LightEditor(beat, score.steps[beat]) { light ->
                change(score.paint(beat, light, paint))
            }
        } else {
            BeatPads(beat, paint) { pad ->
                val current = beat
                val next = score.copy(steps = score.steps.toMutableList().also {
                    it[current] = pad.frame(current, paint)
                })
                change(next, (current + 1) % score.steps.size)
                audition = Edit(next, current)
            }
        }
        Palette(paint) { paint = it }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = { detailed = !detailed; audition = null }) {
                Icon(if (detailed) Icons.Rounded.GridView else Icons.Rounded.Edit, null)
                Spacer(Modifier.width(8.dp))
                Text(if (detailed) "Back to pads" else "Edit lights")
            }
            hi.accent?.let { accent ->
                FilterChip(selected = paint == accent, onClick = { paint = accent },
                    label = { Text("System accent") },
                    leadingIcon = if (paint == accent) { { Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) } } else null)
            }
        }
    }
    Block("Timing") {
        var length by remember(score.ms) { mutableFloatStateOf(score.ms.toFloat()) }
        Text("Beat length · " + length.roundToInt() + " ms")
        Slider(length, { length = it }, valueRange = 100f..600f, steps = 9,
            onValueChangeFinished = { change(score.copy(ms = length.roundToInt())) },
            modifier = Modifier.semantics {
                contentDescription = "Beat length"
                stateDescription = length.roundToInt().toString() + " milliseconds"
            })
        Toggle("Fade between beats", score.smooth) { change(score.copy(smooth = it)) }
        Toggle("Preview tones", sound) { sound = it }
        Hint("The eight beats play twice. Tones only play here.")
    }
    Block("Use this pattern") {
        val options = hi.options
        Hint(if (silent) "Add a light before using this pattern."
            else "Edits save automatically. Your phone keeps its usual sounds.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(enabled = !silent && options.alerts != Look.COMPOSED, onClick = {
                hi.configure(options.copy(alerts = Look.COMPOSED))
            }) { Text(if (options.alerts == Look.COMPOSED) "Used for alerts" else "Use for alerts") }
            OutlinedButton(enabled = !silent && options.ringing != Look.COMPOSED, onClick = {
                hi.configure(options.copy(ringing = Look.COMPOSED))
            }) { Text(if (options.ringing == Look.COMPOSED) "Used for calls" else "Use for calls") }
        }
    }
    PatternFiles(hi) { change(it, 0) }
}

private fun ToneGenerator.playBeat(frame: Frame, duration: Int) {
    val voice = frame.colors().indexOfFirst { it != 0 }
    if (voice >= 0) runCatching { startTone(ToneGenerator.TONE_DTMF_1 + voice, duration) }
}

@Composable
private fun BeatStrip(score: Score, beat: Int, playing: Int, select: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val columns = when {
            maxWidth >= 432.dp -> 8
            maxWidth >= 212.dp -> 4
            else -> 2
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            score.steps.indices.chunked(columns).forEach { indices ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    indices.forEach { index ->
                        val frame = score.steps[index]
                        val selected = index == beat
                        val lit = frame.colors().count { it != 0 }
                        val shape = MaterialTheme.shapes.medium
                        Surface(
                            modifier = Modifier.weight(1f).clip(shape)
                                .selectable(selected, role = Role.RadioButton) { select(index) }
                                .semantics {
                                    contentDescription = "Beat " + (index + 1)
                                    stateDescription = when (lit) {
                                        0 -> "Rest"
                                        1 -> "1 light"
                                        else -> "$lit lights"
                                    }
                                },
                            shape = shape,
                            color = when {
                                index == playing -> scheme.tertiaryContainer
                                selected -> scheme.primaryContainer
                                else -> scheme.surfaceContainerHighest
                            },
                            border = if (selected) BorderStroke(2.dp, scheme.primary) else null,
                        ) {
                            Column(Modifier.heightIn(min = 56.dp).padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center) {
                                MiniRing(frame)
                                Text((index + 1).toString(), style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.clearAndSetSemantics {})
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BeatPads(beat: Int, paint: Int, hit: (BeatPad) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 250.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BeatPad.entries.chunked(columns).forEach { pads ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pads.forEach { pad ->
                        Surface(
                            onClick = { hit(pad) }, modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Column(Modifier.heightIn(min = 74.dp).padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                                MiniRing(pad.frame(beat, paint), 30)
                                Text(pad.label, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniRing(frame: Frame, size: Int = 22) {
    val scheme = MaterialTheme.colorScheme
    val housing = if (scheme.surface.luminance() > .5f) scheme.inverseSurface else scheme.surfaceDim
    Canvas(Modifier.size(size.dp)) {
        val radius = this.size.minDimension / 2
        drawCircle(housing)
        repeat(Frame.CHANNELS) { i ->
            val angle = Math.PI * i / 4
            val at = center + Offset(sin(angle).toFloat(), -cos(angle).toFloat()) * radius * .68f
            val color = frame.color(i)
            if (color != 0) drawCircle(rgb(color), radius * .21f, at)
            else drawCircle(scheme.outline, radius * .115f, at)
        }
    }
}

@Composable
private fun LightEditor(beat: Int, frame: Frame, paint: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(192.dp), contentAlignment = Alignment.Center) {
            repeat(Frame.CHANNELS) { led ->
                val angle = Math.PI * led / 4
                val c = frame.color(led)
                val label = "Beat " + (beat + 1) + ", LED " + (led + 1) +
                    if (c == 0) ", off" else ", colour #%06X".format(c)
                Canvas(Modifier.absoluteOffset((sin(angle) * 72).dp, (-cos(angle) * 72).dp)
                    .size(48.dp).clip(CircleShape)
                    .toggleable(c != 0, role = Role.Checkbox) { paint(led) }
                    .semantics { contentDescription = label }) {
                    val r = 19.dp.toPx()
                    if (c != 0) drawCircle(rgb(c), r)
                    drawCircle(scheme.outline, r, style = Stroke(1.5.dp.toPx()))
                }
            }
        }
    }
}

@Composable
private fun PatternFiles(hi: Hi, replace: (Score) -> Unit) {
    val files = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    val score = hi.options.score
    var pending by rememberSaveable { mutableStateOf<ByteArray?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { checkNotNull(files.openOutputStream(uri, "wt")).use { it.write(score.export()) } }.isSuccess
            }
            hi.message = if (ok) "Pattern exported." else "Could not write the pattern."
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val imported = withContext(Dispatchers.IO) {
                runCatching { checkNotNull(files.openInputStream(uri)).use(Score::importBeat) }.getOrNull()
            }
            if (imported != null) pending = imported.export()
            else hi.message = "Choose a Reveal Hi pattern in JSON format."
        }
    }
    Block("Pattern files") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { export.launch("reveal-hi.json") }) { Text("Export") }
            OutlinedButton(onClick = { load.launch(arrayOf("application/json", "text/plain")) }) { Text("Import") }
            TextButton(onClick = { pending = Score().export() }) { Text("Reset") }
            TextButton(onClick = {
                pending = score.copy(steps = List(8) { Frame.BLACK }).export()
            }) { Text("Clear all") }
        }
    }
    pending?.let { bytes ->
        val next = remember(bytes) { Score.importBeat(bytes.inputStream()) }
        val silent = next.steps.all { it == Frame.BLACK }
        AlertDialog(onDismissRequest = { pending = null },
            title = { Text(if (silent) "Clear all eight beats?" else "Replace your pattern?") },
            text = {
                Text(if (silent) "Anything using My beat will stay dark until you add lights. Undo is beside Play."
                     else "This replaces all eight beats, the timing and fades. Undo is beside Play.")
            },
            confirmButton = {
                TextButton(onClick = {
                    replace(next)
                    pending = null
                }) { Text(if (silent) "Clear" else "Replace") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } })
    }
}
