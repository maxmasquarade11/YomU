package eu.kanade.tachiyomi.data.backup.create

import android.content.Context
import android.net.Uri
import co.touchlab.kermit.Logger
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.data.backup.BackupFileValidator
import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupExtensionRepo
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.models.BackupPreference
import eu.kanade.tachiyomi.data.backup.models.BackupSource
import eu.kanade.tachiyomi.data.backup.models.BackupSourcePreferences
import eu.kanade.tachiyomi.data.backup.create.creators.CategoriesBackupCreator
import eu.kanade.tachiyomi.data.backup.create.creators.MangaBackupCreator
import eu.kanade.tachiyomi.data.backup.create.creators.PreferenceBackupCreator
import eu.kanade.tachiyomi.data.backup.create.creators.SourcesBackupCreator
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.domain.manga.models.Manga
import java.io.FileOutputStream
import java.io.IOException
import java.time.Instant
import kotlinx.serialization.protobuf.ProtoBuf
import okio.buffer
import okio.gzip
import okio.sink
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.backup.BackupPreferences
import yokai.domain.extension.repo.interactor.GetExtensionRepo
import yokai.domain.manga.interactor.GetManga
import yokai.i18n.*
import yokai.util.lang.getString

class BackupCreator(
    val context: Context,
    private val categoriesBackupCreator: CategoriesBackupCreator = CategoriesBackupCreator(),
    private val mangaBackupCreator: MangaBackupCreator = MangaBackupCreator(),
    private val preferenceBackupCreator: PreferenceBackupCreator = PreferenceBackupCreator(),
    private val sourcesBackupCreator: SourcesBackupCreator = SourcesBackupCreator(),
    private val getManga: GetManga = Injekt.get(),
) {

    val parser = ProtoBuf
    private val backupPreferences: BackupPreferences = Injekt.get()
    private val getExtensionRepo: GetExtensionRepo = Injekt.get()

    /**
     * Create backup Json file from database
     *
     * @param uri path of Uri
     * @param isAutoBackup backup called from scheduled backup job
     */
    suspend fun createBackup(uri: Uri, options: BackupOptions, isAutoBackup: Boolean): String {
        var file: UniFile? = null
        try {
            val autoBackupDir = if (isAutoBackup) UniFile.fromUri(context, uri) else null
            file = if (isAutoBackup) {
                // Create new file to place backup. Older backups are rotated out only after this
                // one has been written and validated (see rotateAutoBackups).
                autoBackupDir?.createFile(Backup.getBackupFilename())
            } else {
                UniFile.fromUri(context, uri)
            } ?: throw IllegalStateException("Unable to retrieve backup destination")

            if (!file.isFile) {
                throw IllegalStateException("Invalid backup destination")
            }

            val readNotFavorites = if (options.readManga) getManga.awaitReadNotFavorites() else emptyList()
            val backupManga = backupMangas(getManga.awaitFavorites() + readNotFavorites, options)
            val backup = Backup(
                backupManga = backupManga,
                backupCategories = backupCategories(options),
                backupSources = backupSources(backupManga),
                backupPreferences = backupAppPreferences(options),
                backupSourcePreferences = backupSourcePreferences(options),
                backupExtensionRepo = backupExtensionRepos(),
            )

            val byteArray = parser.encodeToByteArray(Backup.serializer(), backup)
            if (byteArray.isEmpty()) {
                throw IllegalStateException(context.getString(MR.strings.empty_backup_error))
            }

            file.openOutputStream().also {
                // Force overwrite old file. Cloud document providers (Drive etc.) hand out a pipe
                // behind the FileOutputStream: it can't be truncated (EINVAL) and has no stale
                // bytes to begin with, so that failure must not abort the backup.
                try {
                    (it as? FileOutputStream)?.channel?.truncate(0)
                } catch (e: IOException) {
                    Logger.w(e) { "Backup destination can't be truncated, writing as is" }
                }
            }.sink().gzip().buffer().use { it.write(byteArray) }
            val fileUri = file.uri

            // Make sure it's a valid backup file
            BackupFileValidator().validate(context, fileUri)

            if (isAutoBackup) {
                if (autoBackupDir != null) rotateAutoBackups(autoBackupDir, newest = file)
                backupPreferences.lastAutoBackupTimestamp().set(Instant.now().toEpochMilli())
            }

            return fileUri.toString()
        } catch (e: Exception) {
            Logger.e(e) { "Backup failed: ${e.message}" }
            file?.delete()
            throw e
        }
    }

    /**
     * Keeps the newest [BackupPreferences.numberOfBackups] automatic backups, [newest] included.
     * Deleting used to happen before the new backup was even created, so a run that then failed
     * left fewer backups than configured - none at all with the limit set to 1. Ordered by
     * modification time rather than name: names from different app ids don't sort by date.
     */
    private fun rotateAutoBackups(dir: UniFile, newest: UniFile) {
        try {
            val numberOfBackups = backupPreferences.numberOfBackups().get()
            dir.listFiles { _, filename -> Backup.filenameRegex.matches(filename) }
                .orEmpty()
                .filter { it.name != newest.name }
                .sortedWith(compareByDescending<UniFile> { it.lastModified() }.thenByDescending { it.name })
                .drop((numberOfBackups - 1).coerceAtLeast(0))
                .forEach { it.delete() }
        } catch (e: Exception) {
            // The new backup is fine; failing to clean up must not turn it into a failed run.
            Logger.e(e) { "Unable to delete old automatic backups" }
        }
    }

    private suspend fun backupCategories(options: BackupOptions): List<BackupCategory> {
        if (!options.categories) return emptyList()

        return categoriesBackupCreator()
    }

    private suspend fun backupMangas(mangas: List<Manga>, options: BackupOptions): List<BackupManga> {
        if (!options.libraryEntries) return emptyList()

        return mangaBackupCreator(mangas, options)
    }

    private fun backupSources(mangas: List<BackupManga>): List<BackupSource> {
        return sourcesBackupCreator(mangas)
    }

    private fun backupAppPreferences(options: BackupOptions): List<BackupPreference> {
        if (!options.appPrefs) return emptyList()

        return preferenceBackupCreator.createApp(includePrivatePreferences = options.includePrivate)
    }

    private fun backupSourcePreferences(options: BackupOptions): List<BackupSourcePreferences> {
        if (!options.sourcePrefs) return emptyList()

        return preferenceBackupCreator.createSource(includePrivatePreferences = options.includePrivate)
    }

    private suspend fun backupExtensionRepos(): List<BackupExtensionRepo> {
        return getExtensionRepo.getAll().map { repo ->
            BackupExtensionRepo(
                baseUrl = repo.baseUrl,
                name = repo.name,
                shortName = repo.shortName,
                website = repo.website,
                signingKeyFingerprint = repo.signingKeyFingerprint,
            )
        }
    }
}
