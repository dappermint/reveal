package io.github.dappermint.reveal

import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.Settings
import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.hilight.studio.Caption
import com.hilight.studio.HiLightTheme
import com.hilight.studio.PixelCard
import com.hilight.studio.R
import com.hilight.studio.SectionTitle

class AccessActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val access = ClientAccess(this)
        val client = callingPackage?.let(access::resolve)
        if (client == null) {
            finish()
            return
        }
        if (access.hasAndroidGrant(client)) {
            setResult(RESULT_OK)
            finish()
            return
        }
        window.setHideOverlayWindows(true)
        setContent {
            HiLightTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(28.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        Text(stringResource(R.string.sdk_request), style = MaterialTheme.typography.headlineMedium)
                        Text(client.name, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.sdk_scope))
                        Button(onClick = {
                            if (access.allow(client)) setResult(RESULT_OK)
                            finish()
                        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.sdk_allow)) }
                        OutlinedButton(onClick = { finish() }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.sdk_decline))
                        }
                    }
                }
            }
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val obscured = MotionEvent.FLAG_WINDOW_IS_OBSCURED or MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED
        return event.flags and obscured == 0 && super.dispatchTouchEvent(event)
    }
}

@Composable
internal fun ClientAccessCard() {
    val context = LocalContext.current
    val access = remember(context) { ClientAccess(context) }
    var names by remember { mutableStateOf(access.grants.all.keys.sorted()) }
    var androidGrant by remember { mutableStateOf(false) }
    LifecycleResumeEffect(access) {
        androidGrant = access.companionGranted()
        onPauseOrDispose { }
    }
    DisposableEffect(access) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, _ ->
            names = prefs.all.keys.sorted()
        }
        access.grants.registerOnSharedPreferenceChangeListener(listener)
        onDispose { access.grants.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    PixelCard {
        SectionTitle(stringResource(R.string.sdk_title))
        if (androidGrant) {
            Caption(stringResource(R.string.sdk_managed))
            TextButton(onClick = {
                val uri = Uri.fromParts("package", ClientAccess.COMPANION, null)
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
            }) { Text(stringResource(R.string.sdk_settings)) }
        }
        if (names.isEmpty() && !androidGrant) Caption(stringResource(R.string.sdk_empty))
        if (names.isNotEmpty()) Caption(stringResource(R.string.sdk_manage))
        for (name in names) {
            HorizontalDivider()
            Text(name, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { access.revoke(name) }) {
                Text(stringResource(R.string.sdk_revoke))
            }
        }
    }
}
