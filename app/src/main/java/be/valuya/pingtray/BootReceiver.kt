package be.valuya.pingtray

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log

/** Resumes the measurements after the phone restarts or the app is updated. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!context.app.settings.running) return
        // Android lets a service use the GPS from here only with "Allow all the time"
        if (canStartAlone(context)) ProbeService.start(context) else askToOpen(context)
    }

    companion object {
        private const val CHANNEL = "resume"
        const val NOTIFICATION = 2

        /** Not in the Google Play build, see app/build.gradle.kts. */
        fun canAskToStartAlone(context: Context) =
            Manifest.permission.ACCESS_BACKGROUND_LOCATION in context.packageManager
                .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()

        fun canStartAlone(context: Context) =
            context.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

        /** Better a notification to tap than days without measurements, unnoticed. */
        fun askToOpen(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Measurements stopped", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            nm.notify(
                NOTIFICATION,
                Notification.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat)
                    .setContentTitle("pingtray is not measuring")
                    .setContentText("Tap to resume the measurements.")
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build(),
            )
            Log.i("pingtray", "not allowed to start alone, asked to open")
        }
    }
}
