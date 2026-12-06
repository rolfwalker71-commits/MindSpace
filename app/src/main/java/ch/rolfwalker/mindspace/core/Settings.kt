package ch.rolfwalker.mindspace.core

import android.content.Context

enum class ProviderId(val label: String, val defaultModel: String) {
    GEMINI("Gemini", "gemini-flash-latest"),
    OPENAI("OpenAI", "gpt-5.4-mini"),
    CLAUDE("Claude", "claude-sonnet-5-5"),
}

object Settings {
    private fun p(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun provider(ctx: Context): ProviderId =
        runCatching { ProviderId.valueOf(p(ctx).getString("provider", ProviderId.GEMINI.name)!!) }
            .getOrDefault(ProviderId.GEMINI)

    fun setProvider(ctx: Context, id: ProviderId) = p(ctx).edit().putString("provider", id.name).apply()

    fun model(ctx: Context, id: ProviderId): String =
        p(ctx).getString("model_${id.name}", null)?.takeIf { it.isNotBlank() } ?: id.defaultModel

    fun setModel(ctx: Context, id: ProviderId, model: String) =
        p(ctx).edit().putString("model_${id.name}", model.trim()).apply()

    fun apiKey(ctx: Context, id: ProviderId): String = Secrets.get(ctx, "key_${id.name}")

    fun setApiKey(ctx: Context, id: ProviderId, key: String) = Secrets.put(ctx, "key_${id.name}", key.trim())

    /** Calendars to compare against. null = never chosen, which means all calendars. */
    fun readCalendarIds(ctx: Context): Set<Long>? =
        p(ctx).getStringSet("cal_read", null)?.mapNotNull { it.toLongOrNull() }?.toSet()

    fun setReadCalendarIds(ctx: Context, ids: Set<Long>) =
        p(ctx).edit().putStringSet("cal_read", ids.map { it.toString() }.toSet()).apply()

    /** Calendar new events are written to. null = first writable calendar. */
    fun writeCalendarId(ctx: Context): Long? =
        p(ctx).getLong("cal_write", -1L).takeIf { it >= 0 }

    fun setWriteCalendarId(ctx: Context, id: Long) = p(ctx).edit().putLong("cal_write", id).apply()

    fun screenshotWatch(ctx: Context): Boolean = p(ctx).getBoolean("shot_watch", false)

    fun setScreenshotWatch(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("shot_watch", on).apply()

    /** Newest MediaStore DATE_ADDED (seconds) already handled by the screenshot observer. */
    fun lastShot(ctx: Context): Long = p(ctx).getLong("shot_last", 0L)

    fun setLastShot(ctx: Context, secs: Long) = p(ctx).edit().putLong("shot_last", secs).apply()

    fun dailyEnabled(ctx: Context): Boolean = p(ctx).getBoolean("daily_on", false)

    fun setDailyEnabled(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("daily_on", on).apply()

    /** Time of the daily summary as minutes since midnight (default 07:30). */
    fun dailyMinutes(ctx: Context): Int = p(ctx).getInt("daily_min", 7 * 60 + 30)

    fun setDailyMinutes(ctx: Context, m: Int) = p(ctx).edit().putInt("daily_min", m).apply()

    /** Calendars that may be a target for new events. null = every writable calendar. */
    fun writeCalendarIds(ctx: Context): Set<Long>? =
        p(ctx).getStringSet("cal_write_set", null)?.mapNotNull { it.toLongOrNull() }?.toSet()

    fun setWriteCalendarIds(ctx: Context, ids: Set<Long>) =
        p(ctx).edit().putStringSet("cal_write_set", ids.map { it.toString() }.toSet()).apply()

    /** Calendars whose events may be sent to an AI provider. Default: none. */
    fun aiCalendarIds(ctx: Context): Set<Long> =
        p(ctx).getStringSet("cal_ai", emptySet())?.mapNotNull { it.toLongOrNull() }?.toSet().orEmpty()

    fun setAiCalendarIds(ctx: Context, ids: Set<Long>) =
        p(ctx).edit().putStringSet("cal_ai", ids.map { it.toString() }.toSet()).apply()

    /** Comma-separated keywords that route a new event to this calendar. */
    fun calendarKeywords(ctx: Context, id: Long): String = p(ctx).getString("cal_kw_$id", "").orEmpty()

    fun setCalendarKeywords(ctx: Context, id: Long, kw: String) = p(ctx).edit().putString("cal_kw_$id", kw).apply()

    /** Confidence below which an event or reminder counts as uncertain (always checked in a preview first). */
    fun uncertain(ctx: Context): Double = p(ctx).getFloat("uncertain", DEFAULT_UNCERTAIN.toFloat()).toDouble()

    fun setUncertain(ctx: Context, v: Double) {
        p(ctx).edit().putFloat("uncertain", v.toFloat()).apply()
        uncertainThreshold = v
    }

    /** Minimum length of a free slot proposed by "Freie Zeit finden" (minutes). */
    fun freeMinutes(ctx: Context): Int = p(ctx).getInt("free_min", 30)

    fun setFreeMinutes(ctx: Context, m: Int) = p(ctx).edit().putInt("free_min", m).apply()

    /** "system" (default), "light" or "dark". */
    fun themeMode(ctx: Context): String = p(ctx).getString("theme", "system") ?: "system"

    fun setThemeMode(ctx: Context, mode: String) = p(ctx).edit().putString("theme", mode).apply()

    /** Delete the audio file once it has been transcribed (default on). */
    fun deleteAudio(ctx: Context): Boolean = p(ctx).getBoolean("delete_audio", true)

    fun setDeleteAudio(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("delete_audio", on).apply()

    /** App lock (fingerprint or device PIN) on/off. */
    fun lockEnabled(ctx: Context): Boolean = p(ctx).getBoolean("lock_on", false)

    fun setLockEnabled(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("lock_on", on).apply()

    /** Minutes in the background before the lock applies again (0 = every time). */
    fun lockMinutes(ctx: Context): Int = p(ctx).getInt("lock_min", 1)

    fun setLockMinutes(ctx: Context, m: Int) = p(ctx).edit().putInt("lock_min", m).apply()

    /** Hide the app preview in the app switcher and block screenshots (FLAG_SECURE) while the lock is on. */
    fun secureWindow(ctx: Context): Boolean = p(ctx).getBoolean("secure_window", true)

    fun setSecureWindow(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("secure_window", on).apply()

    /** Entries of the category "Support" may be sent to the AI. Default off: they stay local, without AI analysis. */
    fun supportAnalyze(ctx: Context): Boolean = p(ctx).getBoolean("support_ai", false)

    fun setSupportAnalyze(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("support_ai", on).apply()

    /** Entries of the category "Support" need an extra unlock (fingerprint or PIN) every time the app comes back. */
    fun supportLocked(ctx: Context): Boolean = p(ctx).getBoolean("support_lock", false)

    fun setSupportLocked(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("support_lock", on).apply()

    /** Folder (SAF tree URI) the backups go to; empty = none chosen. */
    fun backupTree(ctx: Context): String = p(ctx).getString("backup_tree", "").orEmpty()

    fun setBackupTree(ctx: Context, uri: String) = p(ctx).edit().putString("backup_tree", uri).apply()

    /** Backup password; kept encrypted (Keystore) so the automatic backup can run without asking. */
    fun backupPassword(ctx: Context): String = Secrets.get(ctx, "backup_pw")

    fun setBackupPassword(ctx: Context, pw: String) = Secrets.put(ctx, "backup_pw", pw)

    /** Days between automatic backups; 0 = off. */
    fun backupDays(ctx: Context): Int = p(ctx).getInt("backup_days", 0)

    fun setBackupDays(ctx: Context, d: Int) = p(ctx).edit().putInt("backup_days", d).apply()

    /** Time of the last successful backup (ms), 0 = never, and the last error (empty = none). */
    fun backupLastAt(ctx: Context): Long = p(ctx).getLong("backup_last", 0L)

    fun backupLastError(ctx: Context): String = p(ctx).getString("backup_err", "").orEmpty()

    fun setBackupResult(ctx: Context, at: Long, error: String) = p(ctx).edit().putLong("backup_last", at).putString("backup_err", error).apply()

    /** Weekly preview notification on Sunday evening (local, no AI). */
    fun weeklyEnabled(ctx: Context): Boolean = p(ctx).getBoolean("weekly_on", false)

    fun setWeeklyEnabled(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("weekly_on", on).apply()

    /** The saved AI week preview, when it was made and a fingerprint of what it was made from. */
    fun agendaPreview(ctx: Context): String = p(ctx).getString("agenda_text", "").orEmpty()

    fun agendaPreviewAt(ctx: Context): Long = p(ctx).getLong("agenda_at", 0L)

    fun agendaPreviewHash(ctx: Context): Int = p(ctx).getInt("agenda_hash", 0)

    fun setAgendaPreview(ctx: Context, text: String, hash: Int) =
        p(ctx).edit().putString("agenda_text", text).putLong("agenda_at", System.currentTimeMillis()).putInt("agenda_hash", hash).apply()
}
