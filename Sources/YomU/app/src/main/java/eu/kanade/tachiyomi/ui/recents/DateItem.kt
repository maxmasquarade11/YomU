package eu.kanade.tachiyomi.ui.recents

import android.text.format.DateUtils
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.RecyclerView
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.AbstractHeaderItem
import eu.davidea.flexibleadapter.items.IFlexible
import eu.davidea.viewholders.FlexibleViewHolder
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.timeSpanFromNow
import yokai.i18n.*
import yokai.util.lang.getString
import java.util.*

class DateItem(val date: Date, val addedString: Boolean = false) : AbstractHeaderItem<DateItem.Holder>() {

    override fun getLayoutRes(): Int {
        return R.layout.recent_chapters_section_item
    }

    override fun createViewHolder(view: View, adapter: FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>): Holder {
        return Holder(view, adapter as RecentMangaAdapter)
    }

    override fun bindViewHolder(adapter: FlexibleAdapter<IFlexible<RecyclerView.ViewHolder>>, holder: Holder, position: Int, payloads: MutableList<Any?>?) {
        holder.bind(this)
    }

    override fun isSwipeable(): Boolean {
        return false
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other is DateItem) {
            return date == other.date
        }
        return false
    }

    override fun hashCode(): Int {
        return date.hashCode()
    }

    class Holder(view: View, val adapter: RecentMangaAdapter) : FlexibleViewHolder(view, adapter, true) {

        private val now = Date().time

        private val sectionText: TextView = view.findViewById(R.id.section_text)
        private val lastUpdatedText: TextView = view.findViewById(R.id.last_updated_text)
        private val altSourcesSummaryCard: View = view.findViewById(R.id.alt_sources_summary_card)
        private val altSourcesSummaryText: TextView = view.findViewById(R.id.alt_sources_summary_text)

        init {
            altSourcesSummaryCard.setOnClickListener {
                adapter.delegate.onAltSourceSummaryClick()
            }
        }

        fun bind(item: DateItem) {
            val dateString = DateUtils.getRelativeTimeSpanString(item.date.time, now, DateUtils.DAY_IN_MILLIS)
            sectionText.text =
                if (item.addedString) itemView.context.getString(MR.strings.fetched_, dateString) else dateString
            lastUpdatedText.isVisible = false
            val isFirst = bindingAdapterPosition == 0
            if (isFirst && adapter.lastUpdatedTime > 0L) {
                lastUpdatedText.isVisible = true
                lastUpdatedText.text = lastUpdatedText.context.timeSpanFromNow(
                    MR.strings.updates_last_update_info,
                    adapter.lastUpdatedTime,
                )
            }
            val showAltSummary = isFirst && adapter.viewType.isUpdates && adapter.altSourceHints.isNotEmpty()
            altSourcesSummaryCard.isVisible = showAltSummary
            if (showAltSummary) {
                altSourcesSummaryText.text = itemView.context.getString(
                    MR.strings.alt_source_updates_banner,
                    adapter.altSourceHints.size,
                )
            }
            sectionText.updatePadding(top = if (isFirst) 4.dpToPx else 12.dpToPx)
        }

        override fun onLongClick(view: View?): Boolean {
            super.onLongClick(view)
            return false
        }
    }
}
