package io.github.dappermint.reveal.sample

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.retain.retain
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dappermint.reveal.sdk.Frame
import io.github.dappermint.reveal.sdk.Reveal

/** With no source selected, edit the default style for incoming calls. */
@Composable
internal fun AlertEditor(hi: Hi, rule: Rule?, title: String, close: () -> Unit) {
    val o = hi.options
    val saved = rule != null && o.rules.any { it.pkg == rule.pkg && it.scope == rule.scope }
    var pattern by retain { mutableStateOf(rule?.look ?: o.ringing) }
    var color by retain { mutableStateOf(rule?.color ?: o.callColor) }
    var essential by retain { mutableStateOf(rule?.essential == true) }
    var muted by retain { mutableStateOf(rule?.muted == true) }
    val light = color ?: o.color
    val effect = remember(pattern, light, o.score) { pattern.effect(light, o.score) }
    val previewing = hi.playing?.cue?.let { it.owner == "manual" && it.title == "Alert preview" } == true

    fun stopPreview() {
        if (previewing) hi.stop("manual")
    }
    fun dismiss() {
        stopPreview()
        close()
    }
    fun save() {
        val options = hi.options
        hi.configure(if (rule == null) options.copy(ringing = pattern, callColor = color)
            else options.withRule(rule.copy(look = pattern, color = light, essential = essential, muted = muted)))
        dismiss()
    }

    AlertDialog(onDismissRequest = ::dismiss, title = {
        Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (rule != null) {
                Toggle("Mute lights", muted) {
                    muted = it
                    if (it) { essential = false; stopPreview() }
                }
                if (!muted) SettingSwitch("Essential", "Remind me until I clear the notification", essential) {
                    essential = it
                }
            }
            if (!muted) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly,
                    itemVerticalAlignment = Alignment.CenterVertically) {
                    val first = effect.sample(0)
                    val still = if (first == Frame.BLACK) effect.sample(800) else first
                    Ring(hi, still, 96)
                    FilledTonalButton(onClick = {
                        if (previewing) stopPreview() else hi.preview(effect, "Alert preview")
                    }) { Text(if (previewing) "Stop" else "Preview") }
                }
                if (hi.status != Reveal.Status.READY) Hint(lightState(hi.status).hint)
                Text("Pattern", style = MaterialTheme.typography.titleSmall)
                Looks(pattern) { stopPreview(); pattern = it }
                val fixedColors = pattern == Look.RAINBOW || pattern == Look.COMPOSED
                if (!fixedColors || rule != null) {
                    Text(if (fixedColors) "Reminder and progress colour" else "Colour",
                        style = MaterialTheme.typography.titleSmall)
                    if (rule == null) {
                        Toggle("Match notification colour", color == null) {
                            stopPreview()
                            color = if (it) null else o.color
                        }
                    }
                    Palette(color ?: -1) { stopPreview(); color = it }
                }
                if (fixedColors) Hint("This pattern uses its own colours.")
            }
            if (saved) {
                TextButton(onClick = {
                    hi.configure(hi.options.withRule(rule, remove = true))
                    dismiss()
                }) { Text("Remove custom alert", color = MaterialTheme.colorScheme.error) }
            }
        }
    }, confirmButton = { Button(onClick = ::save) { Text("Save") } },
        dismissButton = { TextButton(onClick = ::dismiss) { Text("Cancel") } })
}
