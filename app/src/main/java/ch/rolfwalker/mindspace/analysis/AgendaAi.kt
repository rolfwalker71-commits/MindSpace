package ch.rolfwalker.mindspace.analysis

import android.content.Context
import ch.rolfwalker.mindspace.core.Agenda
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.Receipts
import ch.rolfwalker.mindspace.core.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * AI evaluation of the coming week (Stufe 2). Only on a tap. Events are taken from the calendars released for the AI
 * (Settings), conflicts and free windows are computed locally from exactly those events, entries that stay local
 * (support notes) and locked support entries are left out.
 */
object AgendaAi {
    const val DAYS = 7

    private const val SYSTEM = """Du erstellst die Wochenvorschau einer persönlichen Notiz-App (Schweiz, Deutsch, Schweizer Schreibweise, kein ß).
Du bekommst die nächsten Tage mit Terminen (Zeit, Titel, Ort), fertig berechneten Überschneidungen, Belegung und freien Fenstern, ausserdem Erinnerungen, Zahlungsfristen und die zu den Terminen gehörenden Einträge mit offenen Aufgaben, sowie erkannte Termine, die noch nicht im Kalender stehen.
Schreibe die Vorschau genau in diesem Aufbau, die Überschriften mit ihrem Emoji genau so übernehmen:
📌 Überblick: 2 bis 3 Sätze zur Woche (Anzahl, ruhige und volle Tage).
⚠️ Achtung: Überschneidungen, volle Tage, knappe Fristen, jede Zeile beginnt mit "- ". Gibt es nichts, schreibe "- Nichts Auffälliges".
🧰 Vorbereiten: pro Termin mit passenden Einträgen oder offenen Aufgaben eine Zeile "- <Termin>: <was zu erledigen oder mitzunehmen ist>". Nur aus den gelieferten Einträgen. Gibt es nichts, lass die Überschrift weg.
📅 Fehlt im Kalender: erkannte Termine, die noch nicht im Kalender stehen, jede Zeile beginnt mit "- ". Gibt es keine, lass die Überschrift weg.
🕐 Freie Fenster: die besten zwei bis drei freien Fenster der Woche, übernommen aus den fertigen Angaben, nie selbst rechnen.
Regeln: Nur aus den gelieferten Daten, nichts dazuerfinden, keine Termine oder Personen erfinden. Kein Markdown ausser "- " für Listenzeilen. Emojis nur an den Überschriften. Keine Passwörter oder Zugangsdaten nennen."""

    private fun released(ctx: Context): Set<Long> = Settings.aiCalendarIds(ctx)

    /** What the preview is made from; changes when events, entries or tasks of the coming week change. */
    suspend fun fingerprint(ctx: Context): Int = withContext(Dispatchers.IO) {
        val days = Agenda.build(ctx, LocalDate.now(CalendarAccess.ZONE), DAYS, released(ctx), forAi = true)
        days.flatMap { d ->
            d.rows.map { r ->
                when (r) {
                    is Agenda.EventRow -> listOf(r.ev.eventId, r.ev.title, r.ev.start, r.ev.end, r.docs.map { it.id to it.doneTasks.size })
                    is Agenda.ReminderRow -> listOf(r.entry.id, r.reminder.at, r.reminder.title)
                    is Agenda.DeadlineRow -> listOf(r.entry.id, r.date)
                }
            }
        }.hashCode()
    }

    private fun material(ctx: Context, from: LocalDate): String = buildString {
        val days = Agenda.build(ctx, from, DAYS, released(ctx), forAi = true)
        appendLine("Heute ist ${Agenda.dayName(from)}.")
        if (released(ctx).isEmpty()) appendLine("(Kein Kalender ist für die KI freigegeben: es gibt keine Termine, nur Erinnerungen, Fristen und Einträge.)")
        for (d in days) {
            if (d.rows.isEmpty()) { appendLine("\n${Agenda.dayName(d.date)}: nichts"); continue }
            appendLine("\n${Agenda.dayName(d.date)} (belegt ${d.busyMinutes / 60} h ${d.busyMinutes % 60} min" +
                (d.free?.let { ", grösstes freies Fenster ${CalendarAccess.format(it.first).takeLast(5)}-${CalendarAccess.format(it.second).takeLast(5)}" } ?: ", kein freies Fenster") + "):")
            for (r in d.rows) when (r) {
                is Agenda.EventRow -> {
                    val ev = r.ev
                    appendLine("- ${if (ev.allDay) "ganztägig" else CalendarAccess.format(ev.start).takeLast(5) + "-" + CalendarAccess.format(ev.end).takeLast(5)} ${ev.title}" +
                        (if (ev.place.isNotBlank()) " (${ev.place})" else "") +
                        (if (r.overlaps.isNotEmpty()) " [ÜBERSCHNEIDET: ${r.overlaps.joinToString { it.title }}]" else "") +
                        (if (r.duplicateOf != null) " [DUBLETTE]" else ""))
                    for (e in r.docs) {
                        val open = e.tasks.filter { it !in e.doneTasks }
                        appendLine("    Eintrag: ${e.title.ifBlank { "Eintrag" }} – ${e.summary.take(200)}" + if (open.isNotEmpty()) " | offen: " + open.joinToString("; ") else "")
                    }
                }
                is Agenda.ReminderRow -> appendLine("- Erinnerung ${CalendarAccess.format(r.reminder.at).takeLast(5)}: ${r.reminder.title}")
                is Agenda.DeadlineRow -> appendLine("- Zahlungsfrist: ${r.entry.title.ifBlank { "Beleg" }}" +
                    (r.entry.receipt?.betrag?.let { " " + Receipts.money(it, r.entry.receipt.waehrung.ifBlank { "CHF" }) } ?: ""))
            }
        }
        val missing = Agenda.missing(ctx).filter { !it.entry.let { e -> ch.rolfwalker.mindspace.core.SupportNotes.localOnly(ctx, e) } }
        if (missing.isNotEmpty()) {
            appendLine("\nErkannte Termine, die noch nicht im Kalender stehen:")
            missing.take(8).forEach { appendLine("- ${it.ev.titel} am ${CalendarAccess.format(it.start)} (aus Eintrag «${it.entry.title.ifBlank { "Eintrag" }}»)") }
        }
    }

    /** Builds the preview and stores it. Throws with a readable message on failure. */
    suspend fun refresh(ctx: Context): String {
        val provider = Providers.current(ctx)
        require(provider.key.isNotBlank()) { "Kein API-Key hinterlegt. Bitte in den Einstellungen eintragen." }
        val text = withContext(Dispatchers.IO) { material(ctx, LocalDate.now(CalendarAccess.ZONE)) }
        val out = try {
            provider.complete(SYSTEM, text)
        } catch (e: ApiException) {
            throw IllegalStateException(e.message ?: "API-Fehler")
        }
        require(out.isNotBlank()) { "Die KI hat keine Vorschau geliefert." }
        Settings.setAgendaPreview(ctx, out.trim(), fingerprint(ctx))
        return out.trim()
    }

    /** "What do I need for this event?" via the normal question flow (finds matching entries and tasks). */
    suspend fun prepare(ctx: Context, ev: CalendarAccess.Found): Ask.Answer {
        require(ev.calendarId in released(ctx)) { "Der Kalender «${ev.calendar}» ist nicht für die KI freigegeben (Einstellungen → Kalender)." }
        val q = "Was muss ich für den Termin «${ev.title}» am ${CalendarAccess.format(ev.start)} vorbereiten? " +
            "Nenne passende Einträge, offene Aufgaben und Fristen dazu."
        return Ask.ask(ctx, q)
    }
}
