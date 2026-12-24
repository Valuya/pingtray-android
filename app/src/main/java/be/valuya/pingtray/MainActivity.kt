package be.valuya.pingtray

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** Where a scanned QR code (or any link) wants the positions sent: nothing changes until the user agrees. */
private data class LaptopLink(val url: String, val token: String, val fingerprint: String)

class MainActivity : ComponentActivity() {
    private var pendingLink by mutableStateOf<LaptopLink?>(null)

    private var explaining by mutableStateOf(false)

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (app.settings.running) ProbeService.start(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // not again when the screen turns
        if (savedInstanceState == null) handle(intent)
        val located = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (located) askPermissions() else explaining = true
        // the app is always dark: light icons in the system bars, whatever the phone's theme
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContent {
            PingtrayApp()
            pendingLink?.let { link -> PingtrayTheme { ConfirmLink(link) } }
            if (explaining) PingtrayTheme { ExplainLocation() }
        }
    }

    private fun askPermissions() = permissions.launch(arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.POST_NOTIFICATIONS,
    ))

    /** What is recorded and where it goes, before Android asks. */
    @Composable
    private fun ExplainLocation() {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Your location") },
            text = {
                Text(
                    "pingtray collects location data to show where your connection was good or bad on a map, " +
                        "even when the app is closed or not in use.\n\n" +
                        "It stays on this phone. It is sent only to your own computer, and only if you set that up. " +
                        "A notification is shown the whole time, and Settings can stop it."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    explaining = false
                    askPermissions()
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { explaining = false }) { Text("Not now") } },
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** pingtray://config?url=…&token=…&cert=…, from the QR code in pingtray's settings on the laptop. */
    private fun handle(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme != "pingtray" || uri.host != "config") return
        val url = uri.getQueryParameter("url")
        if (url.isNullOrBlank()) {
            Toast.makeText(this, "This link has no laptop address", Toast.LENGTH_LONG).show()
            return
        }
        val fingerprint = parseFingerprint(uri.getQueryParameter("cert"))
        if (fingerprint == null) {
            Toast.makeText(this, "Update pingtray on the computer first (0.2 or later)", Toast.LENGTH_LONG).show()
            return
        }
        pendingLink = LaptopLink(completeLaptopUrl(url), uri.getQueryParameter("token").orEmpty(), fingerprint)
    }

    /** Any web page can open such a link, and it decides who gets the phone's positions: always ask. */
    @Composable
    private fun ConfirmLink(link: LaptopLink) {
        AlertDialog(
            onDismissRequest = { pendingLink = null },
            title = { Text("Send this phone's positions?") },
            text = {
                Text(
                    "They will be sent continuously, encrypted, to:\n\n${link.url}\n\n" +
                        "Only accept if you just scanned the QR code shown by pingtray on your own computer."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    app.settings.laptopUrl = link.url
                    app.settings.laptopToken = link.token
                    app.settings.laptopFingerprint = link.fingerprint
                    ProbeService.paired.value++
                    pendingLink = null
                }) { Text("Send") }
            },
            dismissButton = { TextButton(onClick = { pendingLink = null }) { Text("Cancel") } },
        )
    }
}

private enum class Screen(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Graph("Graph", Icons.Rounded.ShowChart),
    Map("Map", Icons.Rounded.Map),
    Notes("Notes", Icons.Rounded.EditNote),
    Settings("Settings", Icons.Rounded.Settings),
}

@Composable
fun PingtrayApp() {
    PingtrayTheme {
        var screen by rememberSaveable { mutableStateOf(Screen.Graph) }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            bottomBar = {
                NavigationBar {
                    Screen.entries.forEach { s ->
                        NavigationBarItem(
                            selected = screen == s,
                            onClick = { screen = s },
                            icon = { Icon(s.icon, contentDescription = null) },
                            label = { Text(s.label) },
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (screen) {
                    Screen.Graph -> GraphScreen()
                    Screen.Map -> MapScreen()
                    Screen.Notes -> NotesScreen()
                    Screen.Settings -> SettingsScreen()
                }
            }
        }
    }
}
