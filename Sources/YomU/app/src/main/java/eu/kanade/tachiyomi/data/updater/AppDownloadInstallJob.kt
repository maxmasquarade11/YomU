package eu.kanade.tachiyomi.data.updater

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.extension.util.ExtensionLoader
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.ProgressListener
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.newCachelessCallWithProgress
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.connectivityManager
import eu.kanade.tachiyomi.util.system.e
import eu.kanade.tachiyomi.util.system.jobIsRunning
import eu.kanade.tachiyomi.util.system.launchUI
import eu.kanade.tachiyomi.util.system.localeContext
import eu.kanade.tachiyomi.util.system.notificationManager
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.tryToSetForeground
import eu.kanade.tachiyomi.util.system.withIOContext
import eu.kanade.tachiyomi.util.system.withUIContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import java.io.File
import java.io.IOException
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.TimeUnit

@OptIn(DelicateCoroutinesApi::class)
class AppDownloadInstallJob(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    private val notifier = AppUpdateNotifier(context.localeContext)
    private val network: NetworkHelper by injectLazy()
    private var runningCall: Call? = null
    val preferences = Injekt.get<PreferencesHelper>()

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val notification = notifier.onDownloadStarted().build()
        val id = Notifications.ID_UPDATER
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, notification)
        }
    }
    override suspend fun doWork(): Result {
        val idleRun = inputData.getBoolean(IDLE_RUN, false)
        val url: String
        val expectedDigest: String?
        if (idleRun) {
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                return Result.failure()
            }
            val autoMode = preferences.appShouldAutoUpdate().get()
            if (autoMode != ALWAYS && autoMode != ONLY_ON_UNMETERED) {
                return Result.success()
            }
            if (autoMode == ONLY_ON_UNMETERED &&
                context.connectivityManager.isActiveNetworkMetered
            ) {
                return Result.retry()
            }

            val result = withIOContext {
                AppUpdateChecker().checkForUpdate(context, true, doExtrasAfterNewUpdate = false)
            }
            if (result is AppUpdateResult.NewUpdate) {
                if (!isValidSha256Digest(result.release.downloadDigest)) {
                    return Result.success()
                }
                AppUpdateNotifier(context.localeContext).cancel()
                AppUpdateNotifier.releasePageUrl = result.release.releaseLink
                url = result.release.downloadLink
                expectedDigest = result.release.downloadDigest
            } else {
                return Result.success()
            }
        } else {
            url = inputData.getString(EXTRA_DOWNLOAD_URL) ?: return Result.failure()
            expectedDigest = inputData.getString(EXTRA_DOWNLOAD_DIGEST)
        }

        tryToSetForeground()
        instance = WeakReference(this)

        val notifyOnInstall = inputData.getBoolean(EXTRA_NOTIFY_ON_INSTALL, false)

        withIOContext {
            downloadApk(url, expectedDigest, notifyOnInstall)
        }

        runningCall?.cancel()
        instance = null
        return Result.success()
    }

    /**
     * Called to start downloading apk of new update
     *
     * @param url url location of file
     */
    private suspend fun downloadApk(url: String, expectedDigest: String?, notifyOnInstall: Boolean) = coroutineScope {
        val progressListener = object : ProgressListener {
            // Progress of the download
            var savedProgress = 0

            // Keep track of the last notification sent to avoid posting too many.
            var lastTick = 0L

            override fun update(bytesRead: Long, contentLength: Long, done: Boolean) {
                if (contentLength <= 0L) return
                val progress = (100 * (bytesRead.toFloat() / contentLength)).toInt().coerceIn(0, 100)
                val currentTime = System.currentTimeMillis()
                if (progress > savedProgress && currentTime - 200 > lastTick) {
                    savedProgress = progress
                    lastTick = currentTime
                    notifier.onProgressChange(progress)
                }
            }
        }

        try {
            if (!isAllowedUpdateUrl(url)) {
                throw SecurityException("Disallowed update download URL")
            }
            if (!isValidSha256Digest(expectedDigest)) {
                throw IOException("Missing or invalid update SHA-256 digest")
            }

            // Download the new update without the global 2-minute whole-call timeout or SSL downgrades.
            val downloadClient = network.client.newBuilder()
                .callTimeout(0, TimeUnit.SECONDS)
                .followSslRedirects(false)
                .build()
            val call = downloadClient.newCachelessCallWithProgress(GET(url, githubHeaders(DOWNLOAD_ACCEPT)), progressListener)
            runningCall = call
            val response = call.await()
            if (isStopped) {
                response.close()
                cancel()
                return@coroutineScope
            }

            if (!isAllowedUpdateUrl(response.request.url.toString())) {
                response.close()
                throw SecurityException("Disallowed redirected update download URL")
            }

            // Store updates strictly in internal cache to prevent external-storage TOCTOU on API 26-29.
            val cacheRoot = File(context.cacheDir, "app_updates").apply { mkdirs() }
            val partFile = File(cacheRoot, "update_${System.currentTimeMillis()}.apk.part")
            val apkFile = File(cacheRoot, "update.apk")

            if (response.isSuccessful) {
                try {
                    response.use { res ->
                        res.body.byteStream().use { input ->
                            partFile.outputStream().use { output ->
                                val buffer = ByteArray(8192)
                                var totalBytes = 0L
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    totalBytes += read
                                    if (totalBytes > MAX_UPDATE_APK_BYTES) {
                                        throw IOException("Update APK exceeds maximum allowed size")
                                    }
                                    output.write(buffer, 0, read)
                                }
                                output.flush()
                            }
                        }
                    }
                } catch (e: Throwable) {
                    partFile.delete()
                    throw e
                }
                runCatching {
                    java.io.RandomAccessFile(partFile, "rw").use { it.fd.sync() }
                }
            } else {
                response.close()
                throw Exception("Unsuccessful response")
            }
            if (!verifySha256Digest(partFile, expectedDigest)) {
                partFile.delete()
                throw IOException("Update APK SHA-256 checksum mismatch")
            }
            if (!verifyApkMatchesCurrentApp(partFile)) {
                partFile.delete()
                throw SecurityException("Update APK package or signing certificate mismatch")
            }
            val moved = try {
                java.nio.file.Files.move(
                    partFile.toPath(),
                    apkFile.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                )
                true
            } catch (_: Exception) {
                if (apkFile.exists()) apkFile.delete()
                partFile.renameTo(apkFile)
            }
            if (!moved) {
                partFile.delete()
                throw IOException("Failed to finalize downloaded update APK")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                startInstalling(apkFile, notifyOnInstall)
            } else {
                notifier.onDownloadFinished(apkFile.getUriCompat(context))
            }
        } catch (error: CancellationException) {
            notifier.cancel()
            throw error
        } catch (error: Exception) {
            Logger.e(error)
            if (isStopped || error.isStreamCancelled()) {
                notifier.cancel()
            } else {
                notifier.onDownloadError(url, expectedDigest)
            }
        }
    }

    private fun verifyApkMatchesCurrentApp(apkFile: File): Boolean {
        val pm = context.packageManager
        val apkPkg = ExtensionLoader.getApkPackageName(pm, apkFile.absolutePath)
        if (apkPkg != BuildConfig.APPLICATION_ID) return false
        val apkSigs = ExtensionLoader.getApkSignatures(pm, apkFile.absolutePath) ?: return false
        val ownSigs = ExtensionLoader.getInstalledPackageSignatures(pm, BuildConfig.APPLICATION_ID) ?: return false
        return apkSigs.isNotEmpty() && ownSigs.isNotEmpty() && apkSigs.any { it in ownSigs }
    }

    @RequiresApi(31)
    private suspend fun startInstalling(file: File, notifyOnInstall: Boolean) {
        val packageInstaller = context.packageManager.packageInstaller
        var sessionId = -1
        var committed = false
        try {
            val params = PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL,
            )
            params.setAppPackageName(BuildConfig.APPLICATION_ID)
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            sessionId = packageInstaller.createSession(params)
            val committedSessionId = sessionId
            packageInstaller.openSession(committedSessionId).use { session ->
                file.inputStream().use { data ->
                    session.openWrite("package", 0, -1).use { packageInSession ->
                        data.copyTo(packageInSession)
                        session.fsync(packageInSession)
                    }
                }
                if (notifyOnInstall) {
                    PreferenceManager.getDefaultSharedPreferences(context).edit {
                        putBoolean(NOTIFY_ON_INSTALL_KEY, true)
                    }
                }

                val newIntent = Intent(context, AppUpdateBroadcast::class.java)
                    .setAction(PACKAGE_INSTALLED_ACTION)
                    .putExtra(EXTRA_NOTIFY_ON_INSTALL, notifyOnInstall)
                    .putExtra(EXTRA_FILE_URI, file.getUriCompat(context).toString())

                val pendingIntent = PendingIntent.getBroadcast(context, -10053, newIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
                val statusReceiver = pendingIntent.intentSender
                session.commit(statusReceiver)
                committed = true
            }
            notifier.onInstalling()
            withContext(Dispatchers.IO) {
                GlobalScope.launchUI {
                    delay(5000)
                    val hasNotification = context.notificationManager
                        .activeNotifications.any { it.id == Notifications.ID_UPDATER }
                    // If the package manager crashes for whatever reason (china phone)
                    // set a timeout and let the user manually install
                    if (packageInstaller.getSessionInfo(committedSessionId) == null && !hasNotification) {
                        notifier.cancelInstallNotification()
                        notifier.onDownloadFinished(file.getUriCompat(context))
                        PreferenceManager.getDefaultSharedPreferences(context).edit {
                            remove(NOTIFY_ON_INSTALL_KEY)
                        }
                    }
                }
            }
        } catch (error: CancellationException) {
            if (sessionId != -1 && !committed) {
                runCatching { packageInstaller.abandonSession(sessionId) }
            }
            throw error
        } catch (error: Exception) {
            if (sessionId != -1 && !committed) {
                runCatching { packageInstaller.abandonSession(sessionId) }
            }
            Logger.e(error) { "Failed to start update install session" }
            withUIContext { context.toast(error.message) }
            notifier.cancelInstallNotification()
            PreferenceManager.getDefaultSharedPreferences(context).edit {
                remove(NOTIFY_ON_INSTALL_KEY)
            }
        }
    }

    companion object {
        private const val TAG = "AppDownloadInstaller"
        internal const val MAX_UPDATE_APK_BYTES = 150L * 1024L * 1024L
        const val PACKAGE_INSTALLED_ACTION =
            "${BuildConfig.APPLICATION_ID}.SESSION_SELF_API_PACKAGE_INSTALLED"
        internal const val EXTRA_FILE_URI = "${BuildConfig.APPLICATION_ID}.AppInstaller.FILE_URI"
        internal const val EXTRA_NOTIFY_ON_INSTALL = "ACTION_ON_INSTALL"
        internal const val EXTRA_DOWNLOAD_URL = "DOWNLOAD_URL"
        internal const val EXTRA_DOWNLOAD_DIGEST = "DOWNLOAD_DIGEST"
        internal const val NOTIFY_ON_INSTALL_KEY = "notify_on_install_complete"
        private const val IDLE_RUN = "idle_run"

        const val ALWAYS = 0
        const val ONLY_ON_UNMETERED = 1
        const val NEVER = 2
        const val ASK = 3

        private var instance: WeakReference<AppDownloadInstallJob>? = null

        fun start(
            context: Context,
            url: String?,
            notifyOnInstall: Boolean,
            waitUntilIdle: Boolean = false,
            digest: String? = null,
        ) {
            val data = Data.Builder()
            data.putString(EXTRA_DOWNLOAD_URL, url)
            if (!digest.isNullOrBlank()) {
                data.putString(EXTRA_DOWNLOAD_DIGEST, digest)
            }
            data.putBoolean(EXTRA_NOTIFY_ON_INSTALL, notifyOnInstall)
            val request = OneTimeWorkRequestBuilder<AppDownloadInstallJob>()
                .addTag(TAG)
                .apply {
                    if (waitUntilIdle) {
                        data.putBoolean(IDLE_RUN, true)
                        val shouldAutoUpdate = Injekt.get<PreferencesHelper>().appShouldAutoUpdate().get()
                        val constraints = Constraints.Builder()
                            .setRequiredNetworkType(
                                if (shouldAutoUpdate == ALWAYS) {
                                    NetworkType.CONNECTED
                                } else {
                                    NetworkType.UNMETERED
                                },
                            )
                            .setRequiresDeviceIdle(true)
                            .build()
                        setConstraints(constraints)
                    } else {
                        setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    }
                    setInputData(data.build())
                }
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(TAG, ExistingWorkPolicy.REPLACE, request)
        }

        fun stop(context: Context) {
            instance?.get()?.runningCall?.cancel()
            WorkManager.getInstance(context).cancelUniqueWork(TAG)
        }

        fun isRunning(context: Context) = WorkManager.getInstance(context).jobIsRunning(TAG)
    }
}

/**
 * OkHttp cancels HTTP/2 calls by resetting the stream with the CANCEL error code.
 * The exception type lives in okhttp3.internal, so it is matched by name to avoid
 * depending on internal API.
 */
private fun Throwable.isStreamCancelled(): Boolean =
    javaClass.simpleName == "StreamResetException" && message?.contains("CANCEL") == true

internal fun isAllowedUpdateUrl(url: String): Boolean {
    val parsed = url.toHttpUrlOrNull() ?: return false
    if (!parsed.isHttps) return false
    val host = parsed.host.lowercase(Locale.ROOT)
    return (host == "github.com" && parsed.encodedPath.startsWith("/maxmasquarade11/YomU/releases/download/")) ||
        host == "objects.githubusercontent.com" ||
        host == "release-assets.githubusercontent.com"
}
