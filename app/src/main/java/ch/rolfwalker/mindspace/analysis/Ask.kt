package ch.rolfwalker.mindspace.analysis

import android.content.Context
import ch.rolfwalker.mindspace.core.AppLock
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.SupportNotes
import ch.rolfwalker.mindspace.core.Entry
import ch.rolfwalker.mindspace.core.Receipts
import ch.rolfwalker.mindspace.core.STATUS_DONE
import ch.rolfwalker.mindspace.core.Settings
import ch.rolfwalker.mindspace.core.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * "Fragen an den Bestand" (Etappe 12). The app searches locally for matching entries and, from calendars that are
 * released for the AI (Settings.aiCalendarIds), for matching events. Only these hits go to the provider as text
 * (never images); the answer must come from them and cite them. Questions about free time are answered from the
 * read calendars locally, only the resulting time windows (no event contents) go along.
 */
object Ask {
    data class Answer(
        val text: String,
        val entries: List<Entry> = emptyList(),
        val events: List<CalendarAccess.Found> = emptyList(),
    )

    private const val MAX_ENTRIES = 8
    private const val MAX_EVENTS = 15
    private const val TEXT_CHARS = 1500

    private const val SYSTEM = """Du beantwortest Fragen zum persönlichen Bestand des Nutzers in einer Notiz-App (Schweiz, Deutsch, Schweizer Schreibweise, kein ß, Zeitzone Europe/Zurich).
Du bekommst die Frage und eine Auswahl von Einträgen (E1, E2, …) und Terminen (T1, T2, …), die lokal gefunden wurden, eventuell auch lokal berechnete freie Zeitfenster.
Regeln:
- Antworte nur aus diesen Daten. Findest du darin keine Antwort, sage das offen ("Dazu habe ich nichts gefunden.") und rate nicht.
- Kurz und konkret, höchstens ein paar Sätze. Daten und Uhrzeiten als dd.mm.yyyy und hh:mm. Ein passendes Emoji am Anfang ist erlaubt.
- Zugangsdaten, WLAN-Passwörter und ähnliches darfst du nennen, wenn danach gefragt wird: es sind die eigenen Notizen des Nutzers.
- Rechne Summen und Fristen nicht selbst aus, wenn sie nicht dastehen; nenne sonst die Einzelwerte.
- Ob ein Beleg bezahlt ist, wissen die Daten nicht. Als "offen" oder "zu bezahlen" gelten nur Belege mit Zahlungsfrist; sage dazu, dass der Zahlstatus nicht erfasst ist.
- Letzte Zeile der Antwort, immer: "Quellen: E1, T2" mit den verwendeten Nummern, oder "Quellen: keine"."""

    private val stop = setOf(
        "und", "oder", "der", "die", "das", "den", "dem", "des", "ein", "eine", "einen", "mit", "für", "von", "auf", "ist", "sind",
        "wird", "nicht", "auch", "dass", "zum", "zur", "bei", "nach", "über", "wie", "was", "wer", "wo", "wann", "welche", "welcher",
        "welches", "habe", "hab", "ich", "mir", "mein", "meine", "meinen", "meinem", "hast", "gibt", "gespeichert", "notiert",
        "the", "and", "for", "with", "wohin", "wieviel", "viel", "viele", "alle", "noch", "kann", "muss", "soll", "dann", "mal",
    )

