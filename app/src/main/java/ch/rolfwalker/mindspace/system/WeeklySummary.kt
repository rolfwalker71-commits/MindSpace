package ch.rolfwalker.mindspace.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ch.rolfwalker.mindspace.MainActivity
import ch.rolfwalker.mindspace.R
import ch.rolfwalker.mindspace.core.Agenda
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.Settings
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/** Sunday evening (18:00): a local preview of the coming week, built from the read calendars. No AI call. */
object WeeklySummary {
    private const val ACTION = "ch.rolfwalker.mindspace.WEEKLY"
    private const val NOTIF_ID = 90002
    private const val HOUR = 18

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = pending(ctx)
        am.cancel(pi)
        if (!Settings.weeklyEnabled(ctx)) return
        val now = ZonedDateTime.now(CalendarAccess.ZONE)
        var at = now.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).withHour(HOUR).withMinute(0).withSecond(0).withNano(0)
        if (!at.isAfter(now)) at = at.plusWeeks(1)
        val ms = at.toInstant().toEpochMilli()
        runCatching {
            if (Reminders.canScheduleExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        }
    }

    private fun pending(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 2, Intent(ctx, WeeklyReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal fun post(ctx: Context) {
        if (!Notifier.canPost(ctx)) return
        val monday = ZonedDateTime.now(CalendarAccess.ZONE).toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        val text = Agenda.weekLine(ctx, monday)
        val open = PendingIntent.getActivity(
            ctx, 3, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, "agenda")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, Notifier.CH_WEEKLY)
            .setSmallIcon(R.drawable.ic_stat_mind)
            .setContentTitle("Die kommende Woche")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text + "\nTippen öffnet die Agenda."))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(NOTIF_ID, n) }
    }
}

class WeeklyReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                WeeklySummary.post(ctx.applicationContext)
                WeeklySummary.schedule(ctx.applicationContext)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
