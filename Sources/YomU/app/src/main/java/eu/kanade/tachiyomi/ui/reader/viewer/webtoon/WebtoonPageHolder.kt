package eu.kanade.tachiyomi.ui.reader.viewer.webtoon

import android.content.res.Resources
import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updateMargins
import androidx.recyclerview.widget.RecyclerView
import co.touchlab.kermit.Logger
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import eu.kanade.tachiyomi.databinding.ReaderErrorBinding
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.viewer.ReaderErrorView
import eu.kanade.tachiyomi.ui.reader.viewer.ReaderPageImageView
import eu.kanade.tachiyomi.ui.reader.viewer.ReaderProgressIndicator
import eu.kanade.tachiyomi.util.system.ImageUtil
import eu.kanade.tachiyomi.util.system.ThemeUtil
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.withIOContext
import eu.kanade.tachiyomi.util.system.withUIContext
import eu.kanade.tachiyomi.util.upscale.EnhanceTimings
import eu.kanade.tachiyomi.util.upscale.PageImageEnhancer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import okio.Buffer
import okio.BufferedSource
import uy.kohesive.injekt.injectLazy
import yokai.domain.ui.settings.ReaderPreferences

/**
 * Holder of the webtoon reader for a single page of a chapter.
 *
 * @param frame the root view for this holder.
 * @param viewer the webtoon viewer.
 * @constructor creates a new webtoon holder.
 */
