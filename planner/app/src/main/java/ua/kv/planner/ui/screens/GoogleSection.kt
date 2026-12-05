package ua.kv.planner.ui.screens

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ua.kv.planner.PlannerApp
import ua.kv.planner.R
import ua.kv.planner.sync.ExternalEvents
import ua.kv.planner.sync.GoogleApi
import ua.kv.planner.sync.GoogleAuth
import ua.kv.planner.sync.SyncRunner
import ua.kv.planner.sync.SyncScheduler
import ua.kv.planner.sync.str
import ua.kv.planner.ui.currentLocale
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private suspend fun finishConnect(context: Context, token: String?) {
    val email = token?.let {
        withContext(Dispatchers.IO) {
            runCatching { GoogleApi(it).json("GET", "https://www.googleapis.com/oauth2/v3/userinfo").str("email") }.getOrNull()
        }
    }
    PlannerApp.sync.edit { it.copy(connected = true, email = email ?: it.email, needsReconnect = false, error = null) }
    SyncScheduler.schedulePeriodic(context)
    SyncRunner.syncNow(context)
}

private fun describe(context: Context, e: Throwable): String {
    val gms = e as? com.google.android.gms.common.api.ApiException
    return when (gms?.statusCode) {
        10 -> context.getString(R.string.google_error_config)
        16, 12501 -> context.getString(R.string.google_error_cancelled)
        else -> e.message ?: e.javaClass.simpleName
    }
}

@Composable
fun GoogleSection() {
    val context = LocalContext.current
    val state by PlannerApp.sync.state.collectAsState()
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val locale = currentLocale()

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        scope.launch {
            try {
                val r = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(res.data)
                finishConnect(context, r.accessToken)
            } catch (e: Exception) {
                error = describe(context, e)
            }
            busy = false
        }
    }

    fun connect() {
        busy = true
        error = null
        scope.launch {
            try {
                val r = GoogleAuth.authorize(context)
                val pi = r.pendingIntent
                if (r.hasResolution() && pi != null) {
                    launcher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                    return@launch
                }
                finishConnect(context, r.accessToken)
            } catch (e: Exception) {
                error = describe(context, e)
            }
            busy = false
        }
    }

    Text(stringResource(R.string.google_section), style = MaterialTheme.typography.titleMedium)

    if (!state.connected) {
        Text(
            stringResource(R.string.google_info),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        Button(onClick = { connect() }, enabled = !busy) { Text(stringResource(R.string.google_connect)) }
        Text(
            stringResource(R.string.google_unverified_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 4.dp),
        )
    } else {
        Text(
            stringResource(R.string.google_connected_as, state.email ?: "Google"),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(vertical = 4.dp),
        )
        SwitchRow(stringResource(R.string.sync_drive), state.driveEnabled) { v ->
            PlannerApp.sync.edit { it.copy(driveEnabled = v) }
            SyncScheduler.requestSoon(context, 0)
        }
        SwitchRow(stringResource(R.string.sync_calendar), state.calendarEnabled) { v ->
            PlannerApp.sync.edit { it.copy(calendarEnabled = v) }
            SyncScheduler.requestSoon(context, 0)
        }
        SwitchRow(stringResource(R.string.sync_external), state.externalEnabled) { v ->
            PlannerApp.sync.edit { it.copy(externalEnabled = v) }
            if (!v) ExternalEvents.clear(context)
            SyncScheduler.requestSoon(context, 0)
        }

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
            if (state.running) {
                CircularProgressIndicator(Modifier.padding(end = 8.dp).size(16.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.sync_running), style = MaterialTheme.typography.bodySmall)
            } else {
                val last = if (state.lastSync == 0L) stringResource(R.string.sync_never)
                else Instant.ofEpochMilli(state.lastSync).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("d MMM, HH:mm", locale))
                Text(stringResource(R.string.last_sync, last), style = MaterialTheme.typography.bodySmall)
            }
        }
        if (state.needsReconnect) {
            Text(
                stringResource(R.string.google_needs_reconnect),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
            Button(onClick = { connect() }, enabled = !busy) { Text(stringResource(R.string.google_connect)) }
        }
        state.error?.let {
            Text(
                stringResource(R.string.sync_error, it),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            OutlinedButton(
                onClick = { scope.launch { SyncRunner.syncNow(context) } },
                enabled = !state.running,
            ) { Text(stringResource(R.string.sync_now)) }
            OutlinedButton(onClick = {
                PlannerApp.sync.disconnect()
                SyncScheduler.cancelAll(context)
                ExternalEvents.clear(context)
            }) { Text(stringResource(R.string.google_disconnect)) }
        }
    }
    error?.let {
        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
    if (busy) CircularProgressIndicator(Modifier.padding(4.dp))
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(label, style = MaterialTheme.typography.bodyMedium) }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
