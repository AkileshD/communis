package io.github.akileshd.communis.domain.model

import java.text.Normalizer
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Archive → Then and now (DECISIONS.md #159): an entry beside an older one. */
object ThenAndNow {
    /** Two entries of one folder are only worth comparing this far apart. */
    const val MIN_FOLDER_DAYS = 30L

    /** [folder] is null when the two share their title. */
    data class Pairing(val then: Entry, val now: Entry, val folder: Folder?)

    /**
     * The oldest and newest entry of each title written about on different days; then the same for
     * each folder that doesn't already hold such a pair. Newest "now" first.
     */
    fun pairs(entries: List<Entry>, folders: List<Folder>, members: Map<String, Set<String>>): List<Pairing> {
        val byAge = entries.sortedWith(compareBy<Entry> { it.experiencedOn }.thenBy { it.createdAt }.thenBy { it.id })
        val titled = byAge.groupBy { titleKey(it.title) }.filterKeys { it != null }.values
            .filter { it.first().experiencedOn < it.last().experiencedOn }
            .map { Pairing(it.first(), it.last(), folder = null) }
        val foldered = folders.mapNotNull { folder ->
            val ids = members[folder.id].orEmpty()
            if (titled.any { it.then.id in ids && it.now.id in ids }) return@mapNotNull null
            val inFolder = byAge.filter { it.id in ids }
            if (inFolder.size < 2) return@mapNotNull null
            Pairing(inFolder.first(), inFolder.last(), folder)
                .takeIf { ChronoUnit.DAYS.between(it.then.experiencedOn, it.now.experiencedOn) >= MIN_FOLDER_DAYS }
        }
        return (titled + foldered)
            .distinctBy { it.then.id to it.now.id }
            .sortedWith(compareByDescending<Pairing> { it.now.experiencedOn }.thenByDescending { it.now.createdAt }.thenBy { it.now.id })
    }

    /** Ignores case and surrounding spaces; entries without a title never match. */
    private fun titleKey(title: String?): String? =
        title?.trim()?.takeIf { it.isNotEmpty() }?.let { Normalizer.normalize(it, Normalizer.Form.NFC).lowercase(Locale.ROOT) }
}
