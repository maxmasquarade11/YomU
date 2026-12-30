package eu.kanade.tachiyomi.util.upscale

import android.content.Context
import android.graphics.Bitmap
import yokai.domain.ui.settings.ReaderPreferences
import yokai.domain.ui.settings.ReaderPreferences.ImageEnhancementMode

internal class ByteBudgetLruCache<K : Any, V : Any>(
    private val maxBytes: Long,
    private val sizeOf: (V) -> Long,
    private val isValid: (V) -> Boolean = { true },
) {
    private val lock = Any()
    private val map = LinkedHashMap<K, Entry<V>>(16, 0.75f, true)
    private var bytesUsed: Long = 0L

    private class Entry<V>(val value: V, val bytes: Long)

    fun get(key: K): V? = synchronized(lock) {
        val entry = map[key] ?: return null
        if (!isValid(entry.value)) {
            map.remove(key)
            bytesUsed = (bytesUsed - entry.bytes).coerceAtLeast(0L)
            return null
        }
        entry.value
    }

    fun put(key: K, value: V) {
        if (maxBytes <= 0L || !isValid(value)) return
        val itemBytes = sizeOf(value).coerceAtLeast(1L)
        if (itemBytes > maxBytes) return
        synchronized(lock) {
            val previous = map.put(key, Entry(value, itemBytes))
            if (previous != null) {
                bytesUsed = (bytesUsed - previous.bytes).coerceAtLeast(0L)
            }
            bytesUsed += itemBytes
            trimLocked()
        }
    }

    fun removeIf(predicate: (K) -> Boolean) = synchronized(lock) {
        val iterator = map.entries.iterator()
        while (iterator.hasNext()) {
            val (key, entry) = iterator.next()
            if (predicate(key)) {
                iterator.remove()
                bytesUsed = (bytesUsed - entry.bytes).coerceAtLeast(0L)
            }
        }
    }

    fun clear() = synchronized(lock) {
        map.clear()
        bytesUsed = 0L
    }

    fun currentBytes(): Long = synchronized(lock) { bytesUsed }

    fun size(): Int = synchronized(lock) { map.size }

    private fun trimLocked() {
        val iterator = map.entries.iterator()
        while (bytesUsed > maxBytes && iterator.hasNext()) {
            val entry = iterator.next().value
            iterator.remove()
            bytesUsed = (bytesUsed - entry.bytes).coerceAtLeast(0L)
        }
    }
}

object UpscaledPageCache {

    private const val MIB = 1024L * 1024L
    internal const val BUDGET_12GB_BYTES = 96L * MIB
    internal const val BUDGET_8GB_BYTES = 64L * MIB

    data class Key(
        val chapterId: Long,
        val pageIndex: Int,
        val mode: ImageEnhancementMode,
        val modelId: String,
        val cpuScale: Float,
        val denoiseLevel: Int,
        val grayscaleMask: Boolean,
        val cropBorders: Boolean,
    )

    @Volatile
    private var cache: ByteBudgetLruCache<Key, Bitmap>? = null

    internal fun computeBudgetBytes(totalRamBytes: Long): Long = when {
        totalRamBytes >= UpscaleCapabilityChecker.MIN_RAM_12GB_CLASS_BYTES -> BUDGET_12GB_BYTES
        totalRamBytes >= UpscaleCapabilityChecker.MIN_RAM_8GB_CLASS_BYTES -> BUDGET_8GB_BYTES
        else -> 0L
    }

    private fun ensureCache(context: Context): ByteBudgetLruCache<Key, Bitmap> {
        cache?.let { return it }
        return synchronized(this) {
            cache?.let { return it }
            val totalRam = UpscaleCapabilityChecker.collectProfile(context.applicationContext).totalRamBytes
            val budget = computeBudgetBytes(totalRam)
            ByteBudgetLruCache<Key, Bitmap>(
                maxBytes = budget,
                sizeOf = { bmp -> bmp.allocationByteCount.toLong().coerceAtLeast(1L) },
                isValid = { bmp -> !bmp.isRecycled },
            ).also { cache = it }
        }
    }

    fun buildKey(
        context: Context,
        prefs: ReaderPreferences,
        chapterId: Long,
        pageIndex: Int,
        cropBorders: Boolean,
    ): Key? {
        if (chapterId < 0L || pageIndex < 0) return null
        val mode = prefs.imageEnhancementMode().get()
        if (mode == ImageEnhancementMode.OFF) return null
        val modelId = if (mode == ImageEnhancementMode.AI_GPU) {
            UpscaleModelCatalog.resolveAvailableModelId(
                prefs.imageEnhancementAiModel().get(),
            ) { UpscaleModelDownloader.isInstalled(context, it) }
        } else {
            ""
        }
        val cpuScale = if (mode == ImageEnhancementMode.CPU_LANCZOS3 ||
            mode == ImageEnhancementMode.CPU_CATMULL_ROM
        ) {
            prefs.imageEnhancementCpuScale().get().coerceIn(1.5f, 3.0f)
        } else {
            0f
        }
        return Key(
            chapterId = chapterId,
            pageIndex = pageIndex,
            mode = mode,
            modelId = modelId,
            cpuScale = cpuScale,
            denoiseLevel = prefs.imageEnhancementDenoiseLevel().get().coerceIn(0, 2),
            grayscaleMask = if (mode == ImageEnhancementMode.AI_GPU) {
                prefs.imageEnhancementGrayscaleMask().get()
            } else {
                false
            },
            cropBorders = cropBorders,
        )
    }

    fun get(context: Context, key: Key): Bitmap? {
        return ensureCache(context).get(key)
    }

    fun put(context: Context, key: Key, bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        ensureCache(context).put(key, bitmap)
    }

    fun clearExceptChapter(chapterId: Long) {
        cache?.removeIf { key -> key.chapterId != chapterId }
    }

    fun clear() {
        // Never recycle bitmaps here: active views or RenderThread may still draw them.
        cache?.clear()
    }
}
