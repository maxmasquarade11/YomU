package eu.kanade.tachiyomi.ui.reader.viewer

import android.animation.Animator
import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.annotation.IntRange
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.AbstractComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.isVisible
import yokai.presentation.component.CombinedCircularProgressIndicator
import yokai.presentation.theme.YokaiTheme

/**
 * A custom progress bar that always rotates while being determinate. By always rotating we give
 * the feedback to the user that the application isn't 'stuck', and by making it determinate the
 * user also approximately knows how much the operation will take.
 */
class ReaderProgressIndicator @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : AbstractComposeView(context, attrs, defStyleAttr) {

    private var progress by mutableFloatStateOf(0f)
    private var isInvertedFromTheme by mutableStateOf(false)

    /**
     * Whether the indicator should be composed at all.
     *
     * [CombinedCircularProgressIndicator] uses `rememberInfiniteTransition` in its determinate
     * state. Leaving it composed while the page is already displayed kept the infinite rotation
     * running at the display refresh rate even though the holder's container is `GONE` — the
     * Compose clock does not care about the visibility of an ancestor and the frame produces no
     * visible output, so it only burned the main thread (and battery) for the whole reading
     * session. Composing the spinner only while it is actually needed stops that loop.
     */
    private var isShowing by mutableStateOf(false)

    fun setInvertMode(value: Boolean) {
        isInvertedFromTheme = value
    }

    init {
        layoutParams = FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindowOrReleasedFromPool)
    }

    @Composable
    override fun Content() {
        if (!isShowing) return

        YokaiTheme {
            CombinedCircularProgressIndicator(progress = { progress }, isInverted = { isInvertedFromTheme })
        }
    }

    fun show() {
        // Cancel a fade-out that is still running so the indicator comes back at full opacity.
        animate().cancel()
        alpha = 1f
        isShowing = true
        isVisible = true
    }

    /**
     * Hides this progress bar with an optional fade out if [animate] is true.
     */
    fun hide(animate: Boolean = false) {
        if (!isVisible) {
            isShowing = false
            return
        }

        if (!animate) {
            isVisible = false
            isShowing = false
        } else {
            // ViewPropertyAnimator instead of a reflection-based ObjectAnimator: the old call
            // resolved the "alpha" property by string lookup and allocated a new animator on
            // EVERY completed page. animate() reuses one preallocated ViewPropertyAnimator per
            // view and drives the same property through the RenderNode (GPU path).
            animate()
                .alpha(0f)
                .setDuration(FADE_OUT_DURATION)
                .setInterpolator(DecelerateInterpolator())
                .setListener(
                    object : Animator.AnimatorListener {
                        override fun onAnimationStart(animation: Animator) {}
                        override fun onAnimationEnd(animation: Animator) {
                            isVisible = false
                            alpha = 1f
                            isShowing = false
                        }
                        override fun onAnimationCancel(animation: Animator) {
                            alpha = 1f
                        }
                        override fun onAnimationRepeat(animation: Animator) {}
                    },
                )
                .start()
        }
    }

    /**
     * Completes this progress bar and fades out the view.
     */
    fun completeAndFadeOut() {
        setProgress(100)
        hide(true)
    }

    fun setProgress(@IntRange(from = 0, to = 100) progress: Int) {
        this.progress = progress / 100f
    }

    private companion object {
        const val FADE_OUT_DURATION = 1000L
    }
}
