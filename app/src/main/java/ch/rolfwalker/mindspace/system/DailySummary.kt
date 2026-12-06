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
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.Entry
import ch.rolfwalker.mindspace.core.REMINDER_SCHEDULED
import ch.rolfwalker.mindspace.core.Reminder
import ch.rolfwalker.mindspace.core.Settings
import ch.rolfwalker.mindspace.core.Store
import java.time.ZonedDateTime

/** The day at a glance, built locally from stored data and the selected calendars. No AI call. */
data class Today(
    val openTasks: List<Pair<Entry, String>>,
    val dueReminders: List<Pair<Entry, Reminder>>,
    val newEntries: List<Entry>,
    val events: List<CalendarAccess.Found>,
) {
    val isEmpty get() = openTasks.isEmpty() && dueReminders.isEmpty() && newEntries.isEmpty() && events.isEmpty()
}

object DailySummary {
    private const val ACTION = "ch.rolfwalker.mindspace.DAILY"
    private const val NOTIF_ID = 90001

    fun build(ctx: Context): Today {
        val now = ZonedDateTime.now(CalendarAccess.ZONE)
        val dayStart = now.toLocalDate().atStartOfDay(CalendarAccess.ZONE)
        val dayEnd = dayStart.plusDays(1).toInstant().toEpochMilli()
        val sinceYesterday = dayStart.minusDays(1).toInstant().toEpochMilli()
        val entries = Store.entries.toList()
        return Today(
            openTasks = entries.flatMap { e -> e.tasks.filter { it !in e.doneTasks }.map { e to it } },
            // due today or overdue and still open
            dueReminders = entries.flatMap { e -> e.reminders.filter { it.state == REMINDER_SCHEDULED && it.at < dayEnd }.map { e to it } }
                .sortedBy { it.second.at },
            newEntries = entries.filter { it.createdAt >= sinceYesterday },
            events = CalendarAccess.eventsBetween(ctx, dayStart.toInstant().toEpochMilli(), dayEnd),
        )
    }

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = pending(ctx)
        am.cancel(pi)
        if (!Settings.dailyEnabled(ctx)) return
        val m = Settings.dailyMinutes(ctx)
        var at = ZonedDateTime.now(CalendarAccess.ZONE).withHour(m / 60).withMinute(m % 60).withSecond(0).withNano(0)
        if (!at.isAfter(ZonedDateTime.now(CalendarAccess.ZONE))) at = at.plusDays(1)
        val ms = at.toInstant().toEpochMilli()
        runCatching {
            if (Reminders.canScheduleExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        }
    }

    private fun pending(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 0, Intent(ctx, DailyReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    internal fun post(ctx: Context) {
        if (!Notifier.canPost(ctx)) return
        val t = build(ctx)
        val lines = buildList {
            t.events.take(4).forEach { add("${CalendarAccess.format(it.start).takeLast(5)}  ${it.title}") }
            if (t.dueReminders.isNotEmpty()) add("${t.dueReminders.size} Erinnerung(en) fällig")
            if (t.openTasks.isNotEmpty()) add("${t.openTasks.size} offene Aufgabe(n)")
            if (t.newEntries.isNotEmpty()) add("${t.newEntries.size} neue Einträge seit gestern")
        }
        val text = if (lines.isEmpty()) "Heute ist nichts offen." else lines.joinToString("\n")
        val open = PendingIntent.getActivity(
            ctx, 1, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_SCREEN, "today")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, Notifier.CH_DAILY)
            .setSmallIcon(R.drawable.ic_stat_mind)
            .setContentTitle("Heute in Mind Space")
            .setContentText(lines.firstOrNull() ?: text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(NOTIF_ID, n) }
    }
}

class DailyReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                DailySummary.post(ctx.applicationContext)
                DailySummary.schedule(ctx.applicationContext) // next day
            } finally {
                pending.finish()
            }
        }.start()
    }
}
