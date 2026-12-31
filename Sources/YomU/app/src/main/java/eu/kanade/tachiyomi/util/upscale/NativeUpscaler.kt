package eu.kanade.tachiyomi.util.upscale

import android.content.Context
import android.graphics.Bitmap
import co.touchlab.kermit.Logger
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.locks.ReentrantLock
import yokai.domain.ui.settings.ReaderPreferences
import yokai.domain.ui.settings.ReaderPreferences.ImageEnhancementMode

object NativeUpscaler {

    private const val TAG = "NativeUpscaler"
    private const val BUNDLED_ASSETS_DIR = "upscale-models"
    private const val LEGACY_CACHE_DIR = "upscale-models/v1"
    private const val CACHE_VERSION_DIR = "upscale-models/v2"
    private const val PARAM_FILE_NAME = "model.param"
    private const val BIN_FILE_NAME = "model.bin"
    private const val TMP_SUFFIX = ".tmp"

    @Volatile
    private var legacyCacheCleaned = false

    sealed interface ProcessResult {
        data class Success(val bitmap: Bitmap, val inferenceMs: Long) : ProcessResult
        data object Aborted : ProcessResult
        data object Failed : ProcessResult
    }

    private data class LoadedConfig(
        val modelId: String,
        val paramPath: String,
        val modelPath: String,
        val scale: Int,
        val prepadding: Int,
        val grayscaleCheck: Boolean,
        val channelOrder: ChannelOrder,
    )

    private val libraryLock = Any()
    @Volatile
    private var libraryLoadAttempted = false
    @Volatile
    private var libraryLoaded = false

    private val inferenceLock = ReentrantLock(true)
    private val modelExtractLocks = ConcurrentHashMap<String, Any>()

    @Volatile
    private var loadedConfig: LoadedConfig? = null

    @Volatile
    private var currentTileSize: Int = 0

    internal fun normalizeTileSize(tileSize: Int): Int =
        if (tileSize <= 0) 0 else tileSize.coerceIn(64, 512)

    @Volatile
    var visiblePageIndex: Int = -1
        private set

    @Volatile
    var visibleWindowRadius: Int = 1
        private set

    internal fun isWithinVisibleWindow(
        pageIndex: Int,
        visibleIndex: Int = visiblePageIndex,
        radius: Int = visibleWindowRadius,
    ): Boolean {
        if (visibleIndex < 0 || pageIndex < 0) return true
        return kotlin.math.abs(pageIndex - visibleIndex) <= radius
    }

