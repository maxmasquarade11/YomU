package eu.kanade.tachiyomi.data.backup.restore

import android.content.Context
import android.net.Uri
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.data.backup.BackupConst
import eu.kanade.tachiyomi.data.backup.BackupNotifier
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.util.system.jobIsRunning
import eu.kanade.tachiyomi.util.system.localeContext
import eu.kanade.tachiyomi.util.system.tryToSetForeground
import eu.kanade.tachiyomi.util.system.withIOContext
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import yokai.i18n.*
import yokai.util.lang.getString
import java.io.File
import java.io.IOException
import java.util.UUID

class BackupRestoreJob(val context: Context, workerParams: WorkerParameters) : CoroutineWorker(context, workerParams) {

    private val notifier = BackupNotifier(context.localeContext)
    private val restorer = BackupRestorer(context, notifier)

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return ForegroundInfo(
            Notifications.ID_RESTORE_PROGRESS,
            notifier.showRestoreProgress(progress = -1).build(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            }
        )
    }

    override suspend fun doWork(): Result {
        val uriPath = inputData.getString(BackupConst.EXTRA_URI) ?: return Result.failure()
        val uri = Uri.parse(uriPath) ?: return Result.failure()
        val restoreExtensionRepos = inputData.getBoolean(KEY_RESTORE_EXTENSION_REPOS, false)

        tryToSetForeground()

        return withIOContext {
            try {
                restorer.restore(uri, restoreExtensionRepos = restoreExtensionRepos)
                Result.success()
            } catch (e: Exception) {
                if (e is CancellationException) {
                    notifier.showRestoreError(context.getString(MR.strings.restoring_backup_canceled))
                    throw e
                } else {
                    Logger.e(e) { "Failed to restore backup" }
                    restorer.writeErrorLog()
                    notifier.showRestoreError(e.message)
                    Result.failure()
                }
            } finally {
                restoreCopyOf(context, uri)?.delete()
            }
        }
    }

    companion object {
        private const val TAG = "BackupRestorer"
        const val KEY_RESTORE_EXTENSION_REPOS = "restore_extension_repos"
        private const val RESTORE_COPY_DIR = "backup_restore"
        private const val MAX_BACKUP_BYTES = 64L * 1024L * 1024L
        private const val STALE_COPY_AGE_MS = 24L * 60L * 60L * 1000L

        private val restoreStartScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val copyLock = Mutex()

        fun start(context: Context, uri: Uri, restoreExtensionRepos: Boolean = false) {
            val appContext = context.applicationContext
            restoreStartScope.launch {
                copyLock.withLock {
                    val source = copyForRestore(appContext, uri) ?: uri
                    val request = OneTimeWorkRequestBuilder<BackupRestoreJob>()
                        .addTag(TAG)
                        .setInputData(
                            workDataOf(
                                BackupConst.EXTRA_URI to source.toString(),
                                KEY_RESTORE_EXTENSION_REPOS to restoreExtensionRepos,
                            ),
                        )
                        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                        .build()
                    appContext.workManager.enqueueUniqueWork(TAG, ExistingWorkPolicy.REPLACE, request)
                }
            }
        }

        private fun copyForRestore(context: Context, uri: Uri): Uri? {
            var target: File? = null
            return try {
                val dir = File(context.cacheDir, RESTORE_COPY_DIR).apply { mkdirs() }
                val cutoffMs = System.currentTimeMillis() - STALE_COPY_AGE_MS
                dir.listFiles()?.forEach { file ->
                    if (file.lastModified() < cutoffMs) {
                        file.delete()
                    }
                }
                val copyTarget = File(dir, "restore_${System.currentTimeMillis()}_${UUID.randomUUID()}.tachibk")
                target = copyTarget
                val input = context.contentResolver.openInputStream(uri) ?: return null
                input.use { source ->
                    copyTarget.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var totalBytes = 0L
                        while (true) {
                            val read = source.read(buffer)
                            if (read == -1) break
                            totalBytes += read
                            if (totalBytes > MAX_BACKUP_BYTES) {
                                throw IOException("Backup file exceeds maximum allowed size")
                            }
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }
                Uri.fromFile(copyTarget)
            } catch (e: Exception) {
                target?.delete()
                Logger.e(e) { "Unable to copy the backup for restoring, reading it in place instead" }
                null
            }
        }

        private fun restoreCopyOf(context: Context, uri: Uri): File? {
            if (uri.scheme != "file") return null
            val file = File(uri.path ?: return null)
            return file.takeIf { it.parentFile == File(context.cacheDir, RESTORE_COPY_DIR) }
        }

        fun stop(context: Context) {
            context.workManager.cancelUniqueWork(TAG)
        }

        fun isRunning(context: Context) = context.workManager.jobIsRunning(TAG)
    }
}
