package eu.kanade.tachiyomi.util.upscale

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.util.upscale.UpscaleCapabilityChecker.UpscaleEligibility
import kotlinx.coroutines.CancellationException
import yokai.domain.ui.settings.ReaderPreferences
import yokai.domain.ui.settings.ReaderPreferences.ImageEnhancementMode
import kotlin.math.roundToInt
import kotlin.system.measureTimeMillis

object PageImageEnhancer {

    private const val TAG = "PageImageEnhancer"

    const val MAX_ENHANCE_OUTPUT_PIXELS = 36_000_000L
    const val MAX_ENHANCE_SOURCE_DIMENSION = 2048
    const val AREA_DOWNSCALE_TRIGGER = 0.85f

    private const val KERNEL_LANCZOS3 = 0
    private const val KERNEL_CATMULL_ROM = 1
    private const val AREA_DOWNSCALE_STRENGTH = 1.0f

    private val libraryLock = Any()
    @Volatile
    private var libraryLoadAttempted = false
    @Volatile
    private var libraryLoaded = false

    private fun ensureLibraryLoaded(): Boolean {
        if (libraryLoadAttempted) return libraryLoaded
        return synchronized(libraryLock) {
            if (libraryLoadAttempted) return libraryLoaded
            libraryLoadAttempted = true
            libraryLoaded = try {
                System.loadLibrary("yomu-enhance")
                true
            } catch (e: UnsatisfiedLinkError) {
                Logger.w(e) { "$TAG: libyomu-enhance unavailable" }
                false
            }
            libraryLoaded
        }
    }

    /**
     * Returns true ONLY when the user enabled an enhancement mode AND the device passes
     * the strict capability gate (and GPU AI is available when AI_GPU is selected).
     * Never triggers native library loading on ineligible devices or when mode is OFF.
     */
    fun isActive(context: Context, prefs: ReaderPreferences): Boolean {
        val mode = prefs.imageEnhancementMode().get()
        if (mode == ImageEnhancementMode.OFF) return false
        if (!UpscaleCapabilityChecker.isSoftwareEligible(context)) return false
        val eligibility = UpscaleCapabilityChecker.check(context) as? UpscaleEligibility.Eligible ?: return false
        if (mode == ImageEnhancementMode.AI_GPU && !eligibility.gpuAiAvailable) return false
        return true
    }

