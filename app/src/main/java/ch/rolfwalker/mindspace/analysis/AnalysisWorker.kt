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
import ch.rolfwalker.mindspace.core.Settings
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

class AnalysisWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("id") ?: return Result.failure()
        val entry = Store.get(id) ?: return Result.success()
        val provider = Providers.current(applicationContext)
        if (provider.key.isBlank()) {
            fail(id, "Kein API-Key hinterlegt. Bitte in den Einstellungen eintragen.")
            return Result.success()
        }
        return try {
            val image = entry.imageFile
                ?.let { Store.imageFile(it) }
                ?.takeIf { it.exists() }
                ?.readBytes()
            var text = entry.text
            val audio = entry.audioFile?.let { Store.audioFile(it) }?.takeIf { it.exists() }
            if (audio != null && text.isBlank()) {
                text = provider.transcribe(audio.readBytes(), "audio/mp4").trim()
                val del = Settings.deleteAudio(applicationContext)
                Store.update(id) { it.copy(text = text, audioFile = if (del) null else it.audioFile) }
                if (del) audio.delete()
            }
            check(text.isNotBlank() || image != null) { "Keine Sprache erkannt" }
            val r = provider.analyze(text, image, ZonedDateTime.now(ZoneId.of("Europe/Zurich")))
            Store.update(id) {
                it.copy(
                    title = r.titel,
                    summary = r.zusammenfassung,
                    category = r.kategorie,
                    tags = r.tags,
                    events = r.termine,
                    tasks = r.aufgaben,
                    reminderSuggestions = r.erinnerungen,
                    status = STATUS_DONE,
                    error = null,
                )
            }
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
}
