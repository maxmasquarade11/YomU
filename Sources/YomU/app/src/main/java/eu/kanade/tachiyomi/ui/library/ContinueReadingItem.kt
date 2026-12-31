package eu.kanade.tachiyomi.ui.library

import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.StaggeredGridLayoutManager
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.AbstractFlexibleItem
import eu.davidea.flexibleadapter.items.IFlexible
import eu.davidea.flexibleadapter.items.IFilterable
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.database.models.MangaChapterHistory
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.databinding.LibraryContinueReadingItemBinding
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.ui.base.holder.BaseFlexibleViewHolder
import eu.kanade.tachiyomi.util.chapter.ChapterUtil.Companion.preferredChapterName
import uy.kohesive.injekt.injectLazy
import yokai.i18n.*
import yokai.presentation.core.util.coil.COVER_LIST_MAX_SIZE
import yokai.presentation.core.util.coil.loadManga
import yokai.util.lang.getString

/**
 * A single full-span item that resumes the most recent unfinished chapter still in the library.
 * It lives inside the adapter's data set, so it follows the recycler's insets, filtering,
 * fast scroller and category animations without extra pinned-view bookkeeping.
 */
class ContinueReadingItem : AbstractFlexibleItem<ContinueReadingItem.Holder>(), IFilterable<String> {

    var entry: MangaChapterHistory? = null
    var onOpen: ((Manga, Chapter) -> Unit)? = null

    override fun getLayoutRes(): Int = R.layout.library_continue_reading_item

    override fun createViewHolder(
        view: View,
        adapter: FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>,
    ): Holder {
        view.updateLayoutParams<ViewGroup.MarginLayoutParams> { width = MATCH_PARENT }
        return Holder(view, adapter)
    }

    override fun bindViewHolder(
        adapter: FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>,
        holder: Holder,
        position: Int,
        payloads: MutableList<Any>,
    ) {
        holder.bind(entry, onOpen)
        val layoutParams = holder.itemView.layoutParams as? StaggeredGridLayoutManager.LayoutParams
        layoutParams?.isFullSpan = true
    }

    override fun isSelectable(): Boolean = false
    override fun isSwipeable(): Boolean = false
    override fun isDraggable(): Boolean = false
    override fun filter(constraint: String): Boolean = constraint.isBlank()

    override fun equals(other: Any?): Boolean = this === other
    override fun hashCode(): Int = -101

    class Holder(
        view: View,
        adapter: FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>,
    ) : BaseFlexibleViewHolder(view, adapter, true) {

        private val binding = LibraryContinueReadingItemBinding.bind(view)
        private val preferences: PreferencesHelper by injectLazy()
        private var currentEntry: MangaChapterHistory? = null
        private var currentOnOpen: ((Manga, Chapter) -> Unit)? = null

        init {
            val open = {
                currentEntry?.let { currentOnOpen?.invoke(it.manga, it.chapter) }
            }
            binding.continueReadingRoot.setOnClickListener { open() }
            binding.continueReadButton.setOnClickListener { open() }
            binding.continueReadButton.text = view.context.getString(MR.strings.continue_reading)
        }

        fun bind(entry: MangaChapterHistory?, onOpen: ((Manga, Chapter) -> Unit)?) {
            currentEntry = entry
            currentOnOpen = onOpen
            binding.continueReadButton.text = itemView.context.getString(MR.strings.continue_reading)
            if (entry == null) {
                binding.continueReadingRoot.isVisible = false
                return
            }
            binding.continueReadingRoot.isVisible = true
            binding.continueCover.loadManga(entry.manga) {
                size(COVER_LIST_MAX_SIZE)
            }
            binding.continueTitle.text = entry.manga.title
            binding.continueChapter.text = entry.chapter.preferredChapterName(
                itemView.context,
                entry.manga,
                preferences,
            )
            val total = entry.chapter.last_page_read + entry.chapter.pages_left
            binding.continueProgress.max = if (total > 0) total else 1
            binding.continueProgress.progress = entry.chapter.last_page_read.coerceAtLeast(0)
            binding.continueReadingRoot.transitionName = "continue reading chapter ${entry.chapter.id} transition"
        }

    }
}
