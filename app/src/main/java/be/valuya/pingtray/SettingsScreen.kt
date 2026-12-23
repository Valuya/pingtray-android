package be.valuya.pingtray

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp

private const val PRIVACY_URL = "https://github.com/Valuya/pingtray-android/blob/main/PRIVACY.md"

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val s = context.app.settings
    val targets = remember { mutableStateListOf(*s.targets.toTypedArray()) }
    var interval by remember { mutableStateOf(s.intervalSecs.toString()) }
    var httpInterval by remember { mutableStateOf(s.httpIntervalSecs.toString()) }
    var laptopUrl by remember { mutableStateOf(s.laptopUrl) }
    var running by remember { mutableStateOf(s.running) }
    var message by remember { mutableStateOf<String?>(null) }
    val field = RoundedCornerShape(14.dp)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)

        Group {
            ListItem(
                headlineContent = { Text("Measure in the background") },
                supportingContent = { Text("Pings, HTTP probes and GPS, with a status notification") },
                trailingContent = {
                    Switch(running, {
                        running = it
                        s.running = it
                        if (it) ProbeService.start(context) else ProbeService.stop(context)
                    })
                },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            )
            if (BootReceiver.canAskToStartAlone(context)) StartWithPhone()
            SaveBattery()
        }

        Text("Destinations", style = MaterialTheme.typography.titleMedium)
        targets.forEachIndexed { i, t ->
            Group {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(t.name, { targets[i] = t.copy(name = it) }, Modifier.weight(1f), label = { Text("Name") }, singleLine = true, shape = field)
                        IconButton(onClick = { targets.removeAt(i) }) { Icon(Icons.Rounded.Close, contentDescription = "Remove") }
                    }
                    OutlinedTextField(t.host, { targets[i] = t.copy(host = it) }, Modifier.fillMaxWidth(), label = { Text("Ping host or IP") }, singleLine = true, shape = field)
                    OutlinedTextField(t.http ?: "", { targets[i] = t.copy(http = it.ifBlank { null }) }, Modifier.fillMaxWidth(), label = { Text("HTTP URL (optional)") }, singleLine = true, shape = field)
                }
            }
        }
        TextButton(onClick = { targets.add(Target("", "", null)) }) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Text(" Add destination")
        }

        Text("Timing", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(interval, { interval = it }, Modifier.weight(1f), label = { Text("Ping every (s)") }, singleLine = true, shape = field)
            OutlinedTextField(httpInterval, { httpInterval = it }, Modifier.weight(1f), label = { Text("HTTP every (s)") }, singleLine = true, shape = field)
        }

        Text("pingtray on the laptop", style = MaterialTheme.typography.titleMedium)
        Group {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Positions are sent encrypted to pingtray on the laptop, and queued while it is out of reach. " +
                        "Scan the \"set up pingtray for Android\" QR code in pingtray's settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(laptopUrl, { laptopUrl = it }, Modifier.fillMaxWidth(), label = { Text("Address") }, placeholder = { Text("pingtray.example.com (port 18765 and /pub added)") }, singleLine = true, shape = field)
                Text(
                    if (s.laptopToken.isBlank()) "Not set up yet: scan the QR code." else "Set up. ${ProbeService.lastUpload ?: ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Button(
            onClick = {
                s.targets = targets.filter { it.name.isNotBlank() && it.host.isNotBlank() }
                interval.toFloatOrNull()?.takeIf { it >= 0.5f }?.let { s.intervalSecs = it }
                httpInterval.toFloatOrNull()?.takeIf { it >= 1f }?.let { s.httpIntervalSecs = it }
                s.laptopUrl = laptopUrl
                if (s.running) {
                    ProbeService.stop(context)
                    ProbeService.start(context)
                }
                message = "Saved, measurements restarted"
            },
            Modifier.fillMaxWidth(),
        ) { Text("Save") }
        message?.let { Text(it, color = Palette.GOOD, style = MaterialTheme.typography.bodyMedium) }
        val browser = LocalUriHandler.current
        TextButton(onClick = { browser.openUri(PRIVACY_URL) }) { Text("Privacy policy") }
    }
}

@Composable
private fun SaveBattery() {
    val context = LocalContext.current
    val s = context.app.settings
    var on by remember { mutableStateOf(s.saveBattery) }
    ListItem(
        headlineContent = { Text("Save battery") },
        supportingContent = {
            Text("With the screen off and not charging: a ping every 10 s, HTTP every minute. GPS off while the phone stays in one place.")
        },
        trailingContent = {
            Switch(on, {
                on = it
                s.saveBattery = it
                if (s.running) {
                    ProbeService.stop(context)
                    ProbeService.start(context)
                }
            })
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    )
}

/** Android only lets the GPS start by itself after a restart with "Allow all the time". */
@Composable
private fun StartWithPhone() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(BootReceiver.canStartAlone(context)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    ListItem(
        headlineContent = { Text("Start with the phone") },
        supportingContent = {
            Text(
                if (allowed) "Measuring resumes by itself after a restart"
                else "Needs location \"Allow all the time\". Otherwise a notification asks you to open the app after a restart."
            )
        },
        trailingContent = {
            if (!allowed) TextButton(onClick = { ask.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) }) { Text("Allow") }
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    )
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        content = content,
    )
}
