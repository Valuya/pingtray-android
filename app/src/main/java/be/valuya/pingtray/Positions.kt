package be.valuya.pingtray

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat

/**
 * The phone's positions: a GPS fix every 3 s on the move. After 5 minutes in one
 * place the GPS is switched off; the phone's motion sensor, which costs next to
 * nothing, or a network position somewhere else switches it back on. Meanwhile
 * the known position is recorded again every 5 minutes, so that the laptop knows
 * that it still holds.
 * Everything here runs on the main thread.
 */
class Positions(private val context: Context, private val onFix: (fix: Fix, sendNow: Boolean) -> Unit) {
    private val locations = context.getSystemService(LocationManager::class.java)
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val motion: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION)
    private val handler = Handler(Looper.getMainLooper())
    private val stillness = Stillness()
    private val listener = LocationListener { onLocation(it) }
    private var lastFixTs = 0L
    private var started = false
    private var resting = false
    /** Last position given to [onFix], of any kind. */
    private var lastRecorded = 0L

    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val wakeLock = context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pingtray:heartbeat").apply { setReferenceCounted(false) }
    private val heartbeat = PendingIntent.getBroadcast(
        context, 0, Intent(HEARTBEAT).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
    private val onHeartbeat = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            if (!resting) return
            nextHeartbeat()
            // location switched off: we no longer know
            if (!locations.isLocationEnabled) return
            val now = System.currentTimeMillis()
            val fix = stillness.heartbeat(now, lastRecorded) ?: return
            wakeLock.acquire(SEND_MS)
            lastRecorded = now
            onFix(fix, true)
        }
    }

    private val onMotion = object : TriggerEventListener() {
        override fun onTrigger(event: TriggerEvent) {
            if (resting) track()
        }
    }
    private val check = object : Runnable {
        override fun run() {
            if (!resting && context.app.settings.saveBattery && motion != null && stillness.still(System.currentTimeMillis())) rest()
            handler.postDelayed(this, 60_000)
        }
    }

    fun start() {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return
        ContextCompat.registerReceiver(context, onHeartbeat, IntentFilter(HEARTBEAT), ContextCompat.RECEIVER_NOT_EXPORTED)
        started = true
        track()
        handler.postDelayed(check, 60_000)
    }

    fun stop() {
        if (!started) return
        started = false
        context.unregisterReceiver(onHeartbeat)
        alarms.cancel(heartbeat)
        handler.removeCallbacks(check)
        locations.removeUpdates(listener)
        motion?.let { sensors.cancelTriggerSensor(onMotion, it) }
    }

    /** An alarm, because timers stop while the phone sleeps. Not exact: Android may delay it to save battery. */
    private fun nextHeartbeat() = alarms.setAndAllowWhileIdle(
        AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + Pace.HEARTBEAT_MS, heartbeat
    )

    private fun track() {
        resting = false
        alarms.cancel(heartbeat)
        stillness.reset(System.currentTimeMillis())
        Log.i("pingtray", "positions: tracking")
        request(LocationManager.GPS_PROVIDER to 3_000L, LocationManager.NETWORK_PROVIDER to 3_000L)
    }

    private fun rest() {
        // without the sensor's agreement, keep tracking
        if (!sensors.requestTriggerSensor(onMotion, motion)) return
        resting = true
        Log.i("pingtray", "positions: resting")
        request(LocationManager.NETWORK_PROVIDER to 300_000L)
        nextHeartbeat()
    }

    @Suppress("MissingPermission") // checked in start()
    private fun request(vararg wanted: Pair<String, Long>) {
        locations.removeUpdates(listener)
        for ((provider, period) in wanted) {
            if (provider in locations.allProviders) {
                locations.requestLocationUpdates(provider, period, 0f, listener, Looper.getMainLooper())
            }
        }
    }

    private fun onLocation(l: Location) {
        // one fix every 3 s at most; GPS wins over network when both report
        if (l.time - lastFixTs < 3_000) return
        if (l.provider == LocationManager.NETWORK_PROVIDER && System.currentTimeMillis() - lastFixTs < 15_000) return
        lastFixTs = l.time
        val fix = Fix(
            l.time, l.latitude, l.longitude,
            if (l.hasAccuracy()) l.accuracy else null,
            if (l.hasAltitude()) l.altitude else null,
            if (l.hasSpeed()) l.speed else null,
        )
        lastRecorded = System.currentTimeMillis()
        onFix(fix, false)
        val moved = stillness.moved(fix, System.currentTimeMillis()) { a, b ->
            FloatArray(1).also { Location.distanceBetween(a.lat, a.lon, b.lat, b.lon, it) }[0]
        }
        if (moved && resting) {
            motion?.let { sensors.cancelTriggerSensor(onMotion, it) }
            track()
        }
    }

    private companion object {
        const val HEARTBEAT = "be.valuya.pingtray.HEARTBEAT"
        /** Awake at most this long to record and send one position. */
        const val SEND_MS = 20_000L
    }
}
