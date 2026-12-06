package ch.rolfwalker.mindspace.system

import android.Manifest
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import ch.rolfwalker.mindspace.R
import ch.rolfwalker.mindspace.core.Capture
import ch.rolfwalker.mindspace.core.Settings

/**
 * Optional screenshot observation. A JobScheduler job with a MediaStore content trigger wakes the app when
 * a new image appears (no foreground service needed). New screenshots only produce a notification
 * "In Mind Space ablegen?"; nothing is stored without tapping "Ablegen".
 */
object ScreenshotWatch {
    private const val JOB_ID = 4711
    const val ACTION_FILE = "ch.rolfwalker.mindspace.SCREENSHOT_FILE"
    const val ACTION_IGNORE = "ch.rolfwalker.mindspace.SCREENSHOT_IGNORE"

    fun permissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_IMAGES) + Notifier.notificationPermissions()
        else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

    fun hasImagePermission(ctx: Context): Boolean {
        val p = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    }

    fun enable(ctx: Context) {
        Settings.setScreenshotWatch(ctx, true)
        Settings.setLastShot(ctx, System.currentTimeMillis() / 1000) // only screenshots from now on
        schedule(ctx)
    }

    fun disable(ctx: Context) {
        Settings.setScreenshotWatch(ctx, false)
        ctx.getSystemService(JobScheduler::class.java).cancel(JOB_ID)
    }

    /** Content-trigger jobs fire once, so this is called again after every run, at app start and after boot. */
    fun schedule(ctx: Context) {
        if (!Settings.screenshotWatch(ctx) || !hasImagePermission(ctx)) return
        val info = JobInfo.Builder(JOB_ID, ComponentName(ctx, ScreenshotJobService::class.java))
            .addTriggerContentUri(
                JobInfo.TriggerContentUri(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS)
            )
            .setTriggerContentUpdateDelay(1500)
            .setTriggerContentMaxDelay(6000)
            .build()
        ctx.getSystemService(JobScheduler::class.java).schedule(info)
    }

    /** Looks for screenshots added since the last check and asks about each one. */
    fun check(ctx: Context) {
        if (!Settings.screenshotWatch(ctx) || !hasImagePermission(ctx)) return
        val since = Settings.lastShot(ctx)
        var newest = since
        val proj = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED)
        val sel = "${MediaStore.Images.Media.DATE_ADDED} > ? AND (" +
            "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ? OR ${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?)"
        val args = arrayOf(since.toString(), "%Screenshot%", "Screenshot%")
        val found = mutableListOf<Pair<Long, Uri>>()
        runCatching {
            ctx.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, proj, sel, args, "${MediaStore.Images.Media.DATE_ADDED} ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    newest = maxOf(newest, c.getLong(1))
                    found += id to ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                }
            }
        }
        Settings.setLastShot(ctx, newest)
        found.forEach { (id, uri) -> notifyAsk(ctx, id, uri) }
    }

    private fun notifyAsk(ctx: Context, id: Long, uri: Uri) {
        if (!Notifier.canPost(ctx)) return
        val notifId = (id % Int.MAX_VALUE).toInt()
        fun pi(action: String, code: Int) = PendingIntent.getBroadcast(
            ctx, code,
            Intent(ctx, ScreenshotActionReceiver::class.java).setAction(action).setData(uri).putExtra("notif", notifId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val thumb = runCatching { ctx.contentResolver.loadThumbnail(uri, Size(256, 256), null) }.getOrNull()
        val n = NotificationCompat.Builder(ctx, Notifier.CH_SCREENSHOT)
            .setSmallIcon(R.drawable.ic_stat_mind)
            .setContentTitle("In Mind Space ablegen?")
            .setContentText("Neuer Screenshot erkannt")
            .setLargeIcon(thumb)
            .addAction(0, "Ablegen", pi(ACTION_FILE, notifId))
            .addAction(0, "Ignorieren", pi(ACTION_IGNORE, notifId))
            .setAutoCancel(true)
            .setTimeoutAfter(10 * 60 * 1000L)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(notifId, n) }
    }
}

class ScreenshotJobService : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        ScreenshotWatch.check(this)
        ScreenshotWatch.schedule(this)
        return false
    }

    override fun onStopJob(params: JobParameters?): Boolean = true
}

class ScreenshotActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val notif = intent.getIntExtra("notif", 0)
        NotificationManagerCompat.from(ctx).cancel(notif)
        if (intent.action != ScreenshotWatch.ACTION_FILE) return
        val uri = intent.data ?: return
        val pending = goAsync()
        Thread {
            try {
                Capture.add(ctx.applicationContext, "", uri)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
