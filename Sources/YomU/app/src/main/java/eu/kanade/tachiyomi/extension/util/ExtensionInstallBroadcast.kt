package eu.kanade.tachiyomi.extension.util

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import android.content.pm.PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import co.touchlab.kermit.Logger
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.extension.util.ExtensionInstallBroadcast.Companion.EXTRA_SESSION_ID
import eu.kanade.tachiyomi.extension.util.ExtensionInstallBroadcast.Companion.PACKAGE_INSTALLED_ACTION
import eu.kanade.tachiyomi.extension.util.ExtensionInstallBroadcast.Companion.packageInstallStep
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.getParcelableCompat
import eu.kanade.tachiyomi.util.system.toast
import uy.kohesive.injekt.injectLazy
import yokai.i18n.*

/**
 * Broadcast used to install extensions, that receives callbacks from package installer.
 */
class ExtensionInstallBroadcast : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (PACKAGE_INSTALLED_ACTION == intent.action) {
            packageInstallStep(context, intent)
            return
        }
        startInstallSession(
            context = context,
            intent = intent,
            callbackClass = ExtensionInstallBroadcast::class.java,
            useActivityPendingIntent = false,
        )
    }

    companion object {
        const val INSTALL_REQUEST_CODE = 500
        const val EXTRA_SESSION_ID = "ExtensionInstaller.extra.SESSION_ID"
        const val PACKAGE_INSTALLED_ACTION =
            "eu.kanade.tachiyomi.SESSION_API_PACKAGE_INSTALLED"

        internal fun startInstallSession(
            context: Context,
            intent: Intent,
            callbackClass: Class<*>,
            useActivityPendingIntent: Boolean,
        ) {
            val downloadId = intent.extras?.getLong(ExtensionInstaller.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
            val packageInstaller = context.packageManager.packageInstaller
            var sessionId = -1
            var committed = false
            try {
                if (downloadId < 0L) {
                    throw IllegalArgumentException("Missing extension download ID")
                }
                val dataUri = intent.data ?: throw IllegalArgumentException("Missing extension APK URI")
                val inputStream = UniFile.fromUri(context, dataUri)?.openInputStream()
                    ?: throw IllegalArgumentException("Unable to open extension APK stream")

                val params = SessionParams(SessionParams.MODE_FULL_INSTALL)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    params.setRequireUserAction(USER_ACTION_NOT_REQUIRED)
                }

                inputStream.use { data ->
                    sessionId = packageInstaller.createSession(params)
                    packageInstaller.openSession(sessionId).use { session ->
                        session.openWrite("package", 0, -1).use { packageInSession ->
                            data.copyTo(packageInSession)
                            session.fsync(packageInSession)
                        }

                        val newIntent = Intent(context, callbackClass)
                            .setAction(PACKAGE_INSTALLED_ACTION)
                            .putExtra(ExtensionInstaller.EXTRA_DOWNLOAD_ID, downloadId)
                            .putExtra(EXTRA_SESSION_ID, sessionId)

                        val mutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            PendingIntent.FLAG_MUTABLE
                        } else {
                            0
                        }
                        val flags = PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag
                        val pendingIntent = if (useActivityPendingIntent) {
                            PendingIntent.getActivity(context, downloadId.hashCode(), newIntent, flags)
                        } else {
                            PendingIntent.getBroadcast(context, downloadId.hashCode(), newIntent, flags)
                        }
                        session.commit(pendingIntent.intentSender)
                        committed = true
                        val extensionManager: ExtensionManager by injectLazy()
                        extensionManager.setInstalling(downloadId, sessionId)
                    }
                }
            } catch (error: Exception) {
                if (sessionId != -1 && !committed) {
                    runCatching { packageInstaller.abandonSession(sessionId) }
                }
                // Either the package can't be read or the session could not be created. Report it so
                // the extension row leaves the "Installing" state instead of staying disabled forever.
                if (downloadId >= 0L) {
                    val extensionManager: ExtensionManager by injectLazy()
                    extensionManager.setInstallationResult(downloadId, false)
                }
                Logger.e(error) { "Failed to install extension package" }
                context.toast(error.message)
            }
        }

        fun packageInstallStep(context: Context, intent: Intent) {
            val extras = intent.extras ?: return
            if (PACKAGE_INSTALLED_ACTION == intent.action) {
                val downloadId = extras.getLong(ExtensionInstaller.EXTRA_DOWNLOAD_ID)
                val extensionManager: ExtensionManager by injectLazy()
                when (val status = extras.getInt(PackageInstaller.EXTRA_STATUS)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        val confirmIntent = extras.getParcelableCompat(Intent.EXTRA_INTENT, Intent::class.java) ?: return
                        if (context is Activity) {
                            context.startActivity(confirmIntent)
                        } else {
                            context.startActivity(confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                    PackageInstaller.STATUS_SUCCESS -> {
                        extensionManager.setInstallationResult(downloadId, true)
                    }
                    PackageInstaller.STATUS_FAILURE, PackageInstaller.STATUS_FAILURE_ABORTED, PackageInstaller.STATUS_FAILURE_BLOCKED, PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE, PackageInstaller.STATUS_FAILURE_INVALID, PackageInstaller.STATUS_FAILURE_STORAGE -> {
                        extensionManager.setInstallationResult(downloadId, false)
                        if (status != PackageInstaller.STATUS_FAILURE_ABORTED) {
                            if (DeviceUtil.isMiui) {
                                context.toast(MR.strings.extensions_miui_warning, Toast.LENGTH_LONG)
                            } else {
                                context.toast(MR.strings.could_not_install_extension)
                            }
                        }
                    }
                    else -> {
                        extensionManager.setInstallationResult(downloadId, false)
                    }
                }
            }
        }
    }
}

/**
 * Activity used to install extensions, that receives callbacks from package installer.
 * Used when we need to prompt the user to install multiple apps
 */
class ExtensionInstallActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (PACKAGE_INSTALLED_ACTION == intent.action) {
            packageInstallStep(this, intent)
            finish()
            return
        }
        ExtensionInstallBroadcast.startInstallSession(
            context = this,
            intent = intent,
            callbackClass = ExtensionInstallActivity::class.java,
            useActivityPendingIntent = true,
        )
        finish()
    }
}
