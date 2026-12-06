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
Du bekommst die Einträge der Sammlung mit Titel, Kategorie, Zusammenfassung, Tags, Aufgaben (mit Status) und Belegen, ausserdem eventuell Termine und fertig berechnete Summen.
Schreibe eine zentrale Zusammenfassung in genau diesem Aufbau, die Überschriften mit ihrem Emoji genau so übernehmen:
📌 Überblick: 2 bis 4 Sätze, worum es in der Sammlung geht und wo sie steht.
⭐ Wichtigste Punkte: 3 bis 6 kurze Zeilen, jede beginnt mit "- " und einem passenden Emoji.
⏳ Offen: offene Aufgaben und anstehende Fristen oder Termine, jede Zeile beginnt mit "- ". Gibt es nichts Offenes, schreibe "- Nichts offen".
💰 Kosten: nur wenn Belege vorhanden sind, die vorgegebenen Summen übernehmen, nie selbst rechnen.
Regeln: Nur aus den gelieferten Daten, nichts dazuerfinden. Kein Markdown ausser "- " für Listenzeilen. Emojis nur an den Überschriften und am Anfang der Listenzeilen. Keine Passwörter oder Zugangsdaten nennen."""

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
            provider.complete(SYSTEM, text)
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
        for (e in entries) {
            appendLine("- ${e.title.ifBlank { "Eintrag" }} [${e.category}]")
            if (e.summary.isNotBlank()) appendLine("  Inhalt: ${e.summary}")
            if (e.tags.isNotEmpty()) appendLine("  Tags: ${e.tags.joinToString(", ")}")
            e.receipt?.let { r ->
                appendLine("  Beleg: ${r.haendler} ${r.betrag?.let { Receipts.money(it, r.waehrung.ifBlank { "CHF" }) }.orEmpty()}" +
                    (r.zahlungsfrist?.let { ", zahlbar bis $it" } ?: ""))
            }
            e.tasks.forEach { t -> appendLine("  Aufgabe [${if (t in e.doneTasks) "erledigt" else "offen"}]: $t") }
        }
        // Calendar contents leave the phone only for calendars released for the AI.
        val released = col.calendarIds.filter { it in Settings.aiCalendarIds(ctx) }
        if (released.isNotEmpty() && CalendarAccess.hasPermission(ctx)) {
            val names = CalendarAccess.calendars(ctx).filter { it.id in released }.map { it.name }.toSet()
            val now = System.currentTimeMillis()
            val events = CalendarAccess.eventsBetween(ctx, now - 90L * 86_400_000, now + 365L * 86_400_000)
                .filter { it.calendar in names }.sortedBy { it.start }.take(40)
            if (events.isNotEmpty()) {
                appendLine()
                appendLine("Termine:")
                events.forEach { appendLine("- ${it.whenText()}: ${it.title}") }
            }
        }
    }
}
