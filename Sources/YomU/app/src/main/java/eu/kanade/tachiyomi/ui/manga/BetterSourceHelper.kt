package eu.kanade.tachiyomi.ui.manga

import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.util.lang.toNormalized
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import yokai.util.normalizedLevenshteinSimilarity

private val altHintsJson = Json { ignoreUnknownKeys = true }

@Serializable
data class AltSourceUpdateHint(
    val mangaId: Long,
    val mangaTitle: String,
    val sourceId: Long,
    val sourceName: String,
    val remoteChapterCount: Int,
    val currentChapterCount: Int,
    val detectedAtMs: Long,
)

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
    preferredSourceIds: Set<String> = emptySet(),
    maxCandidates: Int = 12,
): List<CatalogueSource> {
    if (maxCandidates <= 0) return emptyList()

    val normalizedLang = currentLang.trim().lowercase(Locale.ROOT)
    val hasConcreteLang = normalizedLang.isNotEmpty() && normalizedLang != "all" && normalizedLang != "other"

    val eligible = allSources.filter { source ->
        val langAllowed = source.lang in enabledLanguages ||
            (hasConcreteLang && source.lang.equals(normalizedLang, ignoreCase = true))
        source.id != currentSourceId &&
            source.id != LocalSource.ID &&
            langAllowed &&
            source.id.toString() !in hiddenSourceIds
    }
    if (eligible.isEmpty()) return emptyList()

    val langPool = if (hasConcreteLang) {
        eligible.filter { it.lang.equals(normalizedLang, ignoreCase = true) }.ifEmpty { eligible }
    } else {
        eligible
    }

    return langPool
        .sortedWith(
            compareBy(
                { it.id.toString() !in pinnedSourceIds },
                { it.id.toString() !in preferredSourceIds },
                { it.name.lowercase(Locale.ROOT) },
            ),
        )
        .take(maxCandidates)
}

fun selectConfiguredExtraUpdateSources(
    allSources: List<CatalogueSource>,
    currentSourceId: Long,
    selectedSourceIds: Set<String>,
    hiddenSourceIds: Set<String> = emptySet(),
    enabledLanguages: Set<String>? = null,
): List<CatalogueSource> {
    if (selectedSourceIds.isEmpty()) return emptyList()
    return allSources
        .filter { source ->
            source.id != currentSourceId &&
                source.id != LocalSource.ID &&
                source.id.toString() in selectedSourceIds &&
                source.id.toString() !in hiddenSourceIds &&
                (enabledLanguages == null || source.lang in enabledLanguages)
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

@Volatile
private var cachedAltHintsRaw: String? = null

@Volatile
private var cachedAltHintsMap: Map<Long, List<AltSourceUpdateHint>> = emptyMap()

fun parseAltSourceHints(rawJson: String): Map<Long, List<AltSourceUpdateHint>> {
    if (rawJson.isBlank()) return emptyMap()
    if (rawJson == cachedAltHintsRaw) return cachedAltHintsMap
    val list = try {
        altHintsJson.decodeFromString(ListSerializer(AltSourceUpdateHint.serializer()), rawJson)
    } catch (_: Exception) {
        return emptyMap()
    }
    val parsed = list
        .filter { it.remoteChapterCount > it.currentChapterCount }
        .groupBy { it.mangaId }
        .mapValues { (_, items) ->
            items
                .distinctBy { it.sourceId }
                .sortedWith(
                    compareByDescending<AltSourceUpdateHint> { it.remoteChapterCount }
                        .thenBy { it.sourceName.lowercase(Locale.ROOT) },
                )
        }
    cachedAltHintsRaw = rawJson
    cachedAltHintsMap = parsed
    return parsed
}

fun encodeAltSourceHints(hints: Map<Long, List<AltSourceUpdateHint>>): String {
    val flat = hints.values.flatten()
    if (flat.isEmpty()) return ""
    return altHintsJson.encodeToString(ListSerializer(AltSourceUpdateHint.serializer()), flat)
}

fun mergeAltSourceHints(
    existing: Map<Long, List<AltSourceUpdateHint>>,
    fresh: List<AltSourceUpdateHint>,
    currentCountsByManga: Map<Long, Int>,
): Map<Long, List<AltSourceUpdateHint>> {
    val merged = HashMap<Long, MutableMap<Long, AltSourceUpdateHint>>()
    for ((mangaId, list) in existing) {
        val currentCount = currentCountsByManga[mangaId]
        val perSource = LinkedHashMap<Long, AltSourceUpdateHint>()
        for (hint in list) {
            val effectiveCurrent = currentCount ?: hint.currentChapterCount
            if (hint.remoteChapterCount > effectiveCurrent) {
                perSource[hint.sourceId] = hint.copy(currentChapterCount = effectiveCurrent)
            }
        }
        if (perSource.isNotEmpty()) merged[mangaId] = perSource
    }
    for (hint in fresh) {
        if (hint.remoteChapterCount <= hint.currentChapterCount) continue
        merged.getOrPut(hint.mangaId) { LinkedHashMap() }[hint.sourceId] = hint
    }
    return merged.mapValues { (_, perSource) ->
        perSource.values.sortedWith(
            compareByDescending<AltSourceUpdateHint> { it.remoteChapterCount }
                .thenBy { it.sourceName.lowercase(Locale.ROOT) },
        )
    }
}

fun pruneAltSourceHint(
    existing: Map<Long, List<AltSourceUpdateHint>>,
    mangaId: Long,
    sourceId: Long? = null,
): Map<Long, List<AltSourceUpdateHint>> {
    val current = existing[mangaId] ?: return existing
    val next = LinkedHashMap(existing)
    if (sourceId == null) {
        next.remove(mangaId)
    } else {
        val remaining = current.filterNot { it.sourceId == sourceId }
        if (remaining.isEmpty()) {
            next.remove(mangaId)
        } else {
            next[mangaId] = remaining
        }
    }
    return next
}

fun buildBestAltSourceMigrationMap(
    hints: Map<Long, List<AltSourceUpdateHint>>,
): Map<Long, Long> {
    val result = LinkedHashMap<Long, Long>()
    for ((mangaId, list) in hints) {
        val best = list.maxWithOrNull(
            compareBy<AltSourceUpdateHint> { it.remoteChapterCount - it.currentChapterCount }
                .thenBy { it.remoteChapterCount },
        ) ?: continue
        result[mangaId] = best.sourceId
    }
    return result
}

fun pruneAltSourceHintsNotInFavorites(
    existing: Map<Long, List<AltSourceUpdateHint>>,
    favoriteMangaIds: Set<Long>,
): Map<Long, List<AltSourceUpdateHint>> = existing.filterKeys { it in favoriteMangaIds }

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
