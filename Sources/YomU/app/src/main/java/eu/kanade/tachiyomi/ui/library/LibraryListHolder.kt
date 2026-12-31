package eu.kanade.tachiyomi.ui.library

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import coil3.dispose
import eu.kanade.tachiyomi.databinding.MangaListItemBinding
import eu.kanade.tachiyomi.util.lang.highlightText
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.view.setCards
import yokai.domain.manga.models.MangaCover
import yokai.domain.manga.models.cover
import yokai.i18n.*
import yokai.presentation.core.util.coil.COVER_LIST_MAX_SIZE
import yokai.presentation.core.util.coil.loadManga
import yokai.util.lang.getString

/**
 * Class used to hold the displayed data of a manga in the library, like the cover or the binding.title.
 * All the elements from the layout file "item_library_list" are available in this class.
 *
 * @param view the inflated view for this holder.
 * @param adapter the adapter handling this holder.
 * @constructor creates a new library holder.
 */

class LibraryListHolder(
    private val view: View,
    adapter: LibraryCategoryAdapter,
) : LibraryHolder(view, adapter) {

    private val binding = MangaListItemBinding.bind(view)
    private var lastShowOutline: Boolean? = null
    private var lastBlankState: Boolean? = null
    private var boundCoverKey: MangaCover? = null
    private var coverLoadSucceeded = false
    private var pendingSubtitleRunnable: Runnable? = null
    private var lastSubtitleTitle: CharSequence? = null
    private var lastSubtitleAuthor: String? = null
    private var lastSubtitleFilter: String? = null

    /**
     * Method called from [LibraryCategoryAdapter.onBindViewHolder]. It updates the data for this
     * holder with the given manga.
     *
     * @param item the manga item to bind.
     */
    override fun onSetValues(item: LibraryItem) {
        if (lastShowOutline != adapter.showOutline) {
            lastShowOutline = adapter.showOutline
            setCards(adapter.showOutline, binding.card, binding.unreadDownloadBadge.root)
        }
        binding.title.isVisible = true
        val isBlank = item.manga.isBlank()
        if (isBlank) {
            if (lastBlankState != true) {
                lastBlankState = true
                binding.constraintLayout.minHeight = 0
                binding.constraintLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                    height = ViewGroup.MarginLayoutParams.WRAP_CONTENT
                }
                binding.title.textAlignment = View.TEXT_ALIGNMENT_CENTER
                binding.card.isVisible = false
                binding.unreadDownloadBadge.badgeView.isVisible = false
                binding.padding.isVisible = false
                binding.subtitle.isVisible = false
            }
            if (item.manga.status == -1) {
                binding.title.text = null
                binding.title.isVisible = false
            } else {
                binding.title.text = itemView.context.getString(
                    if (adapter.hasActiveFilters && item.manga.realMangaCount >= 1) {
                        MR.strings.no_matches_for_filters_short
                    } else {
                        MR.strings.category_is_empty
                    },
                )
            }
            return
        }
        if (lastBlankState != false) {
            lastBlankState = false
            binding.constraintLayout.minHeight = 56.dpToPx
            binding.constraintLayout.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                height = 52.dpToPx
            }
            binding.padding.isVisible = true
            binding.card.isVisible = true
            binding.title.textAlignment = View.TEXT_ALIGNMENT_TEXT_START
        }

        // Update the binding.title of the manga.
        binding.title.text = item.manga.title.highlightText(item.filter, color)
        setUnreadBadge(binding.unreadDownloadBadge.badgeView, item)

        val authorArtist =
            if (item.manga.author == item.manga.artist || item.manga.artist.isNullOrBlank()) {
                item.manga.author?.trim() ?: ""
            } else {
                listOfNotNull(
                    item.manga.author?.trim()?.takeIf { it.isNotBlank() },
                    item.manga.artist?.trim()?.takeIf { it.isNotBlank() },
                ).joinToString(", ")
            }

        binding.subtitle.text = authorArtist.highlightText(item.filter, color)
        binding.title.maxLines = 2
        pendingSubtitleRunnable?.let {
            binding.title.removeCallbacks(it)
            pendingSubtitleRunnable = null
        }
        if (authorArtist.isBlank()) {
            binding.subtitle.isVisible = false
            lastSubtitleTitle = null
            lastSubtitleAuthor = null
            lastSubtitleFilter = null
        } else {
            val hasAuthorInFilter =
                item.filter.isNotBlank() && authorArtist.contains(item.filter, true)
            if (hasAuthorInFilter) {
                binding.subtitle.isVisible = true
                binding.title.maxLines = 1
            } else {
                val titleText = binding.title.text
                val changed = titleText != lastSubtitleTitle ||
                    authorArtist != lastSubtitleAuthor ||
                    item.filter != lastSubtitleFilter
                if (binding.title.layout != null) {
                    binding.subtitle.isVisible = binding.title.lineCount <= 1
                    binding.title.maxLines = 2
                } else if (changed) {
                    val runnable = Runnable {
                        pendingSubtitleRunnable = null
                        binding.subtitle.isVisible = binding.title.lineCount <= 1
                        binding.title.maxLines = 2
                    }
                    pendingSubtitleRunnable = runnable
                    binding.title.post(runnable)
                }
                lastSubtitleTitle = titleText
                lastSubtitleAuthor = authorArtist
                lastSubtitleFilter = item.filter
            }
        }

        // Update the cover.
        val coverKey = item.manga.cover()
        if (boundCoverKey == coverKey && coverLoadSucceeded) return
        boundCoverKey = coverKey
        coverLoadSucceeded = false
        binding.coverThumbnail.dispose()
        if ((adapter.recyclerView.context as? Activity)?.isDestroyed == true) return
        binding.coverThumbnail.loadManga(item.manga) {
            size(COVER_LIST_MAX_SIZE)
            listener(
                onSuccess = { _, _ -> coverLoadSucceeded = true },
                onError = { _, _ -> coverLoadSucceeded = false },
            )
        }
    }

    override fun onActionStateChanged(position: Int, actionState: Int) {
        super.onActionStateChanged(position, actionState)
        if (actionState == 2) {
            binding.card.isDragged = true
        }
    }

    override fun onItemReleased(position: Int) {
        super.onItemReleased(position)
        binding.card.isDragged = false
    }
}
