package ch.rolfwalker.mindspace.core

import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * Agenda (calendar + entries for the coming days), computed locally from the read calendars and the stored entries.
 * No AI call in here: conflicts, load and free windows are plain arithmetic.
 */
object Agenda {
    sealed interface Row { val time: Long }

    data class EventRow(
        val ev: CalendarAccess.Found,
        val docs: List<Entry>,
        val overlaps: List<CalendarAccess.Found>,
        val duplicateOf: CalendarAccess.Found?,
        val openTasks: Int,
    ) : Row { override val time get() = ev.start }

    data class ReminderRow(val entry: Entry, val reminder: Reminder) : Row { override val time get() = reminder.at }

    data class DeadlineRow(val entry: Entry, val date: LocalDate) : Row {
        override val time get() = date.atTime(9, 0).atZone(CalendarAccess.ZONE).toInstant().toEpochMilli()
    }

    data class Day(
        val date: LocalDate,
        val rows: List<Row>,
        val busyMinutes: Int,
        /** Largest free window between 08:00 and 20:00 (start, end) of at least the set minimum, or null. */
        val free: Pair<Long, Long>?,
    ) {
        val events get() = rows.filterIsInstance<EventRow>()
        val conflicts get() = events.count { it.overlaps.isNotEmpty() || it.duplicateOf != null }
        /** More than six hours booked counts as a full day. */
        val full get() = busyMinutes >= 360
    }

    data class Missing(val entry: Entry, val ev: EventSuggestion, val start: Long)

    /** Entries linked to this event, by id or (after a sync changed ids) by similar title near the start. */
    fun docsFor(ctx: Context, ev: CalendarAccess.Found): List<Entry> =
        Store.entries.filter { e ->
            !AppLock.hides(ctx, e) && e.linkedEvents.any { l ->
                l.eventId == ev.eventId || (CalendarAccess.similar(l.title, ev.title) && kotlin.math.abs(l.start - ev.start) <= 2 * 3600_000L)
            }
        }

    /** The dates an event covers. All-day events come as UTC or local midnights depending on the provider. */
    fun datesOf(f: CalendarAccess.Found): List<LocalDate> {
        val zone = CalendarAccess.ZONE
        val s: LocalDate
        val lastExclusive: LocalDate
        if (f.allDay) {
            val utc = Instant.ofEpochMilli(f.start).atZone(ZoneOffset.UTC)
            val useUtc = utc.toLocalTime() == LocalTime.MIDNIGHT && Instant.ofEpochMilli(f.start).atZone(zone).toLocalTime() != LocalTime.MIDNIGHT
            val z = if (useUtc) ZoneOffset.UTC else zone
            s = Instant.ofEpochMilli(f.start).atZone(z).toLocalDate()
            lastExclusive = Instant.ofEpochMilli(maxOf(f.end, f.start + 1)).atZone(z).toLocalDate().let { if (it.isAfter(s)) it else s.plusDays(1) }
        } else {
            s = Instant.ofEpochMilli(f.start).atZone(zone).toLocalDate()
            val endDate = Instant.ofEpochMilli(maxOf(f.end - 1, f.start)).atZone(zone).toLocalDate()
            lastExclusive = endDate.plusDays(1)
        }
        return generateSequence(s) { it.plusDays(1) }.takeWhile { it.isBefore(lastExclusive) }.take(31).toList()
    }

    private fun startOf(d: LocalDate) = d.atStartOfDay(CalendarAccess.ZONE).toInstant().toEpochMilli()

