package eu.kanade.tachiyomi.ui.source.globalsearch

import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.util.lang.toNormalized
import java.util.Locale
import yokai.util.normalizedLevenshteinSimilarity

fun pickBestMatchingSearchManga(query: String, mangas: List<Manga>): Manga? {
    if (mangas.isEmpty()) return null
    val candidates = mangas.take(3)
    val normalizedQuery = query.toNormalized().lowercase(Locale.ROOT)
    if (normalizedQuery.isBlank()) return candidates.first()

    var bestManga: Manga = candidates.first()
    var bestScore = -1.0

    for (candidate in candidates) {
        val normalizedTitle = candidate.title.toNormalized().lowercase(Locale.ROOT)
        if (normalizedTitle == normalizedQuery) {
            return candidate
        }
        val score = if (normalizedTitle.isBlank()) {
            0.0
        } else {
            normalizedLevenshteinSimilarity(normalizedQuery, normalizedTitle)
        }
        if (score > bestScore) {
            bestScore = score
            bestManga = candidate
        }
    }

    return bestManga
}

data class GlobalSearchSortKey(
    val sourceId: Long,
    val hasResults: Boolean,
    val chapterCount: Int?,
    val isPinned: Boolean,
    val loadTime: Long,
    val sortName: String,
)

fun compareGlobalSearchItems(
    a: GlobalSearchSortKey,
    b: GlobalSearchSortKey,
    sortByChapters: Boolean,
): Int {
    val resultCmp = b.hasResults.compareTo(a.hasResults)
    if (resultCmp != 0) return resultCmp

    if (sortByChapters && a.hasResults && b.hasResults) {
        val knownA = a.chapterCount != null
        val knownB = b.chapterCount != null
        val knownCmp = knownB.compareTo(knownA)
        if (knownCmp != 0) return knownCmp
        if (knownA && knownB) {
            val countCmp = b.chapterCount!!.compareTo(a.chapterCount!!)
            if (countCmp != 0) return countCmp
        }
    }

    val pinCmp = b.isPinned.compareTo(a.isPinned)
    if (pinCmp != 0) return pinCmp

    val timeCmp = a.loadTime.compareTo(b.loadTime)
    if (timeCmp != 0) return timeCmp

    val nameCmp = a.sortName.compareTo(b.sortName)
    if (nameCmp != 0) return nameCmp

    return a.sourceId.compareTo(b.sourceId)
}
