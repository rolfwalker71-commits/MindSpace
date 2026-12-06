package ch.rolfwalker.mindspace.system

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import ch.rolfwalker.mindspace.core.Backup
import ch.rolfwalker.mindspace.core.Settings
import java.util.concurrent.TimeUnit

/** Periodic encrypted backup into the chosen folder (daily or weekly). The result shows in the settings. */
class BackupWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        run(applicationContext) // failures are reported in the settings, not retried blindly
        return Result.success()
    }

    companion object {
        private const val NAME = "backup-auto"

        /** Runs one backup now. Returns an error text or null. Stores the result for the settings screen. */
        fun run(ctx: Context): String? {
            val tree = Settings.backupTree(ctx)
            val pw = Settings.backupPassword(ctx)
            val err = when {
                tree.isBlank() -> "Kein Backup-Ordner gewählt"
                pw.isBlank() -> "Kein Backup-Passwort gesetzt"
                else -> runCatching { Backup.writeToTree(ctx, Uri.parse(tree), pw) }.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }
            }
            Settings.setBackupResult(ctx, if (err == null) System.currentTimeMillis() else Settings.backupLastAt(ctx), err.orEmpty())
            return err
        }

        fun schedule(ctx: Context) {
            val wm = WorkManager.getInstance(ctx)
            val days = Settings.backupDays(ctx)
            if (days <= 0) { wm.cancelUniqueWork(NAME); return }
            val req = PeriodicWorkRequestBuilder<BackupWorker>(days.toLong(), TimeUnit.DAYS).build()
            wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
