package eu.kanade.tachiyomi.ui.migration.manga.process

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

@Parcelize
data class MigrationProcedureConfig(
    var mangaIds: List<Long>,
    val extraSearchParams: String?,
    val targetSourceIds: List<Long>? = null,
    val perMangaTargetSourceIds: Map<Long, Long>? = null,
) : Parcelable
