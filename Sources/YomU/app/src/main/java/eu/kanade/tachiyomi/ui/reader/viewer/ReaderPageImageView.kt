package eu.kanade.tachiyomi.ui.reader.viewer

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import android.os.Build
import android.graphics.drawable.Animatable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.TextView
import androidx.annotation.AttrRes
import androidx.annotation.CallSuper
import androidx.annotation.StyleRes
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.view.isVisible
import co.touchlab.kermit.Logger
import coil3.BitmapImage
import coil3.asDrawable
import coil3.dispose
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.ViewSizeResolver
import com.davemorrissey.labs.subscaleview.ImageSource
import com.davemorrissey.labs.subscaleview.ImageViewState
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView
import com.davemorrissey.labs.subscaleview.SubsamplingScaleImageView.SCALE_TYPE_CENTER_INSIDE
import com.github.chrisbanes.photoview.PhotoView
import eu.kanade.tachiyomi.data.coil.cropBorders
import eu.kanade.tachiyomi.data.coil.customDecoder
import eu.kanade.tachiyomi.data.coil.displayViewport
import eu.kanade.tachiyomi.data.coil.enhanced
import eu.kanade.tachiyomi.data.coil.pageIndex
import eu.kanade.tachiyomi.ui.reader.viewer.pager.PagerConfig
import eu.kanade.tachiyomi.ui.reader.viewer.webtoon.WebtoonSubsamplingImageView
import eu.kanade.tachiyomi.util.system.DeviceCapabilities
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.ImageUtil
import eu.kanade.tachiyomi.util.system.animatorDurationScale
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.upscale.EnhanceTimings
import eu.kanade.tachiyomi.util.upscale.PageImageEnhancer
import eu.kanade.tachiyomi.util.upscale.UpscaledPageCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.BufferedSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.ui.settings.ReaderPreferences
import yokai.domain.ui.settings.ReaderPreferences.CutoutBehaviour
import yokai.i18n.*
import yokai.util.lang.getString

/**
 * A wrapper view for showing page image.
 *
 * Animated image will be drawn by [PhotoView] while [SubsamplingScaleImageView] will take non-animated image.
 *
 * @param isWebtoon if true, [WebtoonSubsamplingImageView] will be used instead of [SubsamplingScaleImageView]
 * and [AppCompatImageView] will be used instead of [PhotoView]
 */
