package eu.kanade.tachiyomi.ui.reader.loader

import android.content.Context
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.util.system.withIOContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import yokai.core.archive.archiveReader
import yokai.i18n.*
import yokai.util.lang.getString

/**
 * Loader used to retrieve the [PageLoader] for a given chapter.
 */
class ChapterLoader(
    private val context: Context,
    private val downloadManager: DownloadManager,
    private val downloadProvider: DownloadProvider,
    private val manga: Manga,
    private val source: Source,
) {

    private class RefCountedMutex(
        val mutex: Mutex = Mutex(),
        var waiters: Int = 0,
    )

    private val chapterMutexes = HashMap<Long, RefCountedMutex>()

    /**
     * Assigns the chapter's page loader and loads the its pages. Returns immediately if the chapter
     * is already loaded.
     */
    suspend fun loadChapter(chapter: ReaderChapter) {
        val lockKey = chapter.chapter.id ?: System.identityHashCode(chapter).toLong()
        val entry = synchronized(chapterMutexes) {
            chapterMutexes.getOrPut(lockKey) { RefCountedMutex() }.also { it.waiters++ }
        }
        try {
            entry.mutex.withLock {
                if (chapterIsReady(chapter)) {
                    return
                }

                chapter.state = ReaderChapter.State.Loading
                withIOContext {
                    Logger.d { "Loading pages for ${chapter.chapter.name}" }
                    try {
                        // chapterIsReady() is false here whenever state is Error (even with a pageLoader
                        // still assigned) or Wait, so a failed/interrupted attempt reaches this point again
                        // on retry/preload without ever going through ReaderChapter.unref(). Without this,
                        // getPageLoader() below builds a brand-new loader and chapter.pageLoader is simply
                        // overwritten — the old ArchivePageLoader/EpubPageLoader's open archive handle (or
                        // HttpPageLoader's download scope/queue) is never told to recycle(). On a chapter
                        // that keeps failing (flaky connection, corrupt archive entry) each retry leaks
                        // another open file handle, and enough of those crashes the app outright.
                        chapter.pageLoader?.recycle()

                        val loader = getPageLoader(chapter)
                        chapter.pageLoader = loader

                        val pages = loader.getPages()
                            .onEach { it.chapter = chapter }

                        if (pages.isEmpty()) {
                            throw Exception(context.getString(MR.strings.no_pages_found))
                        }

                        // If the chapter is partially read, set the starting page to the last the user read
                        // otherwise use the requested page.
                        if (!chapter.chapter.read) {
                            chapter.requestedPage = chapter.chapter.last_page_read
                        }

                        chapter.state = ReaderChapter.State.Loaded(pages)
                    } catch (e: Throwable) {
                        chapter.state = ReaderChapter.State.Error(e)
                        throw e
                    }
                }
            }
        } finally {
            synchronized(chapterMutexes) {
                entry.waiters--
                if (entry.waiters <= 0) {
                    chapterMutexes.remove(lockKey)
                }
            }
        }
    }

    /**
     * Checks [chapter] to be loaded based on present pages and loader in addition to state.
     */
    private fun chapterIsReady(chapter: ReaderChapter): Boolean {
        return chapter.state is ReaderChapter.State.Loaded && chapter.pageLoader != null
    }

    /**
     * Returns the page loader to use for this [chapter].
     */
    private fun getPageLoader(chapter: ReaderChapter): PageLoader {
        val dbChapter = chapter.chapter
        val isDownloaded = downloadManager.isChapterDownloaded(dbChapter, manga, skipCache = true)
        return when {
            isDownloaded -> DownloadPageLoader(chapter, manga, source, downloadManager, downloadProvider)
            source is HttpSource -> HttpPageLoader(chapter, source)
            source is LocalSource -> source.getFormat(chapter.chapter).let { format ->
                when (format) {
                    is LocalSource.Format.Directory -> DirectoryPageLoader(format.file)
                    is LocalSource.Format.Archive -> ArchivePageLoader(format.file.archiveReader(context))
                    is LocalSource.Format.Epub -> EpubPageLoader(format.file.archiveReader(context))
                }
            }
            else -> error(context.getString(MR.strings.source_not_installed))
        }
    }
}