    // Single-threaded daemon executor so prewarmAsync and releaseAsync run strictly in FIFO order.
    private val lifecycleExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "yomu-upscale-lifecycle").apply { isDaemon = true }
    }

    private fun ensureLibraryLoaded(): Boolean {
        if (libraryLoadAttempted) return libraryLoaded
        return synchronized(libraryLock) {
            if (libraryLoadAttempted) return libraryLoaded
            libraryLoadAttempted = true
            libraryLoaded = try {
                System.loadLibrary("yomu-upscale-jni")
                true
            } catch (e: UnsatisfiedLinkError) {
                Logger.w(e) { "$TAG: libyomu-upscale-jni unavailable" }
                false
            }
            libraryLoaded
        }
    }

    fun probeVulkan(): Int {
        if (!ensureLibraryLoaded()) return 0
        return try {
            nativeProbeVulkan()
        } catch (e: UnsatisfiedLinkError) {
            Logger.w(e) { "$TAG: nativeProbeVulkan missing" }
            0
        } catch (e: Throwable) {
            Logger.e(e) { "$TAG: nativeProbeVulkan failed" }
            0
        }
    }

    fun setVisiblePage(pageIndex: Int, windowRadius: Int = 1) {
        val clampedRadius = windowRadius.coerceIn(0, 3)
        visiblePageIndex = pageIndex
        visibleWindowRadius = clampedRadius
        if (!libraryLoaded) return
        try {
            if (pageIndex < 0) {
                nativeRequestAbortOutside(-1, -1)
            } else {
                nativeRequestAbortOutside(pageIndex - clampedRadius, pageIndex + clampedRadius)
            }
        } catch (e: Throwable) {
            Logger.w(e) { "$TAG: nativeRequestAbortOutside failed" }
        }
    }

    fun process(
        context: Context,
        input: Bitmap,
        pageIndex: Int,
        spec: UpscaleModelSpec,
        tileSize: Int,
        grayscaleCheck: Boolean,
    ): ProcessResult {
        if (!UpscaleCapabilityChecker.isSoftwareEligible(context)) {
            return ProcessResult.Failed
        }
        if (!ensureLibraryLoaded()) {
            return ProcessResult.Failed
        }
        if (!isWithinVisibleWindow(pageIndex)) {
            return ProcessResult.Aborted
        }
        if (visiblePageIndex >= 0 && pageIndex == visiblePageIndex) {
            try {
                nativePreemptNonVisible(pageIndex)
            } catch (e: Throwable) {
                Logger.w(e) { "$TAG: nativePreemptNonVisible failed" }
            }
        }
        val clampedTile = normalizeTileSize(tileSize)
        val resolved = resolveModelFiles(context, spec) ?: return ProcessResult.Failed
        val (effectiveSpec, paramFile, binFile) = resolved

        inferenceLock.lock()
        try {
            if (!isWithinVisibleWindow(pageIndex)) {
                return ProcessResult.Aborted
            }
            if (!ensureInitializedLocked(effectiveSpec, paramFile, binFile, clampedTile, grayscaleCheck)) {
                return ProcessResult.Failed
            }
            nativeClearAbort()
            val out = nativeProcess(input, pageIndex, input.hasAlpha())
            if (out != null) {
                return ProcessResult.Success(out, nativeGetLastInferenceMs().coerceAtLeast(0L))
            }
            return if (nativeWasAborted(pageIndex)) {
                ProcessResult.Aborted
            } else {
                ProcessResult.Failed
            }
        } catch (e: OutOfMemoryError) {
            Logger.e(e) { "$TAG: OOM during GPU inference on page=$pageIndex" }
            return ProcessResult.Failed
        } catch (e: Throwable) {
            Logger.e(e) { "$TAG: GPU inference error on page=$pageIndex" }
            return ProcessResult.Failed
        } finally {
            inferenceLock.unlock()
        }
    }

    fun release() {
        if (!libraryLoaded) return
        try {
            nativeRequestAbortOutside(-1, -1)
        } catch (_: Throwable) {
            // Best-effort abort signal before locking for release.
        }
        inferenceLock.lock()
        try {
            nativeRelease()
            loadedConfig = null
        } catch (e: Throwable) {
            Logger.w(e) { "$TAG: nativeRelease failed" }
        } finally {
            inferenceLock.unlock()
        }
    }

    fun prewarmAsync(context: Context, prefs: ReaderPreferences) {
        if (prefs.imageEnhancementMode().get() != ImageEnhancementMode.AI_GPU) return
        val appContext = context.applicationContext
        if (!UpscaleCapabilityChecker.isSoftwareEligible(appContext)) return
        lifecycleExecutor.execute {
            try {
                // Run full check (including Vulkan probe) off the main thread.
                if (!PageImageEnhancer.isActive(appContext, prefs)) return@execute
                if (!ensureLibraryLoaded()) return@execute
                val activeId = UpscaleModelCatalog.resolveAvailableModelId(
                    prefs.imageEnhancementAiModel().get(),
                ) { UpscaleModelDownloader.isInstalled(appContext, it) }
                val spec = UpscaleModelCatalog.getOrDefault(activeId)
                val resolved = resolveModelFiles(appContext, spec) ?: return@execute
                val tileSize = normalizeTileSize(prefs.imageEnhancementTileSize().get())
                val grayscaleCheck = prefs.imageEnhancementGrayscaleMask().get()
                if (!inferenceLock.tryLock()) return@execute
                try {
                    val ok = ensureInitializedLocked(
                        spec = resolved.spec,
                        paramFile = resolved.paramFile,
                        binFile = resolved.binFile,
                        tileSize = tileSize,
                        grayscaleCheck = grayscaleCheck,
                    )
                    Logger.i { "$TAG: prewarmAsync completed model=${resolved.spec.id} ok=$ok" }
                } finally {
                    inferenceLock.unlock()
                }
            } catch (e: Throwable) {
                Logger.w(e) { "$TAG: prewarmAsync failed" }
            }
        }
    }

    fun releaseAsync() {
        if (!libraryLoaded) return
        try {
            nativeRequestAbortOutside(-1, -1)
        } catch (_: Throwable) {
            // Best-effort abort signal before queueing background release.
        }
        lifecycleExecutor.execute { release() }
    }

    private fun ensureInitializedLocked(
        spec: UpscaleModelSpec,
        paramFile: File,
        binFile: File,
        tileSize: Int,
        grayscaleCheck: Boolean,
    ): Boolean {
        val desired = LoadedConfig(
            modelId = spec.id,
            paramPath = paramFile.absolutePath,
            modelPath = binFile.absolutePath,
            scale = spec.scale,
            prepadding = spec.prepadding,
            grayscaleCheck = grayscaleCheck,
            channelOrder = spec.channelOrder,
        )
        if (loadedConfig == desired) {
            if (currentTileSize != tileSize) {
                nativeUpdateTileSize(tileSize)
                currentTileSize = tileSize
            }
            return true
        }
        val ok = nativeInit(
            paramPath = desired.paramPath,
            modelPath = desired.modelPath,
            scale = desired.scale,
            prepadding = desired.prepadding,
            tileSize = tileSize,
            grayscaleCheck = desired.grayscaleCheck,
            isRgb = desired.channelOrder == ChannelOrder.RGB,
        )
        if (ok) {
            loadedConfig = desired
            currentTileSize = tileSize
        } else {
            loadedConfig = null
        }
        return ok
    }

    private data class ResolvedModel(
        val spec: UpscaleModelSpec,
        val paramFile: File,
        val binFile: File,
    )

    private fun resolveModelFiles(context: Context, spec: UpscaleModelSpec): ResolvedModel? {
        if (spec.bundled) {
            val files = extractBundledModel(context, spec.id) ?: return null
            return ResolvedModel(spec, files.first, files.second)
        }
        val downloaded = UpscaleModelDownloader.resolveDownloadedFiles(context, spec)
        if (downloaded != null) {
            return ResolvedModel(spec, downloaded.first, downloaded.second)
        }
        // Fallback to default bundled model when a downloaded model has been removed.
        val fallback = UpscaleModelCatalog.getOrDefault(UpscaleModelCatalog.DEFAULT_MODEL_ID)
        Logger.w { "$TAG: downloaded model '${spec.id}' missing, falling back to '${fallback.id}'" }
        val fallbackFiles = extractBundledModel(context, fallback.id) ?: return null
        return ResolvedModel(fallback, fallbackFiles.first, fallbackFiles.second)
    }

    fun cleanupLegacyCacheOnce(context: Context) {
        if (legacyCacheCleaned) return
        legacyCacheCleaned = true
        try {
            val cacheRoot = context.cacheDir.canonicalFile
            val legacyDir = File(cacheRoot, LEGACY_CACHE_DIR).canonicalFile
            if (legacyDir.toPath().startsWith(cacheRoot.toPath()) &&
                legacyDir != cacheRoot &&
                legacyDir.exists()
            ) {
                val deleted = legacyDir.deleteRecursively()
                Logger.i { "$TAG: cleaned legacy model cache $legacyDir (deleted=$deleted)" }
            }
        } catch (e: Throwable) {
            Logger.w(e) { "$TAG: failed to clean legacy model cache" }
        }
    }

    private fun extractBundledModel(context: Context, modelId: String): Pair<File, File>? {
        cleanupLegacyCacheOnce(context)
        val lock = modelExtractLocks.computeIfAbsent(modelId) { Any() }
        synchronized(lock) {
            val dir = File(context.cacheDir, "$CACHE_VERSION_DIR/$modelId")
            val paramFile = File(dir, PARAM_FILE_NAME)
            val binFile = File(dir, BIN_FILE_NAME)
            if (paramFile.isFile && paramFile.length() > 0L && binFile.isFile && binFile.length() > 0L) {
                return paramFile to binFile
            }
            if (!dir.exists() && !dir.mkdirs()) {
                Logger.e { "$TAG: failed to create model cache dir $dir" }
                return null
            }
            val assetDir = "$BUNDLED_ASSETS_DIR/$modelId"
            return try {
                extractAssetAtomically(context, "$assetDir/$PARAM_FILE_NAME", paramFile)
                extractAssetAtomically(context, "$assetDir/$BIN_FILE_NAME", binFile)
                paramFile to binFile
            } catch (e: Throwable) {
                Logger.e(e) { "$TAG: failed to extract bundled model '$modelId'" }
                null
            }
        }
    }

    private fun extractAssetAtomically(context: Context, assetPath: String, target: File) {
        val tmp = File(target.parentFile, "${target.name}$TMP_SUFFIX")
        var ok = false
        try {
            context.assets.open(assetPath).use { input ->
                FileOutputStream(tmp).use { output ->
                    input.copyTo(output)
                    output.fd.sync()
                }
            }
            if (tmp.length() <= 0L) {
                error("Extracted asset is empty: $assetPath")
            }
            if (!tmp.renameTo(target)) {
                if (target.exists() && !target.delete()) {
                    error("Failed to replace existing model file: $target")
                }
                if (!tmp.renameTo(target)) {
                    error("Failed to move temp model file into place: $target")
                }
            }
            ok = true
        } finally {
            if (!ok) {
                tmp.delete()
            }
        }
    }

    private external fun nativeProbeVulkan(): Int

    private external fun nativeInit(
        paramPath: String,
        modelPath: String,
        scale: Int,
        prepadding: Int,
        tileSize: Int,
        grayscaleCheck: Boolean,
        isRgb: Boolean,
    ): Boolean

    private external fun nativeUpdateTileSize(tileSize: Int)

    private external fun nativeProcess(input: Bitmap, pageId: Int, bitmapHasAlpha: Boolean): Bitmap?

    private external fun nativeRequestAbortOutside(minPageId: Int, maxPageId: Int)

    private external fun nativePreemptNonVisible(priorityPageId: Int)

    private external fun nativeClearAbort()

    private external fun nativeWasAborted(pageId: Int): Boolean

    private external fun nativeGetLastInferenceMs(): Long

    private external fun nativeRelease()
}
