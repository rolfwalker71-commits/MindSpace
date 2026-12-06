package ch.rolfwalker.mindspace.core

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract
import android.provider.CalendarContract.Events as E
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** A single (non-recurring) calendar event as read from CalendarContract.Events. */
@Serializable
data class CalEvent(
    val eventId: Long,
    val calendarId: Long,
    val calendar: String,
    val title: String,
    val start: Long,
    val end: Long,
    val allDay: Boolean,
    val place: String = "",
    val description: String = "",
    val timezone: String = "",
) {
    /** More filled-in fields = better candidate to keep. */
    val info: Int get() = (if (place.isNotBlank()) 1 else 0) + (if (description.isNotBlank()) 2 else 0)
}

/** Event as saved before deletion, so it can be restored. */
@Serializable
data class LoggedDeletion(val event: CalEvent, val deletedAt: Long, val restoredAt: Long? = null)

object Duplicates {
    /**
     * Groups of events with the same start and a similar title. Recurring events (series and their
     * exceptions) are never included, so a series can't be deleted by accident.
     */
    fun scan(ctx: Context, fromMs: Long, toMs: Long): List<List<CalEvent>> {
        if (!CalendarAccess.hasPermission(ctx)) return emptyList()
        val cals = CalendarAccess.calendars(ctx)
        val ids = CalendarAccess.readIds(ctx, cals)
        if (ids.isEmpty()) return emptyList()
        val names = cals.associate { it.id to it.name }

        val proj = arrayOf(E._ID, E.CALENDAR_ID, E.TITLE, E.DTSTART, E.DTEND, E.ALL_DAY, E.EVENT_LOCATION, E.DESCRIPTION, E.EVENT_TIMEZONE)
        val sel = "${E.DTSTART} >= ? AND ${E.DTSTART} <= ? AND ${E.RRULE} IS NULL AND ${E.RDATE} IS NULL " +
            "AND ${E.ORIGINAL_ID} IS NULL AND ${E.DELETED} = 0 AND ${E.CALENDAR_ID} IN (${ids.joinToString(",")})"
        val events = mutableListOf<CalEvent>()
        runCatching {
            ctx.contentResolver.query(E.CONTENT_URI, proj, sel, arrayOf(fromMs.toString(), toMs.toString()), E.DTSTART)?.use { c ->
                while (c.moveToNext()) {
                    val start = c.getLong(3)
                    events += CalEvent(
                        eventId = c.getLong(0),
                        calendarId = c.getLong(1),
                        calendar = names[c.getLong(1)].orEmpty(),
                        title = c.getString(2).orEmpty(),
                        start = start,
                        end = if (c.isNull(4)) start else c.getLong(4),
                        allDay = c.getInt(5) == 1,
                        place = c.getString(6).orEmpty(),
                        description = c.getString(7).orEmpty(),
                        timezone = c.getString(8).orEmpty(),
                    )
                }
            }
        }

        val groups = mutableListOf<MutableList<CalEvent>>()
        events.filter { it.title.isNotBlank() }
            .groupBy { it.start to it.allDay }
            .values
            .forEach { sameStart ->
                val clusters = mutableListOf<MutableList<CalEvent>>()
                for (e in sameStart) {
                    val c = clusters.firstOrNull { CalendarAccess.similar(it.first().title, e.title) }
                    if (c != null) c += e else clusters += mutableListOf(e)
                }
                groups += clusters.filter { it.size >= 2 }
            }
        return groups.sortedBy { it.first().start }.map { g -> g.sortedByDescending { it.info } }
    }

    /**
     * Deletes one event after saving it to the log. If the log can't be written, nothing is deleted.
     * Only called from the confirmation dialog of the duplicates screen.
     */
    fun deleteLogged(ctx: Context, e: CalEvent): Boolean {
        if (!CalendarAccess.hasPermission(ctx)) return false
        if (!DeletionLog.add(ctx, e)) return false
        val rows = runCatching {
            ctx.contentResolver.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.eventId), null, null)
        }.getOrDefault(0)
        return rows > 0
    }

    /** Re-creates a logged event (in its old calendar if it still exists, otherwise in the write calendar). */
    fun restore(ctx: Context, l: LoggedDeletion): Boolean {
        if (!CalendarAccess.hasPermission(ctx)) return false
        val e = l.event
        val cals = CalendarAccess.calendars(ctx)
        val calId = if (cals.any { it.id == e.calendarId && it.writable }) e.calendarId
        else CalendarAccess.writeId(ctx, cals) ?: return false
        val v = ContentValues().apply {
            put(E.CALENDAR_ID, calId)
            put(E.TITLE, e.title)
            put(E.DTSTART, e.start)
            put(E.DTEND, e.end)
            put(E.ALL_DAY, if (e.allDay) 1 else 0)
            put(E.EVENT_TIMEZONE, e.timezone.ifBlank { if (e.allDay) "UTC" else CalendarAccess.ZONE.id })
            if (e.place.isNotBlank()) put(E.EVENT_LOCATION, e.place)
            if (e.description.isNotBlank()) put(E.DESCRIPTION, e.description)
        }
        val ok = runCatching { ctx.contentResolver.insert(E.CONTENT_URI, v) }.getOrNull() != null
        if (ok) DeletionLog.markRestored(ctx, l)
        return ok
    }
}

/** Local log of deleted events in files/deleted_events.json (title, time, place, description, calendar). */
object DeletionLog {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private fun file(ctx: Context) = File(ctx.filesDir, "deleted_events.json")

    @Synchronized
    fun all(ctx: Context): List<LoggedDeletion> {
        val f = file(ctx)
        if (!f.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<LoggedDeletion>>(f.readText()) }.getOrDefault(emptyList())
    }

    @Synchronized
    fun add(ctx: Context, e: CalEvent): Boolean =
        write(ctx, listOf(LoggedDeletion(e, System.currentTimeMillis())) + all(ctx))

    @Synchronized
    fun markRestored(ctx: Context, l: LoggedDeletion) {
        write(ctx, all(ctx).map { if (it.event == l.event && it.deletedAt == l.deletedAt) it.copy(restoredAt = System.currentTimeMillis()) else it })
    }

    private fun write(ctx: Context, list: List<LoggedDeletion>): Boolean = runCatching {
        val tmp = File(ctx.filesDir, "deleted_events.json.tmp")
        tmp.writeText(json.encodeToString(list))
        tmp.renameTo(file(ctx))
    }.getOrDefault(false)
}
