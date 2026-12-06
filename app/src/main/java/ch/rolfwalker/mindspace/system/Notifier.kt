package ch.rolfwalker.mindspace.system

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object Notifier {
    const val CH_SCREENSHOT = "screenshots"
    const val CH_REMINDER = "reminders"
    const val CH_DAILY = "daily"
    const val CH_WEEKLY = "weekly"

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_SCREENSHOT, "Screenshots", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "Rückfrage, ob ein neuer Screenshot abgelegt werden soll" })
        nm.createNotificationChannel(NotificationChannel(CH_REMINDER, "Erinnerungen", NotificationManager.IMPORTANCE_HIGH)
            .apply { description = "Erinnerungen an Fristen und Zeitpunkte" })
        nm.createNotificationChannel(NotificationChannel(CH_DAILY, "Tägliche Zusammenfassung", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "Aufgaben, Erinnerungen und Termine des Tages" })
        nm.createNotificationChannel(NotificationChannel(CH_WEEKLY, "Wochenvorschau", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "Sonntagabend: Termine und Engpässe der kommenden Woche" })
    }

    fun canPost(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Permissions to ask when the user switches on a feature that posts notifications. */
    fun notificationPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()
}
