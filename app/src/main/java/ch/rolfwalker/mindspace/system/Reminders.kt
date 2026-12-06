package ch.rolfwalker.mindspace.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ch.rolfwalker.mindspace.MainActivity
import ch.rolfwalker.mindspace.R
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.REMINDER_DONE
import ch.rolfwalker.mindspace.core.REMINDER_SCHEDULED
import ch.rolfwalker.mindspace.core.Reminder
import ch.rolfwalker.mindspace.core.Settings
import ch.rolfwalker.mindspace.core.Store
import java.time.ZonedDateTime
import java.util.UUID

/**
 * Local reminders without a calendar event. Alarms go through AlarmManager (exact if the user allowed
 * exact alarms, otherwise inexact but still while idle) and are re-armed after a reboot.
 */
object Reminders {
    const val ACTION_ALARM = "ch.rolfwalker.mindspace.REMINDER_ALARM"
    const val ACTION_DONE = "ch.rolfwalker.mindspace.REMINDER_DONE"
    const val ACTION_HOUR = "ch.rolfwalker.mindspace.REMINDER_HOUR"
    const val ACTION_TOMORROW = "ch.rolfwalker.mindspace.REMINDER_TOMORROW"
    private const val HOUR_MS = 60 * 60 * 1000L

    fun canScheduleExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Creates a reminder for an entry and arms it. */
    fun add(ctx: Context, entryId: String, title: String, at: Long): Reminder {
        val r = Reminder(id = UUID.randomUUID().toString(), title = title.trim(), at = at)
        Store.update(entryId) { it.copy(reminders = it.reminders + r) }
        arm(ctx, entryId, r)
        return r
    }

    fun reschedule(ctx: Context, entryId: String, reminderId: String, at: Long) {
        var updated: Reminder? = null
        Store.update(entryId) { e ->
            e.copy(reminders = e.reminders.map {
                if (it.id == reminderId) it.copy(at = at, state = REMINDER_SCHEDULED).also { r -> updated = r } else it
            })
        }
        updated?.let { arm(ctx, entryId, it) }
        NotificationManagerCompat.from(ctx).cancel(reminderId.hashCode())
    }

    fun markDone(ctx: Context, entryId: String, reminderId: String) {
        Store.update(entryId) { e -> e.copy(reminders = e.reminders.map { if (it.id == reminderId) it.copy(state = REMINDER_DONE) else it }) }
        cancelAlarm(ctx, entryId, reminderId)
        NotificationManagerCompat.from(ctx).cancel(reminderId.hashCode())
    }

    fun remove(ctx: Context, entryId: String, reminderId: String) {
        Store.update(entryId) { e -> e.copy(reminders = e.reminders.filter { it.id != reminderId }) }
        cancelAlarm(ctx, entryId, reminderId)
        NotificationManagerCompat.from(ctx).cancel(reminderId.hashCode())
    }

    /** After a reboot or update: arm all open reminders again (overdue ones fire right away). */
    fun rearm(ctx: Context) {
        val now = System.currentTimeMillis()
        Store.entries.toList().forEach { e ->
            e.reminders.filter { it.state == REMINDER_SCHEDULED }.forEach { r ->
                arm(ctx, e.id, if (r.at < now) r.copy(at = now + 5_000) else r)
            }
        }
    }

    private fun alarmIntent(ctx: Context, entryId: String, reminderId: String) = PendingIntent.getBroadcast(
        ctx, reminderId.hashCode(),
        Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_ALARM)
            .putExtra("entry", entryId).putExtra("reminder", reminderId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun arm(ctx: Context, entryId: String, r: Reminder) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = alarmIntent(ctx, entryId, r.id)
        runCatching {
            if (canScheduleExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, pi)
        }
    }

    private fun cancelAlarm(ctx: Context, entryId: String, reminderId: String) {
        ctx.getSystemService(AlarmManager::class.java).cancel(alarmIntent(ctx, entryId, reminderId))
    }

    fun tomorrowMorning(): Long =
        ZonedDateTime.now(CalendarAccess.ZONE).plusDays(1).withHour(9).withMinute(0).withSecond(0).withNano(0).toInstant().toEpochMilli()

    fun plusHour(): Long = System.currentTimeMillis() + HOUR_MS

    internal fun notifyDue(ctx: Context, entryId: String, reminderId: String) {
        if (!Notifier.canPost(ctx)) return
        val r = Store.get(entryId)?.reminders?.firstOrNull { it.id == reminderId } ?: return
        if (r.state != REMINDER_SCHEDULED) return
        fun action(action: String) = PendingIntent.getBroadcast(
            ctx, (action + reminderId).hashCode(),
            Intent(ctx, ReminderReceiver::class.java).setAction(action).putExtra("entry", entryId).putExtra("reminder", reminderId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val open = PendingIntent.getActivity(
            ctx, reminderId.hashCode(),
            Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, entryId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, Notifier.CH_REMINDER)
            .setSmallIcon(R.drawable.ic_stat_mind)
            .setContentTitle(r.title.ifBlank { "Erinnerung" })
            .setContentText(Store.get(entryId)?.title.orEmpty())
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, "Erledigt", action(ACTION_DONE))
            .addAction(0, "+1 Std.", action(ACTION_HOUR))
            .addAction(0, "Morgen", action(ACTION_TOMORROW))
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(reminderId.hashCode(), n) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val entry = intent.getStringExtra("entry") ?: return
        val id = intent.getStringExtra("reminder") ?: return
        when (intent.action) {
            Reminders.ACTION_ALARM -> Reminders.notifyDue(ctx, entry, id)
            Reminders.ACTION_DONE -> Reminders.markDone(ctx, entry, id)
            Reminders.ACTION_HOUR -> Reminders.reschedule(ctx, entry, id, Reminders.plusHour())
            Reminders.ACTION_TOMORROW -> Reminders.reschedule(ctx, entry, id, Reminders.tomorrowMorning())
        }
    }
}
