package eu.kanade.tachiyomi.data.backup

import android.content.Context
import android.net.Uri
import eu.kanade.tachiyomi.data.backup.models.BackupExtensionRepo
import eu.kanade.tachiyomi.data.track.TrackManager
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.util.BackupUtil
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.util.lang.getString

class BackupFileValidator(
    private val sourceManager: SourceManager = Injekt.get(),
    private val trackManager: TrackManager = Injekt.get(),
) {

    /**
     * Checks for critical backup file data.
     *
     * @throws Exception if manga cannot be found.
     * @return List of missing sources or missing trackers.
     */
    fun validate(context: Context, uri: Uri): Results {
        val backup = try {
            BackupUtil.decodeBackup(context, uri)
        } catch (e: Exception) {
            // Keep the cause's own message: the "Invalid backup file" dialog shows only e.message,
            // which for IllegalStateException(e) is the cause's class name glued to its message.
            throw IllegalStateException(e.message ?: e.javaClass.simpleName, e)
        }

        val sources = backup.backupSources.associate { it.sourceId to it.name }
        val missingSources = sources
            .filter { sourceManager.get(it.key) == null }
            .map { sourceManager.getOrStub(it.key).name }
            .sorted()

        val trackers = backup.backupManga
            .flatMap { it.tracking }
            .map { it.syncId.toLong() }
            .distinct()
        val missingTrackers = trackers
            .mapNotNull { trackManager.getService(it) }
            .filter { !it.isLogged }
            .map { context.getString(it.nameRes()) }
            .sorted()

        return Results(missingSources, missingTrackers, backup.backupExtensionRepo)
    }

    data class Results(
        val missingSources: List<String>,
        val missingTrackers: List<String>,
        val extensionRepos: List<BackupExtensionRepo> = emptyList(),
    )
}

internal fun formatBackupExtensionReposPreview(
    repos: List<BackupExtensionRepo>,
    missingFingerprintLabel: String,
): String {
    return repos.joinToString("\n") { repo ->
        val title = repo.name.trim().takeIf { it.isNotEmpty() }
        val url = repo.baseUrl.trim()
        val header = if (title != null) "- $title ($url)" else "- $url"
        val fingerprint = repo.signingKeyFingerprint.trim().ifEmpty { missingFingerprintLabel }
        "$header\n  SHA-256: $fingerprint"
    }
}
