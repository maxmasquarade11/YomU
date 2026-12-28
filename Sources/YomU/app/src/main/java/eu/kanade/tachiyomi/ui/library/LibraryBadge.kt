package eu.kanade.tachiyomi.ui.library

import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.view.View
import androidx.core.view.isVisible
import androidx.core.view.updatePaddingRelative
import com.google.android.material.card.MaterialCardView
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.shape.MaterialShapeDrawable
import eu.kanade.tachiyomi.R
import yokai.i18n.*
import yokai.util.lang.getString
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.databinding.UnreadDownloadBadgeBinding
import eu.kanade.tachiyomi.util.system.contextCompatColor
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.makeShapeCorners
import java.util.concurrent.ConcurrentHashMap

class LibraryBadge @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    MaterialCardView(context, attrs) {

    private lateinit var binding: UnreadDownloadBadgeBinding

    private val colorSecondary by lazy(LazyThreadSafetyMode.NONE) { context.getResourceColor(R.attr.colorSecondary) }
    private val colorOnSecondary by lazy(LazyThreadSafetyMode.NONE) { context.getResourceColor(R.attr.colorOnSecondary) }
    private val colorTertiary by lazy(LazyThreadSafetyMode.NONE) { context.getResourceColor(R.attr.colorTertiary) }
    private val colorOnTertiary by lazy(LazyThreadSafetyMode.NONE) { context.getResourceColor(R.attr.colorOnTertiary) }
    private val colorBackground by lazy(LazyThreadSafetyMode.NONE) { context.getResourceColor(R.attr.background) }
    private val totalBadgeColor by lazy(LazyThreadSafetyMode.NONE) { context.contextCompatColor(R.color.total_badge) }
    private val totalBadgeTextColor by lazy(LazyThreadSafetyMode.NONE) { context.contextCompatColor(R.color.total_badge_text) }
    private val pad2 by lazy(LazyThreadSafetyMode.NONE) { 2.dpToPx }
    private val pad5 by lazy(LazyThreadSafetyMode.NONE) { 5.dpToPx }
    private val pad8 by lazy(LazyThreadSafetyMode.NONE) { 8.dpToPx }

    private var unreadBgDrawable: MaterialShapeDrawable? = null
    private var downloadBgDrawable: MaterialShapeDrawable? = null
    private var lastSignature: BadgeSignature? = null

    private data class BadgeSignature(
        val unread: Int,
        val downloads: Int,
        val showTotalChapters: Boolean,
        val lang: String?,
        val changeShape: Boolean,
    )

    override fun onFinishInflate() {
        super.onFinishInflate()
        binding = UnreadDownloadBadgeBinding.bind(this)

        shapeAppearanceModel = makeShapeCorners(radius, radius)
    }

    private fun resolveFlagResId(lang: String): Int {
        flagResCache[lang]?.let { return it }
        val normalized = lang.replace("-", "_")
        var id = resources.getIdentifier("ic_flag_$normalized", "drawable", context.packageName)
        if (id == 0 && lang.contains("-")) {
            id = resources.getIdentifier("ic_flag_${lang.substringBefore("-")}", "drawable", context.packageName)
        }
        flagResCache[lang] = id
        return id
    }

    private fun applyShapeBackground(view: View, startRadius: Float, endRadius: Float, bgColor: Int) {
        val model = makeShapeCorners(topStart = startRadius, bottomEnd = endRadius)
        val cached = when (view) {
            binding.unreadText -> unreadBgDrawable
            binding.downloadText -> downloadBgDrawable
            else -> null
        }
        val drawable = if (cached != null) {
            cached.shapeAppearanceModel = model
            cached.fillColor = ColorStateList.valueOf(bgColor)
            cached
        } else {
            MaterialShapeDrawable(model).apply {
                fillColor = ColorStateList.valueOf(bgColor)
            }.also { created ->
                when (view) {
                    binding.unreadText -> unreadBgDrawable = created
                    binding.downloadText -> downloadBgDrawable = created
                }
            }
        }
        if (view.background !== drawable) {
            view.background = drawable
        }
    }

    private fun View.setPaddingRelativeIfChanged(start: Int = paddingStart, end: Int = paddingEnd) {
        if (paddingStart != start || paddingEnd != end) {
            updatePaddingRelative(start = start, end = end)
        }
    }

