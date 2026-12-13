package io.github.dappermint.reveal.sample

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.dappermint.reveal.sdk.Frame
import io.github.dappermint.reveal.sdk.Reveal
import io.github.dappermint.reveal.sdk.Reveal.Status
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val hi by lazy { Hi.get(this) }
    private val music by lazy { AudioLights(hi) }
    private val access = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        hi.connect()
    }
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private val record = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) music.start() else hi.message = "Music visualization needs audio permission."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Lime, onPrimary = Color(0xff16210b), background = Ink,
                surface = Panel, surfaceVariant = Color(0xff303436),
                onSurface = Color(0xfff4f7f6), onSurfaceVariant = Muted,
                secondaryContainer = Color(0xff3b492b), onSecondaryContainer = Lime,
            )) {
                Home(hi, request = {
                    try { access.launch(Reveal.accessIntent()) }
                    catch (_: ActivityNotFoundException) { hi.message = "Install Reveal to connect this phone." }
                }, monitor = {
                    if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    hi.start()
                }, toggleMusic = {
                    if (hi.music) music.stop() else record.launch(Manifest.permission.RECORD_AUDIO)
                })
            }
        }
    }
    override fun onStart() { super.onStart(); hi.visible(true) }
    override fun onResume() { super.onResume(); hi.connect() }
    override fun onStop() {
        music.stop()
        hi.visible(false)
        super.onStop()
    }
}

internal val Ink = Color(0xff0b0d0f)
internal val Panel = Color(0xff191d20)
internal val Lime = Color(0xffcaff64)
internal val Muted = Color(0xffaeb6b9)
internal fun rgb(value: Int) = Color(value or 0xff000000.toInt())
internal fun clock(ms: Long): String {
    val sec = (ms + 999) / 1000
    return "%02d:%02d".format(sec / 60, sec % 60)
}

@Composable
internal fun Block(title: String, body: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(24.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, letterSpacing = (-.4).sp)
        body()
    }
}

@Composable
internal fun Hint(text: String) = Text(text, color = Muted, style = MaterialTheme.typography.bodyMedium)

@Composable
internal fun Toggle(title: String, value: Boolean, action: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { action(!value) },
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(value, action)
    }
}

@Composable
internal fun Palette(value: Int, pick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        colors.forEachIndexed { i, color ->
            val selected = color == value
            val name = listOf("Lime", "Mint", "Sky", "Iris", "Pink", "Coral", "Amber", "White")[i]
            Box(Modifier.weight(1f).height(46.dp).semantics { contentDescription = name; this.selected = selected }
                .clickable { pick(color) }, contentAlignment = Alignment.Center) {
                Box(Modifier.aspectRatio(1f).then(
                    if (selected) Modifier.border(2.dp, Color.White, CircleShape) else Modifier
                ).padding(5.dp).background(rgb(color), CircleShape))
            }
        }
    }
}

@Composable
internal fun Looks(value: Look, pick: (Look) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Look.entries.forEach { look ->
            FilterChip(look == value, { pick(look) }, { Text(look.title) })
        }
    }
}

@Composable
internal fun Ring(hi: Hi, idle: Frame, size: Int = 192) {
    val p = hi.playing
    var time by remember(p) { mutableLongStateOf(Hi.now()) }
    LaunchedEffect(p) {
        if (p != null) while (time < p.end) { delay(34); time = Hi.now() }
    }
    val frame = if (p != null) p.cue.effect.sample(time - p.start) else idle
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(18.dp).semantics {
            contentDescription = "Ring preview, " + (p?.cue?.title ?: "idle")
        }) {
            repeat(Frame.CHANNELS) { led ->
                val color = frame.color(led)
                val paint = if (color == 0) Color(0xff31373b) else rgb(color)
                val start = -90f + led * 45f - 16f
                if (color != 0) drawArc(paint.copy(alpha = .10f), start, 32f, false,
                    style = Stroke(27.dp.toPx(), cap = StrokeCap.Round))
                drawArc(paint, start, 32f, false, style = Stroke(12.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(when {
                hi.waitingForFlip -> "Flip"
                hi.remaining > 0 -> clock(hi.remaining)
                p != null -> "▶"
                else -> "Hi"
            }, fontSize = 29.sp, fontWeight = FontWeight.Medium, letterSpacing = (-1).sp)
            Text(if (hi.remaining > 0) "FOCUS" else "PREVIEW", fontSize = 10.sp, color = Muted,
                letterSpacing = 1.5.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun Home(hi: Hi, request: () -> Unit, monitor: () -> Unit, toggleMusic: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val titles = listOf("Ring", "Alerts", "Compose", "Tools")
    val icons = listOf(Icons.Rounded.DonutLarge, Icons.Rounded.Notifications,
        Icons.Rounded.GraphicEq, Icons.Rounded.Tune)
    val context = androidx.compose.ui.platform.LocalContext.current
    val scroll = List(4) { rememberScrollState() }
    Scaffold(bottomBar = {
        NavigationBar(containerColor = Panel) {
            titles.forEachIndexed { i, title ->
                NavigationBarItem(tab == i, { tab = i }, { Icon(icons[i], null) }, label = { Text(title) })
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Reveal Hi", fontSize = 29.sp, fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-1.2).sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { hi.connect(); tab = 0 }) {
                    Text(when {
                        hi.bedtime -> "Bedtime"
                        hi.status == Status.READY -> "●  " + hi.channels + " LEDs"
                        hi.status == Status.NEEDS_ACCESS -> "Connect"
                        else -> "Preview"
                    })
                }
            }
            Column(Modifier.fillMaxWidth().verticalScroll(scroll[tab]).padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (hi.message.isNotBlank()) {
                    TextButton(onClick = { hi.message = "" }) { Text(hi.message + "   ×") }
                }
                when (tab) {
                    0 -> Dashboard(hi, request, monitor) {
                        val intent = Reveal.hostIntent(context)
                        if (intent != null) context.startActivity(intent)
                        else hi.message = "Install Reveal on a supported Pixel to use the rear LEDs."
                    }
                    1 -> AlertSettings(hi) {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                    2 -> Composer(hi)
                    3 -> Tools(hi, monitor, toggleMusic)
                }
            }
        }
    }
}
