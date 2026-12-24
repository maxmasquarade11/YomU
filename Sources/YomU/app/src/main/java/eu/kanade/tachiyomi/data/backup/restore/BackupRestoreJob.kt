package eu.kanade.tachiyomi.data.backup.restore

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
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
import kotlinx.coroutines.launch
import yokai.i18n.*
import yokai.util.lang.getString
import java.io.File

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

        tryToSetForeground()

        return withIOContext {
            try {
                restorer.restore(uri)
                Result.success()
            } catch (e: Exception) {
                if (e is CancellationException) {
                    notifier.showRestoreError(context.getString(MR.strings.restoring_backup_canceled))
                    Result.success()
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
        private const val RESTORE_COPY_DIR = "backup_restore"

        fun start(context: Context, uri: Uri) {
            val appContext = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch {
                val source = copyForRestore(appContext, uri) ?: uri
                val request = OneTimeWorkRequestBuilder<BackupRestoreJob>()
                    .addTag(TAG)
                    .setInputData(workDataOf(BackupConst.EXTRA_URI to source.toString()))
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .build()
                appContext.workManager.enqueueUniqueWork(TAG, ExistingWorkPolicy.REPLACE, request)
            }
        }

        /**
         * The picked file comes from ACTION_GET_CONTENT, whose read grant is temporary and tied to
         * the activity that received it. The worker used to open that URI whenever it got to run:
         * fine when it started instantly, "Permission Denial" when it ran later (expedited quota
         * exhausted, OEM job deferral, the user leaving the app, a rerun after process death).
         * Copying it now, while the grant is certainly valid, takes the grant out of the picture.
         * Backups are compressed and the chooser flow has already read the whole file once to
         * validate it, so this is cheap. Falls back to the original URI if copying fails.
         */
        private fun copyForRestore(context: Context, uri: Uri): Uri? {
            return try {
                val dir = File(context.cacheDir, RESTORE_COPY_DIR).apply { mkdirs() }
                // Leftovers of earlier restores. Unique names so that a replaced (cancelled) job
                // deleting its own copy in doWork's finally can never hit this new one.
                dir.listFiles()?.forEach { it.delete() }
                val target = File(dir, "restore_${System.currentTimeMillis()}.tachibk")
                val input = context.contentResolver.openInputStream(uri) ?: return null
                input.use { source -> target.outputStream().use { source.copyTo(it) } }
                Uri.fromFile(target)
            } catch (e: Exception) {
                Logger.e(e) { "Unable to copy the backup for restoring, reading it in place instead" }
                null
            }
        }

        /** The private copy made by [copyForRestore] behind [uri], or null if [uri] isn't one. */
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
