package eu.kanade.tachiyomi.ui.more

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.view.View
import android.widget.TextView
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.preference.PreferenceScreen
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.preference.PreferenceKeys
import eu.kanade.tachiyomi.data.preference.changesIn
import eu.kanade.tachiyomi.data.updater.AppDownloadInstallJob
import eu.kanade.tachiyomi.data.updater.AppUpdateChecker
import eu.kanade.tachiyomi.data.updater.AppUpdateJob
import eu.kanade.tachiyomi.data.updater.AppUpdateNotifier
import eu.kanade.tachiyomi.data.updater.AppUpdateResult
import eu.kanade.tachiyomi.data.updater.GITHUB_REPO
import eu.kanade.tachiyomi.data.updater.parseAvailablePendingUpdate
import eu.kanade.tachiyomi.ui.base.controller.DialogController
import eu.kanade.tachiyomi.ui.setting.SettingsLegacyController
import eu.kanade.tachiyomi.ui.setting.addThenInit
import eu.kanade.tachiyomi.ui.setting.bindTo
import eu.kanade.tachiyomi.ui.setting.defaultValue
import eu.kanade.tachiyomi.ui.setting.iconRes
import eu.kanade.tachiyomi.ui.setting.iconTint
import eu.kanade.tachiyomi.ui.setting.intListPreference
import eu.kanade.tachiyomi.ui.setting.onChange
import eu.kanade.tachiyomi.ui.setting.onClick
import eu.kanade.tachiyomi.ui.setting.preference
import eu.kanade.tachiyomi.ui.setting.preferenceCategory
import eu.kanade.tachiyomi.ui.setting.switchPreference
import eu.kanade.tachiyomi.ui.setting.titleMRes
import eu.kanade.tachiyomi.util.CrashLogUtil
import eu.kanade.tachiyomi.util.lang.toTimestampString
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.system.isOnline
import eu.kanade.tachiyomi.util.system.localeContext
import eu.kanade.tachiyomi.util.system.materialAlertDialog
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.view.setNegativeButton
import eu.kanade.tachiyomi.util.view.setPositiveButton
import eu.kanade.tachiyomi.util.view.setTitle
import eu.kanade.tachiyomi.util.view.snack
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import eu.kanade.tachiyomi.widget.preference.AboutHeaderPreference
import io.noties.markwon.Markwon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import yokai.i18n.*
import yokai.util.lang.getString
import java.text.DateFormat
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.*
import android.R as AR

class AboutController : SettingsLegacyController() {

    /**
     * Checks for new releases
     */
    private val updateChecker by lazy { AppUpdateChecker() }

    private val dateFormat: DateFormat by lazy {
        preferences.dateFormat()
    }

    private val isUpdaterEnabled = BuildConfig.INCLUDE_UPDATER

    override fun setupPreferenceScreen(screen: PreferenceScreen) = screen.apply {
        titleMRes = MR.strings.about
        val tintColor = context.getResourceColor(R.attr.colorSecondary)

        addThenInit(AboutHeaderPreference(context)) {
            key = "pref_version"
            versionText = if (BuildConfig.DEBUG || BuildConfig.NIGHTLY) {
                "r" + BuildConfig.COMMIT_COUNT
            } else {
                "v" + BuildConfig.VERSION_NAME
            }
            summaryText = null
            buildTimeText = context.getString(MR.strings.build_time) + ": " + getFormattedBuildTime(dateFormat)
            hintText = context.getString(MR.strings.tap_to_copy_info)

            onClick {
                activity?.let {
                    val deviceInfo = CrashLogUtil(it.localeContext).getDebugInfo()
                    val clipboard = it.getSystemService<ClipboardManager>()!!
                    val appInfo = it.getString(MR.strings.app_info)
                    clipboard.setPrimaryClip(ClipData.newPlainText(appInfo, deviceInfo))
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        view?.snack(context.getString(MR.strings._copied_to_clipboard, appInfo))
                    }
                }
            }
        }

