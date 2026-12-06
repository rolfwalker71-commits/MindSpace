package ch.rolfwalker.mindspace.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Re-arms everything that doesn't survive a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        ScreenshotWatch.schedule(ctx)
        Reminders.rearm(ctx)
        DailySummary.schedule(ctx)
        WeeklySummary.schedule(ctx)
    }
}