open class ReaderPageImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    @AttrRes defStyleAttrs: Int = 0,
    @StyleRes defStyleRes: Int = 0,
    private val isWebtoon: Boolean = false,
) : FrameLayout(context, attrs, defStyleAttrs, defStyleRes) {

    protected var pageView: View? = null

    private var config: Config? = null

    /**
     * The in-flight Coil request for this holder, if any.
     *
     * IMPORTANT: requests here are enqueued with a custom lambda [coil3.request.ImageRequest.Builder.target]
     * (onSuccess/onError) rather than `target(imageView)`, so Coil never tags the ImageView with the
     * request the way [coil3.dispose] expects. That means the "obvious" cleanup call
     * (`(pageView as? AppCompatImageView)?.dispose()`) silently does nothing, and a decode started
     * for a page that's since been scrolled past keeps running to completion. On a long webtoon
     * chapter that's a steady trickle of orphaned decodes racing the recycled/rebound holder — extra
     * CPU/memory pressure that shows up as scroll jank and, on large pages, as OOM. We keep the
     * [coil3.request.Disposable] ourselves and cancel it explicitly whenever a request is
     * superseded or the view is recycled.
     */
    private var imageRequestDisposable: coil3.request.Disposable? = null
    private var progressiveUpscaleJob: Job? = null
    private val progressiveScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var inFlightPreviewBitmap: Bitmap? = null
    private var loadGeneration: Int = 0
    private var suppressNextAutoZoom: Boolean = false

    /**
     * Bitmap handed to [SubsamplingScaleImageView] through [ImageSource.bitmap]. Kept so the
     * pixels can be recycled deterministically when the page view is detached/recycled, even if
     * the library still considers the bitmap shared after its scale/region state resets.
     */
    private var ownedBitmap: Bitmap? = null

    private var enhanceStatusView: TextView? = null

    var onImageLoaded: (() -> Unit)? = null
    var onImageLoadError: (() -> Unit)? = null
    var onScaleChanged: ((newScale: Float) -> Unit)? = null
    var onViewClicked: (() -> Unit)? = null

    open fun onNeedsLandscapeZoom() { }

    @CallSuper
    open fun onImageLoaded() {
        onImageLoaded?.invoke()
    }

    @CallSuper
    open fun onImageLoadError() {
        onImageLoadError?.invoke()
    }

    @CallSuper
    open fun onScaleChanged(newScale: Float) {
        onScaleChanged?.invoke(newScale)
    }

    @CallSuper
    open fun onViewClicked() {
        onViewClicked?.invoke()
    }

    fun setImage(drawable: Drawable, config: Config) {
        this.config = config
        cancelPendingImageRequest()
        if (drawable is Animatable) {
            prepareAnimatedImageView()
            setAnimatedImage(drawable, config)
        } else {
            prepareNonAnimatedImageView()
            setNonAnimatedImage(drawable, config)
        }
    }

    fun setImage(source: BufferedSource, isAnimated: Boolean, config: Config) {
        this.config = config
        cancelPendingImageRequest()
        if (isAnimated) {
            prepareAnimatedImageView()
            setAnimatedImage(source, config)
        } else {
            prepareNonAnimatedImageView()
            setNonAnimatedImage(source, config)
        }
    }

    /**
     * Cancels whichever Coil request is currently outstanding for this holder, if any.
     * Must be called both before starting a new request (holder rebound to a different page
     * without going through [recycle], e.g. fast scroll) and from [recycle] itself.
     */
    private fun cancelPendingImageRequest() {
        loadGeneration++
        suppressNextAutoZoom = false
        imageRequestDisposable?.dispose()
        imageRequestDisposable = null
        progressiveUpscaleJob?.cancel()
        progressiveUpscaleJob = null
    }

    override fun onDetachedFromWindow() {
        progressiveScope.coroutineContext.cancelChildren()
        progressiveUpscaleJob = null
        super.onDetachedFromWindow()
    }

    fun recycle() = pageView?.let {
        cancelPendingImageRequest()
        when (it) {
            is SubsamplingScaleImageView -> it.recycle()
            is AppCompatImageView -> {
                it.dispose()
                // Drop the bitmap reference right away instead of waiting for the next
                // setImageDrawable() call — otherwise a large decoded frame can sit pinned
                // in memory for the entire time the holder spends off-screen in the view cache.
                it.setImageDrawable(null)
            }
        }
        ownedBitmap?.let { bitmap ->
            Logger.d { "ReaderPageImageView recycle ${bitmap.width}x${bitmap.height} recycled=${bitmap.isRecycled}" }
            if (!bitmap.isRecycled && bitmap !== inFlightPreviewBitmap) bitmap.recycle()
        }
        ownedBitmap = null
        enhanceStatusView?.isVisible = false
        it.isVisible = false
    }

    private fun updateEnhanceBadge(config: Config) {
        val prefs = Injekt.get<ReaderPreferences>()
        if (!config.enhanced || !prefs.imageEnhancementShowBadge().get()) {
            enhanceStatusView?.isVisible = false
            return
        }
        val entry = EnhanceTimings.get(config.pageIndex)
        if (entry == null) {
            enhanceStatusView?.isVisible = false
            return
        }
        val badgeText = when (entry.status) {
            EnhanceTimings.Status.ENHANCED ->
                "${entry.engineLabel} · ${entry.inferenceMs} ms · ${entry.outWidth}×${entry.outHeight}"
            EnhanceTimings.Status.SKIPPED ->
                if (entry.engineLabel == "hd") {
                    context.getString(MR.strings.upscale_badge_hd)
                } else {
                    context.getString(MR.strings.upscale_badge_skipped)
                }
            EnhanceTimings.Status.INTERRUPTED -> return
        }
        val badge = enhanceStatusView ?: TextView(context).apply {
            textSize = 10f
            setTextColor(Color.WHITE)
            setPadding(8.dpToPx, 3.dpToPx, 8.dpToPx, 3.dpToPx)
            background = GradientDrawable().apply {
                setColor(0xB3000000.toInt())
                cornerRadius = 6.dpToPx.toFloat()
            }
            isClickable = false
            isFocusable = false
            val lp = LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.START).apply {
                marginStart = 8.dpToPx
                bottomMargin = 8.dpToPx
            }
            addView(this, lp)
            enhanceStatusView = this
        }
        badge.text = badgeText
        badge.bringToFront()
        badge.isVisible = true
    }

    private fun setOwnedBitmap(bitmap: Bitmap) {
        val previous = ownedBitmap
        ownedBitmap = bitmap
        Logger.d { "ReaderPageImageView own ${bitmap.width}x${bitmap.height} ${bitmap.config}" }
        (pageView as? SubsamplingScaleImageView)?.setImage(ImageSource.bitmap(bitmap))
        if (previous != null && previous !== bitmap && !previous.isRecycled) {
            previous.recycle()
        }
    }

    private fun setCachedBitmap(bitmap: Bitmap) {
        val previous = ownedBitmap
        ownedBitmap = null
        Logger.d { "ReaderPageImageView cached ${bitmap.width}x${bitmap.height} ${bitmap.config}" }
        (pageView as? SubsamplingScaleImageView)?.setImage(ImageSource.cachedBitmap(bitmap))
        if (previous != null && previous !== bitmap && !previous.isRecycled) {
            previous.recycle()
        }
    }

    private fun prepareNonAnimatedImageView() {
        if (pageView is SubsamplingScaleImageView) return
        removeView(pageView)

        pageView = if (isWebtoon) {
            WebtoonSubsamplingImageView(context)
        } else {
            SubsamplingScaleImageView(context)
        }.apply {
            // Own pool instead of the shared AsyncTask one, which never grows past four threads
            // regardless of core count and is contended with every other AsyncTask in the process.
            setExecutor(DeviceCapabilities.tileDecodeExecutor)
            setMaxTileSize(ImageUtil.hardwareBitmapThreshold)
            setDoubleTapZoomStyle(SubsamplingScaleImageView.ZOOM_FOCUS_CENTER)
            setPanLimit(SubsamplingScaleImageView.PAN_LIMIT_INSIDE)
            setMinimumTileDpi(180)
            setOnStateChangedListener(
                object : SubsamplingScaleImageView.OnStateChangedListener {
                    override fun onScaleChanged(newScale: Float, origin: Int) {
                        this@ReaderPageImageView.onScaleChanged(newScale)
                    }

                    override fun onCenterChanged(newCenter: PointF?, origin: Int) {
                        // Not used
                    }
                },
            )
            setOnClickListener { this@ReaderPageImageView.onViewClicked() }
        }
        addView(pageView, MATCH_PARENT, MATCH_PARENT)
    }

    protected fun SubsamplingScaleImageView.setupZoom(config: Config?) {
        // 5x zoom
        maxScale = scale * MAX_ZOOM_SCALE
        setDoubleTapZoomScale(scale * 2)

        config ?: return

        var centerV = 0f
        when (config.zoomStartPosition) {
            PagerConfig.ZoomType.Left -> {
                setScaleAndCenter(scale, PointF(0f, 0f))
            }
            PagerConfig.ZoomType.Right -> {
                setScaleAndCenter(scale, PointF(sWidth.toFloat(), 0f))
                centerV = sWidth.toFloat()
            }
            PagerConfig.ZoomType.Center -> {
                setScaleAndCenter(scale, center.also { it?.y = 0f })
                centerV = center?.x ?: 0f
            }
        }
        val insetInfo = config.insetInfo ?: return
        val topInsets = insetInfo.topCutoutInset
        val bottomInsets = insetInfo.bottomCutoutInset
        if (insetInfo.cutoutBehavior == CutoutBehaviour.SHOW &&
            topInsets + bottomInsets > 0 &&
            insetInfo.scaleTypeIsFullFit
        ) {
            setScaleAndCenter(
                scale,
                PointF(centerV, (center?.y?.plus(topInsets)?.minus(bottomInsets) ?: 0f)),
            )
        }
    }

    private fun setNonAnimatedImage(
        data: Any,
        config: Config,
    ) = (pageView as? SubsamplingScaleImageView)?.apply {
        setDebug(config.debugMode)
        setDoubleTapZoomDuration(config.zoomDuration.getSystemScaledDuration())
        setMinimumScaleType(config.minimumScaleType)
        setMinimumDpi(1) // Just so that very small image will be fit for initial load
        setCropBorders(config.cropBorders)
        if (config.insetInfo != null) {
            val topInsets = config.insetInfo.topCutoutInset
            val bottomInsets = config.insetInfo.bottomCutoutInset
            setExtendPastCutout(
                config.insetInfo.cutoutBehavior == CutoutBehaviour.SHOW &&
                    config.insetInfo.scaleTypeIsFullFit && topInsets + bottomInsets > 0,
            )
            if ((config.insetInfo.cutoutBehavior != CutoutBehaviour.IGNORE || !config.insetInfo.scaleTypeIsFullFit) &&
                config.insetInfo.isFullscreen
            ) {
                val insets: WindowInsets? = config.insetInfo.insets
                setExtraSpace(
                    0f,
                    DeviceUtil.getCutoutHeight(context as? Activity, config.insetInfo.cutoutSupport).toFloat(),
                    0f,
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q)
                        insets?.displayCutout?.boundingRectBottom?.height()?.toFloat() ?: 0f
                    else 0f,
                )
            }
        }
        setOnImageEventListener(
            object : SubsamplingScaleImageView.DefaultOnImageEventListener() {
                override fun onReady() {
                    if (suppressNextAutoZoom) {
                        suppressNextAutoZoom = false
                        // Preserve zoomed/panned state; update zoom bounds relative to new resolution.
                        maxScale = minScale * MAX_ZOOM_SCALE
                        setDoubleTapZoomScale(minScale * 2)
                        return
                    }
                    // 5x zoom
                    setupZoom(config)
                    this@ReaderPageImageView.onNeedsLandscapeZoom()
                    this@ReaderPageImageView.onImageLoaded()
                }

                override fun onImageLoadError(e: Exception) {
                    this@ReaderPageImageView.onImageLoadError()
                }
            },
        )

        when (data) {
            is BitmapDrawable -> {
                setOwnedBitmap(data.bitmap)
                isVisible = true
            }
            is BufferedSource -> {
                val useCoilForEnhanced = config.enhanced && !ImageUtil.isMaxTextureSizeExceeded(data)
                // SSIV doesn't tile bitmaps, so if the image exceeded max texture size it won't load regardless.
                if ((!isWebtoon && !useCoilForEnhanced) || ImageUtil.isMaxTextureSizeExceeded(data)) {
                    setHardwareConfig(!ImageUtil.isHardwareThresholdExceeded(data))
                    setImage(ImageSource.inputStream(data.inputStream()))
                    enhanceStatusView?.isVisible = false
                    isVisible = true
                    return@apply
                }

                val viewportW = width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
                val viewportH = height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
                val readerPrefs = Injekt.get<ReaderPreferences>()
                val cacheKey = if (useCoilForEnhanced && config.chapterId >= 0L) {
                    UpscaledPageCache.buildKey(
                        context = context,
                        prefs = readerPrefs,
                        chapterId = config.chapterId,
                        pageIndex = config.pageIndex,
                        cropBorders = config.cropBorders,
                    )
                } else {
                    null
                }
                if (cacheKey != null) {
                    val cached = UpscaledPageCache.get(context, cacheKey)
                    if (cached != null && !cached.isRecycled) {
                        setCachedBitmap(cached)
                        updateEnhanceBadge(config)
                        isVisible = true
                        return@apply
                    }
                }

                val isProgressiveAi = !isWebtoon &&
                    useCoilForEnhanced &&
                    readerPrefs.imageEnhancementMode().get() == ReaderPreferences.ImageEnhancementMode.AI_GPU
                val expectedGeneration = loadGeneration

                if (isProgressiveAi) {
                    val appContext = context.applicationContext
                    val previewRequest = ImageRequest.Builder(context)
                        .data(data)
                        .allowHardware(false)
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .diskCachePolicy(CachePolicy.DISABLED)
                        .target(
                            onSuccess = { previewResult ->
                                imageRequestDisposable = null
                                val previewBitmap = (previewResult as BitmapImage).bitmap
                                if (loadGeneration != expectedGeneration || !isAttachedToWindow) {
                                    if (!previewBitmap.isRecycled && previewBitmap !== ownedBitmap) {
                                        previewBitmap.recycle()
                                    }
                                    return@target
                                }
                                setCachedBitmap(previewBitmap)
                                inFlightPreviewBitmap = previewBitmap
                                isVisible = true

                                progressiveUpscaleJob = progressiveScope.launch {
                                    var enhanced: Bitmap = previewBitmap
                                    var swapped = false
                                    var keepPreviewAsOwned = false
                                    try {
                                        val resultPair = withContext(Dispatchers.Default) {
                                            val out = PageImageEnhancer.enhance(
                                                context = appContext,
                                                input = previewBitmap,
                                                prefs = readerPrefs,
                                                pageIndex = config.pageIndex,
                                                displayWidth = viewportW,
                                                displayHeight = viewportH,
                                            )
                                            if (!isActive) {
                                                if (out !== previewBitmap && !out.isRecycled) out.recycle()
                                                return@withContext previewBitmap to false
                                            }
                                            val isEnhanced =
                                                EnhanceTimings.get(config.pageIndex)?.status ==
                                                    EnhanceTimings.Status.ENHANCED &&
                                                    out !== previewBitmap
                                            if (!isEnhanced) {
                                                return@withContext out to false
                                            }
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                                                !ImageUtil.isHardwareThresholdExceeded(out)
                                            ) {
                                                val hwBitmap = try {
                                                    out.copy(Bitmap.Config.HARDWARE, false)
                                                } catch (_: Throwable) {
                                                    null
                                                }
                                                if (hwBitmap != null) {
                                                    if (!out.isRecycled) out.recycle()
                                                    if (!isActive) {
                                                        if (!hwBitmap.isRecycled) hwBitmap.recycle()
                                                        return@withContext previewBitmap to false
                                                    }
                                                    return@withContext hwBitmap to true
                                                }
                                            }
                                            out to true
                                        }
                                        enhanced = resultPair.first
                                        val wasEnhanced = resultPair.second
                                        if (!isActive || loadGeneration != expectedGeneration || !isAttachedToWindow) {
                                            if (enhanced !== previewBitmap && !enhanced.isRecycled) {
                                                enhanced.recycle()
                                            }
                                            return@launch
                                        }
                                        if (!wasEnhanced) {
                                            if (enhanced !== previewBitmap && !enhanced.isRecycled) {
                                                enhanced.recycle()
                                            }
                                            keepPreviewAsOwned = true
                                            updateEnhanceBadge(config)
                                            return@launch
                                        }
                                        val source = if (cacheKey != null) {
                                            UpscaledPageCache.put(context, cacheKey, enhanced)
                                            ownedBitmap = null
                                            ImageSource.cachedBitmap(enhanced)
                                        } else {
                                            ownedBitmap = enhanced
                                            ImageSource.bitmap(enhanced)
                                        }
                                        val ssiv = pageView as? SubsamplingScaleImageView
                                        val oldW = ssiv?.sWidth ?: 0
                                        val oldCenter = ssiv?.center
                                        val oldScale = ssiv?.scale ?: 0f
                                        val oldMinScale = ssiv?.minScale ?: 0f
                                        val preserveState = ssiv != null &&
                                            ssiv.isReady &&
                                            oldW > 0 &&
                                            oldScale > oldMinScale * 1.02f
                                        if (ssiv != null && preserveState && oldCenter != null) {
                                            val ratio = enhanced.width.toFloat() / oldW.toFloat()
                                            if (ratio > 0f) {
                                                suppressNextAutoZoom = true
                                                ssiv.setImage(
                                                    source,
                                                    ImageViewState(
                                                        oldScale / ratio,
                                                        PointF(oldCenter.x * ratio, oldCenter.y * ratio),
                                                    ),
                                                )
                                            } else {
                                                suppressNextAutoZoom = true
                                                ssiv.setImage(source)
                                            }
                                        } else if (ssiv != null) {
                                            suppressNextAutoZoom = true
                                            ssiv.setImage(source)
                                        }
                                        swapped = true
                                        updateEnhanceBadge(config)
                                    } catch (e: CancellationException) {
                                        if (enhanced !== previewBitmap && !enhanced.isRecycled) {
                                            enhanced.recycle()
                                        }
                                        throw e
                                    } catch (e: Throwable) {
                                        if (enhanced !== previewBitmap && !enhanced.isRecycled) {
                                            enhanced.recycle()
                                        }
                                        keepPreviewAsOwned = true
                                        Logger.w(e) { "ReaderPageImageView progressive enhance failed" }
                                    } finally {
                                        if (inFlightPreviewBitmap === previewBitmap) {
                                            inFlightPreviewBitmap = null
                                        }
                                        val stillShowingPreview =
                                            !swapped && loadGeneration == expectedGeneration
                                        if ((keepPreviewAsOwned || stillShowingPreview) && !previewBitmap.isRecycled) {
                                            ownedBitmap = previewBitmap
                                        } else if (!previewBitmap.isRecycled && previewBitmap !== ownedBitmap) {
                                            previewBitmap.recycle()
                                        }
                                        if (loadGeneration == expectedGeneration) {
                                            progressiveUpscaleJob = null
                                        }
                                    }
                                }
                            },
                            onError = {
                                imageRequestDisposable = null
                                onImageLoadError()
                            },
                        )
                        .size(ViewSizeResolver(this@ReaderPageImageView))
                        .precision(Precision.INEXACT)
                        .cropBorders(config.cropBorders)
                        .customDecoder(true)
                        .enhanced(false)
                        .pageIndex(config.pageIndex)
                        .displayViewport(viewportW, viewportH)
                        .crossfade(false)
                        .build()
                    imageRequestDisposable = context.imageLoader.enqueue(previewRequest)
                    return@apply
                }

                val request = ImageRequest.Builder(context)
                    .data(data)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .diskCachePolicy(CachePolicy.DISABLED)
                    .target(
                        onSuccess = { result ->
                            imageRequestDisposable = null
                            val image = result as BitmapImage
                            val shouldCache = cacheKey != null &&
                                EnhanceTimings.get(config.pageIndex)?.status == EnhanceTimings.Status.ENHANCED
                            if (shouldCache) {
                                UpscaledPageCache.put(context, cacheKey, image.bitmap)
                                setCachedBitmap(image.bitmap)
                            } else {
                                setOwnedBitmap(image.bitmap)
                            }
                            updateEnhanceBadge(config)
                            isVisible = true
                        },
                        onError = {
                            imageRequestDisposable = null
                            onImageLoadError()
                        },
                    )
                    .size(ViewSizeResolver(this@ReaderPageImageView))
                    .precision(Precision.INEXACT)
                    .cropBorders(config.cropBorders)
                    .customDecoder(true)
                    .enhanced(useCoilForEnhanced)
                    .pageIndex(config.pageIndex)
                    .displayViewport(viewportW, viewportH)
                    .crossfade(false)
                    .build()
                imageRequestDisposable = context.imageLoader.enqueue(request)
            }
            else -> {
                throw IllegalArgumentException("Not implemented for class ${data::class.simpleName}")
            }
        }
    }

    private fun prepareAnimatedImageView() {
        if (pageView is AppCompatImageView) return
        removeView(pageView)

        pageView = if (isWebtoon) {
            AppCompatImageView(context)
        } else {
            PhotoView(context)
        }.apply {
            adjustViewBounds = true

            if (this is PhotoView) {
                setScaleLevels(1F, 2F, MAX_ZOOM_SCALE)
                // Force 2 scale levels on double tap
                setOnDoubleTapListener(
                    object : GestureDetector.SimpleOnGestureListener() {
                        override fun onDoubleTap(e: MotionEvent): Boolean {
                            if (scale > 1F) {
                                setScale(1F, e.x, e.y, true)
                            } else {
                                setScale(2F, e.x, e.y, true)
                            }
                            return true
                        }

                        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                            this@ReaderPageImageView.onViewClicked()
                            return super.onSingleTapConfirmed(e)
                        }
                    },
                )
                setOnScaleChangeListener { _, _, _ ->
                    this@ReaderPageImageView.onScaleChanged(scale)
                }
            }
        }
        addView(pageView, MATCH_PARENT, MATCH_PARENT)
    }

    private fun setAnimatedImage(
        data: Any,
        config: Config,
    ) = (pageView as? AppCompatImageView)?.apply {
        if (this is PhotoView) {
            setZoomTransitionDuration(config.zoomDuration.getSystemScaledDuration())
        }

        val request = ImageRequest.Builder(context)
            .data(data)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.DISABLED)
            .target(
                onSuccess = { result ->
                    imageRequestDisposable = null
                    val drawable = result.asDrawable(context.resources)
                    setImageDrawable(drawable)
                    (drawable as? Animatable)?.start()
                    isVisible = true
                    this@ReaderPageImageView.onImageLoaded()
                },
                onError = {
                    imageRequestDisposable = null
                    this@ReaderPageImageView.onImageLoadError()
                },
            )
            .crossfade(false)
            .build()
        imageRequestDisposable = context.imageLoader.enqueue(request)
    }

    private fun Int.getSystemScaledDuration(): Int {
        return (this * context.animatorDurationScale).toInt().coerceAtLeast(1)
    }

    /**
     * All of the config except [zoomDuration] will only be used for non-animated image.
     */
    data class Config(
        val zoomDuration: Int,
        val minimumScaleType: Int = SCALE_TYPE_CENTER_INSIDE,
        val cropBorders: Boolean = false,
        val zoomStartPosition: PagerConfig.ZoomType = PagerConfig.ZoomType.Center,
        val landscapeZoom: Boolean = false,
        val insetInfo: InsetInfo? = null,
        val hingeGapSize: Int = 0,
        val debugMode: Boolean = false,
        val pageIndex: Int = -1,
        val enhanced: Boolean = false,
        val chapterId: Long = -1L,
    )

    data class InsetInfo(
        val cutoutSupport: DeviceUtil.CutoutSupport,
        val cutoutBehavior: CutoutBehaviour,
        val topCutoutInset: Float,
        val bottomCutoutInset: Float,
        val scaleTypeIsFullFit: Boolean,
        val isFullscreen: Boolean,
        val isSplitScreen: Boolean,
        val insets: WindowInsets?,
    )
}

private const val MAX_ZOOM_SCALE = 5F
