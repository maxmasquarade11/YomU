package eu.kanade.tachiyomi.source

import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.util.awaitSingle
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import rx.Observable

/**
 * A basic interface for creating a source. It could be an online source, a local source, etc.
 */
interface Source {

    /**
     * ID for the source. Must be unique.
     */
    val id: Long

    /**
     * Name of the source.
     */
    val name: String

    val lang: String
        get() = ""

    /**
     * Get the updated details for a manga.
     *
     * @since extensions-lib 1.5
     * @param manga the manga to update.
     * @return the updated manga.
     */
    suspend fun getMangaDetails(manga: SManga): SManga {
        return getMangaUpdate(manga, emptyList(), fetchDetails = true, fetchChapters = false).manga
    }

    /**
     * Get all the available chapters for a manga.
     *
     * @since extensions-lib 1.5
     * @param manga the manga to update.
     * @return the chapters for the manga.
     */
    suspend fun getChapterList(manga: SManga): List<SChapter> {
        return getMangaUpdate(manga, emptyList(), fetchDetails = false, fetchChapters = true).chapters
    }

    /**
     * Fetches updated manga details and/or chapters in a single combined call. Extensions built
     * against extensions-lib 1.6+ implement this directly instead of the old separate
     * fetchMangaDetails/fetchChapterList RxJava hooks; [getMangaDetails] and [getChapterList]
     * above both funnel through here so either kind of extension works transparently.
     *
     * The default implementation bridges to the legacy [fetchMangaDetails]/[fetchChapterList]
     * RxJava methods for extensions that only implement those.
     *
     * @since tachiyomix 1.6
     * @param manga the manga to update.
     * @param chapters existing chapters of the manga.
     * @param fetchDetails whether to fetch updated manga details.
     * @param fetchChapters whether to fetch available chapters.
     */
    @Suppress("DEPRECATION")
    suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate = coroutineScope {
        // For a legacy (extensions-lib 1.5) extension these are two independent HTTP requests, and
        // the details screen used to issue them in parallel itself. Now that it makes a single
        // combined call — it has to, since extensions built on keiyoushi's KeiSource reject
        // concurrent getMangaUpdate calls for the same manga — the parallelism has to live here,
        // otherwise old extensions would have become measurably slower to open.
        val mangaTask = if (fetchDetails) async { fetchMangaDetails(manga).awaitSingle() } else null
        val chapterTask = if (fetchChapters) async { fetchChapterList(manga).awaitSingle() } else null
        SMangaUpdate(mangaTask?.await() ?: manga, chapterTask?.await() ?: chapters)
    }

    /**
     * Get the list of pages a chapter has. Pages should be returned
     * in the expected order; the index is ignored.
     *
     * @since extensions-lib 1.5
     * @param chapter the chapter.
     * @return the pages for the chapter.
     */
    @Suppress("DEPRECATION")
    suspend fun getPageList(chapter: SChapter): List<Page> {
        return fetchPageList(chapter).awaitSingle()
    }

    @Deprecated(
        "Use the combined suspend API instead",
        ReplaceWith("getMangaUpdate"),
    )
    fun fetchMangaDetails(manga: SManga): Observable<SManga> =
        throw IllegalStateException("Not used")

    @Deprecated(
        "Use the combined suspend API instead",
        ReplaceWith("getMangaUpdate"),
    )
    fun fetchChapterList(manga: SManga): Observable<List<SChapter>> =
        throw IllegalStateException("Not used")

    @Deprecated(
        "Use the non-RxJava API instead",
        ReplaceWith("getPageList"),
    )
    fun fetchPageList(chapter: SChapter): Observable<List<Page>> =
        throw IllegalStateException("Not used")
}

fun Source.preferenceKey(): String = "source_$id"
