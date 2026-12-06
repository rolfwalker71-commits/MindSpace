package ch.rolfwalker.mindspace.analysis

import android.content.Context
import ch.rolfwalker.mindspace.core.AppLock
import ch.rolfwalker.mindspace.core.CalendarAccess
import ch.rolfwalker.mindspace.core.SupportNotes
import ch.rolfwalker.mindspace.core.Collection
import ch.rolfwalker.mindspace.core.Collections
import ch.rolfwalker.mindspace.core.Entry
import ch.rolfwalker.mindspace.core.Receipts
import ch.rolfwalker.mindspace.core.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The central summary of a collection. Sent to the AI: titles, categories, summaries, tags, tasks and receipt
 * lines of the entries (never images or original texts), plus events only from calendars that are released
 * for the AI (Settings.aiCalendarIds) and assigned to the collection.
 */
object CollectionSummary {
    private const val SYSTEM = """Du fasst eine Sammlung (ein Projekt) in einer persönlichen Notiz-App zusammen (Schweiz, Deutsch, Schweizer Schreibweise, kein ß).
Du bekommst ALLE Einträge der Sammlung mit Titel, Kategorie, Inhalt, Originaltext-Auszug, Tags, Terminen und Terminvorschlägen, Erinnerungen, Aufgaben (mit Status), Belegen und Links, ausserdem eventuell Kalendertermine und fertig berechnete Summen.
Ziel: eine möglichst umfangreiche, lückenlose Zusammenfassung, in der alle relevanten Informationen der Sammlung gebündelt an einem Ort stehen. Lieber zu ausführlich als lückenhaft: nichts Wichtiges auslassen, es gibt keine Längenbegrenzung. Wiederhole aber nichts unnötig und schreibe keine Füllsätze.
Aufbau, die Überschriften mit ihrem Emoji genau so übernehmen, jede Überschrift in einer eigenen Zeile:
📌 Überblick: 4 bis 8 Sätze: worum es geht, Beteiligte, Orte, Zeitraum, aktueller Stand und das Gesamtbild.
⭐ Wichtigste Punkte: 5 bis 10 Zeilen, jede beginnt mit "- " und einem passenden Emoji.
🗂️ Inhalt: JEDER Eintrag kommt vor (zusammengehörige oder doppelte Einträge dürfen zu einem Block werden, mit dem Hinweis darauf). Pro Eintrag oder Thema ein Block: erst eine Zeile "**Titel**" (ohne Emoji), darunter Zeilen "- Label: Wert" mit allen relevanten Fakten: Daten (dd.MM.yyyy, mit Uhrzeit wenn bekannt), Orte, Namen, Preise mit Währung, Dauer, Referenz- und Rechnungsnummern, Kontakte, Bedingungen, Fristen, Links. Zahlen, Preise, Daten und Namen genau übernehmen. Leerzeile zwischen den Blöcken.
📅 Termine & Fristen: ALLE Daten der Sammlung chronologisch, jede Zeile "- dd.MM.yyyy HH:mm: Was (Eintrag oder Kalender)". Terminvorschläge der Einträge, Kalendertermine, Erinnerungen und Zahlungsfristen gehören dazu. Unbestätigte Vorschläge mit "(Vorschlag)" kennzeichnen, Doppelte nur einmal nennen. Ohne Daten die Überschrift weglassen.
⏳ Offen: offene Aufgaben (mit Eintrag) und noch nicht erledigte Fristen. Gibt es nichts Offenes, schreibe "- Nichts offen".
💰 Kosten: nur wenn Belege oder Preise vorhanden sind. Die vorgegebenen Summen übernehmen, nie selbst rechnen, dazu die Einzelposten (Händler, Datum, Betrag, Frist).
⚠️ Hinweise: nur wenn es welche gibt: Widersprüche zwischen Einträgen, Dubletten, fehlende Angaben, Terminüberschneidungen, Unklarheiten.
Regeln: Nur aus den gelieferten Daten, nichts dazuerfinden; fehlt eine Angabe, lass sie weg, statt zu raten. Kein Markdown ausser "- " für Listenzeilen und "**Titel**" für die Block-Titel im Teil 🗂️ Inhalt. Emojis nur an den Überschriften und am Anfang der Zeilen in "Wichtigste Punkte". Keine Passwörter oder Zugangsdaten nennen."""

    /** Section headings of the summary, used for display and PDF export. */
    private val HEADINGS = listOf("📌", "⭐", "🗂", "📅", "⏳", "💰", "⚠")
    fun isHeading(line: String) = HEADINGS.any { line.trimStart().startsWith(it) }

    /** Changes whenever something the summary is built from changes (entries, their analysis, task state, membership). */
    fun fingerprint(entries: List<Entry>): Int =
        entries.sortedBy { it.id }.fold(0) { acc, e ->
            31 * acc + listOf(e.id, e.title, e.summary, e.tags, e.tasks, e.doneTasks, e.receipt?.betrag, e.link).hashCode()
        }