        if (isUpdaterEnabled) {
            preference {
                key = "pref_check_for_updates"
                isPersistent = false
                iconTint = tintColor

                fun bindUpdatePref(raw: String) {
                    val pending = parseAvailablePendingUpdate(raw, BuildConfig.VERSION_NAME)
                    if (pending != null) {
                        iconRes = R.drawable.ic_system_update_24dp
                        title = context.getString(MR.strings.update_available_banner_title, pending.version)
                        summary = context.getString(MR.strings.update_available_banner_summary)
                        onClick {
                            AppUpdateNotifier.releasePageUrl = pending.releaseLink
                            NewUpdateDialogController(
                                pending.info,
                                pending.downloadLink,
                                pending.preRelease,
                                pending.downloadDigest,
                            ).showDialog(router)
                        }
                    } else {
                        iconRes = R.drawable.ic_refresh_24dp
                        titleMRes = MR.strings.check_for_updates
                        summary = context.getString(MR.strings.check_for_updates_summary)
                        onClick {
                            if (activity?.isOnline() == true) {
                                checkVersion()
                            } else {
                                activity?.toast(MR.strings.no_network_connection)
                            }
                        }
                    }
                }

                bindUpdatePref(preferences.pendingUpdateJson().get())
                preferences.pendingUpdateJson().changesIn(viewScope) { bindUpdatePref(it) }
            }
            switchPreference {
                bindTo(preferences.autoCheckAppUpdates())
                iconRes = R.drawable.ic_sync_24dp
                iconTint = tintColor
                titleMRes = MR.strings.auto_check_app_updates
                summary = context.getString(MR.strings.auto_check_app_updates_summary)
                onChange { value ->
                    if (value as Boolean) {
                        AppUpdateJob.setupTask(context)
                    } else {
                        AppUpdateJob.cancelTask(context)
                    }
                    true
                }
            }
            intListPreference(activity) {
                key = PreferenceKeys.shouldAutoUpdate
                iconRes = R.drawable.ic_system_update_24dp
                iconTint = tintColor
                titleMRes = MR.strings.app_update_behavior
                entriesRes = arrayOf(
                    MR.strings.update_behavior_ask,
                    MR.strings.over_wifi_only,
                    MR.strings.over_any_network,
                    MR.strings.dont_auto_update,
                )
                entryValues = listOf(
                    AppDownloadInstallJob.ASK,
                    AppDownloadInstallJob.ONLY_ON_UNMETERED,
                    AppDownloadInstallJob.ALWAYS,
                    AppDownloadInstallJob.NEVER,
                )
                defaultValue = AppDownloadInstallJob.ASK
                onChange { value ->
                    val mode = value as? Int
                    if (mode == AppDownloadInstallJob.ASK || mode == AppDownloadInstallJob.NEVER) {
                        AppDownloadInstallJob.stop(context)
                    }
                    true
                }
            }
        }

        preferenceCategory {
            titleMRes = MR.strings.github
            preference {
                key = "pref_github_repo"
                iconRes = R.drawable.ic_code_24dp
                iconTint = tintColor
                titleMRes = MR.strings.github_repository
                summary = context.getString(MR.strings.github_repository_summary)
                onClick { openUrl("https://github.com/$GITHUB_REPO") }
            }
            preference {
                key = "pref_github_releases"
                iconRes = R.drawable.ic_file_download_24dp
                iconTint = tintColor
                titleMRes = MR.strings.github_releases
                summary = context.getString(MR.strings.github_releases_summary)
                onClick { openUrl("https://github.com/$GITHUB_REPO/releases") }
            }
        }

