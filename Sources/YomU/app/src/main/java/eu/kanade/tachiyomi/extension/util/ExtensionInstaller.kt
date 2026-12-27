package eu.kanade.tachiyomi.extension.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.core.net.toUri
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.extension.ExtensionInstallerJob
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.extension.ShizukuInstaller
import eu.kanade.tachiyomi.extension.model.InstallStep
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.ui.extension.ExtensionIntallInfo
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.isPackageInstalled
import eu.kanade.tachiyomi.util.system.launchUI
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.onCompletion
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import yokai.domain.base.BasePreferences
import yokai.i18n.*
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * The installer which installs, updates and uninstalls the extensions.
 *
 * The APK itself is fetched with the app's own OkHttp stack rather than the system
 * [android.app.DownloadManager]. The old DownloadManager-based implementation was the cause of the
 * "stuck on Pending forever" bug:
 *
 *  * its status poll only translated `STATUS_PENDING` and `STATUS_RUNNING` into an [InstallStep];
 *    `STATUS_FAILED` and `STATUS_PAUSED` were mapped to an empty flow, so a download that failed or
 *    entered the system's wait-to-retry loop produced *no* further UI update at all. The button
 *    stayed disabled on "Pending" and the user could not even retry;
 *  * the install-status poll never terminates while no [android.content.pm.PackageInstaller]
 *    session exists, so the merged flow never completed either and the cleanup in `onCompletion`
 *    never ran, leaking the queued download and the broadcast receiver registration;
 *  * DownloadManager runs in a system process and therefore ignores everything the app configured
 *    for its own traffic — DNS-over-HTTPS, user agent, Cloudflare handling, proxy. On a network
 *    where the repo's CDN is only reachable through the app's own stack, the system download simply
 *    never progressed past "Pending".
 *
 * Downloading in-process fixes all three: every outcome maps to a real terminal step, cleanup is in
 * `finally`, and the request goes through the same client the rest of the app uses.
 *
 * @param context The application context.
 */
internal class ExtensionInstaller(private val context: Context) {

    private val network: NetworkHelper by injectLazy()

    /**
     * Client used to fetch extension APKs. Derived from the app client so it inherits DoH, the
     * configured user agent and the Cloudflare interceptor, but with the call timeout lifted: the
     * shared client caps a whole call at two minutes, which is an API-call budget, not a
     * file-download one.
     */
    private val downloadClient by lazy {
        network.client.newBuilder()
            .followSslRedirects(false)
            .addInterceptor { chain ->
                val request = chain.request()
                if (!request.url.isHttps) {
                    throw SecurityException("Cleartext HTTP blocked for extension APK download: ${request.url.host}")
                }
                chain.proceed(request)
            }
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            // The shared client keeps a 5 MiB response cache for API traffic; repos serve apks with
            // a week-long max-age, so leaving it on would let a single extension evict the whole
            // cache. Apks are written straight to disk anyway.
            .cache(null)
            .build()
    }

    /**
     * The currently requested downloads, with the package name (unique id) as key, and a synthetic
     * download id as value. The id is kept because the install plumbing (Shizuku queue, package
     * installer broadcast/activity) identifies an install by it.
     */
    val activeDownloads = ConcurrentHashMap<String, Long>()

    /** In-flight download jobs, so a retry can pre-empt a previous attempt. */
    private val downloadJobs = ConcurrentHashMap<String, Job>()

    /** In-flight package-installer session polls, keyed by package name. */
    private val sessionPollJobs = ConcurrentHashMap<String, Job>()