    /**
     * [days] days from [from]. [calendars] limits the events to these calendar ids (null = all read calendars).
     * [forAi] drops entries that must not leave the device and rows of locked support entries.
     */
    fun build(ctx: Context, from: LocalDate, days: Int, calendars: Set<Long>? = null, forAi: Boolean = false): List<Day> {
        val zone = CalendarAccess.ZONE
        val fromMs = startOf(from)
        val toMs = startOf(from.plusDays(days.toLong()))
        val events = CalendarAccess.eventsBetween(ctx, fromMs, toMs).filter { calendars == null || it.calendarId in calendars }
        val minFree = Settings.freeMinutes(ctx) * 60_000L
        fun visible(e: Entry) = !AppLock.hides(ctx, e) && !(forAi && SupportNotes.localOnly(ctx, e))
        val now = System.currentTimeMillis()

        return (0 until days).map { i ->
            val date = from.plusDays(i.toLong())
            val dayStart = startOf(date)
            val dayEnd = startOf(date.plusDays(1))
            val today = events.filter { date in datesOf(it) }.sortedWith(compareBy({ !it.allDay }, { it.start }))
            val timed = today.filter { !it.allDay }

            val evRows = today.map { ev ->
                val dup = if (ev.allDay) null else timed.firstOrNull {
                    it.eventId != ev.eventId && kotlin.math.abs(it.start - ev.start) <= 5 * 60_000L && CalendarAccess.similar(it.title, ev.title)
                }
                val overlaps = if (ev.allDay) emptyList() else timed.filter {
                    it.eventId != ev.eventId && it != dup && it.start < ev.end && it.end > ev.start &&
                        !(kotlin.math.abs(it.start - ev.start) <= 5 * 60_000L && CalendarAccess.similar(it.title, ev.title))
                }
                val docs = docsFor(ctx, ev).filter(::visible)
                EventRow(ev, docs, overlaps, dup, docs.sumOf { e -> e.tasks.count { it !in e.doneTasks } })
            }
            val reminders = Store.entries.filter(::visible).flatMap { e ->
                e.reminders.filter { it.state == REMINDER_SCHEDULED && it.at in dayStart until dayEnd }.map { ReminderRow(e, it) }
            }
            val deadlines = Store.entries.filter(::visible).mapNotNull { e ->
                val d = e.receipt?.zahlungsfrist?.let { parseReceiptDate(it) }
                if (d == date) DeadlineRow(e, d) else null
            }
            val rows: List<Row> = (evRows + reminders + deadlines).sortedBy { it.time }

            // busy minutes: union of the timed events clipped to the day
            var busy = 0L
            var cursor = dayStart
            for (b in timed.sortedBy { it.start }) {
                val s = maxOf(b.start, dayStart, cursor)
                val e = minOf(b.end, dayEnd)
                if (e > s) { busy += e - s; cursor = e }
            }
            // largest free window 08:00-20:00, not in the past
            val open = maxOf(date.atTime(8, 0).atZone(zone).toInstant().toEpochMilli(), now)
            val close = date.atTime(20, 0).atZone(zone).toInstant().toEpochMilli()
            var best: Pair<Long, Long>? = null
            if (close > open) {
                var c = open
                for (b in timed.sortedBy { it.start }) {
                    if (b.end <= c || b.start >= close) continue
                    if (b.start - c >= minFree && (best == null || b.start - c > best!!.second - best!!.first)) best = c to b.start
                    c = maxOf(c, b.end)
                }
                if (close - c >= minFree && (best == null || close - c > best!!.second - best!!.first)) best = c to close
            }
            Day(date, rows, (busy / 60_000L).toInt(), best)
        }
    }

    /** Events recognised in entries within the next [withinDays] days that are neither linked nor in the calendar yet. */
    fun missing(ctx: Context, withinDays: Int = 30): List<Missing> {
        if (!CalendarAccess.hasPermission(ctx)) return emptyList()
        val now = System.currentTimeMillis()
        val until = now + withinDays * 86_400_000L
        val out = mutableListOf<Missing>()
        for (e in Store.entries) {
            if (AppLock.hides(ctx, e)) continue
            for (ev in e.events) {
                val start = CalendarAccess.parseIso(ev.start) ?: continue
                if (start !in now..until) continue
                if (e.linkedEvents.any { CalendarAccess.similar(it.title, ev.titel) && kotlin.math.abs(it.start - start) <= 2 * 3600_000L }) continue
                if (CalendarAccess.match(ctx, ev).status == CalendarAccess.Status.EXISTING) continue
                out += Missing(e, ev, start)
            }
        }
        return out.sortedBy { it.start }
    }

    /** One line for the Sunday notification: the coming seven days at a glance. */
    fun weekLine(ctx: Context, from: LocalDate): String {
        val days = build(ctx, from, 7)
        val events = days.sumOf { d -> d.events.size }
        if (events == 0 && days.all { it.rows.isEmpty() }) return "Die Woche ist frei."
        val conflicts = days.sumOf { it.conflicts }
        val busiest = days.filter { it.events.isNotEmpty() }.maxByOrNull { it.busyMinutes }
        return buildList {
            add("$events Termine")
            busiest?.let { add("meiste Last am " + dayName(it.date)) }
            if (conflicts > 0) add("$conflicts Überschneidung(en)")
        }.joinToString(" · ")
    }

    fun dayName(d: LocalDate): String =
        d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.GERMAN) + " " + "%02d.%02d.".format(d.dayOfMonth, d.monthValue)
}
