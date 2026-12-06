package ch.rolfwalker.mindspace.analysis

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import ch.rolfwalker.mindspace.core.STATUS_DONE
import ch.rolfwalker.mindspace.core.SUPPORT
import ch.rolfwalker.mindspace.core.SupportNotes
import ch.rolfwalker.mindspace.core.Rules
import ch.rolfwalker.mindspace.core.Settings
import ch.rolfwalker.mindspace.core.Similar
import ch.rolfwalker.mindspace.core.STATUS_FAILED
import ch.rolfwalker.mindspace.core.STATUS_PENDING
import ch.rolfwalker.mindspace.core.Store
import java.io.IOException
import java.time.ZoneId
import java.time.ZonedDateTime

object Analysis {
    fun enqueue(ctx: Context, id: String) {
        Store.update(id) { it.copy(status = STATUS_PENDING, error = null) }
        val req = OneTimeWorkRequestBuilder<AnalysisWorker>()
            .setInputData(workDataOf("id" to id))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("analysis-$id", ExistingWorkPolicy.REPLACE, req)
    }
}

/** Events from a linked web page are offers or plans, never confirmed bookings: always only a suggestion to check. */
private const val LINK_MAX_CONFIDENCE = 0.6

class AnalysisWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("id") ?: return Result.failure()
        val entry = Store.get(id) ?: return Result.success()
        if (SupportNotes.blocksAi(applicationContext, entry)) {
            // Customer information stays local: no AI call, the note is only categorised.
            Store.update(id) {
                it.copy(
                    category = SUPPORT,
                    title = it.title.ifBlank {
                        // Never let a password end up in the title that shows in the list.
                        if (SupportNotes.looksLikeSecret(it)) "Support-Notiz" else it.text.lineSequence().firstOrNull().orEmpty().take(60)
                    },
                    status = STATUS_DONE, error = null,
                )
            }
            return Result.success()
        }
        val provider = Providers.current(applicationContext)
        if (provider.key.isBlank()) {
            fail(id, "Kein API-Key hinterlegt. Bitte in den Einstellungen eintragen.")
            return Result.success()
        }
        return try {
            val images = (listOfNotNull(entry.imageFile) + entry.pages)
                .map { Store.imageFile(it) }
                .filter { it.exists() }
                .map { it.readBytes() }
            var text = entry.text
            val audio = entry.audioFile?.let { Store.audioFile(it) }?.takeIf { it.exists() }
            if (audio != null && text.isBlank()) {
                text = provider.transcribe(audio.readBytes(), "audio/mp4").trim()
                val del = Settings.deleteAudio(applicationContext)
                Store.update(id) { it.copy(text = text, audioFile = if (del) null else it.audioFile) }
                if (del) audio.delete()
            }
            check(text.isNotBlank() || images.isNotEmpty()) { "Keine Sprache erkannt" }
            // A saved link: load the page and let the AI summarise it.
            val link = if (images.isEmpty()) WebPage.linkOf(text) else null
            var linkInfo = ""
            val forAi = if (link == null) text else {
                val fetched = WebPage.fetch(link)
                val page = fetched.page
                linkInfo = fetched.info
                val note = WebPage.withoutLink(text, link)
                buildString {
                    appendLine("Webseite: $link")
                    WebPage.urlDates(link).takeIf { it.isNotEmpty() }?.let {
                        appendLine("Daten aus der Adresse (gewähltes Datum der Seite, z. B. Abfahrt/Anreise): ${it.joinToString(", ")}")
                    }
                    if (page == null) appendLine("(Die Seite konnte nicht geladen werden. Nur aus der Adresse ableiten, nichts erfinden.)")
                    else {
                        if (page.title.isNotBlank()) appendLine("Seitentitel: ${page.title}")
                        appendLine("Seiteninhalt:")
                        appendLine(page.text)
                    }
                    if (note.isNotBlank()) appendLine("\nNotiz des Nutzers: $note")
                }
            }
            val r = provider.analyze(forAi, images, ZonedDateTime.now(ZoneId.of("Europe/Zurich")))
            Store.update(id) {
                it.copy(
                    link = link,
                    linkInfo = linkInfo,
                    title = r.titel,
                    summary = r.zusammenfassung,
                    category = r.kategorie,
                    tags = r.tags,
                    events = if (link != null) r.termine.map { ev -> ev.copy(confidence = minOf(ev.confidence, LINK_MAX_CONFIDENCE)) } else r.termine,
                    tasks = r.aufgaben,
                    reminderSuggestions = withPaymentDeadline(r),
                    receipt = r.beleg,
                    status = STATUS_DONE,
                    error = null,
                )
            }
            // Rules run after every analysis; then check whether this looks like something already stored.
            Store.update(id) { Rules.apply(it) }
            Store.get(id)?.let { e -> Store.update(id) { it.copy(duplicateOf = Similar.duplicateOf(e)?.id) } }
            Result.success()
        } catch (e: ApiException) {
            if ((e.code == 429 || e.code >= 500) && runAttemptCount < 3) {
                Result.retry()
            } else {
                fail(id, e.message ?: "API-Fehler")
                Result.success()
            }
        } catch (e: IOException) {
            if (runAttemptCount < 3) Result.retry() else {
                fail(id, "Netzwerkfehler: " + (e.message ?: ""))
                Result.success()
            }
        } catch (e: Exception) {
            fail(id, "Analyse fehlgeschlagen: " + (e.message ?: e.javaClass.simpleName))
            Result.success()
        }
    }

    private fun fail(id: String, msg: String) {
        Store.update(id) { it.copy(status = STATUS_FAILED, error = msg) }
    }

    /** A payment deadline on a receipt always becomes a reminder suggestion (09:00 on that day), unless the AI already made one. */
    private fun withPaymentDeadline(r: ch.rolfwalker.mindspace.core.AnalysisResult): List<ch.rolfwalker.mindspace.core.ReminderSuggestion> {
        val frist = r.beleg?.zahlungsfrist?.let { ch.rolfwalker.mindspace.core.parseReceiptDate(it) } ?: return r.erinnerungen
        val iso = frist.atTime(9, 0).atZone(ZoneId.of("Europe/Zurich")).format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME)
        if (r.erinnerungen.any { it.zeit?.startsWith(frist.toString()) == true }) return r.erinnerungen
        val who = r.beleg.haendler.ifBlank { r.titel }
        return r.erinnerungen + ch.rolfwalker.mindspace.core.ReminderSuggestion("Rechnung $who bezahlen", iso, 0.9)
    }
}
