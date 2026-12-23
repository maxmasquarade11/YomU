package eu.kanade.tachiyomi.ui.source

import android.view.View
import android.view.animation.OvershootInterpolator
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.databinding.SourceItemBinding
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.source.icon
import eu.kanade.tachiyomi.ui.base.holder.BaseFlexibleViewHolder
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.view.compatToolTipText
import yokai.i18n.*
import yokai.util.lang.getString

class SourceHolder(view: View, val adapter: SourceAdapter) :
    BaseFlexibleViewHolder(view, adapter) {

    val binding = SourceItemBinding.bind(view)
    private var boundSourceId: Long = -1L

    init {
        binding.sourcePin.setOnClickListener { pinButton ->
            pinButton.animate()
                .scaleX(0.75f)
                .scaleY(0.75f)
                .setDuration(80L)
                .withEndAction {
                    pinButton.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(200L)
                        .setInterpolator(OvershootInterpolator(2.0f))
                        .start()
                }
                .start()
            adapter.sourceListener.onPinClick(flexibleAdapterPosition)
        }
        binding.sourceLatest.setOnClickListener {
            adapter.sourceListener.onLatestClick(flexibleAdapterPosition)
        }
    }

    fun bind(item: SourceItem) {
        val source = item.source
        boundSourceId = source.id

        val context = itemView.context
        val colors = adapter.getColors(context)
        val underPinnedSection = item.header?.code?.equals(SourcePresenter.PINNED_KEY) ?: false
        val underLastUsedSection = item.header?.code?.equals(SourcePresenter.LAST_USED_KEY) ?: false
        val isPinned = item.isPinned ?: underPinnedSection
        binding.title.text = source.name

        val subtitle = if (source.id == LocalSource.ID) {
            ""
        } else {
            LocaleHelper.getSourceDisplayName(source.lang, context)
        }
        val showSubtitle = subtitle.isNotBlank() && !subtitle.equals(source.name, ignoreCase = true)
        binding.sourceSubtitle.text = subtitle
        binding.sourceSubtitle.isVisible = showSubtitle

        // Use cached 100% opaque colors so RecyclerView bind stays fast and swipe backdrops never bleed through
        val highlighted = underPinnedSection || underLastUsedSection
        binding.card.setCardBackgroundColor(if (highlighted) colors.pinnedCardColor else colors.baseCardColor)
        binding.card.strokeColor = if (highlighted) colors.pinnedStrokeColor else colors.defaultStrokeColor

        binding.sourcePin.apply {
            imageTintList = if (isPinned) colors.pinActiveTint else colors.pinInactiveTint
            compatToolTipText = context.getString(if (isPinned) MR.strings.unpin else MR.strings.pin)
            setImageResource(
                if (isPinned) {
                    R.drawable.ic_pin_24dp
                } else {
                    R.drawable.ic_pin_outline_24dp
                },
            )
        }

        // Reset before loading to prevent recycled ViewHolder icon flicker/mismatch
        val initialIcon = if (source.id == LocalSource.ID) {
            ContextCompat.getDrawable(context, R.mipmap.ic_local_source)
        } else {
            null
        }
        binding.sourceImage.setImageDrawable(initialIcon)
        val targetSourceId = source.id
        itemView.post {
            if (boundSourceId != targetSourceId) return@post
            val icon = source.icon()
            when {
                icon != null -> binding.sourceImage.setImageDrawable(icon)
                targetSourceId == LocalSource.ID -> binding.sourceImage.setImageResource(R.mipmap.ic_local_source)
            }
        }

        binding.sourceLatest.isVisible = source.supportsLatest
    }

    override fun getFrontView(): View {
        return binding.card
    }

    override fun getRearStartView(): View {
        return binding.startView
    }

    override fun getRearEndView(): View {
        return binding.endView
    }
}