class WebtoonPageHolder(
    private val frame: ReaderPageImageView,
    viewer: WebtoonViewer,
) : WebtoonBaseHolder(frame, viewer) {

    /**
     * Loading progress bar to indicate the current progress.
     */
    private val progressIndicator = createProgressIndicator()

    /**
     * Progress bar container. Needed to keep a minimum height size of the holder, otherwise the
     * adapter would create more views to fill the screen, which is not wanted.
     */
    private lateinit var progressContainer: ViewGroup

    /**
     * Error layout to show when the image fails to load.
     */
    private var errorLayout: ReaderErrorView? = null

    /**
     * Getter to retrieve the height of the recycler view.
     */
    private val parentHeight
        get() = viewer.recycler.height

    /**
     * Page of a chapter.
     */
    private var page: ReaderPage? = null

    /**
     * Whether the decoded image has been released (holder detached/recycled). When the holder is
     * attached again without a rebind, [restoreImageIfNeeded] reloads the image from page cache.
     */
    private var imageReleased = false

    private val scope = MainScope()
    private val readerPreferences: ReaderPreferences by injectLazy()

    /**
     * Job for loading the page.
     */
    private var loadJob: Job? = null

    /**
     * Job for collecting download progress. Kept separate so it can be cancelled on recycle
     * (and before being relaunched) to avoid leaking a never-completing collector.
     */
    private var progressJob: Job? = null

    init {
        refreshLayoutParams()

        frame.onImageLoaded = { onImageDecoded() }
        frame.onImageLoadError = { onImageDecodeError() }
        frame.onScaleChanged = { viewer.activity.hideMenu() }
    }

    /**
     * Binds the given [page] with this view holder, subscribing to its state.
     */
    fun bind(page: ReaderPage) {
        this.page = page
        imageReleased = false
        loadJob?.cancel()
        loadJob = scope.launch { loadPageAndProcessStatus() }
        refreshLayoutParams()
    }

    /**
     * Reloads the page image after [recycle] released it while the holder was detached, without
     * requiring a new bind (RecyclerView reattaches cached holders without rebinding them).
     */
    fun restoreImageIfNeeded() {
        val currentPage = page ?: return
        if (imageReleased) {
            Logger.d { "WebtoonPageHolder restore page=${currentPage.index}" }
            imageReleased = false
            loadJob?.cancel()
            loadJob = scope.launch { loadPageAndProcessStatus() }
            return
        }
        if (EnhanceTimings.hasInterrupted(currentPage.index) &&
            PageImageEnhancer.isActive(context, readerPreferences) &&
            EnhanceTimings.consumeInterrupted(currentPage.index)
        ) {
            Logger.d { "WebtoonPageHolder re-enhance interrupted page=${currentPage.index}" }
            loadJob?.cancel()
            loadJob = scope.launch { loadPageAndProcessStatus() }
        }
    }

    internal fun resumeInterruptedEnhancement() {
        val currentPage = page ?: return
        if (imageReleased) return
        if (EnhanceTimings.hasInterrupted(currentPage.index) &&
            PageImageEnhancer.isActive(context, readerPreferences) &&
            EnhanceTimings.consumeInterrupted(currentPage.index)
        ) {
            Logger.d { "WebtoonPageHolder idle resume page=${currentPage.index}" }
            loadJob?.cancel()
            loadJob = scope.launch { loadPageAndProcessStatus() }
        }
    }

    private fun refreshLayoutParams() {
        // Keep RecyclerView.LayoutParams when the item view is already attached: replacing them
        // with FrameLayout.LayoutParams makes RecyclerView.measureChildWithMargins throw a
        // ClassCastException on the next layout pass. Only freshly inflated views need new params.
        val params = frame.layoutParams as? RecyclerView.LayoutParams ?: FrameLayout.LayoutParams(
            MATCH_PARENT,
            WRAP_CONTENT,
        ).also { frame.layoutParams = it }
        params.bottomMargin = if (viewer.hasMargins) 15.dpToPx else 0

        val margin = (Resources.getSystem().displayMetrics.widthPixels * (viewer.config.sidePadding / 100f)).toInt()
        params.marginStart = margin
        params.marginEnd = margin
    }

    /**
     * Called when the view is recycled and added to the view pool.
     */
    override fun recycle() {
        if (imageReleased) return
        imageReleased = true
        Logger.d { "WebtoonPageHolder recycle page=${page?.index}" }
        loadJob?.cancel()
        loadJob = null
        progressJob?.cancel()
        progressJob = null

        removeErrorLayout()
        frame.recycle()
        progressIndicator.setProgress(0)
        progressContainer.isVisible = true
    }

    private suspend fun loadPageAndProcessStatus() {
        val page = page ?: return
        val loader = page.chapter.pageLoader ?: return
        supervisorScope {
            launchIO { loader.loadPage(page) }
            page.statusFlow.collectLatest { status ->
                when (status) {
                    Page.State.Queue -> setQueued()
                    Page.State.LoadPage -> setLoading()
                    Page.State.DownloadImage -> {
                        setDownloading()
                        progressJob?.cancel()
                        progressJob = scope.launch {
                            page.progressFlow.collectLatest { value ->
                                progressIndicator.setProgress(value)
                            }
                        }
                    }
                    Page.State.Ready -> {
                        progressJob?.cancel()
                        setImage()
                    }
                    is Page.State.Error -> {
                        progressJob?.cancel()
                        setError()
                    }
                }
            }
        }
    }

    /**
     * Called when the page is queued.
     */
    private fun setQueued() {
        progressContainer.isVisible = true
        progressIndicator.show()
        removeErrorLayout()
    }

    /**
     * Called when the page is loading.
     */
    private fun setLoading() {
        progressContainer.isVisible = true
        progressIndicator.show()
        removeErrorLayout()
    }

    /**
     * Called when the page is downloading
     */
    private fun setDownloading() {
        progressContainer.isVisible = true
        progressIndicator.show()
        removeErrorLayout()
    }

    /**
     * Called when the page is ready.
     */
    private suspend fun setImage() {
        progressContainer.isVisible = true
        progressIndicator.show()
        progressIndicator.completeAndFadeOut()

        val streamFn = page?.stream ?: return

        try {
            val (source, isAnimated) = withIOContext {
                val source = streamFn().use { process(Buffer().readFrom(it)) }
                val isAnimated = ImageUtil.isAnimatedAndSupported(source)
                Pair(source, isAnimated)
            }
            withUIContext {
                frame.setImage(
                    source,
                    isAnimated,
                    ReaderPageImageView.Config(
                        zoomDuration = viewer.config.doubleTapAnimDuration,
                        minimumScaleType = SubsamplingScaleImageView.SCALE_TYPE_FIT_WIDTH,
                        cropBorders = viewer.config.run {
                            if (viewer.hasMargins) { verticalCropBorders } else { webtoonCropBorders }
                        },
                        debugMode = viewer.config.debugMode,
                        pageIndex = page?.index ?: -1,
                        enhanced = PageImageEnhancer.isActive(context, readerPreferences),
                        chapterId = page?.chapter?.chapter?.id ?: -1L,
                    ),
                )
                removeErrorLayout()
            }
        } catch (e: CancellationException) {
            Logger.w(e) { "Failed to set reader page image (cancelled)" }
            throw e
        } catch (e: Throwable) {
            Logger.e(e) { "Failed to set reader page image" }
            withUIContext {
                setError()
            }
        }
    }

    private fun process(imageSource: BufferedSource): BufferedSource {
        if (!viewer.config.splitPages) {
            return imageSource
        }

        val isDoublePage = ImageUtil.isWideImage(imageSource)
        if (!isDoublePage) {
            return imageSource
        }

        return ImageUtil.splitAndStackBitmap(imageSource, viewer.config.invertDoublePages, viewer.hasMargins)
    }

    /**
     * Called when the page has an error.
     */
    private fun setError() {
        progressContainer.isVisible = false
        showErrorLayout(false)
    }

    /**
     * Called when the image is decoded and going to be displayed.
     */
    private fun onImageDecoded() {
        progressContainer.isVisible = false
        removeErrorLayout()
    }

    /**
     * Called when the image fails to decode.
     */
    private fun onImageDecodeError() {
        progressContainer.isVisible = false
        showErrorLayout(true)
    }

    /**
     * Creates a new progress bar.
     */
    private fun createProgressIndicator(): ReaderProgressIndicator {
        progressContainer = FrameLayout(context)
        frame.addView(progressContainer, MATCH_PARENT, parentHeight)

        val progress = ReaderProgressIndicator(context).apply {
            updateLayoutParams<FrameLayout.LayoutParams> {
                gravity = Gravity.CENTER_HORIZONTAL
                updateMargins(top = parentHeight / 4)
            }
        }
        progressContainer.addView(progress)
        return progress
    }

    private fun showErrorLayout(withOpenInWebView: Boolean): ReaderErrorBinding {
        if (errorLayout == null) {
            errorLayout = ReaderErrorBinding.inflate(LayoutInflater.from(context), frame, true).root
            errorLayout?.binding?.actionRetry?.setOnClickListener {
                page?.let { it.chapter.pageLoader?.retryPage(it) }
            }
        }
        val imageUrl = if (withOpenInWebView) {
            page?.imageUrl
        } else {
            viewer.activity.viewModel.getChapterUrl(page?.chapter?.chapter)
        }
        errorLayout?.setTextColor(
            ThemeUtil.readerContentColor(
                viewer.config.readerTheme,
                context.getResourceColor(eu.kanade.tachiyomi.R.attr.colorOnBackground),
            ),
        )
        return errorLayout!!.configureView(imageUrl)
    }

    private fun removeErrorLayout() {
        errorLayout?.let {
            frame.removeView(it)
            errorLayout = null
        }
    }
}