    fun enhance(
        context: Context,
        input: Bitmap,
        prefs: ReaderPreferences,
        pageIndex: Int,
        displayWidth: Int,
        displayHeight: Int,
    ): Bitmap {
        val mode = prefs.imageEnhancementMode().get()
        if (mode == ImageEnhancementMode.OFF) return input
        if (!isActive(context, prefs)) return input
        if (input.isRecycled) {
            EnhanceTimings.markSkipped(pageIndex, "recycled")
            return input
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && input.config == Bitmap.Config.HARDWARE) {
            EnhanceTimings.markSkipped(pageIndex, "hw")
            return input
        }
        val isVisiblePage = pageIndex >= 0 && pageIndex == NativeUpscaler.visiblePageIndex
        if (!EnhanceBurst.allows(isVisiblePage)) {
            EnhanceTimings.markInterrupted(pageIndex)
            return input
        }
        if (isSystemLowMemory(context)) {
            EnhanceTimings.markInterrupted(pageIndex)
            return input
        }

        val scale = when (mode) {
            ImageEnhancementMode.OFF -> return input
            ImageEnhancementMode.CPU_LANCZOS3, ImageEnhancementMode.CPU_CATMULL_ROM ->
                prefs.imageEnhancementCpuScale().get().coerceIn(1.5f, 3.0f)
            ImageEnhancementMode.AI_GPU ->
                UpscaleModelCatalog.getOrDefault(prefs.imageEnhancementAiModel().get()).scale.toFloat()
        }

        val projectedW = (input.width * scale).roundToInt().toLong()
        val projectedH = (input.height * scale).roundToInt().toLong()
        if (projectedW <= 0L || projectedH <= 0L || projectedW * projectedH > MAX_ENHANCE_OUTPUT_PIXELS) {
            EnhanceTimings.markSkipped(pageIndex, "limit")
            return input
        }

        var working: Bitmap = input
        var ownsWorking = false
        try {
            if (working.config != Bitmap.Config.ARGB_8888) {
                val converted = working.copy(Bitmap.Config.ARGB_8888, false) ?: return input
                working = converted
                ownsWorking = true
            }

            val denoiseLevel = prefs.imageEnhancementDenoiseLevel().get().coerceIn(0, 2)
            var totalMs = 0L

            if (denoiseLevel > 0 && ensureLibraryLoaded()) {
                val (radius, eps) = if (denoiseLevel == 1) 4 to 8.0f else 8 to 24.0f
                var denoised: Bitmap = working
                totalMs += measureTimeMillis {
                    denoised = nativeGuidedDenoise(working, radius, eps)
                }
                if (denoised !== working) {
                    if (ownsWorking && !working.isRecycled) working.recycle()
                    working = denoised
                    ownsWorking = true
                }
            }

            when (mode) {
                ImageEnhancementMode.OFF -> return input
                ImageEnhancementMode.CPU_LANCZOS3, ImageEnhancementMode.CPU_CATMULL_ROM -> {
                    if (!ensureLibraryLoaded()) return input
                    val kernel = if (mode == ImageEnhancementMode.CPU_LANCZOS3) {
                        KERNEL_LANCZOS3
                    } else {
                        KERNEL_CATMULL_ROM
                    }
                    var upscaled: Bitmap = working
                    totalMs += measureTimeMillis {
                        upscaled = nativeResample(working, scale, kernel)
                    }
                    if (upscaled === working) {
                        if (ownsWorking && !working.isRecycled) working.recycle()
                        EnhanceTimings.markSkipped(pageIndex, "cpu")
                        return input
                    }
                    if (ownsWorking && !working.isRecycled) working.recycle()
                    working = upscaled
                    ownsWorking = true
                    val label = if (mode == ImageEnhancementMode.CPU_LANCZOS3) "Lanczos3" else "Catmull-Rom"
                    EnhanceTimings.recordEnhanced(pageIndex, label, totalMs, working.width, working.height)
                    return working
                }
                ImageEnhancementMode.AI_GPU -> {
                    val spec = UpscaleModelCatalog.getOrDefault(prefs.imageEnhancementAiModel().get())
                    val tileSize = prefs.imageEnhancementTileSize().get()
                    val grayscaleMask = prefs.imageEnhancementGrayscaleMask().get()
                    when (val result = NativeUpscaler.process(context, working, pageIndex, spec, tileSize, grayscaleMask)) {
                        is NativeUpscaler.ProcessResult.Aborted -> {
                            if (ownsWorking && !working.isRecycled) working.recycle()
                            EnhanceTimings.markInterrupted(pageIndex)
                            return input
                        }
                        is NativeUpscaler.ProcessResult.Failed -> {
                            if (ownsWorking && !working.isRecycled) working.recycle()
                            EnhanceTimings.markSkipped(pageIndex, "gpu")
                            return input
                        }
                        is NativeUpscaler.ProcessResult.Success -> {
                            if (ownsWorking && !working.isRecycled) working.recycle()
                            working = result.bitmap
                            ownsWorking = true
                            totalMs += result.inferenceMs

                            // Apply anti-moire Gaussian downscale if AI 2x output exceeds viewport significantly.
                            if (displayWidth > 0 && displayHeight > 0 && ensureLibraryLoaded()) {
                                val maxAllowedW = (displayWidth / AREA_DOWNSCALE_TRIGGER).roundToInt()
                                val maxAllowedH = (displayHeight / AREA_DOWNSCALE_TRIGGER).roundToInt()
                                if (working.width > maxAllowedW && working.height > maxAllowedH) {
                                    val ratio = maxOf(
                                        displayWidth.toFloat() / working.width.toFloat(),
                                        displayHeight.toFloat() / working.height.toFloat(),
                                    ).coerceAtMost(1.0f)
                                    val targetW = (working.width * ratio).roundToInt().coerceAtLeast(1)
                                    val targetH = (working.height * ratio).roundToInt().coerceAtLeast(1)
                                    if (targetW < working.width || targetH < working.height) {
                                        var downscaled: Bitmap = working
                                        totalMs += measureTimeMillis {
                                            downscaled = nativeAreaDownscaleTo(
                                                working,
                                                targetW,
                                                targetH,
                                                AREA_DOWNSCALE_STRENGTH,
                                            )
                                        }
                                        if (downscaled !== working) {
                                            if (!working.isRecycled) working.recycle()
                                            working = downscaled
                                        }
                                    }
                                }
                            }
                            EnhanceTimings.recordEnhanced(pageIndex, "GPU", totalMs, working.width, working.height)
                            return working
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            if (ownsWorking && working !== input && !working.isRecycled) working.recycle()
            throw e
        } catch (e: Throwable) {
            Logger.e(e) { "$TAG: enhancement failed on page=$pageIndex" }
            if (ownsWorking && working !== input && !working.isRecycled) working.recycle()
            EnhanceTimings.markSkipped(pageIndex, "err")
            return input
        }
    }

    private fun isSystemLowMemory(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return info.lowMemory
    }

    private external fun nativeResample(bitmap: Bitmap, scale: Float, kernel: Int): Bitmap

    private external fun nativeAreaDownscaleTo(
        bitmap: Bitmap,
        dstWidth: Int,
        dstHeight: Int,
        strength: Float,
    ): Bitmap

    private external fun nativeGuidedDenoise(bitmap: Bitmap, radius: Int, eps: Float): Bitmap
}
