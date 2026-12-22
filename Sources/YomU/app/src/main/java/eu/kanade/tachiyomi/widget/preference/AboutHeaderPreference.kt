package eu.kanade.tachiyomi.widget.preference

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.getResourceColor
import android.R as AR

/**
 * Card-shaped header for the About screen.
 *
 * Replaces the plain "Version" / "Build time" rows with a single tappable card that shows the
 * app identity, a version badge and the build timestamp. Tapping it keeps the old behaviour of
 * copying the full debug info to the clipboard.
 */
class AboutHeaderPreference(context: Context) : Preference(context) {

    var versionText: CharSequence? = null
    var summaryText: CharSequence? = null
    var buildTimeText: CharSequence? = null
    var hintText: CharSequence? = null

    init {
        layoutResource = R.layout.pref_about_header
        isIconSpaceReserved = false
        isSingleLineTitle = false
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val itemView = holder.itemView

        itemView.findViewById<TextView>(R.id.about_version).apply {
            text = versionText
            // Gradient pill instead of a flat fill: keeps the theme accent but gives the badge a
            // bit more life and ties it to the gradient buttons elsewhere in the app. The text
            // colour still comes from the layout (?attr/colorOnPrimary).
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    context.getResourceColor(AR.attr.colorPrimary),
                    context.getResourceColor(AR.attr.colorSecondary),
                ),
            ).apply {
                cornerRadius = 100f * resources.displayMetrics.density
            }
        }

        itemView.findViewById<TextView>(R.id.about_summary).apply {
            text = summaryText
            isVisible = !summaryText.isNullOrBlank()
        }

        itemView.findViewById<TextView>(R.id.about_build_time).text = buildTimeText

        itemView.findViewById<TextView>(R.id.about_hint).apply {
            text = hintText
            isVisible = !hintText.isNullOrBlank()
        }

        // The card fills the whole item, so it has to forward taps to the preference itself;
        // otherwise the ripple works but the click listener never fires.
        itemView.findViewById<View>(R.id.about_card)?.setOnClickListener {
            onPreferenceClickListener?.onPreferenceClick(this)
        }
    }
}
