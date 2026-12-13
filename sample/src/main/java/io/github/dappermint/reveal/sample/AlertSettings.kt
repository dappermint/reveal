package io.github.dappermint.reveal.sample

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.retain.retain
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dappermint.reveal.sdk.Reveal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun AlertSettings(
    hi: Hi, permissions: () -> Unit, monitor: () -> Unit, go: (Detail) -> Unit,
) {
    val o = hi.options
    var editingCalls by retain { mutableStateOf(false) }

    if (!hi.listenerReady) {
        Block("Connect your notifications") {
            Hint("Allow access to recognise calls and messages on this phone. Previews work without it.")
            Button(onClick = permissions) { Text("Allow notification access") }
        }
    } else if (!hi.running) {
        Block("Automatic lights are off") {
            Hint("Turn them on to light the ring when alerts arrive, even with your screen off.")
            Button(onClick = monitor) { Text("Turn on automatic lights") }
        }
    }

    Block("What lights up") {
        Toggle("Notifications", o.notifications) { hi.configure(o.copy(notifications = it)) }
        if (o.notifications) {
            ActionRow(Icons.Rounded.Notifications, "Notification pattern", o.alerts.title) { go(Detail.STYLE) }
        }
        HorizontalDivider()
        Toggle("Incoming calls", o.calls) { hi.configure(o.copy(calls = it)) }
        if (o.calls) {
            ActionRow(Icons.Rounded.PhoneInTalk, "Call pattern", o.ringing.title) { editingCalls = true }
        }
        HorizontalDivider()
        SettingSwitch("Live progress", "Fill the ring as downloads, rides or deliveries report progress.", o.progress) {
            hi.configure(o.copy(progress = it))
        }
    }

    Block("Essential alerts") {
        Hint("Star an app or person to repeat a soft light every 15 seconds until you clear the notification.")
        if (o.notifications) {
            Toggle("Essential only", o.onlyEssential) { hi.configure(o.copy(onlyEssential = it)) }
            if (o.onlyEssential) Hint(
                if (o.rules.none { it.essential && !it.muted })
                    "Star an app or person below to see notification lights."
                else "Only starred notifications light up. Calls and live progress keep their own settings."
            )
        } else Hint("Turn on Notifications above to get reminders.")
        AlertSources(hi)
    }

    if (hi.listenerReady) TextButton(onClick = permissions) { Text("Manage notification access") }
    if (editingCalls) AlertEditor(hi, rule = null, title = "Call pattern") { editingCalls = false }
}

private fun fallbackName(pkg: String) = pkg.substringAfterLast('.').replace('_', ' ').replaceFirstChar { it.titlecase() }

// A narrower choice starts with the style the user already sees. Never save it until a
// person explicitly stars the source or saves an edit. A parent mute is honored on edit.
internal fun Options.recentChoices(sources: List<Source>, appNames: Map<String, String>): List<Rule> {
    val saved = rules.mapTo(mutableSetOf()) { it.pkg to it.scope }
    return buildList {
        for (source in sources) {
            val pkg = source.pkg
            val app = appNames[pkg] ?: fallbackName(pkg)
            fun choice(scope: String, name: String) {
                if (!saved.add(pkg to scope)) return
                val parent = source.copy(
                    person = if (scope == source.person) source.person else "",
                    channel = if (scope.isEmpty()) "" else source.channel,
                ).match(this@recentChoices)
                add(Rule(pkg, scope, name,
                    color = parent?.color ?: if (source.incoming) callColor ?: color else color,
                    look = parent?.look ?: if (source.incoming) ringing else alerts,
                    essential = parent?.essential == true, muted = parent?.muted == true))
            }
            if (source.person.isNotEmpty()) {
                choice(source.person, source.label.ifBlank { if (source.incoming) "Caller" else "Conversation" })
            }
            if (source.channel.isNotEmpty()) choice(source.channel, source.channelLabel.ifBlank { "Notification category" })
            choice("", app)
        }
    }
}

private fun Rule.displayName(app: String): String = when {
    scope.isEmpty() -> app
    scope.startsWith("channel:") && (label.isBlank() || label == scope.removePrefix("channel:")) ->
        "Notification category"
    else -> label.ifBlank { "Conversation" }
}

