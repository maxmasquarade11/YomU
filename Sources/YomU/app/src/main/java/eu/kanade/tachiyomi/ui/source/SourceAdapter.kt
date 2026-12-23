package eu.kanade.tachiyomi.ui.source

import android.content.Context
import android.content.res.ColorStateList
import androidx.core.graphics.ColorUtils
import eu.davidea.flexibleadapter.FlexibleAdapter
import eu.davidea.flexibleadapter.items.IFlexible
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.util.system.getResourceColor
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Adapter that holds the catalogue cards.
 *
 * @param controller instance of [BrowseController].
 */
class SourceAdapter(val controller: BrowseController) :
    FlexibleAdapter<IFlexible<*>>(null, controller, true) {

    init {
        setDisplayHeadersAtStartUp(true)
    }

    val sourceListener: SourceListener = controller

    val enabledLanguages: Set<String>
        get() = Injekt.get<PreferencesHelper>().enabledLanguages().get()

    val extensionManager = controller.presenter.extensionManager

    class CachedColors(context: Context) {
        val baseCardColor: Int = ColorUtils.setAlphaComponent(
            context.getResourceColor(com.google.android.material.R.attr.colorSurfaceContainerLow),
            255,
        )
        val accentCardColor: Int = context.getResourceColor(com.google.android.material.R.attr.colorSecondaryContainer)
        val pinnedCardColor: Int = ColorUtils.setAlphaComponent(
            ColorUtils.blendARGB(baseCardColor, accentCardColor, 0.22f),
            255,
        )
        val defaultStrokeColor: Int = context.getResourceColor(com.google.android.material.R.attr.colorOutlineVariant)
        val pinnedStrokeColor: Int = ColorUtils.setAlphaComponent(
            context.getResourceColor(R.attr.colorSecondary),
            72,
        )
        val pinActiveTint: ColorStateList = ColorStateList.valueOf(context.getResourceColor(R.attr.colorSecondary))
        val pinInactiveTint: ColorStateList = ColorStateList.valueOf(context.getResourceColor(R.attr.colorOnSurfaceVariant))
    }

    private var cachedColors: CachedColors? = null

    fun getColors(context: Context): CachedColors {
        return cachedColors ?: CachedColors(context).also { cachedColors = it }
    }

    override fun onItemSwiped(position: Int, direction: Int) {
        super.onItemSwiped(position, direction)
        controller.hideCatalogue(position)
    }

    interface SourceListener {
        fun onPinClick(position: Int)
        fun onLatestClick(position: Int)
    }
}
