package eu.kanade.tachiyomi.util.manga

import android.graphics.BitmapFactory
import androidx.annotation.ColorInt
import androidx.collection.LruCache
import androidx.palette.graphics.Palette
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.coil.getBestColor
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.domain.manga.models.Manga
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import uy.kohesive.injekt.injectLazy

/** Object that holds info about a covers size ratio + dominant colors */
object MangaCoverMetadata {
    private val coverRatioMap = ConcurrentHashMap<Long, Float>()
    private val coverColorMap = ConcurrentHashMap<Long, Pair<Int, Int>>()
    private val vibrantCoverColorMap = LruCache<Long, Int>(256)
    @Volatile
    private var dirty = false
    private val preferences by injectLazy<PreferencesHelper>()
    private val coverCache by injectLazy<CoverCache>()

    /**
     * Whether [hydrate] already read the persisted ratios/colors out of preferences.
     *
     * Hydrating used to happen synchronously in `App.onCreate()`: every entry of two string sets
     * (one per library manga) was split and parsed on the main thread before the first frame.
     * [loadAsync] now does it on an IO thread, and every public entry point calls [ensureLoaded]
     * first, so a caller never observes a half-filled map - it just pays the cost itself if it
     * wins the race (which is exactly what used to happen unconditionally).
     */
    @Volatile
    private var loaded = false

    private val loadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Warms the maps up off the main thread. Safe to call more than once. */
    fun loadAsync() {
        loadScope.launch { ensureLoaded() }
    }

    /** Hydrates the maps if that has not happened yet. */
    fun load() {
        ensureLoaded()
    }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            hydrate()
            loaded = true
        }
    }

    private fun hydrate() {
        val ratios = preferences.coverRatios().get()
        // putAll, not reassignment: a ratio added concurrently (setRatioAndColors runs while the
        // user browses covers) must not be dropped by the hydration that finishes after it.
        coverRatioMap.putAll(
            ratios.mapNotNull {
                val splits = it.split("|")
                val id = splits.firstOrNull()?.toLongOrNull()
                val ratio = splits.lastOrNull()?.toFloatOrNull()
                if (id != null && ratio != null) {
                    id to ratio
                } else {
                    null
                }
            }.toMap(),
        )
        val colors = preferences.coverColors().get()
        coverColorMap.putAll(
            colors.mapNotNull {
                val splits = it.split("|")
                val id = splits.firstOrNull()?.toLongOrNull()
                val color = splits.getOrNull(1)?.toIntOrNull()
                val textColor = splits.getOrNull(2)?.toIntOrNull()
                if (id != null && color != null) {
                    id to (color to (textColor ?: 0))
                } else {
                    null
                }
            }.toMap(),
        )
    }

    fun setRatioAndColors(mangaId: Long?, mangaThumbnailUrl: String?, isInLibrary: Boolean, ogFile: UniFile? = null, force: Boolean = false) {
        if (!isInLibrary) {
            remove(mangaId)
        }
        if (getVibrantColor(mangaId) != null && !isInLibrary) return
        val hasColors = getColors(mangaId) != null
        val hasRatio = getRatio(mangaId) != null
        if (!force && isInLibrary && hasColors && hasRatio) return
        val file = ogFile
            ?: UniFile.fromFile(coverCache.getCustomCoverFile(mangaId))?.takeIf { it.exists() }
            ?: UniFile.fromFile(coverCache.getCoverFile(mangaThumbnailUrl, !isInLibrary))
        // if the file exists and the there was still an error then the file is corrupted
        if (file?.exists() == true) {
            val options = BitmapFactory.Options()
            if (!force && isInLibrary && hasColors) {
                options.inJustDecodeBounds = true
            } else {
                options.inSampleSize = 4
            }
            val bitmap = if (file.filePath != null) {
                BitmapFactory.decodeFile(file.filePath, options)
            } else {
                file.openInputStream().use { BitmapFactory.decodeStream(it, null, options) }
            }
            if (bitmap != null) {
                try {
                    val palette = Palette.from(bitmap).generate()
                    if (isInLibrary) {
                        palette.dominantSwatch?.let { swatch ->
                            addCoverColor(mangaId, swatch.rgb, swatch.titleTextColor)
                        }
                    }
                    palette.getBestColor()?.let { color ->
                        setVibrantColor(mangaId, color)
                    }
                } finally {
                    bitmap.recycle()
                }
            }
            if (isInLibrary && options.outWidth > 0 && options.outHeight > 0) {
                addCoverRatio(mangaId, options.outWidth / options.outHeight.toFloat())
            }
        }
    }

    fun remove(manga: Manga) {
        remove(manga.id)
    }

    fun remove(mangaId: Long?) {
        ensureLoaded()
        mangaId ?: return
        val removedRatio = coverRatioMap.remove(mangaId) != null
        val removedColor = coverColorMap.remove(mangaId) != null
        if (removedRatio || removedColor) {
            dirty = true
        }
    }

    fun addCoverRatio(manga: Manga, ratio: Float) {
        addCoverRatio(manga.id, ratio)
    }

    fun addCoverRatio(mangaId: Long?, ratio: Float) {
        mangaId ?: return
        ensureLoaded()
        if (coverRatioMap.put(mangaId, ratio) != ratio) {
            dirty = true
        }
    }

    fun addCoverColor(manga: Manga, @ColorInt color: Int, @ColorInt textColor: Int) {
        addCoverColor(manga.id, color, textColor)
    }

    fun addCoverColor(mangaId: Long?, @ColorInt color: Int, @ColorInt textColor: Int) {
        mangaId ?: return
        ensureLoaded()
        val value = color to textColor
        if (coverColorMap.put(mangaId, value) != value) {
            dirty = true
        }
    }

    fun getColors(manga: Manga): Pair<Int, Int>? = getColors(manga.id)

    fun getColors(mangaId: Long?): Pair<Int, Int>? {
        ensureLoaded()
        return coverColorMap[mangaId]
    }

    fun getRatio(manga: Manga): Float? = getRatio(manga.id)

    fun getRatio(mangaId: Long?): Float? {
        ensureLoaded()
        return coverRatioMap[mangaId]
    }

    fun setVibrantColor(mangaId: Long?, @ColorInt color: Int?) {
        mangaId ?: return

        if (color == null) {
            vibrantCoverColorMap.remove(mangaId)
            return
        }

        vibrantCoverColorMap.put(mangaId, color)
    }

    fun getVibrantColor(mangaId: Long?): Int? {
        mangaId ?: return null
        return vibrantCoverColorMap.get(mangaId)
    }

    fun savePrefs() {
        ensureLoaded()
        if (!dirty) return
        dirty = false
        val mapCopy = coverRatioMap.toMap()
        preferences.coverRatios().set(mapCopy.map { "${it.key}|${it.value}" }.toSet())
        val mapColorCopy = coverColorMap.toMap()
        preferences.coverColors().set(mapColorCopy.map { "${it.key}|${it.value.first}|${it.value.second}" }.toSet())
    }

    internal fun resetForTest() {
        coverRatioMap.clear()
        coverColorMap.clear()
        vibrantCoverColorMap.evictAll()
        loaded = true
        dirty = false
    }
}
