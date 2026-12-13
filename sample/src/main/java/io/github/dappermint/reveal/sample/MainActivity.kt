package io.github.dappermint.reveal.sample

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import io.github.dappermint.reveal.sdk.Reveal

class MainActivity : ComponentActivity() {
    private val hi by lazy { Hi.get(this) }
    private val music by lazy { AudioLights(hi) }
    private val access = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        hi.connect()
    }
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (!it) hi.message = "You can still stop automatic lights or a timer in Reveal Hi."
    }
    private val record = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) music.start() else hi.message = "Music visualisation needs audio permission."
    }

    // Notification posting is optional. Ask once, in context, when starting a foreground task.
    private fun offerControls() {
        if (Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = getSharedPreferences("hi", MODE_PRIVATE)
        if (!prefs.getBoolean("offeredControls", false)) {
            prefs.edit { putBoolean("offeredControls", true) }
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun listenerSettings() {
        if (Build.VERSION.SDK_INT >= 30) {
            val component = ComponentName(this, Alerts::class.java).flattenToString()
            val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component)
            try { startActivity(detail); return } catch (_: ActivityNotFoundException) { }
        }
        try { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        catch (_: ActivityNotFoundException) { hi.message = "Open Notification access in Android Settings." }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HiTheme {
                Home(hi, request = {
                    try { access.launch(Reveal.accessIntent()) }
                    catch (_: ActivityNotFoundException) { hi.message = "Install Reveal to connect this phone." }
                }, open = {
                    val intent = Reveal.hostIntent(this)
                    if (intent != null) startActivity(intent)
                    else hi.message = "Install Reveal on a supported Pixel to use its lights."
                }, monitor = {
                    hi.start()
                    offerControls()
                }, notify = ::offerControls, permissions = ::listenerSettings, toggleMusic = {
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

internal enum class Detail(val title: String) {
    STYLE("Pattern and colour"), SCHEDULE("Bedtime"), TIMER("Focus timer"),
    COMPOSE("Create a pattern"), MUSIC("Music visualiser"), MANUAL("Light controls"),
    CONNECTION("Connection"),
}

private val tabs = listOf("Lights" to Icons.Rounded.DonutLarge,
    "Alerts" to Icons.Rounded.Notifications, "Tools" to Icons.Rounded.Widgets)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Home(
    hi: Hi, request: () -> Unit, open: () -> Unit, monitor: () -> Unit,
    notify: () -> Unit, permissions: () -> Unit, toggleMusic: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var detail by rememberSaveable { mutableStateOf<Detail?>(null) }
    val states = rememberSaveableStateHolder()
    val snackbar = remember { SnackbarHostState() }
    val message = hi.message
    LaunchedEffect(message) {
        if (message.isNotBlank()) {
            snackbar.showSnackbar(message, withDismissAction = true)
            if (hi.message == message) hi.message = ""
        }
    }
    fun back() {
        if (detail == Detail.MUSIC && hi.music) toggleMusic()
        if (detail != null) detail = null else tab = 0
    }
    BackHandler(detail != null || tab != 0) { back() }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 640.dp
        Row {
            if (wide && detail == null) NavigationRail {
                Spacer(Modifier.weight(1f))
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationRailItem(tab == i, { tab = i }, { Icon(icon, null) }, label = { Text(label) })
                }
                Spacer(Modifier.weight(1f))
            }
            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                topBar = {
                    TopAppBar(
                        title = { Text(detail?.title ?: if (tab == 0) "Reveal Hi" else tabs[tab].first) },
                        navigationIcon = {
                            if (detail != null) IconButton(onClick = ::back) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                            }
                        },
                        actions = {
                            if (detail == null && tab == 0) IconButton(onClick = { detail = Detail.CONNECTION }) {
                                Icon(Icons.Rounded.Settings, "Connection settings")
                            }
                        },
                    )
                },
                snackbarHost = { SnackbarHost(snackbar) },
                bottomBar = {
                    if (!wide && detail == null) NavigationBar {
                        tabs.forEachIndexed { i, (label, icon) ->
                            NavigationBarItem(tab == i, { tab = i }, { Icon(icon, null) }, label = { Text(label) })
                        }
                    }
                },
            ) { insets ->
                Box(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).imePadding(),
                    contentAlignment = Alignment.TopCenter) {
                    states.SaveableStateProvider(detail?.name ?: tabs[tab].first) {
                        Column(
                            Modifier.widthIn(max = 620.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val go: (Detail) -> Unit = { detail = it }
                            when (detail) {
                                Detail.STYLE -> StyleScreen(hi)
                                Detail.SCHEDULE -> Schedule(hi)
                                Detail.TIMER -> TimerScreen(hi, notify)
                                Detail.COMPOSE -> Composer(hi)
                                Detail.MUSIC -> MusicScreen(hi, toggleMusic)
                                Detail.MANUAL -> ManualLights(hi)
                                Detail.CONNECTION -> Connection(hi, request, open)
                                null -> when (tab) {
                                    0 -> Dashboard(hi, request, monitor, open, permissions, go)
                                    1 -> AlertSettings(hi, permissions, monitor, go)
                                    else -> Tools(hi, go)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