@Composable
private fun AlertSources(hi: Hi) {
    val o = hi.options
    val pm = LocalContext.current.packageManager
    var picker by retain { mutableStateOf(false) }
    // Survive rotation without serializing unsaved caller or conversation details.
    var edit by retain { mutableStateOf<Rule?>(null) }
    val packages = remember(hi.recent, o.rules) {
        (hi.recent.map { it.pkg } + o.rules.map { it.pkg }).distinct().sorted()
    }
    val names by produceState<Map<String, String>>(emptyMap(), packages, pm) {
        value = withContext(Dispatchers.IO) {
            packages.associateWith { pkg ->
                try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                        .takeUnless { it.isBlank() || it == pkg } ?: fallbackName(pkg)
                } catch (_: PackageManager.NameNotFoundException) {
                    fallbackName(pkg)
                } catch (_: SecurityException) {
                    fallbackName(pkg)
                }
            }
        }
    }
    val recent = remember(hi.recent, o, names) { o.recentChoices(hi.recent, names) }
    val saved = o.rules.sortedByDescending { it.essential }
    fun appName(rule: Rule) = when {
        rule.scope.isEmpty() && rule.label.isNotBlank() -> rule.label
        else -> names[rule.pkg] ?: fallbackName(rule.pkg)
    }

    @Composable fun sourceRow(rule: Rule, existing: Boolean) {
        val app = appName(rule)
        val title = rule.displayName(app)
        val scope = when {
            rule.scope.isEmpty() -> "All alerts"
            rule.scope.startsWith("channel:") -> "Category in $app"
            else -> app
        }
        val summary = when {
            rule.muted -> "$scope · Muted"
            !existing -> scope
            rule.essential -> "$scope · Essential · ${rule.look.title}"
            else -> "$scope · ${rule.look.title}"
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = "Edit lights") { edit = rule }
                .heightIn(min = 56.dp).padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                when {
                    rule.muted -> Icon(Icons.Rounded.NotificationsOff, null)
                    existing -> Box(Modifier.size(24.dp).background(rgb(rule.color), CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                    rule.scope.isEmpty() -> Icon(Icons.Rounded.Apps, null)
                    rule.scope.startsWith("channel:") -> Icon(Icons.Rounded.Category, null)
                    else -> Icon(Icons.Rounded.Person, null)
                }
                Column {
                    Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Hint(summary)
                }
            }
            if (!rule.muted) {
                IconToggleButton(rule.essential, { checked ->
                    hi.configure(hi.options.withRule(rule.copy(essential = checked)))
                }) {
                    Icon(if (rule.essential) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = if (rule.essential) "Unstar $title" else "Star $title")
                }
            }
        }
    }

    FilledTonalButton(onClick = { picker = true }) {
        Icon(Icons.Rounded.Add, null)
        Spacer(Modifier.width(8.dp))
        Text("Add an app")
    }
    saved.forEach { sourceRow(it, true) }
    if (recent.isNotEmpty()) {
        HorizontalDivider()
        Text("Recent alerts", style = MaterialTheme.typography.titleMedium)
        Hint("Tap a name to change its lights, or star it for reminders.")
        var expanded by retain { mutableStateOf(false) }
        recent.take(if (expanded) recent.size else 3).forEach { sourceRow(it, false) }
        if (recent.size > 3) TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Show fewer" else "Show all recent alerts")
        }
    } else if (hi.listenerReady && hi.running && hi.recent.isEmpty()) {
        Hint("Recent callers and conversations will appear here when their notifications arrive.")
    }
    if (picker) AlertAppPicker({ picker = false }) { pkg, label ->
        picker = false
        edit = o.rules.find { it.pkg == pkg && it.scope.isEmpty() } ?:
            Rule(pkg, label = label, color = o.color, look = o.alerts)
    }
    edit?.let { rule ->
        val app = appName(rule)
        AlertEditor(hi, rule, rule.displayName(app)) { edit = null }
    }
}

@Composable
private fun AlertAppPicker(close: () -> Unit, choose: (String, String) -> Unit) {
    val context = LocalContext.current
    val pm = context.packageManager
    var query by retain { mutableStateOf("") }
    val apps by produceState<List<Pair<String, String>>?>(null, pm) {
        value = withContext(Dispatchers.IO) {
            val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val excluded = setOf(context.packageName, Reveal.HOST)
            val launchers = try {
                pm.queryIntentActivities(launch, 0)
            } catch (_: SecurityException) {
                emptyList()
            }
            launchers.asSequence().filterNot { it.activityInfo.packageName in excluded }
                .distinctBy { it.activityInfo.packageName }
                .mapNotNull {
                    val pkg = it.activityInfo.packageName
                    try {
                        pkg to it.loadLabel(pm).toString().ifBlank { fallbackName(pkg) }
                    } catch (_: SecurityException) {
                        null
                    }
                }
                .sortedBy { it.second.lowercase() }.toList()
        }
    }
    val results = apps.orEmpty().filter { (pkg, name) ->
        name.contains(query.trim(), true) || pkg.contains(query.trim(), true)
    }
    val counts = remember(apps) { apps.orEmpty().groupingBy { it.second }.eachCount() }
    AlertDialog(onDismissRequest = close, title = { Text("Choose an app") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it }, singleLine = true, label = { Text("Search apps") })
            when {
                apps == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                apps.isNullOrEmpty() -> Hint("No apps available. Try choosing a recent alert instead.")
                results.isEmpty() -> Hint("No matching apps")
                else -> LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(results, key = { it.first }) { (pkg, title) ->
                        Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { choose(pkg, title) }
                            .heightIn(min = 48.dp).padding(vertical = 12.dp)) {
                            Text(title, style = MaterialTheme.typography.bodyLarge)
                            if (counts[title] != 1) Hint(pkg)
                        }
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = close) { Text("Cancel") } })
}
