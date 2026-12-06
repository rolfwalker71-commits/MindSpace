package ch.rolfwalker.mindspace.core

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** If-then rules (files/rules.json). They run after every analysis and can be switched off one by one. */
object Rules {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var file: File
    val all = mutableStateListOf<Rule>()

    fun init(ctx: Context) {
        file = File(ctx.filesDir, "rules.json")
        if (file.exists()) runCatching { all.addAll(json.decodeFromString<List<Rule>>(file.readText())) }
    }

    fun reload() {
        all.clear()
        if (file.exists()) runCatching { all.addAll(json.decodeFromString<List<Rule>>(file.readText())) }
    }

    fun add(r: Rule) { all.add(r.copy(id = UUID.randomUUID().toString())); save() }

    fun update(id: String, change: (Rule) -> Rule) {
        val i = all.indexOfFirst { it.id == id }
        if (i >= 0) { all[i] = change(all[i]); save() }
    }

    fun delete(id: String) { all.removeAll { it.id == id }; save() }

    fun matches(r: Rule, e: Entry): Boolean {
        val v = r.condValue.trim()
        if (v.isEmpty()) return false
        return when (r.condKind) {
            COND_CATEGORY -> e.category.equals(v, ignoreCase = true)
            COND_TAG -> e.tags.any { it.equals(v.removePrefix("#"), ignoreCase = true) }
            COND_KEYWORD -> (e.text + " " + e.title + " " + e.summary).contains(v, ignoreCase = true)
            else -> false
        }
    }

    /** How many stored entries this rule would hit (preview in the editor). */
    fun previewCount(r: Rule): Int = Store.entries.count { matches(r, it) }

    /** Applies one rule to an entry. Safe to run repeatedly: nothing is added twice. */
    fun applyTo(r: Rule, e: Entry): Entry {
        if (!r.enabled || !matches(r, e)) return e
        return when (r.actKind) {
            ACT_CALENDAR -> r.actValue.toLongOrNull()?.let { e.copy(targetCalendarId = it) } ?: e
            ACT_COLLECTION -> if (Collections.get(r.actValue) != null && r.actValue !in e.collectionIds) e.copy(collectionIds = e.collectionIds + r.actValue) else e
            ACT_TAG -> {
                val t = r.actValue.trim().removePrefix("#").lowercase()
                if (t.isNotEmpty() && e.tags.none { it.equals(t, true) }) e.copy(tags = e.tags + t) else e
            }
            ACT_REMINDER -> {
                val title = e.title.ifBlank { "Eintrag" }
                if (e.reminderSuggestions.any { it.titel == title } || e.reminders.any { it.title == title }) e
                else e.copy(reminderSuggestions = e.reminderSuggestions + ReminderSuggestion(title, null, 0.5))
            }
            ACT_IMPORTANT -> e.copy(important = true)
            else -> e
        }
    }

    /** Runs every enabled rule on the entry, in list order. */
    fun apply(e: Entry): Entry = all.fold(e) { acc, r -> applyTo(r, acc) }

    /** Readable one-liner, e.g. "Kategorie = Beleg → Sammlung Steuern". */
    fun describe(ctx: Context, r: Rule): String {
        val cond = when (r.condKind) {
            COND_CATEGORY -> "Kategorie = ${r.condValue}"
            COND_TAG -> "Tag = #${r.condValue.removePrefix("#")}"
            else -> "Text enthält \"${r.condValue}\""
        }
        val act = when (r.actKind) {
            ACT_CALENDAR -> "Zielkalender ${CalendarAccess.calendars(ctx).firstOrNull { it.id.toString() == r.actValue }?.name ?: "(unbekannt)"}"
            ACT_COLLECTION -> "Sammlung ${Collections.get(r.actValue)?.name ?: "(gelöscht)"}"
            ACT_TAG -> "Tag #${r.actValue.removePrefix("#")}"
            ACT_REMINDER -> "Erinnerung vorschlagen"
            else -> "als wichtig markieren"
        }
        return "$cond → $act"
    }

    @Synchronized
    private fun save() {
        val tmp = File(file.parentFile, "rules.json.tmp")
        tmp.writeText(json.encodeToString(all.toList()))
        tmp.renameTo(file)
    }
}
