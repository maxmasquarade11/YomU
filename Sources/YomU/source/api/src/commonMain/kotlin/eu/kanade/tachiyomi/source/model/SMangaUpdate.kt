package eu.kanade.tachiyomi.source.model

/**
 * Result of a combined manga+chapters fetch.
 *
 * @since tachiyomix 1.6
 */
@Suppress("UNUSED")
class SMangaUpdate(val manga: SManga, val chapters: List<SChapter>)
