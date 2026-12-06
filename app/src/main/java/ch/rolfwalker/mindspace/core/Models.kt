package ch.rolfwalker.mindspace.core

import kotlinx.serialization.Serializable

const val STATUS_PENDING = "pending"
const val STATUS_DONE = "done"
const val STATUS_FAILED = "failed"

/** Confidence below this value marks an event as uncertain (see PROMPT.md, "Unsichere Ergebnisse"). */
const val UNCERTAIN_THRESHOLD = 0.7

val CATEGORIES = listOf("Termin", "Aufgabe", "Idee", "Rezept", "Einkauf", "Kontakt", "Wissen", "Beleg", "Sonstiges")

@Serializable
data class EventSuggestion(
    val titel: String = "",
    val start: String? = null,
    val ende: String? = null,
    val ort: String? = null,
    val ganztaegig: Boolean = false,
    val confidence: Double = 0.0,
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
)

@Serializable
data class Entry(
    val id: String,
    val createdAt: Long,
    val text: String = "",
    val imageFile: String? = null,
    val title: String = "",
    val summary: String = "",
    val category: String = "Sonstiges",
    val tags: List<String> = emptyList(),
    val events: List<EventSuggestion> = emptyList(),
    val tasks: List<String> = emptyList(),
    val status: String = STATUS_PENDING,
    val error: String? = null,
)
