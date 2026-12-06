package ch.rolfwalker.mindspace.core

/** Similar entries and duplicate detection, computed locally from words, tags and category. */
object Similar {
    private val stop = setOf("und", "oder", "der", "die", "das", "den", "dem", "ein", "eine", "mit", "für", "von", "auf", "ist", "sind", "wird", "nicht", "auch", "dass", "zum", "zur", "bei", "nach", "über", "the", "and", "for", "with")

    private fun words(s: String): Set<String> =
        s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 4 && it !in stop }.toSet()

    private fun tokens(e: Entry): Set<String> = words(e.title + " " + e.summary + " " + e.text)

    private fun jaccard(a: Set<*>, b: Set<*>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        return a.intersect(b).size.toDouble() / a.union(b).size
    }

    fun score(a: Entry, b: Entry): Double {
        val tags = jaccard(a.tags.map { it.lowercase() }.toSet(), b.tags.map { it.lowercase() }.toSet())
        return 0.6 * jaccard(tokens(a), tokens(b)) + 0.3 * tags + if (a.category == b.category) 0.1 else 0.0
    }

    /** The most related entries, best first. Pending/failed entries without content are ignored. */
    fun related(e: Entry, n: Int = 5, min: Double = 0.2): List<Entry> =
        Store.entries.filter { it.id != e.id && it.status == STATUS_DONE }
            .map { it to score(e, it) }.filter { it.second >= min }
            .sortedByDescending { it.second }.take(n).map { it.first }

    /** An older entry that looks like [e]: same link, same invoice, identical text or almost the same words. */
    fun duplicateOf(e: Entry): Entry? = Store.entries.filter { it.id != e.id && it.createdAt <= e.createdAt }.firstOrNull { o ->
        (e.link != null && e.link == o.link) ||
            (e.receipt?.rechnungsnummer?.isNotBlank() == true && e.receipt.rechnungsnummer == o.receipt?.rechnungsnummer &&
                e.receipt.haendler.equals(o.receipt.haendler, true)) ||
            (e.text.isNotBlank() && e.text.trim().equals(o.text.trim(), true)) ||
            tokens(e).let { t -> t.size >= 6 && jaccard(t, tokens(o)) >= 0.8 }
    }

    /** Merges [from] into [into]: tags, tasks, collections and extra text move over, then [from] is deleted. */
    fun merge(fromId: String, intoId: String) {
        val from = Store.get(fromId) ?: return
        Store.update(intoId) { o ->
            o.copy(
                tags = (o.tags + from.tags).distinct(),
                tasks = (o.tasks + from.tasks).distinct(),
                doneTasks = (o.doneTasks + from.doneTasks).distinct(),
                collectionIds = (o.collectionIds + from.collectionIds).distinct(),
                important = o.important || from.important,
                text = if (from.text.isNotBlank() && !o.text.contains(from.text.trim())) (o.text + "\n\n" + from.text.trim()).trim() else o.text,
            )
        }
        Store.remove(fromId)
    }
}