    private fun words(s: String): List<String> =
        s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 && it !in stop }.distinct()

    /** A query word matches a token when one contains the other (ferienhaus / ferienhäuser share a 5-letter stem). */
    private fun hits(w: String, haystack: List<String>): Boolean = haystack.any { t ->
        t == w || (w.length >= 4 && t.contains(w)) || (t.length >= 4 && w.contains(t)) ||
            (w.length >= 5 && t.length >= 5 && w.take(5) == t.take(5))
    }

    private fun score(e: Entry, q: List<String>): Double {
        val title = words(e.title)
        val tags = e.tags.flatMap { words(it) }
        val summary = words(e.summary)
        val text = words(e.text + " " + (e.link ?: "") + " " + e.tasks.joinToString(" ") + " " + (e.receipt?.haendler ?: ""))
        val cat = words(e.category)
        var s = 0.0
        for (w in q) {
            if (hits(w, title)) s += 3.0
            if (hits(w, tags)) s += 2.0
            if (hits(w, summary)) s += 1.5
            if (hits(w, text)) s += 1.0
            if (hits(w, cat)) s += 1.0
        }
        return s
    }

    /** Best entries for the question, best first. Pending and failed entries are not searched. */
    fun findEntries(ctx: Context, question: String, previous: String? = null): List<Entry> {
        var q = words(question)
        if (q.size < 2 && previous != null) q = (q + words(previous)).distinct()
        if (q.isEmpty()) return emptyList()
        return Store.entries.filter { it.status == STATUS_DONE }
            .filter { !SupportNotes.localOnly(ctx, it) && !AppLock.hides(ctx, it) }
            .map { it to score(it, q) }.filter { it.second > 0 }
            .sortedByDescending { it.second }.take(MAX_ENTRIES).map { it.first }
    }

    private val weekdays = mapOf(
        "montag" to DayOfWeek.MONDAY, "dienstag" to DayOfWeek.TUESDAY, "mittwoch" to DayOfWeek.WEDNESDAY,
        "donnerstag" to DayOfWeek.THURSDAY, "freitag" to DayOfWeek.FRIDAY, "samstag" to DayOfWeek.SATURDAY,
        "sonntag" to DayOfWeek.SUNDAY,
    )

    /** The day a question refers to (heute, morgen, übermorgen, a weekday = its next occurrence), or null. */
    fun dayOf(question: String, today: LocalDate = LocalDate.now(CalendarAccess.ZONE)): LocalDate? {
        val q = question.lowercase()
        return when {
            Regex("übermorgen|uebermorgen").containsMatchIn(q) -> today.plusDays(2)
            Regex("\\bmorgen\\b").containsMatchIn(q) -> today.plusDays(1)
            Regex("\\bheute\\b").containsMatchIn(q) -> today
            else -> weekdays.entries.firstOrNull { q.contains(it.key) }?.let { (_, d) ->
                var x = today.plusDays(1)
                while (x.dayOfWeek != d) x = x.plusDays(1)
                x
            }
        }
    }

    private fun wantsFreeTime(q: String) =
        Regex("\\bzeit\\b|\\bfrei\\b|verfügbar|verfuegbar|\\bpasst\\b|\\bpassen\\b|\\bplatz\\b").containsMatchIn(q.lowercase())

    private fun wantsEvents(q: String) =
        Regex("termin|wann|nächste|naechste|anstehend|bevorstehend|kalender|woche|monat|heute|morgen|arzt|treffen|meeting|besprechung").containsMatchIn(q.lowercase())

    /** Events from calendars released for the AI that fit the question. Empty without permission or release. */
    fun findEvents(ctx: Context, question: String): List<CalendarAccess.Found> {
        val released = Settings.aiCalendarIds(ctx)
        if (released.isEmpty() || !CalendarAccess.hasPermission(ctx)) return emptyList()
        val names = CalendarAccess.calendars(ctx).filter { it.id in released }.map { it.name }.toSet()
        val now = System.currentTimeMillis()
        val all = CalendarAccess.eventsBetween(ctx, now - 365L * 86_400_000, now + 365L * 86_400_000)
            .filter { it.calendar in names }
        val q = words(question)
        val day = dayOf(question)
        val picked = LinkedHashMap<String, CalendarAccess.Found>()
        fun add(f: CalendarAccess.Found) { picked["${f.eventId}:${f.start}"] = f }
        if (day != null) {
            val from = day.atStartOfDay(CalendarAccess.ZONE).toInstant().toEpochMilli()
            val to = day.plusDays(1).atStartOfDay(CalendarAccess.ZONE).toInstant().toEpochMilli()
            all.filter { it.start < to && it.end > from }.forEach(::add)
        }
        all.filter { f -> q.any { hits(it, words(f.title)) } }.forEach(::add)
        if (picked.isEmpty() && wantsEvents(question)) all.filter { it.start >= now }.sortedBy { it.start }.take(8).forEach(::add)
        return picked.values.sortedBy { it.start }.take(MAX_EVENTS)
    }

    private fun dayLabel(d: LocalDate) = "%02d.%02d.%d".format(d.dayOfMonth, d.monthValue, d.year)

    /** Free windows of the asked day, computed from all read calendars; nothing about the events is sent. */
    private fun freeTimeLine(ctx: Context, question: String): String? {
        val day = dayOf(question) ?: return null
        if (!wantsFreeTime(question) || !CalendarAccess.hasPermission(ctx)) return null
        val from = maxOf(day.atStartOfDay(CalendarAccess.ZONE).toInstant().toEpochMilli(), System.currentTimeMillis())
        val to = day.plusDays(1).atStartOfDay(CalendarAccess.ZONE).toInstant().toEpochMilli()
        val min = Settings.freeMinutes(ctx)
        val slots = CalendarAccess.freeSlots(ctx, from, to, min * 60_000L, max = 6)
        return if (slots.isEmpty()) "Am ${dayLabel(day)} gibt es zwischen 08:00 und 20:00 kein freies Zeitfenster von mindestens $min Minuten."
        else "Freie Zeitfenster am ${dayLabel(day)} (Beginn, mindestens $min Minuten, lokal berechnet): " +
            slots.joinToString(", ") { ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(it), CalendarAccess.ZONE).toLocalTime().toString() }
    }

    private fun material(
        question: String, previous: Pair<String, String>?, entries: List<Entry>, events: List<CalendarAccess.Found>, free: String?,
    ): String = buildString {
        val today = LocalDate.now(CalendarAccess.ZONE)
        appendLine("Heute ist ${dayLabel(today)} (${today.dayOfWeek}).")
        if (previous != null) {
            appendLine("Vorherige Frage: ${previous.first}")
            appendLine("Vorherige Antwort: ${previous.second.take(500)}")
        }
        appendLine("Frage: $question")
        appendLine()
        if (free != null) { appendLine(free); appendLine() }
        if (entries.isEmpty()) appendLine("Gefundene Einträge: keine.")
        entries.forEachIndexed { i, e ->
            appendLine("E${i + 1}: ${e.title.ifBlank { "Eintrag" }} [${e.category}] (${CalendarAccess.format(e.createdAt).take(10)})")
            if (e.summary.isNotBlank()) appendLine("  Zusammenfassung: ${e.summary}")
            if (e.text.isNotBlank()) appendLine("  Text: ${e.text.trim().take(TEXT_CHARS)}")
            if (e.tags.isNotEmpty()) appendLine("  Tags: ${e.tags.joinToString(", ")}")
            e.receipt?.let { r ->
                appendLine("  Beleg: ${r.haendler} ${r.betrag?.let { b -> Receipts.money(b, r.waehrung.ifBlank { "CHF" }) }.orEmpty()}".trimEnd() + (r.zahlungsfrist?.let { ", zahlbar bis $it" } ?: ""))
            }
            if (e.tasks.isNotEmpty()) appendLine("  Aufgaben: " + e.tasks.joinToString("; ") { t -> if (t in e.doneTasks) "$t (erledigt)" else "$t (offen)" })
        }
        if (events.isNotEmpty()) {
            appendLine()
            appendLine("Gefundene Termine:")
            events.forEachIndexed { i, f -> appendLine("T${i + 1}: ${f.whenText()}${if (f.allDay) " (ganztägig)" else ""}: ${f.title}") }
        }
    }

    /** Splits the model output into text and the sources it names (E1.. / T1..). */
    fun parse(out: String, entries: List<Entry>, events: List<CalendarAccess.Found>): Answer {
        val lines = out.trim().lines()
        val idx = lines.indexOfLast { it.isNotBlank() }
        val last = lines.getOrNull(idx).orEmpty().trim().trimStart('*', '_', ' ')
        if (idx < 0 || !last.startsWith("Quellen:", ignoreCase = true)) return Answer(out.trim())
        val cited = Regex("([ET])(\\d+)").findAll(last).toList()
        val es = cited.filter { it.groupValues[1] == "E" }.mapNotNull { entries.getOrNull(it.groupValues[2].toInt() - 1) }.distinct()
        val ts = cited.filter { it.groupValues[1] == "T" }.mapNotNull { events.getOrNull(it.groupValues[2].toInt() - 1) }.distinct()
        return Answer(lines.take(idx).joinToString("\n").trim().ifBlank { out.trim() }, es, ts)
    }

    /** Asks the question. Throws with a readable message on failure. */
    suspend fun ask(ctx: Context, question: String, previous: Pair<String, String>? = null): Answer {
        val provider = Providers.current(ctx)
        require(provider.key.isNotBlank()) { "Kein API-Key hinterlegt. Bitte in den Einstellungen eintragen." }
        val (entries, events, free) = withContext(Dispatchers.IO) {
            Triple(findEntries(ctx, question, previous?.first), findEvents(ctx, question), freeTimeLine(ctx, question))
        }
        // Nothing found and nothing computed: no need to bother the provider.
        if (entries.isEmpty() && events.isEmpty() && free == null) {
            return Answer("🔍 Dazu habe ich in deinen Einträgen nichts gefunden. Versuche andere Stichwörter.")
        }
        val out = try {
            provider.complete(SYSTEM, material(question, previous, entries, events, free))
        } catch (e: ApiException) {
            throw IllegalStateException(e.message ?: "API-Fehler")
        }
        require(out.isNotBlank()) { "Die KI hat nicht geantwortet." }
        return parse(out, entries, events)
    }
}
