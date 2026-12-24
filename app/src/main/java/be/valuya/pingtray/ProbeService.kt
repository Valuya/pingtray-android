package be.valuya.pingtray

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress

/**
 * Measures in the background: pings and HTTP probes to each destination,
 * the phone's GPS, and sends positions to pingtray on the laptop. Shows a
 * permanent notification with the current latency and a mini graph.
 */
class ProbeService : LifecycleService() {
    private lateinit var conditions: Conditions
    private var positions: Positions? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Connection status", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
        )
        try {
            startForeground(NOTIFICATION, notification(null), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (e: SecurityException) {
            // no location permission, or restarted by Android without "Allow all the time"
            BootReceiver.askToOpen(this)
            stopSelf()
            return
        }
        nm.cancel(BootReceiver.NOTIFICATION)
        conditions = Conditions(this).also { it.start() }
        positions = Positions(this) { fix, now ->
            lifecycleScope.launch(Dispatchers.IO) {
                app.db.insertFix(fix)
                if (now) conditions.sendNow.value++
            }
        }.also { it.start() }
        val settings = app.settings
        for (t in settings.targets) {
            lifecycleScope.launch(Dispatchers.IO) { pingLoop(t) }
            if (t.http != null) lifecycleScope.launch(Dispatchers.IO) { httpLoop(t) }
        }
        lifecycleScope.launch(Dispatchers.IO) { uploadLoop() }
        lifecycleScope.launch(Dispatchers.IO) { notificationLoop() }
        lifecycleScope.launch(Dispatchers.IO) {
            app.db.purgeBefore(System.currentTimeMillis() - 180L * 86_400_000, keepUnsent = settings.laptopUrl.isNotBlank())
        }
    }

    override fun onDestroy() {
        positions?.let {
            it.stop()
            conditions.stop()
        }
        super.onDestroy()
    }

    private suspend fun pingLoop(t: Target) {
        val s = app.settings
        val period = (s.intervalSecs * 1000).toLong()
        var addr: InetAddress? = null
        var resolvedAt = 0L
        while (lifecycleScope.isActive) {
            val tick = System.currentTimeMillis()
            if (addr == null || tick - resolvedAt > 300_000) {
                addr = runCatching { InetAddress.getByName(t.host) }.getOrNull()
                resolvedAt = tick
            }
            val rtt = addr?.let { Icmp.ping(it, minOf(s.timeoutMs, (period * 0.9).toInt())) }
            app.db.insertSample(t.name, "ping", tick, rtt)
            conditions.awaitTick(period, Pace.SLOW_PING_MS)
        }
    }

    private suspend fun httpLoop(t: Target) {
        val s = app.settings
        val period = (s.httpIntervalSecs * 1000).toLong()
        while (lifecycleScope.isActive) {
            val tick = System.currentTimeMillis()
            val result = HttpProbe.probe(t.http!!, minOf(s.httpTimeoutMs, (period * 0.9).toInt()))
            app.db.insertSample(t.name, "http", tick, result?.first?.total?.let { (it * 1000).toLong() })
            result?.let { (p, status) -> app.db.insertHttp(t.name, tick, p, status) }
            conditions.awaitTick(period, Pace.SLOW_HTTP_MS)
        }
    }

    /** Positions to pingtray on the laptop, in OwnTracks' format; queued while unreachable. */
    private suspend fun uploadLoop() {
        var laptop: LaptopTls? = null
        var laptopFor: Pair<String, String?>? = null
        var failures = 0
        var greeted = paired.value
        while (lifecycleScope.isActive) {
            val s = app.settings
            val sendAsked = conditions.sendNow.value
            val pairing = paired.value
            if (pairing != greeted) failures = 0
            if (s.laptopUrl.isNotBlank()) {
                // just set up: send something even if nothing is new, the computer waits for it
                val batch = app.db.unsentFixes(500).ifEmpty { if (pairing != greeted) listOfNotNull(app.db.lastFix()) else emptyList() }
                if (batch.isNotEmpty()) {
                    val body = JSONArray(batch.map { f ->
                        JSONObject().put("_type", "location").put("tst", f.ts / 1000).put("lat", f.lat).put("lon", f.lon).apply {
                            f.acc?.let { put("acc", it.toDouble()) }
                            f.alt?.let { put("alt", it) }
                            f.speed?.let { put("vel", it * 3.6) }
                        }
                    }).toString()
                    val address = s.laptopUrl to s.laptopFingerprint
                    if (address != laptopFor) {
                        laptop = LaptopTls.of(address.first, address.second)
                        laptopFor = address
                    }
                    val auth = Base64.encodeToString("pingtray:${s.laptopToken}".toByteArray(), Base64.NO_WRAP)
                    val answer = laptop?.let { to ->
                        runCatching {
                            val request = Request.Builder().url(to.url)
                                .header("Authorization", "Basic $auth")
                                .header("User-Agent", "pingtray-android/${BuildConfig.VERSION_NAME}")
                                .post(body.toRequestBody("application/json".toMediaType()))
                                .build()
                            to.client.newCall(request).execute().use { it.code }
                        }
                    }
                    val status = answer?.getOrNull()
                    val ok = status in 200..299
                    lastUpload = when {
                        answer == null && s.laptopFingerprint == null -> "Nothing is sent before it can be encrypted: scan the QR code of pingtray 0.2 or later"
                        answer == null -> "laptop URL not valid"
                        ok -> "Sent ${batch.size}, encrypted"
                        status == 401 -> "Token refused: scan the QR code again"
                        status != null -> "laptop answered with error $status"
                        LaptopTls.isStranger(answer.exceptionOrNull()) -> "Another device answered at this address, nothing was sent. If you reinstalled pingtray, scan the QR code again"
                        else -> "laptop not reachable"
                    }
                    if (ok) {
                        app.db.markSent(batch.last().ts)
                        failures = 0
                        greeted = pairing
                        continue
                    }
                    failures++
                }
            }
            // sooner when the screen comes on or on another network: the laptop may be there
            val network = conditions.network.value
            val full = conditions.full.value
            withTimeoutOrNull(Pace.uploadDelay(failures, full)) {
                combine(conditions.network, conditions.full, conditions.sendNow, paired) { n, f, asked, p ->
                    n != network || (f && !full) || asked != sendAsked || p != pairing
                }.first { it }
            }
            if (conditions.network.value != network || (conditions.full.value && !full)) failures = 0
        }
    }

    private suspend fun notificationLoop() {
        val nm = getSystemService(NotificationManager::class.java)
        var last: String? = null
        while (lifecycleScope.isActive) {
            // nobody looks at it with the screen off
            conditions.screenOn.first { it }
            val status = Status.compute(this)
            // only when something visible changed
            if (status.signature != last) {
                nm.notify(NOTIFICATION, notification(status))
                last = status.signature
            }
            delay(5_000)
        }
    }

    private fun notification(status: Status?): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setContentTitle(status?.title ?: "pingtray")
            .setContentText(status?.text ?: "starting…")
        status?.graph?.let { g ->
            b.setLargeIcon(g)
            b.style = Notification.BigPictureStyle().bigPicture(g).setSummaryText(status.text)
        }
        return b.build()
    }

    companion object {
        const val CHANNEL = "status"
        const val NOTIFICATION = 1
        /** How the last upload went; shown in the settings. */
        var lastUpload by mutableStateOf<String?>(null)
            private set

        /** Counts the computers accepted from a QR code: each one gets a position at once. */
        val paired = MutableStateFlow(0)

        fun start(context: Context) {
            // Android kills an app whose location service starts without that permission
            val located = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                .any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
            if (!located) return
            context.startForegroundService(Intent(context, ProbeService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ProbeService::class.java))
        }
    }
}
