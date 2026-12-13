package com.hilight.studio

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.dappermint.reveal.ClientAccess

internal enum class LightState {
    UNAVAILABLE, DISCONNECTED, OFF, RESTING, PAUSED, TESTING, READY, TIMED_OUT, GLOWING
}

private fun Suppression?.allowsManualTest(): Boolean =
    this == null || this == Suppression.SCREEN_ON || this == Suppression.NOT_FACE_DOWN

/** Only ambient output has an auto-off timer. Rules and connected apps can still play after it ends. */
internal fun lightState(
    supported: Boolean,
    connected: Boolean,
    enabled: Boolean,
    status: HelperStatus,
    suppression: Suppression?,
    testing: Boolean,
    ambient: Pattern,
): LightState = when {
    !supported -> LightState.UNAVAILABLE
    !connected -> LightState.DISCONNECTED
    !enabled -> LightState.OFF
    status.resting -> LightState.RESTING
    suppression != null && (!testing || !suppression.allowsManualTest()) ->
        LightState.PAUSED
    testing -> LightState.TESTING
    ambient == Pattern.OFF -> LightState.READY
    status.ambientHeld || status.ambientRemainingMs <= 0 -> LightState.TIMED_OUT
    else -> LightState.GLOWING
}

@Composable
fun LiveScreen(store: Store, onOpenSetup: () -> Unit, onOpenStyle: () -> Unit, onOpenApps: () -> Unit) {
    val enabled by store.enabled.collectAsStateWithLifecycle()
    val ambient by store.ambient.collectAsStateWithLifecycle()
    val status by store.status.collectAsStateWithLifecycle()
    val rules by store.rules.collectAsStateWithLifecycle()
    val suppression by store.suppression.collectAsStateWithLifecycle()
    val preview by store.previewLook.collectAsStateWithLifecycle()
    val profile = rememberDeviceProfile()
    val model = profile.labelRes?.let { stringResource(it) } ?: profile.label
    val state = lightState(profile.hasHiLight, store.isRendererConnectedForUi(status), enabled,
        status, suppression, preview != null, ambient.pattern)
    val shown = preview ?: ambient
    val message = when (state) {
        LightState.UNAVAILABLE -> stringResource(R.string.live_hint_no_array, model)
        LightState.DISCONNECTED -> stringResource(R.string.live_hint_no_renderer)
        LightState.OFF -> stringResource(R.string.live_status_system)
        LightState.RESTING -> stringResource(R.string.live_safety_resting)
        LightState.PAUSED -> stringResource(
            when (requireNotNull(suppression)) {
                Suppression.QUIET_HOURS -> R.string.live_suppressed_quiet_hours
                Suppression.LOW_BATTERY -> R.string.live_suppressed_low_battery
                Suppression.POWER_SAVER -> R.string.live_suppressed_power_saver
                Suppression.SCREEN_ON -> R.string.live_suppressed_screen_on
                Suppression.NOT_FACE_DOWN -> R.string.live_suppressed_not_face_down
            }
        )
        LightState.TESTING -> stringResource(R.string.live_status_testing, stringResource(shown.pattern.labelRes))
        LightState.READY -> stringResource(R.string.live_ready)
        LightState.TIMED_OUT -> stringResource(R.string.live_safety_timed_out)
        LightState.GLOWING -> stringResource(R.string.live_safety_countdown,
            stringResource(ambient.pattern.labelRes), (status.ambientRemainingMs + 999) / 1000)
    }

    PixelCard {
        DeviceHero(
            pattern = shown.pattern,
            cfg = shown,
            active = state == LightState.GLOWING || state == LightState.TESTING,
            profile = profile,
            detected = status.pixelFinish,
        )
        if (profile.hasHiLight) {
            PixelToggleRow(stringResource(R.string.live_use_hilight), message, enabled, store::setEnabled)
        } else {
            Text(message)
        }
        when {
            state == LightState.DISCONNECTED -> Button(onClick = onOpenSetup, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.live_connect), textAlign = TextAlign.Center)
            }
            preview != null -> FilledTonalButton(onClick = store::stopPreview, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.live_stop_test), textAlign = TextAlign.Center)
            }
            state == LightState.TIMED_OUT -> Button(
                onClick = { store.setAmbient(ambient) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.live_resume, stringResource(ambient.pattern.labelRes)), textAlign = TextAlign.Center) }
            state == LightState.GLOWING || state == LightState.READY ||
                (state == LightState.PAUSED && suppression.allowsManualTest()) ->
                TestLights(store)
        }
    }

    val context = LocalContext.current
    var companion by remember { mutableStateOf<Intent?>(null) }
    LifecycleResumeEffect(context) {
        companion = context.packageManager.getLaunchIntentForPackage(ClientAccess.COMPANION)
        onPauseOrDispose { }
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(MaterialTheme.shapes.large),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        companion?.let { intent ->
            LiveLink(Icons.Rounded.Notifications, stringResource(R.string.live_open_hi),
                stringResource(R.string.live_hi_summary)) {
                try {
                    context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    companion = null
                }
            }
        }
        LiveLink(Icons.Rounded.AutoAwesome, stringResource(R.string.style_always_on_style),
            stringResource(ambient.pattern.labelRes), onOpenStyle)
        LiveLink(Icons.Rounded.Apps, stringResource(R.string.live_rules_title),
            if (rules.isEmpty()) stringResource(R.string.live_rules_empty)
            else stringResource(R.string.live_rules_on_count, rules.count { it.enabled }), onOpenApps)
    }
}

@Composable
private fun LiveLink(icon: ImageVector, title: String, summary: String, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(summary) },
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.clip(MaterialTheme.shapes.extraSmall).clickable(role = Role.Button, onClick = onClick),
    )
}

private val testEffects = listOf(
    Pattern.BREATHE, Pattern.RAINBOW, Pattern.COMET, Pattern.WAVE, Pattern.HEARTBEAT,
    Pattern.RADAR, Pattern.PULSE, Pattern.RANDOM, Pattern.STROBE,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TestLights(store: Store) {
    val launchPreview = rememberPreviewLauncher(store)
    val accent = wallpaperLedColours().first()
    var choosing by remember { mutableStateOf(false) }
    fun play(effect: Pattern) {
        choosing = false
        launchPreview(effect, accent, if (effect == Pattern.BREATHE) 2000 else 1200, 0.7f, 4_000)
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(onClick = { play(Pattern.BREATHE) }, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.PlayArrow, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.live_test_lights), textAlign = TextAlign.Center)
        }
        FilledTonalIconButton(onClick = { choosing = true }) {
            Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.live_tests_title))
        }
    }
    if (choosing) ModalBottomSheet(onDismissRequest = { choosing = false }) {
        LazyColumn {
            item {
                Text(stringResource(R.string.live_tests_title), style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
            }
            items(testEffects, key = { it.key }) { pattern ->
                ListItem(
                    headlineContent = { Text(stringResource(pattern.labelRes)) },
                    trailingContent = { Icon(Icons.Rounded.PlayArrow, null) },
                    modifier = Modifier.clickable(role = Role.Button) { play(pattern) },
                )
            }
        }
    }
}
