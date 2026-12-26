package eu.kanade.tachiyomi.ui.reader.chapter

import android.graphics.Typeface
import android.view.View
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.isVisible
import com.mikepenz.fastadapter.FastAdapter
import com.mikepenz.fastadapter.items.AbstractItem
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.databinding.ReaderChapterItemBinding
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.util.chapter.ChapterUtil
import eu.kanade.tachiyomi.util.chapter.ChapterUtil.Companion.preferredChapterName
import uy.kohesive.injekt.injectLazy
import kotlin.math.roundToInt

class ReaderChapterItem(
    val chapter: Chapter,
    val manga: Manga,
    val isCurrent: Boolean,
    var progress: Float? = null,
) :
    AbstractItem<ReaderChapterItem.ViewHolder>(),
    Chapter by chapter {

    val preferences: PreferencesHelper by injectLazy()

    /** defines the type defining this item. must be unique. preferably an id */
    override val type: Int = R.id.reader_chapter_layout

    /** defines the layout which will be used for this item in the list */
    override val layoutRes: Int = R.layout.reader_chapter_item

    override var identifier: Long = chapter.id!!

    override fun getViewHolder(v: View): ViewHolder {
        return ViewHolder(v)
    }

    class ViewHolder(view: View) : FastAdapter.ViewHolder<ReaderChapterItem>(view) {
        val binding = ReaderChapterItemBinding.bind(view)
        private val defaultTitleTypeface: Typeface? = binding.chapterTitle.typeface
        private val defaultSubtitleTypeface: Typeface? = binding.chapterSubtitle.typeface

        override fun bindView(item: ReaderChapterItem, payloads: List<Any>) {
            val manga = item.manga

            val chapterColor = ChapterUtil.chapterColor(itemView.context, item.chapter)

            binding.chapterTitle.text =
                item.preferredChapterName(itemView.context, manga, item.preferences)

            val statuses = mutableListOf<String>()
            ChapterUtil.relativeDate(item)?.let { statuses.add(it) }
            item.scanlator?.takeIf { it.isNotBlank() }?.let { statuses.add(item.scanlator ?: "") }

            if (item.isCurrent) {
                binding.chapterTitle.setTypeface(defaultTitleTypeface, Typeface.BOLD_ITALIC)
                binding.chapterSubtitle.setTypeface(defaultSubtitleTypeface, Typeface.BOLD_ITALIC)
            } else {
                binding.chapterTitle.typeface = defaultTitleTypeface
                binding.chapterSubtitle.typeface = defaultSubtitleTypeface
            }

            // match color of the chapter title
            binding.chapterTitle.setTextColor(chapterColor)
            binding.chapterSubtitle.setTextColor(chapterColor)

            binding.bookmarkImage.setImageResource(
                if (item.bookmark) {
                    R.drawable.ic_bookmark_24dp
                } else {
                    R.drawable.ic_bookmark_border_24dp
                },
            )

            val drawableColor = ChapterUtil.bookmarkColor(itemView.context, item)

            DrawableCompat.setTint(binding.bookmarkImage.drawable, drawableColor)

            binding.chapterSubtitle.text = statuses.joinToString(" • ")

            bindProgress(if (item.isCurrent) item.progress else null, animate = false)
        }

        /**
         * Updates the thin reading-progress bar at the bottom of the row. Called live from the
         * reader on page changes so the list reflects the current position without a full rebind.
         */
        fun bindProgress(progress: Float?, animate: Boolean = false) {
            if (progress == null) {
                binding.readingProgress.isVisible = false
                return
            }
            binding.readingProgress.isVisible = true
            binding.readingProgress.setProgressCompat(
                (progress * 100).roundToInt().coerceIn(0, 100),
                animate,
            )
        }

        override fun unbindView(item: ReaderChapterItem) {
            binding.chapterTitle.text = null
            binding.chapterSubtitle.text = null
            binding.readingProgress.isVisible = false
        }
    }
}
