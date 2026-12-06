package ch.rolfwalker.mindspace.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val STATUS_PENDING = "pending"
const val STATUS_DONE = "done"
/** Category for customer information; stays local unless "Support-Notizen analysieren" is on. */
const val SUPPORT = "Support"
const val STATUS_FAILED = "failed"

/** Confidence below this value marks an event as uncertain (see PROMPT.md, "Unsichere Ergebnisse"). */
const val DEFAULT_UNCERTAIN = 0.7

/** Current threshold (setting, loaded at app start). */
var uncertainThreshold: Double = DEFAULT_UNCERTAIN

val CATEGORIES = listOf("Termin", "Aufgabe", "Idee", "Rezept", "Einkauf", "Kontakt", "Wissen", "Beleg", "Sonstiges")

@Serializable
data class EventSuggestion(
    val titel: String = "",
    val start: String? = null,
    val ende: String? = null,
    val ort: String? = null,
    val ganztaegig: Boolean = false,
    val confidence: Double = 0.0,
    /** Short keyword from the AI ("familie", "arbeit"), never a calendar id. Used to suggest a target calendar. */
    @SerialName("kalender_hinweis") val kalenderHinweis: String? = null,
)

/** A deadline/point in time the AI found ("bis Freitag zahlen"). Only a suggestion until the user sets it up. */
@Serializable
data class ReminderSuggestion(
    val titel: String = "",
    val zeit: String? = null,
    val confidence: Double = 0.0,
)

const val REMINDER_SCHEDULED = "scheduled"
const val REMINDER_DONE = "done"

/** A reminder the user confirmed. [at] is epoch millis. */
@Serializable
data class Reminder(
    val id: String,
    val title: String,
    val at: Long,
    val state: String = REMINDER_SCHEDULED,
)

/**
 * Link from an entry to a calendar event. Event ids can change through CalDAV sync, so title and start are kept
 * to find the event again.
 */
@Serializable
data class LinkedEvent(val eventId: Long, val calendarId: Long, val title: String, val start: Long)

/** Receipt/invoice details from the AI. Missing values stay null/blank; nothing is ever paid automatically. */
@Serializable
data class Receipt(
    val haendler: String = "",
    /** dd.MM.yyyy as shown on the document, or ISO date; kept as text because OCR dates are often partial. */
    val datum: String? = null,
    val betrag: Double? = null,
    val waehrung: String = "CHF",
    val mwst: Double? = null,
    val zahlungsfrist: String? = null,
    val rechnungsnummer: String = "",
    @SerialName("iban_referenz") val ibanReferenz: String = "",
)

/** JSON schema the AI must answer with. */
@Serializable
data class AnalysisResult(
    val titel: String = "",
    val zusammenfassung: String = "",
    val kategorie: String = "Sonstiges",
    val tags: List<String> = emptyList(),
    val termine: List<EventSuggestion> = emptyList(),
    val aufgaben: List<String> = emptyList(),
    val erinnerungen: List<ReminderSuggestion> = emptyList(),
    val beleg: Receipt? = null,
)

@Serializable
data class Entry(
    val id: String,
    val createdAt: Long,
    val text: String = "",
    val imageFile: String? = null,
    /** Voice note recorded in the app; removed after transcription unless the setting says otherwise. */
    val audioFile: String? = null,
    /** Further pages of a multi-page scan; [imageFile] is page 1. */
    val pages: List<String> = emptyList(),
    val receipt: Receipt? = null,
    /** Web address of a saved link; the page is summarised in [summary]. */
    val link: String? = null,
    /** What loading the linked page gave ("Seite geladen: ...", "HTTP 403 ..."), shown under the link. */
    val linkInfo: String = "",
    val title: String = "",
    val summary: String = "",
    val category: String = "Sonstiges",
    val tags: List<String> = emptyList(),
    val events: List<EventSuggestion> = emptyList(),
    val tasks: List<String> = emptyList(),
    val doneTasks: List<String> = emptyList(),
    val reminderSuggestions: List<ReminderSuggestion> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    val linkedEvents: List<LinkedEvent> = emptyList(),
    /** Collections (projects) this entry belongs to; an entry can be in several. */
    val collectionIds: List<String> = emptyList(),
    val important: Boolean = false,
    /** Customer of a support note; the customer view groups by it. */
    val customer: String = "",
    /** The user allowed this one support note to be analysed by the AI although the general switch is off. */
    val aiAllowed: Boolean = false,
    /** Calendar a rule assigned for new events of this entry; beats the keyword suggestion. */
    val targetCalendarId: Long? = null,
    /** Set after analysis when this entry looks like an already stored one; the user decides what to do. */
    val duplicateOf: String? = null,
    val status: String = STATUS_PENDING,
    val error: String? = null,
)

/** A collection (project) such as "Reise". Its calendars show their events next to the entries. */
@Serializable
data class Collection(
    val id: String,
    val name: String,
    val calendarIds: List<Long> = emptyList(),
    /** Central AI summary of the whole collection, with the time it was made and a fingerprint of what it was made from. */
    val summary: String = "",
    val summaryAt: Long = 0,
    val summaryHash: Int = 0,
)

const val COND_CATEGORY = "category"
const val COND_TAG = "tag"
const val COND_KEYWORD = "keyword"
const val ACT_CALENDAR = "calendar"
const val ACT_COLLECTION = "collection"
const val ACT_TAG = "tag"
const val ACT_REMINDER = "reminder"
const val ACT_IMPORTANT = "important"

/** If-then rule that runs after every analysis. [condValue] and [actValue] are text, ids as strings. */
@Serializable
data class Rule(
    val id: String,
    val enabled: Boolean = true,
    val condKind: String = COND_CATEGORY,
    val condValue: String = "",
    val actKind: String = ACT_COLLECTION,
    val actValue: String = "",
)

/** Parses "dd.MM.yyyy" (also d.M.yy and ISO dates) from receipts; null if it is not a date. */
fun parseReceiptDate(s: String): java.time.LocalDate? {
    val t = s.trim()
    for (f in listOf("dd.MM.yyyy", "d.M.yyyy", "d.M.yy", "yyyy-MM-dd")) {
        runCatching { return java.time.LocalDate.parse(t, java.time.format.DateTimeFormatter.ofPattern(f)) }
    }
    return null
}
