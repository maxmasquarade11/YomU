package eu.kanade.tachiyomi.ui.source

import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.isVisible
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.databinding.SourceItemBinding
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.source.icon
import eu.kanade.tachiyomi.ui.base.holder.BaseFlexibleViewHolder
import eu.kanade.tachiyomi.util.system.LocaleHelper
import yokai.i18n.*
import yokai.util.lang.getString

class SourceHolder(view: View, val adapter: SourceAdapter) :
    BaseFlexibleViewHolder(view, adapter) {

    val binding = SourceItemBinding.bind(view)
    private var boundSourceId: Long = -1L

    fun bind(item: SourceItem) {
        val source = item.source
        boundSourceId = source.id

        val context = itemView.context
        val colors = adapter.getColors(context)
        val headerCode = item.header?.code
        val underPinnedSection = headerCode == SourcePresenter.PINNED_KEY
        val underLastUsedSection = headerCode == SourcePresenter.LAST_USED_KEY
        val isPinned = item.isPinned ?: underPinnedSection
        binding.title.text = source.name

        val subtitle = if (shouldShowSourceLanguageSubtitle(source.id == LocalSource.ID, headerCode)) {
            LocaleHelper.getSourceDisplayName(source.lang, context)
        } else {
            ""
        }
        val showSubtitle = subtitle.isNotBlank() && !subtitle.equals(source.name, ignoreCase = true)
        binding.title.maxLines = if (showSubtitle) 1 else 2
        binding.sourceSubtitle.text = subtitle
        binding.sourceSubtitle.isVisible = showSubtitle

        val highlighted = underPinnedSection
        binding.card.setCardBackgroundColor(if (highlighted) colors.pinnedCardColor else colors.baseCardColor)
        binding.card.strokeColor = if (highlighted) colors.pinnedStrokeColor else colors.defaultStrokeColor

        when {
            isPinned -> {
                binding.sourcePinBadge.isVisible = true
                binding.sourcePinBadge.setImageResource(R.drawable.ic_pin_24dp)
                binding.sourcePinBadge.imageTintList = colors.pinActiveTint
            }
            underLastUsedSection -> {
                binding.sourcePinBadge.isVisible = true
                binding.sourcePinBadge.setImageResource(R.drawable.ic_history_24dp)
                binding.sourcePinBadge.imageTintList = colors.lastUsedIconTint
            }
            else -> {
                binding.sourcePinBadge.isVisible = false
            }
        }

        val stateLabel = when {
            isPinned -> context.getString(MR.strings.pinned)
            underLastUsedSection -> context.getString(MR.strings.last_used)
            else -> null
        }
        binding.card.contentDescription = listOfNotNull(
            source.name,
            subtitle.takeIf { showSubtitle },
            stateLabel,
        ).joinToString(", ")
        ViewCompat.replaceAccessibilityAction(
            itemView,
            AccessibilityActionCompat.ACTION_LONG_CLICK,
            context.getString(MR.strings.more),
        ) { _, _ ->
            adapter.controller.onItemLongClick(flexibleAdapterPosition)
            true
        }

        // Reset before loading to prevent recycled ViewHolder icon flicker/mismatch
        val cachedIcon = if (source.id == LocalSource.ID) {
            ContextCompat.getDrawable(context, R.mipmap.ic_local_source)
        } else {
            adapter.extensionManager.getCachedAppIconForSource(source)
        }
        binding.sourceImage.setImageDrawable(cachedIcon)
        if (cachedIcon == null) {
            val targetSourceId = source.id
            itemView.post {
                if (boundSourceId != targetSourceId) return@post
                val icon = source.icon()
                when {
                    icon != null -> binding.sourceImage.setImageDrawable(icon)
                    targetSourceId == LocalSource.ID -> binding.sourceImage.setImageResource(R.mipmap.ic_local_source)
                }
            }
        }
    }
}
