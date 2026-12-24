package eu.kanade.tachiyomi.ui.manga

import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.util.lang.toNormalized
import java.util.Locale
import yokai.util.normalizedLevenshteinSimilarity

data class BetterSourceAlternative(
    val source: CatalogueSource,
    val sManga: SManga,
    val chapterCount: Int,
    val extraChapters: Int,
    val latestChapterNumber: Float?,
)

fun selectCandidateSourcesForBetterCheck(
    allSources: List<CatalogueSource>,
    currentSourceId: Long,
    currentLang: String,
    enabledLanguages: Set<String>,
    hiddenSourceIds: Set<String>,
    pinnedSourceIds: Set<String>,
    maxCandidates: Int = 6,
): List<CatalogueSource> {
    if (maxCandidates <= 0) return emptyList()

    val eligible = allSources.filter { source ->
        source.id != currentSourceId &&
            source.id != LocalSource.ID &&
            source.lang in enabledLanguages &&
            source.id.toString() !in hiddenSourceIds
    }
    if (eligible.isEmpty()) return emptyList()

    val normalizedLang = currentLang.trim().lowercase(Locale.ROOT)
    val langPool = if (normalizedLang.isNotEmpty() && normalizedLang != "all" && normalizedLang != "other") {
        eligible.filter { it.lang.equals(normalizedLang, ignoreCase = true) }.ifEmpty { eligible }
    } else {
        eligible
    }

    return langPool
        .sortedWith(
            compareBy(
                { it.id.toString() !in pinnedSourceIds },
                { it.name.lowercase(Locale.ROOT) },
            ),
        )
        .take(maxCandidates)
}

fun selectConfiguredExtraUpdateSources(
    allSources: List<CatalogueSource>,
    currentSourceId: Long,
    selectedSourceIds: Set<String>,
): List<CatalogueSource> {
    if (selectedSourceIds.isEmpty()) return emptyList()
    return allSources
        .filter { source ->
            source.id != currentSourceId &&
                source.id != LocalSource.ID &&
                source.id.toString() in selectedSourceIds
        }
        .sortedBy { it.name.lowercase(Locale.ROOT) }
}

fun parseNotifiedChapterMap(entries: Set<String>): MutableMap<Pair<Long, Long>, Int> {
    val result = HashMap<Pair<Long, Long>, Int>()
    for (entry in entries) {
        val parts = entry.split(':')
        if (parts.size != 3) continue
        val mangaId = parts[0].toLongOrNull() ?: continue
        val sourceId = parts[1].toLongOrNull() ?: continue
        val count = parts[2].toIntOrNull() ?: continue
        result[mangaId to sourceId] = count
    }
    return result
}

fun encodeNotifiedChapterMap(map: Map<Pair<Long, Long>, Int>): Set<String> {
    return map.entries.map { (key, count) -> "${key.first}:${key.second}:$count" }.toSet()
}

fun shouldNotifyAlternativeChapter(
    currentCount: Int,
    remoteCount: Int,
    lastNotifiedCount: Int?,
): Boolean {
    return remoteCount > currentCount && (lastNotifiedCount == null || remoteCount > lastNotifiedCount)
}

fun findBestTitleMatch(
    targetTitle: String,
    candidates: List<SManga>,
    minSimilarity: Double = 0.72,
): SManga? {
    val normalizedTarget = targetTitle.toNormalized().lowercase(Locale.ROOT)
    if (normalizedTarget.isBlank() || candidates.isEmpty()) return null

    var bestMatch: SManga? = null
    var bestScore = -1.0

    for (candidate in candidates) {
        val normalizedCandidate = candidate.title.toNormalized().lowercase(Locale.ROOT)
        if (normalizedCandidate.isBlank()) continue
        if (normalizedCandidate == normalizedTarget) {
            return candidate
        }
        val score = normalizedLevenshteinSimilarity(normalizedTarget, normalizedCandidate)
        if (score >= minSimilarity && score > bestScore) {
            bestScore = score
            bestMatch = candidate
        }
    }

    return bestMatch
}

fun rankBetterSourceAlternatives(
    alternatives: List<BetterSourceAlternative>,
    currentChapterCount: Int,
    pinnedSourceIds: Set<String>,
): List<BetterSourceAlternative> {
    return alternatives
        .filter { it.chapterCount > currentChapterCount }
        .sortedWith(
            compareByDescending<BetterSourceAlternative> { it.chapterCount }
                .thenByDescending { it.latestChapterNumber ?: -1f }
                .thenBy { it.source.id.toString() !in pinnedSourceIds }
                .thenBy { it.source.name.lowercase(Locale.ROOT) },
        )
}