        preferenceCategory {
            preference {
                key = "pref_oss"
                iconRes = R.drawable.ic_info_outline_24dp
                iconTint = tintColor
                titleMRes = MR.strings.open_source_licenses

                onClick {
                    router.pushController(AboutLicenseController().withFadeTransaction())
                }
            }
        }
    }

    private fun openUrl(url: String) {
        val activity = activity ?: return
        runCatching {
            activity.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        }
    }

    /**
     * Checks version and shows a user prompt if an update is available.
     */
    private fun checkVersion() {
        val activity = activity ?: return

        activity.toast(MR.strings.searching_for_updates)
        viewScope.launch {
            val result = try {
                updateChecker.checkForUpdate(activity, isUserPrompt = true, doExtrasAfterNewUpdate = false)
            } catch (error: Exception) {
                withContext(Dispatchers.Main) {
                    activity.toast(error.message)
                    Logger.e(error) { "Couldn't check new update" }
                }
            }
            when (result) {
                is AppUpdateResult.NewUpdate -> {
                    val body = result.release.info.orEmpty()
                    val url = result.release.downloadLink
                    val digest = result.release.downloadDigest
                    val isBeta = result.release.preRelease == true
                    preferences.lastPromptedUpdateVersion().set(result.release.version)

                    // Create confirmation window
                    withContext(Dispatchers.Main) {
                        AppUpdateNotifier.releasePageUrl = result.release.releaseLink
                        NewUpdateDialogController(body, url, isBeta, digest).showDialog(router)
                    }
                }
                is AppUpdateResult.NoNewUpdate -> {
                    withContext(Dispatchers.Main) {
                        activity.toast(MR.strings.no_new_updates_available)
                    }
                }
            }
        }
    }

    class NewUpdateDialogController(bundle: Bundle? = null) : DialogController(bundle) {

        constructor(body: String, url: String, isBeta: Boolean?, digest: String? = null) : this(
            Bundle().apply {
                putString(BODY_KEY, body)
                putString(URL_KEY, url)
                putBoolean(IS_BETA, isBeta == true)
                putString(DIGEST_KEY, digest)
            },
        )

        override fun onCreateDialog(savedViewState: Bundle?): Dialog {
            val releaseBody = (args.getString(BODY_KEY) ?: "")
                .replace("""---(\R|.)*Checksums(\R|.)*""".toRegex(), "")
            val info = Markwon.create(activity!!).toMarkdown(releaseBody)

            val isOnA12 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            val isBeta = args.getBoolean(IS_BETA, false)
            val downloadUrl = args.getString(URL_KEY).orEmpty()
            val downloadDigest = args.getString(DIGEST_KEY)
            val canDirectDownload = downloadUrl.isNotBlank() &&
                eu.kanade.tachiyomi.data.updater.isValidSha256Digest(downloadDigest)
            return activity!!.materialAlertDialog()
                .setTitle(
                    if (isBeta) {
                        MR.strings.new_beta_version_available
                    } else {
                        MR.strings.new_version_available
                    },
                )
                .setMessage(info)
                .setPositiveButton(
                    when {
                        !canDirectDownload -> MR.strings.release_page
                        isOnA12 -> MR.strings.update
                        else -> MR.strings.download
                    },
                ) { _, _ ->
                    if (canDirectDownload) {
                        applicationContext?.let {
                            AppDownloadInstallJob.start(it, downloadUrl, true, digest = downloadDigest)
                        }
                    } else {
                        AppUpdateNotifier.releasePageUrl?.let { releaseUrl ->
                            runCatching {
                                activity?.startActivity(Intent(Intent.ACTION_VIEW, releaseUrl.toUri()))
                            }
                        }
                    }
                }
                .setNegativeButton(MR.strings.ignore) { _, _ ->
                    applicationContext?.let { AppDownloadInstallJob.stop(it) }
                }
                .create()
        }

        override fun onAttach(view: View) {
            super.onAttach(view)
            (dialog?.findViewById(AR.id.message) as? TextView)?.movementMethod =
                LinkMovementMethod.getInstance()
        }

        companion object {
            const val BODY_KEY = "NewUpdateDialogController.body"
            const val URL_KEY = "NewUpdateDialogController.key"
            const val IS_BETA = "NewUpdateDialogController.is_beta"
            const val DIGEST_KEY = "NewUpdateDialogController.digest"
        }
    }

    companion object {
        fun getFormattedBuildTime(dateFormat: DateFormat): String {
            try {
                val patterns = listOf(
                    "yyyy-MM-dd'T'HH:mm:ss'Z'",
                    "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                    "yyyy-MM-dd'T'HH:mm:ss.SSS",
                    "yyyy-MM-dd'T'HH:mm:ss",
                )
                val buildTime = patterns.firstNotNullOfOrNull { pattern ->
                    runCatching {
                        SimpleDateFormat(pattern, Locale.getDefault()).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                            isLenient = false
                        }.parse(BuildConfig.BUILD_TIME)
                    }.getOrNull()
                } ?: return BuildConfig.BUILD_TIME

                return buildTime.toTimestampString(dateFormat)
            } catch (e: ParseException) {
                return BuildConfig.BUILD_TIME
            }
        }
    }
}
