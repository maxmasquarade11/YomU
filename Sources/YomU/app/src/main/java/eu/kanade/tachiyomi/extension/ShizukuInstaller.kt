package eu.kanade.tachiyomi.extension

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.util.system.getUriSize
import eu.kanade.tachiyomi.util.system.isPackageInstalled
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
import rikka.sui.Sui
import uy.kohesive.injekt.injectLazy
import yokai.i18n.*
import yokai.util.lang.getString
import java.io.BufferedReader
import java.io.InputStream
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicReference

class ShizukuInstaller(private val context: Context, val finishedQueue: (ShizukuInstaller) -> Unit) {

    private val extensionManager: ExtensionManager by injectLazy()

    private var waitingInstall = AtomicReference<Entry>(null)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    data class Entry(val downloadId: Long, val pkgName: String, val uri: Uri)
    private val queue = mutableListOf<Entry>()

    private val shizukuDeadListener = Shizuku.OnBinderDeadListener {
        Logger.d { "Shizuku was killed prematurely" }
        finishedQueue(this)
    }

    fun isInQueue(pkgName: String): Boolean = synchronized(queue) {
        queue.any { it.pkgName == pkgName }
    }

    private val shizukuPermissionListener = object : Shizuku.OnRequestPermissionResultListener {
        override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
            if (requestCode == SHIZUKU_PERMISSION_REQUEST_CODE) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    ready = true
                    checkQueue()
                } else {
                    finishedQueue(this@ShizukuInstaller)
                }
                Shizuku.removeRequestPermissionResultListener(this)
            }
        }
    }

    @Volatile
    var ready = false

    private val newProcess: Method

    init {
        Shizuku.addBinderDeadListener(shizukuDeadListener)
        require(Shizuku.pingBinder() && (context.isPackageInstalled(shizukuPkgName) || Sui.isSui())) {
            finishedQueue(this)
            context.getString(MR.strings.ext_installer_shizuku_stopped)
        }
        ready = if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            true
        } else {
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
            Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
            false
        }
        newProcess = Shizuku::class.java
            .getDeclaredMethod("newProcess", Array<out String>::class.java, Array<out String>::class.java, String::class.java)
        newProcess.isAccessible = true
    }

    @Suppress("BlockingMethodInNonBlockingContext")
    fun processEntry(entry: Entry) {
        extensionManager.setInstalling(entry.downloadId, entry.uri.hashCode())
        ioScope.launch {
            var sessionId: String? = null
            try {
                val size = context.getUriSize(entry.uri)?.takeIf { it > 0L }
                    ?: throw IllegalStateException("Invalid APK size for ${entry.pkgName}")
                val inputStream = context.contentResolver.openInputStream(entry.uri)
                    ?: throw IllegalStateException("Unable to open APK stream for ${entry.pkgName}")
                inputStream.use { stream ->
                    val createArgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        val userId = Process.myUserHandle().hashCode().toString()
                        arrayOf(
                            "pm",
                            "install-create",
                            "--user",
                            userId,
                            "-r",
                            "-i",
                            context.packageName,
                            "-S",
                            size.toString(),
                        )
                    } else {
                        arrayOf(
                            "pm",
                            "install-create",
                            "-r",
                            "-i",
                            context.packageName,
                            "-S",
                            size.toString(),
                        )
                    }
                    val createResult = exec(createArgs)
                    val id = parseShizukuSessionId(createResult.out)
                        ?: throw RuntimeException("Failed to create install session")
                    sessionId = id

                    val writeResult = exec(
                        arrayOf("pm", "install-write", "-S", size.toString(), id, "base", "-"),
                        stream,
                    )
                    if (writeResult.resultCode != 0) {
                        throw RuntimeException("Failed to write APK to session $id")
                    }

                    val commitResult = exec(arrayOf("pm", "install-commit", id))
                    if (commitResult.resultCode != 0) {
                        throw RuntimeException("Failed to commit install session $id")
                    }

                    continueQueue(true)
                }
            } catch (e: CancellationException) {
                sessionId?.let { id ->
                    runCatching { exec(arrayOf("pm", "install-abandon", id)) }
                }
                throw e
            } catch (e: Exception) {
                Logger.e(e) { "Failed to install extension ${entry.downloadId} ${entry.uri}" }
                sessionId?.let { id ->
                    runCatching { exec(arrayOf("pm", "install-abandon", id)) }
                }
                continueQueue(false)
            }
        }
    }

    /**
     * Checks the queue. The provided service will be stopped if the queue is empty.
     * Will not be run when not ready.
     *
     * @see ready
     */
    fun checkQueue() {
        if (!ready) {
            return
        }
        val nextEntry: Entry?
        val shouldFinish: Boolean
        synchronized(queue) {
            if (queue.isEmpty()) {
                nextEntry = null
                shouldFinish = waitingInstall.get() == null
            } else if (waitingInstall.compareAndSet(null, queue.first())) {
                nextEntry = queue.removeAt(0)
                shouldFinish = false
            } else {
                return
            }
        }
        if (nextEntry != null) {
            processEntry(nextEntry)
        } else if (shouldFinish) {
            finishedQueue(this)
        }
    }

    /**
     * Tells the queue to continue processing the next entry and updates the install step
     * of the completed entry ([waitingInstall]) to [ExtensionManager].
     *
     * @param succeeded whether the processed entry installed successfully.
     * @see waitingInstall
     */
    fun continueQueue(succeeded: Boolean) {
        val completedEntry = waitingInstall.getAndSet(null)
        if (completedEntry != null) {
            extensionManager.setInstallationResult(completedEntry.downloadId, succeeded)
            checkQueue()
        }
    }

    /**
     * Add an item to install queue.
     *
     * @param downloadId Download ID as known by [ExtensionManager]
     * @param uri Uri of APK to install
     */
    fun addToQueue(downloadId: Long, pkgName: String, uri: Uri) {
        synchronized(queue) {
            queue.add(Entry(downloadId, pkgName, uri))
        }
        checkQueue()
    }

    // Don't cancel if entry is already started installing
    fun cancelEntry(entry: Entry): Boolean = getActiveEntry() != entry
    fun getActiveEntry(): Entry? = waitingInstall.get()

    fun onDestroy() {
        Shizuku.removeBinderDeadListener(shizukuDeadListener)
        Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        ioScope.cancel()
        val remaining = synchronized(queue) {
            val copy = queue.toList()
            queue.clear()
            copy
        }
        remaining.forEach { extensionManager.setInstallationResult(it.pkgName, false) }
        waitingInstall.getAndSet(null)?.let {
            extensionManager.setInstallationResult(it.pkgName, false)
        }
    }

    private fun exec(args: Array<String>, stdin: InputStream? = null): ShellResult {
        val process = newProcess.invoke(null, args, null, null) as ShizukuRemoteProcess
        return try {
            if (stdin != null) {
                process.outputStream.use { stdin.copyTo(it) }
            } else {
                runCatching { process.outputStream.close() }
            }
            val output = process.inputStream.bufferedReader().use(BufferedReader::readText)
            runCatching { process.errorStream.use { it.readBytes() } }
            val resultCode = process.waitFor()
            ShellResult(resultCode, output)
        } finally {
            runCatching { process.outputStream.close() }
            runCatching { process.inputStream.close() }
            runCatching { process.errorStream.close() }
            runCatching { process.destroy() }
        }
    }

    private data class ShellResult(val resultCode: Int, val out: String)

    companion object {
        const val shizukuPkgName = "moe.shizuku.privileged.api"
        const val downloadLink = "https://shizuku.rikka.app/download"
        private const val SHIZUKU_PERMISSION_REQUEST_CODE = 14045
        internal val SESSION_ID_REGEX = Regex("""(?<=\[)\d+(?=])""")
        fun isShizukuRunning(): Boolean {
            return Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }
    }
}

internal fun parseShizukuSessionId(output: String): String? =
    ShizukuInstaller.SESSION_ID_REGEX.find(output)?.value
