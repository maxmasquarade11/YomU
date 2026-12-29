package eu.kanade.tachiyomi.util.upscale

import android.content.Context
import android.graphics.Bitmap
import co.touchlab.kermit.Logger
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.locks.ReentrantLock

object NativeUpscaler {

    private const val TAG = "NativeUpscaler"
    private const val BUNDLED_ASSETS_DIR = "upscale-models"
    private const val CACHE_VERSION_DIR = "upscale-models/v1"
    private const val PARAM_FILE_NAME = "model.param"
    private const val BIN_FILE_NAME = "model.bin"
    private const val TMP_SUFFIX = ".tmp"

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
    private var currentTileSize: Int = 192

    @Volatile
    var visiblePageIndex: Int = -1
        private set

    private val releaseExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "yomu-upscale-release").apply { isDaemon = true }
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

    fun setVisiblePage(pageIndex: Int) {
        visiblePageIndex = pageIndex
        if (!libraryLoaded) return
        try {
            nativeRequestAbort(pageIndex)
        } catch (e: Throwable) {
            Logger.w(e) { "$TAG: nativeRequestAbort failed" }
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
        val clampedTile = tileSize.coerceIn(64, 512)
        val resolved = resolveModelFiles(context, spec) ?: return ProcessResult.Failed
        val (effectiveSpec, paramFile, binFile) = resolved

        inferenceLock.lock()
        try {
            if (visiblePageIndex >= 0 && pageIndex >= 0 && pageIndex != visiblePageIndex) {
                return ProcessResult.Aborted
            }
            if (!ensureInitializedLocked(effectiveSpec, paramFile, binFile, clampedTile, grayscaleCheck)) {
                return ProcessResult.Failed
            }
            nativeClearAbort()
            val out = nativeProcess(input, pageIndex)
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
            nativeRequestAbort(-1)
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

    fun releaseAsync() {
        if (!libraryLoaded) return
        try {
            nativeRequestAbort(-1)
        } catch (_: Throwable) {
            // Best-effort abort signal before queueing background release.
        }
        releaseExecutor.execute { release() }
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

    private fun extractBundledModel(context: Context, modelId: String): Pair<File, File>? {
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
    ): Boolean

    private external fun nativeUpdateTileSize(tileSize: Int)

    private external fun nativeProcess(input: Bitmap, pageId: Int): Bitmap?

    private external fun nativeRequestAbort(keepPageId: Int)

    private external fun nativeClearAbort()

    private external fun nativeWasAborted(pageId: Int): Boolean

    private external fun nativeGetLastInferenceMs(): Long

    private external fun nativeRelease()
}
