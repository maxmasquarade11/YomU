package eu.kanade.tachiyomi.ui.library

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.IFlexible
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.util.lang.chop
import eu.kanade.tachiyomi.util.lang.removeArticles
import eu.kanade.tachiyomi.util.system.isLTR
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.launchUI
import eu.kanade.tachiyomi.util.system.timeSpanFromNow
import eu.kanade.tachiyomi.util.system.withDefContext
import eu.kanade.tachiyomi.util.system.withUIContext
import uy.kohesive.injekt.injectLazy
import yokai.domain.ui.UiPreferences
import yokai.i18n.*
import yokai.util.lang.getString
import java.util.*
import yokai.domain.category.interactor.GetCategories

/**
 * Adapter storing a list of manga in a certain category.
 *
 * @param view the fragment containing this adapter.
 */
class LibraryCategoryAdapter(val controller: LibraryController?) :
    FlexibleAdapter<IFlexible<*>>(null, controller, true) {

    val sourceManager by injectLazy<SourceManager>()

    private val uiPreferences: UiPreferences by injectLazy()
    private val preferences: PreferencesHelper by injectLazy()
    private val getCategories: GetCategories by injectLazy()

    var showNumber = preferences.categoryNumberOfItems().get()

    var showOutline = uiPreferences.outlineOnCovers().get()

    val startReadingButtonLeft: Boolean
        get() = preferences.startReadingButtonLeft().get()

    private var lastCategory = ""

    val hasActiveFilters: Boolean
        get() = controller?.hasActiveFilters == true

    init {
        setDisplayHeadersAtStartUp(true)
    }

    /**
     * The number of manga in each category.
     */
    var itemsPerCategory: Map<Int, Int> = emptyMap()

    /**
     * The list of manga in this category.
     */
    private var mangas: List<LibraryItem> = emptyList()
    var continueItem: ContinueReadingItem? = null

    val libraryListener: LibraryListener? = controller

    val isSingleCategory
        get() = controller?.singleCategory == true || controller?.presenter?.showAllCategories == false

    /**
     * Sets a list of manga in the adapter.
     *
     * @param list the list to set.
     */
    fun setItems(list: List<LibraryItem>) {
        // A copy of manga always unfiltered.
        mangas = list.toList()

        performFilter()
    }

    private fun setItemsPerCategoryMap() {
        val controller = controller ?: return
        itemsPerCategory = headerItems.associate { header ->
            (header as LibraryHeaderItem).catId to
                controller.presenter.getItemCountInCategories(header.catId)
        }
    }

    /**
     * Returns the position in the adapter for the given manga.
     *
     * @param manga the manga to find.
     */
    fun indexOf(categoryOrder: Int): Int {
        return currentItems.indexOfFirst {
            if (it is LibraryHeaderItem) {
                it.category.order == categoryOrder
            } else {
                false
            }
        }
    }

    /**
     * Returns the position in the adapter for the given manga.
     *
     * @param manga the manga to find.
     */
    fun findCategoryHeader(catId: Int): LibraryHeaderItem? {
        return currentItems.find {
            (it is LibraryHeaderItem) && it.category.id == catId
        } as? LibraryHeaderItem
    }

    /**
     * Returns the position in the adapter for the given manga.
     *
     * @param manga the manga to find.
     */
    fun indexOf(manga: Manga): Int {
        return currentItems.indexOfFirst {
            if (it is LibraryItem) {
                it.manga.id == manga.id
            } else {
                false
            }
        }
    }

    fun getHeaderPositions(): List<Int> {
        return currentItems.mapIndexedNotNull { index, it ->
            if (it is LibraryHeaderItem) {
                index
            } else {
                null
            }
        }
    }

    /**
     * Returns the position in the adapter for the given manga.
     *
     * @param manga the manga to find.
     */
    fun allIndexOf(manga: Manga): List<Int> {
        return currentItems.mapIndexedNotNull { index, it ->
            if (it is LibraryItem && it.manga.id == manga.id) {
                index
            } else {
                null
            }
        }
    }

    private fun performFilter() {
        controller?.viewScope?.launchUI { performFilterAsync() }
    }

    suspend fun performFilterAsync() {
        // Positions (and their bubble texts) are invalidated with the dataset.
        bubbleTextCache.clear()
        mangaCategoryNameCache.clear()
        inFlightCategoryIds.clear()
        val s = getFilter(String::class.java)
        val includeContinue = s.isNullOrBlank() && continueItem?.entry != null
        if (s.isNullOrBlank()) {
            if (mangas.firstOrNull()?.filter?.isNotBlank() == true) {
                mangas.forEach { it.filter = "" }
            }
            updateDataSet(if (includeContinue) listOf(continueItem!!) + mangas else mangas)
        } else {
            val filteredManga = withDefContext { mangas.filter { it.filter(s) } }
            if (filteredManga.isEmpty() && controller?.presenter?.showAllCategories == false) {
                val catId = mangas.firstOrNull()?.let { it.header?.catId ?: it.manga.category }
                val blankItem = catId?.let { controller.presenter.blankItem(it) }
                updateDataSet(blankItem ?: emptyList())
            } else {
                updateDataSet(filteredManga)
            }
        }
        isLongPressDragEnabled = libraryListener?.canDrag() == true && s.isNullOrBlank()
        setItemsPerCategoryMap()
    }

    private fun getFirstLetter(name: String): String {
        val letter = name.firstOrNull() ?: '#'
        return if (letter.isLetter()) getFirstChar(name) else "#"
    }

    private fun getFirstChar(string: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val chars = string.codePoints().toArray().firstOrNull() ?: return ""
            val char = Character.toChars(chars)
            return String(char).uppercase(Locale.US)
        } else {
            return string.toCharArray().firstOrNull()?.toString()?.uppercase(Locale.US) ?: ""
        }
    }

    /**
     * Fast-scroll bubble texts, memoized per adapter item position.
     *
     * Computing one title used to translate into a blocking DB query on the MAIN thread while
     * the user drags the fast scroller (DragAndDrop -> categories of the manga, DateFetched ->
     * ALL chapters of the manga, LastRead -> ALL history rows) — and the bubble recomputes it
     * on every scroll tick for the position under the finger. Entries reset with the dataset,
     * so all data shown in a bubble is still single-source-of-truth per refresh.
     */
    private var bubbleTextCache: MutableMap<Int, String> = HashMap()
    private val mangaCategoryNameCache: MutableMap<Long, String> = HashMap()
    private val inFlightCategoryIds = HashSet<Long>()

    override fun onCreateBubbleText(position: Int): String {
        return bubbleTextCache.getOrPut(position) { computeBubbleText(position) }
    }

    private fun computeBubbleText(position: Int): String {
        val context = recyclerView.context
        if (position == itemCount - 1) return context.getString(MR.strings.bottom)
        return when (val item: IFlexible<*>? = getItem(position)) {
            is LibraryHeaderItem -> {
                vibrateOnCategoryChange(item.category.name)
                item.category.name
            }
            is LibraryItem -> {
                val text = if (item.manga.isBlank()) {
                    return item.header?.category?.name.orEmpty()
                } else {
                    when (getSort(position)) {
                        LibrarySort.DragAndDrop -> {
                            val mangaId = item.manga.id
                            if (item.header.category.isDynamic && mangaId != null) {
                                val cached = mangaCategoryNameCache[mangaId]
                                if (cached != null) {
                                    cached
                                } else {
                                    if (inFlightCategoryIds.add(mangaId)) {
                                        controller?.viewScope?.launchIO {
                                            try {
                                                val name = getCategories.awaitByMangaId(mangaId).firstOrNull()?.name
                                                    ?: context.getString(MR.strings.default_value)
                                                withUIContext {
                                                    mangaCategoryNameCache[mangaId] = name
                                                    bubbleTextCache.remove(position)
                                                }
                                            } finally {
                                                withUIContext {
                                                    inFlightCategoryIds.remove(mangaId)
                                                }
                                            }
                                        }
                                    }
                                    item.manga.title.take(10)
                                }
                            } else {
                                val title = item.manga.title
                                if (preferences.removeArticles().get()) {
                                    title.removeArticles().chop(15)
                                } else {
                                    title.take(10)
                                }
                            }
                        }
                        LibrarySort.DateFetched -> {
                            // The library view already exposes max(chapters.date_fetch) as
                            // LibraryManga.lastFetch; querying every chapter here used to block
                            // the UI thread on each fast-scroll tick.
                            context.timeSpanFromNow(MR.strings.fetched_, item.manga.lastFetch)
                        }
                        LibrarySort.LastRead -> {
                            // Same as above: max(history.history_last_read) is precomputed in the
                            // library view as LibraryManga.lastRead.
                            context.timeSpanFromNow(MR.strings.read_, item.manga.lastRead)
                        }
                        LibrarySort.Unread -> {
                            val unread = item.manga.unread
                            if (unread > 0) {
                                context.getString(MR.strings._unread, unread)
                            } else {
                                context.getString(MR.strings.read)
                            }
                        }
                        LibrarySort.TotalChapters -> {
                            val total = item.manga.totalChapters
                            if (total > 0) {
                                recyclerView.context.getString(
                                    MR.plurals.chapters_plural,
                                    total,
                                    total,
                                )
                            } else {
                                "N/A"
                            }
                        }
                        LibrarySort.LatestChapter -> {
                            context.timeSpanFromNow(MR.strings.updated_, item.manga.last_update)
                        }
                        LibrarySort.DateAdded -> {
                            context.timeSpanFromNow(MR.strings.added_, item.manga.date_added)
                        }
                        LibrarySort.Title -> {
                            val title = if (preferences.removeArticles().get()) {
                                item.manga.title.removeArticles()
                            } else {
                                item.manga.title
                            }
                            getFirstLetter(title)
                        }
                    }
                }
                if (!isSingleCategory) {
                    vibrateOnCategoryChange(item.header?.category?.name.orEmpty())
                }
                when {
                    isSingleCategory -> text
                    recyclerView.resources.isLTR -> text + " - " + item.header?.category?.name.orEmpty()
                    else -> item.header?.category?.name.orEmpty() + " - " + text
                }
            }
            else -> ""
        }
    }

    private fun vibrateOnCategoryChange(categoryName: String) {
        if (categoryName != lastCategory) {
            lastCategory = categoryName
            recyclerView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }

    private fun getSort(position: Int): LibrarySort {
        val header = (getItem(position) as? LibraryItem)?.header
        return header?.category?.sortingMode() ?: LibrarySort.DragAndDrop
    }

    interface LibraryListener {
        fun startReading(position: Int, view: View?)
        fun onItemReleased(position: Int)
        fun canDrag(): Boolean
        fun updateCategory(position: Int): Boolean
        fun sortCategory(catId: Int, sortBy: Char)
        fun selectAll(position: Int)
        fun allSelected(position: Int): Boolean
        fun toggleCategoryVisibility(position: Int)
        fun manageCategory(position: Int)
        fun globalSearch(query: String)
        fun openContinueReading(manga: Manga, chapter: Chapter)
    }
}
