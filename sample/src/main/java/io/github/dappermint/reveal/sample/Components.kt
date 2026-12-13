package io.github.dappermint.reveal.sample

import android.animation.ValueAnimator
import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import io.github.dappermint.reveal.sdk.Frame
import kotlinx.coroutines.delay

@Composable
internal fun HiTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
        dark -> darkColorScheme(
            primary = Color(0xff93d5c3), onPrimary = Color(0xff00382f),
            primaryContainer = Color(0xff104e43), onPrimaryContainer = Color(0xffb0f4df),
            secondaryContainer = Color(0xff334b44), onSecondaryContainer = Color(0xffd0e8df),
        )
        else -> lightColorScheme(
            primary = Color(0xff146856), onPrimary = Color.White,
            primaryContainer = Color(0xffb0f4df), onPrimaryContainer = Color(0xff002119),
            secondaryContainer = Color(0xffd0e8df), onSecondaryContainer = Color(0xff10221d),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

internal fun rgb(value: Int) = Color(value or 0xff000000.toInt())
internal fun clock(ms: Long): String {
    val sec = (ms + 999) / 1000
    return "%02d:%02d".format(sec / 60, sec % 60)
}

@Composable
internal fun Block(title: String, body: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title.isNotBlank()) Text(title, Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            body()
        }
    }
}

@Composable
internal fun Hint(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun Toggle(title: String, value: Boolean, action: (Boolean) -> Unit) {
    SettingSwitch(title, null, value, action = action)
}

@Composable
internal fun SettingSwitch(title: String, summary: String?, value: Boolean, enabled: Boolean = true,
    action: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
        .toggleable(value, enabled = enabled, role = Role.Switch, onValueChange = action)
        .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (summary != null) Hint(summary)
        }
        Switch(value, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun ActionRow(icon: ImageVector, title: String, summary: String, action: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp)
        .clickable(role = Role.Button, onClick = action).padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (summary.isNotEmpty()) Hint(summary)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val colorNames = listOf("Lime", "Mint", "Sky", "Iris", "Pink", "Coral", "Amber", "White")

@Composable
internal fun Palette(value: Int, pick: (Int) -> Unit) {
    FlowRow(Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.SpaceEvenly, maxItemsInEachRow = 4) {
        colors.forEachIndexed { index, color ->
            val selected = color == value
            Box(Modifier.weight(1f).sizeIn(minWidth = 48.dp, minHeight = 52.dp).clip(CircleShape)
                .semantics { contentDescription = colorNames[index] }
                .selectable(selected, role = Role.RadioButton) { pick(color) },
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(40.dp).then(
                    if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier
                ).padding(4.dp).background(rgb(color), CircleShape)
                    .border(1.dp, Color.Black.copy(alpha = .25f), CircleShape), contentAlignment = Alignment.Center) {
                    if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(21.dp), tint = Color.Black)
                }
            }
        }
    }
}

@Composable
internal fun Looks(value: Look, pick: (Look) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Look.entries.forEach { look ->
            FilterChip(look == value, { pick(look) }, { Text(look.title) },
                leadingIcon = if (look == value) { { Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) } } else null)
        }
    }
}

/** A diagram of the eight independent channels around a flash. Only LED paint uses literal RGB. */
@Composable
internal fun Ring(hi: Hi, idle: Frame, size: Int = 156) {
    val playing = hi.playing
    val animate = ValueAnimator.areAnimatorsEnabled()
    var time by remember(playing) { mutableLongStateOf(Hi.now()) }
    LaunchedEffect(playing, animate) {
        if (playing != null && animate) while (time < playing.end) {
            delay(34)
            time = Hi.now()
        }
    }
    val frame = if (playing != null && animate) playing.cue.effect.sample(time - playing.start) else idle
    val description = playing?.cue?.title ?: "Eight lights around the camera flash"
    Canvas(Modifier.size(size.dp).semantics { contentDescription = "Ring preview, $description" }) {
        val d = this.size.minDimension
        drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = .22f), Color.Transparent),
            center.copy(y = center.y + .04f * d), .50f * d), d / 2)
        drawCircle(Brush.linearGradient(listOf(Color(0xff596169), Color(0xff121418), Color(0xff454c51))), d * .428f)
        drawCircle(Brush.radialGradient(listOf(Color(0xff23262b), Color(0xff090b0d))), d * .409f)
        val r = d * .313f
        val origin = center - Offset(r, r)
        repeat(Frame.CHANNELS) { led ->
            val color = frame.color(led)
            // Screen paint for light on a dark diffuser. Never modify the outgoing RGB frame.
            val paint = if (color == 0) Color(0xff383c40) else {
                val gain = 1f / kotlin.math.sqrt(maxOf(color shr 16, (color shr 8) and 255, color and 255) / 255f)
                val source = rgb(color)
                Color(source.red * gain, source.green * gain, source.blue * gain)
            }
            fun segment(ink: Color, width: Float) {
                drawArc(ink, -90f + led * 45f - 12f, 24f, false, origin, Size(2 * r, 2 * r),
                    style = Stroke(d * width, cap = StrokeCap.Round))
            }
            if (color != 0) {
                segment(paint.copy(alpha = .10f), .211f)
                segment(paint.copy(alpha = .22f), .144f)
            }
            segment(paint, .088f)
        }
        drawCircle(Color(0xff484c4f), d * .187f)
        drawCircle(Brush.radialGradient(listOf(Color(0xfffffbf0), Color(0xffd4d1c7), Color(0xff909087)),
            center - Offset(d * .045f, d * .06f), d * .24f), d * .171f)
    }
}
