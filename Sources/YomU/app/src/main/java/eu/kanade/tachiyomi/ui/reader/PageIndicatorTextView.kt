package eu.kanade.tachiyomi.ui.reader

import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView

/**
 * Page indicator found at the bottom of the reader.
 *
 * Renders as plain text on a semi-transparent pill background (set in
 * reader_activity.xml), so it stays legible over any page content without
 * needing a hand-drawn stroke outline.
 */
class PageIndicatorTextView(
    context: Context,
    attrs: AttributeSet? = null,
) : AppCompatTextView(context, attrs)

