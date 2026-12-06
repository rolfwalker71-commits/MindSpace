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

    /** Minimum length of a free slot proposed by "Freie Zeit finden" (minutes). */
    fun freeMinutes(ctx: Context): Int = p(ctx).getInt("free_min", 30)

    fun setFreeMinutes(ctx: Context, m: Int) = p(ctx).edit().putInt("free_min", m).apply()

    /** "system" (default), "light" or "dark". */
    fun themeMode(ctx: Context): String = p(ctx).getString("theme", "system") ?: "system"

    fun setThemeMode(ctx: Context, mode: String) = p(ctx).edit().putString("theme", mode).apply()

    /** Delete the audio file once it has been transcribed (default on). */
    fun deleteAudio(ctx: Context): Boolean = p(ctx).getBoolean("delete_audio", true)

    fun setDeleteAudio(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("delete_audio", on).apply()
}
