package ch.rolfwalker.mindspace.core

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.CalendarContract.Events as Ev
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Calendar access only via CalendarContract. The CalDAV calendar is synced to the device by DAVx5,
 * so there is no own CalDAV client. Nothing here deletes events.
 */
object CalendarAccess {
    val ZONE: ZoneId = ZoneId.of("Europe/Zurich")
    val DISPLAY: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZONE)
    private val DISPLAY_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZONE)

    /** ± window around the suggested start in which an event counts as "already there" (see PROMPT.md). */
    private const val WINDOW_MS = 2 * 60 * 60 * 1000L
    private const val DEFAULT_DURATION_MS = 60 * 60 * 1000L

    val PERMISSIONS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

    data class CalendarInfo(val id: Long, val name: String, val account: String, val writable: Boolean)

    data class Found(
        val eventId: Long, val title: String, val start: Long, val end: Long, val allDay: Boolean, val calendar: String,
        val place: String = "", val calendarId: Long = 0,
    ) {
        fun whenText(): String = if (allDay) DISPLAY_DAY.format(java.time.Instant.ofEpochMilli(start))
        else DISPLAY.format(java.time.Instant.ofEpochMilli(start))
    }

    enum class Status { EXISTING, CONFLICT, FREE }

    data class Match(val status: Status, val existing: Found? = null, val overlapping: List<Found> = emptyList())

    fun hasPermission(ctx: Context): Boolean = PERMISSIONS.all {
        ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
    }

    fun calendars(ctx: Context): List<CalendarInfo> {
        if (!hasPermission(ctx)) return emptyList()
        val out = mutableListOf<CalendarInfo>()
        val proj = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
        )
        runCatching {
            ctx.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, null, null,
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)?.use { c ->
                while (c.moveToNext()) {
                    out += CalendarInfo(
                        id = c.getLong(0),
                        name = c.getString(1).orEmpty(),
                        account = c.getString(2).orEmpty(),
                        writable = c.getInt(3) >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR,
                    )
                }
            }
        }
        return out
    }

    /** Calendars to read: the user's choice, otherwise all. */
    fun readIds(ctx: Context, all: List<CalendarInfo>): Set<Long> {
        val chosen = Settings.readCalendarIds(ctx)
        return if (chosen == null) all.map { it.id }.toSet() else chosen.intersect(all.map { it.id }.toSet())
    }

    /** Writable calendars the user allowed as targets. */
    fun writeTargets(ctx: Context, all: List<CalendarInfo> = calendars(ctx)): List<CalendarInfo> {
        val allowed = Settings.writeCalendarIds(ctx)
        return all.filter { it.writable && (allowed == null || it.id in allowed) }
    }

    /** Default calendar for new events: the user's choice if still allowed, otherwise the first target. */
    fun writeId(ctx: Context, all: List<CalendarInfo> = calendars(ctx)): Long? {
        val targets = writeTargets(ctx, all)
        val chosen = Settings.writeCalendarId(ctx)
        if (chosen != null && targets.any { it.id == chosen }) return chosen
        return targets.firstOrNull()?.id
    }

    /**
     * Suggests the target calendar for a new event from the AI hint, the event title, the calendar's own
     * keywords and its name. Falls back to the default calendar. Only a suggestion: the preview lets the user change it.
     */
    fun suggestTarget(ctx: Context, ev: EventSuggestion): Long? {
        val targets = writeTargets(ctx)
        val hint = ev.kalenderHinweis.orEmpty().lowercase()
        val text = (hint + " " + ev.titel).lowercase()
        val best = targets.map { cal ->
            val kw = Settings.calendarKeywords(ctx, cal.id).split(',', ';').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            var score = 0
            if (kw.any { text.contains(it) }) score += 3
            if (hint.isNotEmpty() && (similar(cal.name, hint) || cal.name.lowercase().contains(hint))) score += 2
            cal to score
        }.filter { it.second > 0 }.maxByOrNull { it.second }
        return best?.first?.id ?: writeId(ctx)
    }

    /** Events (incl. recurring instances) in the selected calendars between two instants. */
    fun eventsBetween(ctx: Context, from: Long, to: Long): List<Found> =
        if (!hasPermission(ctx)) emptyList() else instances(ctx, from, to, calendars(ctx))

    private fun instances(ctx: Context, from: Long, to: Long, all: List<CalendarInfo>): List<Found> {
        val ids = readIds(ctx, all)
        if (ids.isEmpty()) return emptyList()
        val names = all.associate { it.id to it.name }
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from)
            ContentUris.appendId(it, to)
        }.build()
        val proj = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.EVENT_LOCATION,
        )
        val sel = "${CalendarContract.Instances.CALENDAR_ID} IN (${ids.joinToString(",")})"
        val out = mutableListOf<Found>()
        runCatching {
            ctx.contentResolver.query(uri, proj, sel, null, CalendarContract.Instances.BEGIN)?.use { c ->
                while (c.moveToNext()) {
                    out += Found(
                        eventId = c.getLong(0),
                        title = c.getString(1).orEmpty(),
                        start = c.getLong(2),
                        end = c.getLong(3),
                        allDay = c.getInt(4) == 1,
                        calendar = names[c.getLong(5)].orEmpty(),
                        place = c.getString(6).orEmpty(),
                        calendarId = c.getLong(5),
                    )
                }
            }
        }
        return out
    }

    /** Compares a suggested event with the selected calendars. Returns FREE if the start is unknown. */
    fun match(ctx: Context, ev: EventSuggestion): Match {
        if (!hasPermission(ctx)) return Match(Status.FREE)
        val start = parseIso(ev.start) ?: return Match(Status.FREE)
        val end = (parseIso(ev.ende) ?: (start + DEFAULT_DURATION_MS)).coerceAtLeast(start + 1)
        val near = instances(ctx, start - WINDOW_MS, end + WINDOW_MS, calendars(ctx))

        val same = near.filter { kotlin.math.abs(it.start - start) <= WINDOW_MS && similar(it.title, ev.titel) }
            .minByOrNull { kotlin.math.abs(it.start - start) }
        if (same != null) return Match(Status.EXISTING, existing = same)

        val overlapping = near.filter { it.start < end && it.end > start }
        return if (overlapping.isEmpty()) Match(Status.FREE) else Match(Status.CONFLICT, overlapping = overlapping)
    }

    /** Inserts a single event. Returns the new event id or null (e.g. no writable calendar). */
    fun insert(ctx: Context, title: String, start: Long, end: Long, place: String?, allDay: Boolean, calendarId: Long? = null): Long? {
        if (!hasPermission(ctx)) return null
        val calId = calendarId ?: writeId(ctx) ?: return null
        val v = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, calId)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DTSTART, start)
            put(CalendarContract.Events.DTEND, end)
            put(CalendarContract.Events.ALL_DAY, if (allDay) 1 else 0)
            put(CalendarContract.Events.EVENT_TIMEZONE, if (allDay) "UTC" else ZONE.id)
            if (!place.isNullOrBlank()) put(CalendarContract.Events.EVENT_LOCATION, place)
        }
        val uri = runCatching { ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, v) }.getOrNull()
        return uri?.let { ContentUris.parseId(it) }
    }

    /** Adds a link entry -> event unless the entry already has it. */
    fun link(entryId: String, f: Found, calendarId: Long) {
        Store.update(entryId) { e ->
            if (e.linkedEvents.any { it.eventId == f.eventId }) e
            else e.copy(linkedEvents = e.linkedEvents + LinkedEvent(f.eventId, calendarId, f.title, f.start))
        }
    }

    /**
     * Finds the event a link points to: by id first, otherwise by similar title near the saved start
     * (the id may have changed through sync). Null = event not found anymore.
     */
    fun resolve(ctx: Context, l: LinkedEvent): Found? {
        if (!hasPermission(ctx)) return null
        val cals = calendars(ctx)
        val names = cals.associate { it.id to it.name }
        runCatching {
            ctx.contentResolver.query(
                eventUri(l.eventId), arrayOf(Ev.TITLE, Ev.DTSTART, Ev.DTEND, Ev.ALL_DAY, Ev.CALENDAR_ID, Ev.DELETED), null, null, null,
            )?.use { c ->
                if (c.moveToFirst() && c.getInt(5) == 0) {
                    val start = c.getLong(1)
                    return Found(l.eventId, c.getString(0).orEmpty(), start, if (c.isNull(2)) start else c.getLong(2), c.getInt(3) == 1, names[c.getLong(4)].orEmpty(), calendarId = c.getLong(4))
                }
            }
        }
        return instances(ctx, l.start - WINDOW_MS, l.start + WINDOW_MS, cals)
            .filter { similar(it.title, l.title) }
            .minByOrNull { kotlin.math.abs(it.start - l.start) }
    }

    /**
     * Up to [max] free slots (start times) of at least [minMs] between 08:00 and 20:00, over all read
     * calendars. Computed locally; all-day events don't block.
     */
    fun freeSlots(ctx: Context, from: Long, until: Long, minMs: Long, max: Int = 3): List<Long> {
        val busy = eventsBetween(ctx, from, until).filter { !it.allDay }.sortedBy { it.start }
        val out = mutableListOf<Long>()
        val quarter = 15 * 60 * 1000L
        fun up(t: Long) = ((t + quarter - 1) / quarter) * quarter
        var day = java.time.Instant.ofEpochMilli(from).atZone(ZONE).toLocalDate()
        val lastDay = java.time.Instant.ofEpochMilli(until).atZone(ZONE).toLocalDate()
        while (!day.isAfter(lastDay) && out.size < max) {
            val open = day.atTime(8, 0).atZone(ZONE).toInstant().toEpochMilli()
            val close = minOf(day.atTime(20, 0).atZone(ZONE).toInstant().toEpochMilli(), until)
            var cursor = up(maxOf(open, from))
            for (b in busy) {
                if (b.end <= cursor || b.start >= close) continue
                if (b.start - cursor >= minMs && out.size < max) out += cursor
                cursor = up(maxOf(cursor, b.end))
            }
            if (close - cursor >= minMs && out.size < max) out += cursor
            day = day.plusDays(1)
        }
        return out
    }

    /** Why an event cannot be moved here (null = it can): recurring events and read-only calendars are left alone. */
    fun cannotMove(ctx: Context, f: Found): String? {
        if (!hasPermission(ctx)) return "Kalenderzugriff fehlt"
        val cal = calendars(ctx).firstOrNull { it.id == f.calendarId }
        if (cal != null && !cal.writable) return "Der Kalender «${cal.name}» ist schreibgeschützt"
        var recurring = false
        runCatching {
            ctx.contentResolver.query(eventUri(f.eventId), arrayOf(Ev.RRULE, Ev.RDATE, Ev.ORIGINAL_ID), null, null, null)?.use { c ->
                if (c.moveToFirst()) recurring = !c.getString(0).isNullOrBlank() || !c.getString(1).isNullOrBlank() || !c.isNull(2)
            }
        }
        return if (recurring) "Wiederkehrende Termine verschiebst du im Kalender selbst" else null
    }

    /** Moves a single event to a new start, keeping its length. Returns true on success. Never deletes anything. */
    fun move(ctx: Context, f: Found, newStart: Long): Boolean {
        if (cannotMove(ctx, f) != null) return false
        val length = (f.end - f.start).coerceAtLeast(0)
        val v = ContentValues().apply {
            put(Ev.DTSTART, newStart)
            put(Ev.DTEND, newStart + length)
        }
        val ok = runCatching { ctx.contentResolver.update(eventUri(f.eventId), v, null, null) }.getOrDefault(0) > 0
        if (ok) {
            // links of entries follow the event
            Store.entries.toList().filter { e -> e.linkedEvents.any { it.eventId == f.eventId } }.forEach { e ->
                Store.update(e.id) { x -> x.copy(linkedEvents = x.linkedEvents.map { if (it.eventId == f.eventId) it.copy(start = newStart) else it }) }
            }
        }
        return ok
    }

    fun eventUri(eventId: Long) = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)

    /** Parses ISO 8601 with offset, without offset (Europe/Zurich) or a plain date (start of day). */
    fun parseIso(s: String?): Long? {
        if (s.isNullOrBlank()) return null
        return runCatching { OffsetDateTime.parse(s).toInstant().toEpochMilli() }
            .recoverCatching { LocalDateTime.parse(s).atZone(ZONE).toInstant().toEpochMilli() }
            .recoverCatching { LocalDate.parse(s).atStartOfDay(ZONE).toInstant().toEpochMilli() }
            .getOrNull()
    }

    fun format(millis: Long): String = DISPLAY.format(java.time.Instant.ofEpochMilli(millis))

    fun parseDisplay(s: String): Long? =
        runCatching { LocalDateTime.parse(s.trim(), DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")).atZone(ZONE).toInstant().toEpochMilli() }
            .getOrNull()

    /** Midnight UTC of the local date, as CalendarContract wants it for all-day events. */
    fun allDayMillis(localMillis: Long): Long =
        java.time.Instant.ofEpochMilli(localMillis).atZone(ZONE).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    // --- fuzzy title match ---

    private fun norm(s: String): List<String> =
        s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().split(' ').filter { it.length > 1 }

    /** Similar if one title contains the other or at least half of the words overlap. */
    fun similar(a: String, b: String): Boolean {
        val x = norm(a)
        val y = norm(b)
        if (x.isEmpty() || y.isEmpty()) return false
        val sa = x.joinToString(" ")
        val sb = y.joinToString(" ")
        if (sa.contains(sb) || sb.contains(sa)) return true
        val inter = x.toSet().intersect(y.toSet()).size
        val union = x.toSet().union(y.toSet()).size
        return inter.toDouble() / union >= 0.5
    }
}
