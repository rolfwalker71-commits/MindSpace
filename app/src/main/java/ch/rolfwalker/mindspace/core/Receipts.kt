package ch.rolfwalker.mindspace.core

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/** Receipts are entries with [Entry.receipt]. Lists, monthly sums and the CSV export are computed locally. */
object Receipts {
    private val zone = ZoneId.of("Europe/Zurich")
    private val ch = Locale.Builder().setLanguage("de").setRegion("CH").build()

    fun all(): List<Entry> = Store.entries.filter { it.receipt != null }.sortedByDescending { dateOf(it) }

    /** Date on the document, otherwise the day it was filed. */
    fun dateOf(e: Entry): LocalDate =
        e.receipt?.datum?.let { parseReceiptDate(it) } ?: Instant.ofEpochMilli(e.createdAt).atZone(zone).toLocalDate()

    /** Swiss number format: CHF 1’234.50 */
    fun money(v: Double, currency: String): String = "$currency " + String.format(ch, "%,.2f", v)

    /** Sum per currency, e.g. "CHF 120.50 · EUR 30.00". */
    fun sums(list: List<Entry>): String =
        list.mapNotNull { it.receipt }.filter { it.betrag != null }
            .groupBy { it.waehrung.ifBlank { "CHF" } }
            .map { (cur, rs) -> money(rs.sumOf { it.betrag!! }, cur) }
            .joinToString(" · ")

    private fun cell(s: String): String =
        if (s.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    private fun num(v: Double?): String = v?.let { String.format(Locale.US, "%.2f", it) }.orEmpty()

    private val dmy = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")

    /** Columns: Datum;Händler;Betrag;Währung;MwSt;Zahlungsfrist;Rechnungsnummer;IBAN/Referenz;Titel. UTF-8 with BOM, semicolon separated. */
    fun csv(list: List<Entry>): String {
        val sb = StringBuilder("\uFEFFDatum;Händler;Betrag;Währung;MwSt;Zahlungsfrist;Rechnungsnummer;IBAN/Referenz;Titel\r\n")
        for (e in list) {
            val r = e.receipt ?: continue
            sb.append(
                listOf(
                    dateOf(e).format(dmy), r.haendler, num(r.betrag), r.waehrung.ifBlank { "CHF" }, num(r.mwst),
                    r.zahlungsfrist.orEmpty(), r.rechnungsnummer, r.ibanReferenz, e.title,
                ).joinToString(";") { cell(it) }
            ).append("\r\n")
        }
        return sb.toString()
    }

    /** Writes the CSV to the cache and returns a share intent (mail, Nextcloud, ...). */
    fun shareIntent(ctx: Context, list: List<Entry>): Intent {
        val dir = File(ctx.cacheDir, "export").apply { mkdirs() }
        val f = File(dir, "belege-" + LocalDate.now(zone).format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd")) + ".csv")
        f.writeText(csv(list), Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
        return Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            "Belege exportieren",
        )
    }
}
