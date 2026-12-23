package be.valuya.pingtray

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.os.BatteryManager
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Screen, charger and network, as they change: what [Pace] depends on. */
class Conditions(private val context: Context) {
    val screenOn = MutableStateFlow(context.getSystemService(PowerManager::class.java).isInteractive)
    val full = MutableStateFlow(true)
    /** Counts the networks joined: a new one may reach the laptop. */
    val network = MutableStateFlow(0)
    /** Counts the positions to send without waiting for the next round. */
    val sendNow = MutableStateFlow(0)
    private var charging = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0).let { it != null && it != 0 }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON -> screenOn.value = true
                Intent.ACTION_SCREEN_OFF -> screenOn.value = false
                Intent.ACTION_POWER_CONNECTED -> charging = true
                Intent.ACTION_POWER_DISCONNECTED -> charging = false
            }
            update()
        }
    }
    private val networks = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(n: Network) { network.value++ }
    }

    fun start() {
        update()
        context.registerReceiver(receiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        })
        context.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(networks)
    }

    fun stop() {
        context.unregisterReceiver(receiver)
        context.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(networks)
    }

    private fun update() {
        full.value = Pace.full(context.app.settings.saveBattery, screenOn.value, charging)
    }

    /** Waits for the next common tick, or less when full speed comes back. */
    suspend fun awaitTick(chosenMs: Long, slowMs: Long) {
        val wasFull = full.value
        val wait = Pace.untilNextTick(System.currentTimeMillis(), Pace.period(chosenMs, slowMs, wasFull))
        withTimeoutOrNull(wait) { full.first { it && !wasFull } }
    }
}
