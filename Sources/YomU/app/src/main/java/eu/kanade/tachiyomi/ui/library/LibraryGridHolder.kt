package eu.kanade.tachiyomi.ui.library

import android.app.Activity
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.isVisible
import androidx.core.view.marginBottom
import androidx.core.view.updateLayoutParams
import coil3.dispose
import coil3.size.Scale
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.dominantCoverColors
import eu.kanade.tachiyomi.databinding.MangaGridItemBinding
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.util.lang.highlightText
import eu.kanade.tachiyomi.util.manga.MangaCoverMetadata
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.backgroundColor
import eu.kanade.tachiyomi.util.view.setCards
import eu.kanade.tachiyomi.widget.AutofitRecyclerView
import yokai.domain.manga.models.MangaCover
import yokai.domain.manga.models.cover
import yokai.presentation.core.util.coil.COVER_GRID_MAX_SIZE
import yokai.presentation.core.util.coil.loadManga

/**
 * Class used to hold the displayed data of a manga in the library, like the cover or the title.
 * All the elements from the layout file "item_catalogue_grid" are available in this class.
 *
 * @param view the inflated view for this holder.
 * @param adapter the adapter handling this holder.
 * @constructor creates a new library holder.
 */
class LibraryGridHolder(
    private val view: View,
    adapter: LibraryCategoryAdapter,
    compact: Boolean,
    val fixedSize: Boolean,
) : LibraryHolder(view, adapter) {

    private val binding = MangaGridItemBinding.bind(view)
    private val isCompact = compact
    private val defaultBgColor = view.context.getResourceColor(R.attr.background)
    private val defaultTextColor = view.context.getResourceColor(R.attr.colorOnBackground)
    private val noBorders: Boolean
    private val styleStrokePx: Int
    private val selectedStrokePx = 3.dpToPx
    private val outlineStrokePx = 1.dpToPx
    private var lastShowOutline: Boolean? = null
    private var lastPlayGravity: Int = -1
    private var pendingSubtitleRunnable: Runnable? = null
    private var lastSubtitleTitle: CharSequence? = null
    private var lastSubtitleAuthor: String? = null
    private var lastSubtitleFilter: String? = null

    /**
     * Cover identity whose request is currently attached to the thumbnail, and whether it
     * finished successfully. A `MangaCover` data class carries mangaId, url and
     * lastModified — exactly the fields Coil keys its cache entries by — so equality here
     * means "the previous request is for the identical bytes".
     */
    private var boundCoverKey: MangaCover? = null

    private var coverLoadSucceeded = false

    init {
        val tv = TypedValue()
        val theme = binding.card.context.theme
        noBorders = theme.resolveAttribute(R.attr.yomuNoBorders, tv, true) && tv.data != 0
        styleStrokePx = if (!noBorders && theme.resolveAttribute(R.attr.yomuCoverStrokeWidth, tv, true)) {
            TypedValue.complexToDimensionPixelSize(tv.data, binding.card.resources.displayMetrics)
        } else {
            0
        }
        binding.playLayout.setOnClickListener { playButtonClicked() }
        binding.playLayout.setOnLongClickListener { itemView.performLongClick() }
        if (compact) {
            binding.textLayout.isVisible = false
        } else {
            binding.compactTitle.isVisible = false
            binding.gradient.isVisible = false
        }
    }

    /**
     * Method called from [LibraryCategoryAdapter.onBindViewHolder]. It updates the data for this
     * holder with the given manga.
     *
     * @param item the manga item to bind.
     */
    override fun onSetValues(item: LibraryItem) {
        // Update the title and subtitle of the manga.
        if (lastShowOutline != adapter.showOutline) {
            lastShowOutline = adapter.showOutline
            setCards(adapter.showOutline, binding.card, binding.unreadDownloadBadge.root)
        }
        binding.playButton.transitionName = "library chapter $bindingAdapterPosition transition"
        val alignStart = adapter.startReadingButtonLeft
        val horizontalGravity = if (alignStart) Gravity.START else Gravity.END
        val verticalGravity = if (isCompact) Gravity.TOP else Gravity.BOTTOM
        val playGravity = verticalGravity or horizontalGravity
        if (lastPlayGravity != playGravity) {
            lastPlayGravity = playGravity
            binding.playLayout.updateLayoutParams<FrameLayout.LayoutParams> {
                gravity = playGravity
            }
            binding.playButton.updateLayoutParams<FrameLayout.LayoutParams> {
                gravity = playGravity
            }
        }
        binding.constraintLayout.isVisible = !item.manga.isBlank()
        binding.title.text = item.manga.title.highlightText(item.filter, color)
        binding.behindTitle.text = item.manga.title
        val mangaColor = item.manga.dominantCoverColors
        binding.coverConstraint.backgroundColor = mangaColor?.first ?: defaultBgColor
        binding.behindTitle.setTextColor(mangaColor?.second ?: defaultTextColor)
        val authorArtist = if (item.manga.author == item.manga.artist || item.manga.artist.isNullOrBlank()) {
            item.manga.author?.trim() ?: ""
        } else {
            listOfNotNull(
                item.manga.author?.trim()?.takeIf { it.isNotBlank() },
                item.manga.artist?.trim()?.takeIf { it.isNotBlank() },
            ).joinToString(", ")
        }
        binding.subtitle.text = authorArtist.highlightText(item.filter, color)

        pendingSubtitleRunnable?.let {
            binding.title.removeCallbacks(it)
            pendingSubtitleRunnable = null
        }
        if (isCompact) {
            binding.compactTitle.text = binding.title.text?.toString()?.highlightText(item.filter, color)
        } else if (authorArtist.isBlank()) {
            binding.subtitle.isVisible = false
            binding.title.maxLines = 2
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

        setUnreadBadge(binding.unreadDownloadBadge.badgeView, item)
        setReadingButton(item)
        setSelected(adapter.isSelected(flexibleAdapterPosition))

        // Update the cover.
        val coverKey = item.manga.cover()
        // FlexibleAdapter rebinds holders on every selection toggle, badge update and filter
        // keystroke. The old unconditional `dispose(); loadManga()` cancelled any in-flight
        // request and cleared the drawable, then re-enqueued the very same request — for the
        // common same-cover rebind that's pure churn (cancel storm on fast interactions,
        // re-decode / re-fade for identical bytes). Skipping it is visually identical to
        // hitting Coil's memory cache. The key includes cover lastModified (the same field
        // Coil's cache key uses), so a refreshed cover still reloads; a failed load keeps
        // coverLoadSucceeded == false so the next rebind retries like before.
        if (boundCoverKey == coverKey && coverLoadSucceeded) return
        boundCoverKey = coverKey
        coverLoadSucceeded = false
        binding.coverThumbnail.dispose()
        setCover(item.manga)
    }

    override fun toggleActivation() {
        super.toggleActivation()
        setSelected(adapter.isSelected(flexibleAdapterPosition))
    }

    fun setSelected(isSelected: Boolean) {
        with(binding) {
            val targetStrokeWidth = when {
                isSelected -> selectedStrokePx
                noBorders -> 0
                adapter.showOutline -> outlineStrokePx
                styleStrokePx > 0 -> styleStrokePx
                else -> 0
            }
            if (card.strokeWidth != targetStrokeWidth) {
                card.strokeWidth = targetStrokeWidth
            }
            if (card.isSelected != isSelected) {
                card.isSelected = isSelected
                unreadDownloadBadge.root.isSelected = isSelected
                title.isSelected = isSelected
                subtitle.isSelected = isSelected
            }
        }
    }

    private fun setCover(manga: Manga) {
        if ((adapter.recyclerView.context as? Activity)?.isDestroyed == true) return
        binding.coverThumbnail.loadManga(manga) {
            size(COVER_GRID_MAX_SIZE)
            val hasRatio = binding.coverThumbnail.layoutParams.height != ViewGroup.LayoutParams.WRAP_CONTENT
            if (!fixedSize && !hasRatio) {
                scale(Scale.FIT)
            }
            listener(
                onSuccess = { _, _ ->
                    coverLoadSucceeded = true
                    if (!fixedSize && !hasRatio && MangaCoverMetadata.getRatio(manga) != null) {
                        setFreeformCoverRatio(manga)
                    }
                },
                onError = { _, _ ->
                    // Keep the previous behaviour of being able to retry on a later rebind.
                    coverLoadSucceeded = false
                },
            )
        }
    }

    fun setFreeformCoverRatio(manga: Manga, parent: AutofitRecyclerView? = null) {
        binding.setFreeformCoverRatio(manga, parent)
    }

    private fun playButtonClicked() {
        adapter.libraryListener?.startReading(flexibleAdapterPosition, binding.playButton)
    }

    override fun onActionStateChanged(position: Int, actionState: Int) {
        super.onActionStateChanged(position, actionState)
        if (actionState == 2) {
            binding.card.isDragged = true
            binding.unreadDownloadBadge.badgeView.isDragged = true
        }
    }

    override fun onItemReleased(position: Int) {
        super.onItemReleased(position)
        binding.card.isDragged = false
        binding.unreadDownloadBadge.badgeView.isDragged = false
    }
}

fun MangaGridItemBinding.setFreeformCoverRatio(manga: Manga?, parent: AutofitRecyclerView? = null) {
    val ratio = manga?.let { MangaCoverMetadata.getRatio(it) }
    val itemWidth = parent?.itemWidth ?: root.width
    if (ratio != null) {
        coverThumbnail.adjustViewBounds = false
        coverThumbnail.maxHeight = (itemWidth / 3f * 10f).toInt()
        coverThumbnail.minimumHeight = 56.dpToPx
        constraintLayout.minHeight = 56.dpToPx
    } else {
        val coverHeight = (itemWidth / 3f * 4f).toInt()
        constraintLayout.minHeight = coverHeight / 2
        coverThumbnail.minimumHeight =
            (itemWidth / 3f * 3.6f).toInt()
        coverThumbnail.maxHeight = (itemWidth / 3f * 6f).toInt()
        coverThumbnail.adjustViewBounds = true
    }
    coverThumbnail.updateLayoutParams<ConstraintLayout.LayoutParams> {
        if (ratio != null) {
            height = ConstraintLayout.LayoutParams.MATCH_CONSTRAINT
            matchConstraintMaxHeight = coverThumbnail.maxHeight
            matchConstraintMinHeight = coverThumbnail.minimumHeight
            dimensionRatio = "W,1:$ratio"
        } else {
            height = ViewGroup.LayoutParams.WRAP_CONTENT
            dimensionRatio = null
        }
    }
}

fun MangaGridItemBinding.setBGAndFG(libraryLayout: Int) {
    val bottom =
        if (libraryLayout == LibraryItem.LAYOUT_COMFORTABLE_GRID) {
            2.dpToPx
        } else {
            card.marginBottom - 2.dpToPx
        }
    val others =
        if (libraryLayout == LibraryItem.LAYOUT_COMPACT_GRID) {
            4.dpToPx
        } else {
            5.dpToPx
        }
    (constraintLayout.background as? RippleDrawable)?.apply {
        for (i in 0 until numberOfLayers) {
            setLayerInset(i, others, others, others, bottom)
        }
    }
    (constraintLayout.foreground as? RippleDrawable)?.apply {
        if (libraryLayout == LibraryItem.LAYOUT_COMFORTABLE_GRID) {
            setLayerSize(1, 0, 0)
        }
        for (i in 0 until numberOfLayers) {
            setLayerInset(i, others, others, others, bottom)
        }
    }
}
