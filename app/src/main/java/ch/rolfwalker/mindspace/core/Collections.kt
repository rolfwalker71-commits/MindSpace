package ch.rolfwalker.mindspace.core

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.compose.runtime.mutableStateListOf
import androidx.core.content.FileProvider
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Collections (projects) as Compose state, persisted in files/collections.json. Entries point to them by id. */
object Collections {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var file: File
    val all = mutableStateListOf<Collection>()

    fun init(ctx: Context) {
        file = File(ctx.filesDir, "collections.json")
        if (file.exists()) runCatching { all.addAll(json.decodeFromString<List<Collection>>(file.readText())) }
    }

    fun reload() {
        all.clear()
        if (file.exists()) runCatching { all.addAll(json.decodeFromString<List<Collection>>(file.readText())) }
    }

    fun get(id: String): Collection? = all.firstOrNull { it.id == id }

    fun create(name: String): Collection {
        val c = Collection(UUID.randomUUID().toString(), name.trim())
        all.add(c); save()
        return c
    }

    fun update(id: String, change: (Collection) -> Collection) {
        val i = all.indexOfFirst { it.id == id }
        if (i >= 0) { all[i] = change(all[i]); save() }
    }

    /** Deletes the collection only; its entries stay and just lose the membership. */
    fun delete(id: String) {
        all.removeAll { it.id == id }
        save()
        Store.entries.filter { id in it.collectionIds }.forEach { e ->
            Store.update(e.id) { it.copy(collectionIds = it.collectionIds - id) }
        }
    }

    fun entriesOf(id: String): List<Entry> = Store.entries.filter { id in it.collectionIds }

    fun toggle(entryId: String, collectionId: String) = Store.update(entryId) {
        it.copy(collectionIds = if (collectionId in it.collectionIds) it.collectionIds - collectionId else it.collectionIds + collectionId)
    }

    /** Open and done task counts over all entries of the collection. */
    fun progress(entries: List<Entry>): Pair<Int, Int> {
        val done = entries.sumOf { e -> e.tasks.count { it in e.doneTasks } }
        val total = entries.sumOf { it.tasks.size }
        return done to total
    }

    @Synchronized
    private fun save() {
        val tmp = File(file.parentFile, "collections.json.tmp")
        tmp.writeText(json.encodeToString(all.toList()))
        tmp.renameTo(file)
    }

    /** One-document summary of a collection as PDF (entries, tasks, receipts, events), shared via the share sheet. */
    fun shareSummary(ctx: Context, c: Collection, events: List<CalendarAccess.Found>) {
        val entries = entriesOf(c.id).sortedBy { it.createdAt }
        val lines = mutableListOf<Pair<String, Boolean>>() // text, bold
        val day = SimpleDateFormat("dd.MM.yyyy", Locale.GERMAN)
        lines += c.name to true
        lines += "Stand ${SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMAN).format(Date())}" to false
        val (done, total) = progress(entries)
        if (total > 0) lines += "Aufgaben: $done von $total erledigt" to false
        Receipts.sums(entries).takeIf { it.isNotBlank() }?.let { lines += "Belege: $it" to false }
        lines += "" to false
        if (c.summary.isNotBlank()) {
            lines += "Zusammenfassung" to true
            c.summary.lines().forEach { l ->
                val t = l.trim()
                lines += when {
                    ch.rolfwalker.mindspace.analysis.CollectionSummary.isHeading(t) -> t to true
                    t.startsWith("**") && t.endsWith("**") && t.length > 4 -> t.removeSurrounding("**") to true
                    else -> l to false
                }
            }
            lines += "" to false
        }
        if (events.isNotEmpty()) {
            lines += "Termine" to true
            events.forEach { lines += "${it.whenText()}  ${it.title}" to false }
            lines += "" to false
        }
        lines += "Einträge" to true
        for (e in entries) {
            lines += "${day.format(Date(e.createdAt))}  ${e.title.ifBlank { "Eintrag" }} (${e.category})" to true
            if (e.summary.isNotBlank()) lines += "   ${e.summary}" to false
            e.receipt?.let { r ->
                lines += "   Beleg: ${r.haendler} ${r.betrag?.let { Receipts.money(it, r.waehrung.ifBlank { "CHF" }) }.orEmpty()}".trimEnd() to false
            }
            e.tasks.forEach { t -> lines += "   [${if (t in e.doneTasks) "x" else " "}] $t" to false }
            e.link?.let { lines += "   $it" to false }
        }

        // The PDF canvas cannot draw colour emojis, so they are left out there.
        fun plain(t: String) = t.filter { ch -> !(ch.isSurrogate() || ch.code in 0x2600..0x27BF || ch.code == 0xFE0F || ch.code == 0x200D || ch.code in 0x2B00..0x2BFF || ch.code == 0x23F3) }
            .replace("**", "").replace(Regex(" {2,}"), " ").trimEnd()
        for (i in lines.indices) lines[i] = plain(lines[i].first) to lines[i].second
        val pdf = PdfDocument()
        val normal = Paint().apply { textSize = 11f; isAntiAlias = true }
        val bold = Paint(normal).apply { typeface = Typeface.DEFAULT_BOLD }
        val w = 595; val h = 842; val margin = 40f
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(w, h, 1).create())
        var canvas = page.canvas
        var y = margin + 12f
        var n = 1
        fun newPage() {
            pdf.finishPage(page)
            page = pdf.startPage(PdfDocument.PageInfo.Builder(w, h, ++n).create())
            canvas = page.canvas; y = margin + 12f
        }
        for ((text, isBold) in lines) {
            val paint = if (isBold) bold else normal
            if (text.isEmpty()) { y += 8f; continue }
            var rest = text
            while (rest.isNotEmpty()) {
                val count = paint.breakText(rest, true, w - 2 * margin, null).coerceAtLeast(1)
                var cut = count
                if (count < rest.length) rest.lastIndexOf(' ', count).takeIf { it > 0 }?.let { cut = it }
                if (y > h - margin) newPage()
                canvas.drawText(rest.substring(0, cut).trim(), margin, y, paint)
                y += 15f
                rest = rest.substring(cut).trim()
            }
        }
        pdf.finishPage(page)
        val dir = File(ctx.cacheDir, "export").apply { mkdirs() }
        val out = File(dir, c.name.replace(Regex("[^A-Za-z0-9äöüÄÖÜ_-]+"), "_").ifBlank { "Sammlung" } + ".pdf")
        out.outputStream().use { pdf.writeTo(it) }
        pdf.close()
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", out)
        ctx.startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_SUBJECT, c.name).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                "Sammlung teilen",
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