    fun setUnreadDownload(
        unread: Int,
        downloads: Int,
        showTotalChapters: Boolean,
        lang: String?,
        changeShape: Boolean,
    ) {
        val signature = BadgeSignature(unread, downloads, showTotalChapters, lang, changeShape)
        if (signature == lastSignature) return
        lastSignature = signature

        val unreadBadgeBackground = if (showTotalChapters) totalBadgeColor else colorSecondary

        with(binding.unreadText) {
            isVisible = unread > 0 || unread == -1 || showTotalChapters
            if (!isVisible) {
                return@with
            }
            val newText = if (unread == -1) "0" else unread.toString()
            if (text != newText) text = newText
            setTextColor(
                when {
                    unread == -1 && !showTotalChapters -> unreadBadgeBackground
                    showTotalChapters -> totalBadgeTextColor
                    else -> colorOnSecondary
                },
            )
            if (!changeShape) {
                setBackgroundColor(unreadBadgeBackground)
            }
        }

        with(binding.downloadText) {
            isVisible = downloads == -2 || downloads > 0
            if (!isVisible) {
                return@with
            }
            val newText = if (downloads == -2) {
                context.getString(MR.strings.local)
            } else {
                downloads.toString()
            }
            if (text != newText) text = newText
            setTextColor(colorOnTertiary)
            if (!changeShape) {
                setBackgroundColor(colorTertiary)
            }
        }

        with(binding.langImage) {
            val hasLang = !lang.isNullOrBlank()
            isVisible = hasLang
            if (hasLang && lang != null) {
                val flagId = resolveFlagResId(lang)
                if (flagId != 0) {
                    setImageResource(flagId)
                } else {
                    isVisible = false
                }
            }
        }

        binding.unreadAngle.isVisible = false
        binding.downloadAngle.isVisible = false
        val visibleChildren = ArrayList<View>(3)
        for (i in 0 until binding.cardConstraint.childCount) {
            val child = binding.cardConstraint.getChildAt(i)
            if (child.isVisible) visibleChildren.add(child)
        }
        shapeAppearanceModel = shapeAppearanceModel.withCornerSize(radius)
        if (changeShape) {
            if (visibleChildren.size == 1 && binding.unreadText.isVisible && unread == -1) {
                binding.unreadText.setBackgroundColor(unreadBadgeBackground)
                shapeAppearanceModel = shapeAppearanceModel.withCornerSize(radius)
            } else {
                shapeAppearanceModel = makeShapeCorners(radius, radius)
                val lastIdx = visibleChildren.size - 1
                visibleChildren.forEachIndexed { index, view ->
                    val startRadius = if (index == 0) radius else 0f
                    val endRadius = if (index == lastIdx) radius else 0f
                    val bgColor = when (view) {
                        binding.downloadText -> colorTertiary
                        binding.unreadText -> unreadBadgeBackground
                        else -> colorBackground
                    }
                    if (view is ShapeableImageView) {
                        view.shapeAppearanceModel =
                            makeShapeCorners(topStart = startRadius, bottomEnd = endRadius)
                    } else {
                        applyShapeBackground(view, startRadius, endRadius, bgColor)
                    }
                }
            }
        }

        isVisible = visibleChildren.isNotEmpty()

        binding.unreadAngle.isVisible =
            binding.unreadText.isVisible && visibleChildren.size > 1
        binding.downloadAngle.isVisible =
            binding.downloadText.isVisible && binding.langImage.isVisible

        binding.unreadAngle.setColorFilter(unreadBadgeBackground)
        if (binding.unreadAngle.isVisible) {
            binding.downloadText.setPaddingRelativeIfChanged(
                start = if (binding.downloadAngle.isVisible) pad2 else pad5,
                end = pad8,
            )
            binding.unreadText.setPaddingRelativeIfChanged(start = pad2)
        } else {
            binding.downloadText.setPaddingRelativeIfChanged(
                start = if (binding.downloadAngle.isVisible) pad2 else pad5,
                end = pad5,
            )
            binding.unreadText.setPaddingRelativeIfChanged(start = pad5)
        }
    }

    fun setChapters(chapters: Int?) {
        setUnreadDownload(chapters ?: 0, 0, chapters != null, null, true)
    }

    fun setInLibrary(inLibrary: Boolean) {
        lastSignature = null
        this.isVisible = inLibrary
        binding.unreadAngle.isVisible = false
        binding.unreadText.setPaddingRelativeIfChanged(start = pad5)
        binding.unreadText.isVisible = inLibrary
        binding.unreadText.text = context.getString(MR.strings.in_library)
        applyShapeBackground(binding.unreadText, radius, radius, colorSecondary)
    }

    companion object {
        private val flagResCache = ConcurrentHashMap<String, Int>()
    }
}