    /** Ids start well above any plausible system DownloadManager id so the two never collide. */
    private val idGenerator = AtomicLong(SYNTHETIC_ID_BASE)

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        // Sweep apks left behind by a process death mid-install. Nothing can be in flight yet:
        // this object is built lazily on the first extension screen/job, before any enqueue.
        ioScope.launch {
            try {
                File(context.cacheDir, DOWNLOAD_DIR).listFiles()?.forEach { it.delete() }
            } catch (_: Exception) {
            }
        }
    }

    private var installer: ShizukuInstaller? = null

    private val shizukuInstaller: ShizukuInstaller?
        get() = installer ?: run {
            try {
                installer = ShizukuInstaller(context) {
                    it.onDestroy()
                    ioScope.launch {
                        delay(500)
                        _downloadsSharedFlow.tryEmit("Finished" to (InstallStep.Installed to null))
                    }
                    installer = null
                }
            } catch (e: Exception) {
                ioScope.launchUI {
                    context.toast(e.message)
                }
            }
            installer
        }

    /**
     * Flow used to notify the installation step of every download.
     *
     * Buffered on purpose: it used to be a rendezvous [MutableSharedFlow], which made every emit
     * suspend until each subscriber had processed it (the extensions screen hops to the main thread
     * per update), stalling the installer behind UI work.
     */
    private val _downloadsSharedFlow = MutableSharedFlow<Pair<String, ExtensionIntallInfo>>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val downloadSharedFlow = _downloadsSharedFlow.asSharedFlow()

    /**
     * Per-package state of the install currently in progress.
     *
     * The caller of [downloadAndInstall] subscribes to the returned flow *after* the function
     * returns, so with a plain shared flow anything emitted in between was silently dropped. Backing
     * the returned flow with a [MutableStateFlow] makes late subscription safe and guarantees the
     * terminal step is always observed.
     */
    private val installStates = ConcurrentHashMap<String, MutableStateFlow<ExtensionIntallInfo>>()

    /** Map of package name to installer session id */
    val downloadInstallerMap = ConcurrentHashMap<String, Int>()

    fun emitToFlow(name: String, extensionInfo: ExtensionIntallInfo) {
        installStates[name]?.value = extensionInfo
        _downloadsSharedFlow.tryEmit(name to extensionInfo)
    }

    /**
     * Adds the given extension to the downloads queue and returns a flow containing its
     * step in the installation process.
     *
     * @param url The url of the apk.
     * @param extension The extension to install.
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun downloadAndInstall(
        url: String,
        extension: ExtensionManager.ExtensionInfo,
        scope: CoroutineScope,
    ): Flow<ExtensionIntallInfo> {
        val pkgName = extension.pkgName

        // Drop whatever is left of a previous attempt for the same package first, otherwise a retry
        // would race the old job over the same temp file.
        downloadJobs.remove(pkgName)?.cancel()
        deleteDownload(pkgName)
        downloadInstallerMap.remove(pkgName)?.let { oldSession ->
            try {
                context.packageManager.packageInstaller.abandonSession(oldSession)
            } catch (_: Exception) {
            }
        }

        val downloadId = idGenerator.incrementAndGet()
        activeDownloads[pkgName] = downloadId

        val state = MutableStateFlow<ExtensionIntallInfo>(InstallStep.Pending to null)
        installStates[pkgName] = state
        emitToFlow(pkgName, InstallStep.Pending to null)

        // Deliberately the installer's own scope rather than the caller's: leaving the extensions
        // screen (which cancels the presenter scope) should not kill an install in progress.
        val job = ioScope.launch {
            try {
                if (!isSafeExtensionApkUrl(url)) {
                    throw SecurityException("Extension APK URL must use HTTPS: $pkgName")
                }
                val apk = downloadApk(url, downloadId, pkgName)
                val apkPkg = ExtensionLoader.getApkPackageName(context.packageManager, apk.absolutePath)
                if (!verifyExtensionApkPackage(apkPkg, pkgName)) {
                    apk.delete()
                    throw SecurityException("Extension APK package mismatch: expected $pkgName, got $apkPkg")
                }
                val expectedSigningKey = extension.signingKey?.trim().orEmpty()
                if (expectedSigningKey.isEmpty()) {
                    apk.delete()
                    ioScope.launchUI {
                        context.toast(MR.strings.extension_install_missing_signing_key, Toast.LENGTH_LONG)
                    }
                    throw SecurityException("Missing pinned signingKey for extension $pkgName")
                }
                val apkSigs = ExtensionLoader.getApkSignatures(context.packageManager, apk.absolutePath)
                if (!verifyExtensionSigner(apkSigs, expectedSigningKey)) {
                    apk.delete()
                    ioScope.launchUI {
                        context.toast(MR.strings.extension_install_signing_key_mismatch, Toast.LENGTH_LONG)
                    }
                    throw SecurityException("Extension APK signature mismatch for $pkgName")
                }
                emitToFlow(pkgName, InstallStep.Loading to null)
                installApk(downloadId, apk.getUriCompat(context))
            } catch (e: CancellationException) {
                deleteDownload(pkgName)
                throw e
            } catch (e: Throwable) {
                Logger.e(e) { "Failed to download extension $pkgName" }
                // Always surface a terminal step: the button goes back to "Retry" instead of
                // being stuck disabled on "Pending".
                setInstallationResult(pkgName, false)
            }
        }
        downloadJobs[pkgName] = job
        job.invokeOnCompletion { downloadJobs.remove(pkgName, job) }

        return state
            .transformWhile {
                emit(it)
                !it.first.isCompleted()
            }
            .onCompletion { installStates.remove(pkgName, state) }
    }

    /**
     * Downloads the apk to the app's own cache directory and returns the resulting file.
     *
     * Written to a `.part` file first and renamed on success, so a half-written apk from a
     * connection that dropped can never be handed to the package installer.
     */
    private suspend fun downloadApk(url: String, downloadId: Long, pkgName: String): File {
        val dir = File(context.cacheDir, DOWNLOAD_DIR).apply { mkdirs() }
        val target = File(dir, "$downloadId.apk")
        val partial = File(dir, "$downloadId.apk.part")
        target.delete()
        partial.delete()

        emitToFlow(pkgName, InstallStep.Downloading to null)

        val call = downloadClient.newCall(GET(url))
        // A blocking read on a dead socket would otherwise ignore coroutine cancellation until the
        // read timeout expires; cancelling the call makes it fail immediately.
        val cancelHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
            if (cause != null) call.cancel()
        }

        try {
            call.awaitSuccess().use { response ->
                response.body.byteStream().use { input ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
                        var totalBytes = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            totalBytes += read
                            if (totalBytes > MAX_EXTENSION_APK_BYTES) {
                                throw IOException("Extension APK exceeds maximum allowed size: $pkgName")
                            }
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }
            }

            if (partial.length() <= 0L) {
                throw IOException("Downloaded extension apk is empty: $url")
            }
            if (!partial.renameTo(target)) {
                partial.copyTo(target, overwrite = true)
            }
            return target
        } catch (e: Throwable) {
            target.delete()
            throw e
        } finally {
            cancelHandle.dispose()
            partial.delete()
        }
    }

    /**
     * Starts an intent to install the extension at the given uri.
     *
     * @param uri The uri of the extension to install.
     */
    fun installApk(downloadId: Long, uri: Uri) {
        val pkgName = activeDownloads.entries.find { it.value == downloadId }?.key
        val useActivity =
            (pkgName?.let { !ExtensionLoader.isExtensionInstalledByApp(context, pkgName) } ?: true) ||
                Build.VERSION.SDK_INT < Build.VERSION_CODES.S
        val basePreferences: BasePreferences by injectLazy()
        when (basePreferences.extensionInstaller().get()) {
            BasePreferences.ExtensionInstaller.SHIZUKU -> {
                pkgName ?: return
                val installer = shizukuInstaller ?: run {
                    setInstallationResult(pkgName, false)
                    return
                }
                // The "session id" here is a synthetic handle, not a real package installer
                // session, so there is nothing to poll.
                setInstalling(pkgName, uri.hashCode(), pollSession = false)
                installer.addToQueue(downloadId, pkgName, uri)
            }
            BasePreferences.ExtensionInstaller.PRIVATE -> installPrivately(downloadId, pkgName, uri)
            else -> {
                val extensionManager = Injekt.get<ExtensionManager>()
                if (extensionManager.installedExtensionsFlow.value.find { it.pkgName == pkgName }?.isShared == false) {
                    installPrivately(downloadId, pkgName, uri)
                    return
                }
                val intent =
                    if (useActivity) {
                        Intent(context, ExtensionInstallActivity::class.java)
                    } else {
                        Intent(context, ExtensionInstallBroadcast::class.java)
                    }
                        .setDataAndType(uri, APK_MIME)
                        .putExtra(EXTRA_DOWNLOAD_ID, downloadId)
                        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                try {
                    if (useActivity) {
                        context.startActivity(intent)
                    } else {
                        context.sendBroadcast(intent)
                    }
                } catch (e: Exception) {
                    // Handing off to the package installer can fail (no activity, security
                    // exception). Report it instead of leaving the item mid-install forever.
                    Logger.e(e) { "Could not hand $pkgName over to the package installer" }
                    pkgName?.let { setInstallationResult(it, false) }
                }
            }
        }
    }

    private fun installPrivately(downloadId: Long, pkgName: String?, uri: Uri) {
        val tempFile = File(context.cacheDir, "temp_$downloadId")

        pkgName ?: return
        if (tempFile.exists() && !tempFile.delete()) {
            // Unlikely but just in case
            setInstallationResult(pkgName, false)
            return
        }

        try {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Unable to open APK stream for $uri")
            inputStream.use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            if (ExtensionLoader.installPrivateExtensionFile(context, tempFile)) {
                setInstallationResult(pkgName, true)
            } else {
                setInstallationResult(pkgName, false)
            }
        } catch (e: Exception) {
            Logger.e(e) { "Failed to read downloaded extension file." }
            setInstallationResult(pkgName, false)
        }

        tempFile.delete()
    }

    /**
     * Starts an intent to uninstall the extension by the given package name.
     *
     * @param pkgName The package name of the extension to uninstall
     */
    fun uninstallApk(pkgName: String) {
        if (context.isPackageInstalled(pkgName)) {
            @Suppress("DEPRECATION")
            val intent = Intent(Intent.ACTION_UNINSTALL_PACKAGE, "package:$pkgName".toUri())
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } else {
            ExtensionLoader.uninstallPrivateExtension(context, pkgName)
            ExtensionInstallReceiver.notifyRemoved(context, pkgName)
        }
    }

    /**
     * Sets the result of the installation of an extension.
     *
     * @param pkgName the name of the package being installed
     * @param sessionId The id of the package manager's session or other installer.
     */
    fun setInstalling(pkgName: String, sessionId: Int, pollSession: Boolean = true) {
        downloadInstallerMap[pkgName] = sessionId
        emitToFlow(pkgName, ExtensionIntallInfo(InstallStep.Installing, null))
        if (pollSession) pollInstallSession(pkgName, sessionId)
    }

    /**
     * Follows a package installer session so the row can show install progress and a cancel button.
     *
     * Unlike the old poll this one always terminates: it stops as soon as the session is no longer
     * ours, reports an error if the session disappears without a status callback (the user
     * dismissing the system installer dialog used to leave the row disabled forever), and gives up
     * after [SESSION_POLL_TIMEOUT_MS].
     */
    private fun pollInstallSession(pkgName: String, sessionId: Int) {
        sessionPollJobs.remove(pkgName)?.cancel()
        val job = ioScope.launch {
            val deadline = SystemClock.elapsedRealtime() + SESSION_POLL_TIMEOUT_MS
            while (isActive && SystemClock.elapsedRealtime() < deadline) {
                delay(SESSION_POLL_INTERVAL_MS)
                // Someone already reported a result (or started a new attempt) for this package.
                if (downloadInstallerMap[pkgName] != sessionId) return@launch
                val session = try {
                    context.packageManager.packageInstaller.getSessionInfo(sessionId)
                } catch (_: Exception) {
                    null
                }
                if (session == null) {
                    if (downloadInstallerMap[pkgName] == sessionId) {
                        setInstallationResult(pkgName, false)
                    }
                    return@launch
                }
                emitToFlow(pkgName, ExtensionIntallInfo(InstallStep.Installing, session))
            }
        }
        sessionPollJobs[pkgName] = job
        job.invokeOnCompletion { sessionPollJobs.remove(pkgName, job) }
    }

    fun setPending(pkgName: String) {
        emitToFlow(pkgName, ExtensionIntallInfo(InstallStep.Pending, null))
    }

    fun cancelInstallation(sessionId: Int) {
        val pkgName = downloadInstallerMap.entries.find { it.value == sessionId }?.key ?: return
        setInstallationResult(pkgName, false)
        try {
            context.packageManager.packageInstaller.abandonSession(sessionId)
        } catch (_: Exception) { }
    }

    fun cleanUpInstallation(pkgName: String) {
        downloadJobs.remove(pkgName)?.cancel()
        sessionPollJobs.remove(pkgName)?.cancel()
        deleteDownload(pkgName)
        val sessionId = downloadInstallerMap.remove(pkgName) ?: return
        try {
            context.packageManager.packageInstaller.abandonSession(sessionId)
        } catch (_: Exception) { }
    }

    /**
     * Sets the result of the installation of an extension.
     *
     * @param pkgName The package name of the extension.
     * @param result Whether the extension was installed or not.
     */
    fun setInstallationResult(pkgName: String, result: Boolean) {
        deleteDownload(pkgName)
        downloadInstallerMap.remove(pkgName)
        sessionPollJobs.remove(pkgName)?.cancel()
        val step = if (result) InstallStep.Installed else InstallStep.Error
        emitToFlow(pkgName, ExtensionIntallInfo(step, null))
    }

    /**
     * Drops the bookkeeping and the cached apk for the given package name.
     */
    private fun deleteDownload(pkgName: String) {
        val downloadId = activeDownloads.remove(pkgName)
        if (downloadId != null) {
            val dir = File(context.cacheDir, DOWNLOAD_DIR)
            File(dir, "$downloadId.apk").delete()
            File(dir, "$downloadId.apk.part").delete()
        }
        ExtensionInstallerJob.removeActiveInstall(pkgName)
    }

    companion object {
        const val APK_MIME = "application/vnd.android.package-archive"
        const val EXTRA_DOWNLOAD_ID = "ExtensionInstaller.extra.DOWNLOAD_ID"

        private const val DOWNLOAD_DIR = "extension_apks"
        private const val DOWNLOAD_BUFFER_SIZE = 64 * 1024
        private const val MAX_EXTENSION_APK_BYTES = 100L * 1024L * 1024L
        private const val SYNTHETIC_ID_BASE = 1_000_000_000L
        private const val SESSION_POLL_INTERVAL_MS = 500L
        private const val SESSION_POLL_TIMEOUT_MS = 10 * 60 * 1000L
    }
}

internal fun isSafeExtensionApkUrl(url: String): Boolean {
    val parsed = url.trim().toHttpUrlOrNull() ?: return false
    return parsed.scheme.equals("https", ignoreCase = true)
}

internal fun verifyExtensionApkPackage(
    apkPackageName: String?,
    expectedPackageName: String,
): Boolean = !apkPackageName.isNullOrBlank() && apkPackageName == expectedPackageName

internal fun verifyExtensionSigner(
    apkSignatures: List<String>?,
    expectedSigningKey: String?,
): Boolean {
    val expected = expectedSigningKey?.trim().orEmpty()
    if (expected.isEmpty()) return true
    if (apkSignatures.isNullOrEmpty()) return false
    return apkSignatures.any { it.equals(expected, ignoreCase = true) }
}