    fun isStale(c: Collection): Boolean = c.summary.isNotBlank() && c.summaryHash != fingerprint(Collections.entriesOf(c.id))

    /** Builds the summary and stores it in the collection. Throws with a readable message on failure. */
    suspend fun refresh(ctx: Context, id: String) {
        val col = Collections.get(id) ?: return
        val entries = Collections.entriesOf(id).filter { !SupportNotes.localOnly(ctx, it) && !AppLock.hides(ctx, it) }.sortedBy { it.createdAt }
        require(entries.isNotEmpty()) { "Die Sammlung ist noch leer." }
        val provider = Providers.current(ctx)
        require(provider.key.isNotBlank()) { "Kein API-Key hinterlegt. Bitte in den Einstellungen eintragen." }

        val text = withContext(Dispatchers.IO) { material(ctx, col, entries) }
        val out = try {
            provider.complete(SYSTEM, text, maxTokens = 12_000)
        } catch (e: ApiException) {
            throw IllegalStateException(e.message ?: "API-Fehler")
        }
        require(out.isNotBlank()) { "Die KI hat keine Zusammenfassung geliefert." }
        Collections.update(id) { it.copy(summary = out, summaryAt = System.currentTimeMillis(), summaryHash = fingerprint(entries)) }
    }

    private fun material(ctx: Context, col: Collection, entries: List<Entry>): String = buildString {
        appendLine("Sammlung: ${col.name}")
        appendLine("Einträge: ${entries.size}")
        val sums = Receipts.sums(entries)
        if (sums.isNotBlank()) appendLine("Summe der Belege (fertig berechnet): $sums")
        appendLine()
        val zone = java.time.ZoneId.of("Europe/Zurich")
        val day = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(zone)
        val full = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(zone)
        fun at(ms: Long) = full.format(java.time.Instant.ofEpochMilli(ms))
        for (e in entries) {
            appendLine("- ${e.title.ifBlank { "Eintrag" }} [${e.category}]" + (if (e.important) " (wichtig)" else ""))
            appendLine("  Erfasst: ${day.format(java.time.Instant.ofEpochMilli(e.createdAt))}")
            if (e.summary.isNotBlank()) appendLine("  Inhalt: ${e.summary.replace("\n", "\n  ")}")
            val raw = e.text.trim()
            if (raw.isNotBlank() && raw != e.link && !e.summary.contains(raw.take(60))) appendLine("  Originaltext: ${raw.take(1200).replace("\n", " ")}")
            e.link?.let { appendLine("  Link: $it") }
            if (e.tags.isNotEmpty()) appendLine("  Tags: ${e.tags.joinToString(", ")}")
            e.receipt?.let { r ->
                appendLine("  Beleg: ${r.haendler} ${r.betrag?.let { Receipts.money(it, r.waehrung.ifBlank { "CHF" }) }.orEmpty()}" +
                    (r.datum?.let { ", Datum $it" } ?: "") + (r.rechnungsnummer.takeIf { it.isNotBlank() }?.let { ", Nr. $it" } ?: "") +
                    (r.zahlungsfrist?.let { ", zahlbar bis $it" } ?: ""))
            }
            e.events.forEach { ev ->
                appendLine("  Terminvorschlag: ${ev.titel}, ${ev.start ?: "ohne Datum"}" + (ev.ende?.let { " bis $it" } ?: "") +
                    (ev.ort?.takeIf { it.isNotBlank() }?.let { ", Ort $it" } ?: "") + ", Sicherheit ${(ev.confidence * 100).toInt()} %")
            }
            e.linkedEvents.forEach { appendLine("  Im Kalender: ${it.title}, ${at(it.start)}") }
            e.reminders.forEach { appendLine("  Erinnerung: ${it.title}, ${at(it.at)}") }
            e.reminderSuggestions.forEach { appendLine("  Erinnerungsvorschlag: ${it.titel}${it.zeit?.let { z -> ", $z" } ?: ""}") }
            e.tasks.forEach { t -> appendLine("  Aufgabe [${if (t in e.doneTasks) "erledigt" else "offen"}]: $t") }
        }
        // Calendar contents leave the phone only for calendars released for the AI.
        val released = col.calendarIds.filter { it in Settings.aiCalendarIds(ctx) }
        if (released.isNotEmpty() && CalendarAccess.hasPermission(ctx)) {
            val names = CalendarAccess.calendars(ctx).filter { it.id in released }.map { it.name }.toSet()
            val now = System.currentTimeMillis()
            val events = CalendarAccess.eventsBetween(ctx, now - 90L * 86_400_000, now + 365L * 86_400_000)
                .filter { it.calendar in names }.sortedBy { it.start }.take(120)
            if (events.isNotEmpty()) {
                appendLine()
                appendLine("Termine:")
                events.forEach { appendLine("- ${it.whenText()}: ${it.title}" + (if (it.place.isNotBlank()) " (${it.place})" else "") + " [${it.calendar}]") }
            }
        }
    }
}
