package ch.rolfwalker.mindspace.core

import android.content.Context
import ch.rolfwalker.mindspace.system.Reminders

/** Deletes an entry for good: its reminders (alarms, notifications), image and audio files. Calendar events stay. */
object EntryDelete {
    fun delete(ctx: Context, id: String) {
        Store.get(id)?.reminders?.forEach { Reminders.remove(ctx, id, it.id) }
        Store.remove(id)
    }
}
