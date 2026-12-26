package eu.kanade.tachiyomi.data.updater

import android.content.Context
import android.os.Build
import androidx.annotation.VisibleForTesting
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.parseAs
import eu.kanade.tachiyomi.util.system.localeContext
import eu.kanade.tachiyomi.util.system.withIOContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Headers
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.base.models.Version
import java.util.Date
import java.util.concurrent.TimeUnit

class AppUpdateChecker(
    private val json: Json = Injekt.get(),
    private val networkService: NetworkHelper = Injekt.get(),
    private val preferences: PreferencesHelper = Injekt.get(),
) {

    suspend fun checkForUpdate(
        context: Context,
        isUserPrompt: Boolean = false,
        doExtrasAfterNewUpdate: Boolean = true,
    ): AppUpdateResult {
        val nowMs = Date().time
        if (!shouldCheckForUpdatesNow(
                nowMs = nowMs,
                lastCheckMs = preferences.lastAppCheck().get(),
                minIntervalMs = TimeUnit.HOURS.toMillis(12),
                isUserPrompt = isUserPrompt,
            )
        ) {
            return AppUpdateResult.NoNewUpdate
        }

        return withIOContext {
            val result = with(json) {
                if (preferences.checkForBetas().get()) {
                    networkService.client
                        .newCall(GET("https://api.github.com/repos/$GITHUB_REPO/releases", githubHeaders(API_ACCEPT)))
                        .await()
                        .parseAs<List<GithubRelease>>(json)
                        .let { githubReleases ->
                            val releases = githubReleases.take(10).filter { isNewVersion(it.version) }
                            val release = releases.maxWithOrNull { r1, r2 ->
                                when {
                                    r1.version == r2.version -> 0
                                    isNewVersion(r2.version, r1.version) -> -1
                                    else -> 1
                                }
                            }
                            preferences.lastAppCheck().set(Date().time)

                            if (release != null) {
                                AppUpdateResult.NewUpdate(release)
                            } else {
                                AppUpdateResult.NoNewUpdate
                            }
                        }
                } else {
                    networkService.client
                        .newCall(GET("https://api.github.com/repos/$GITHUB_REPO/releases/latest", githubHeaders(API_ACCEPT)))
                        .await()
                        .parseAs<GithubRelease>(json)
                        .let {
                            preferences.lastAppCheck().set(Date().time)

                            if (isNewVersion(it.version)) {
                                AppUpdateResult.NewUpdate(it)
                            } else {
                                AppUpdateResult.NoNewUpdate
                            }
                        }
                }
            }

            if (result is AppUpdateResult.NewUpdate) {
                val pending = PendingAppUpdate(
                    version = result.release.version,
                    info = result.release.info.orEmpty(),
                    downloadLink = result.release.downloadLink,
                    releaseLink = result.release.releaseLink,
                    downloadDigest = result.release.downloadDigest,
                    preRelease = result.release.preRelease == true,
                )
                preferences.pendingUpdateJson().set(json.encodeToString(pending))

                if (doExtrasAfterNewUpdate) {
                    val autoMode = preferences.appShouldAutoUpdate().get()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        (autoMode == AppDownloadInstallJob.ALWAYS || autoMode == AppDownloadInstallJob.ONLY_ON_UNMETERED) &&
                        isValidSha256Digest(result.release.downloadDigest)
                    ) {
                        AppDownloadInstallJob.start(context, null, false, waitUntilIdle = true)
                    }
                    AppUpdateNotifier(context.localeContext).promptUpdate(result.release)
                }
            } else {
                preferences.pendingUpdateJson().set("")
            }

            result
        }
    }

    @VisibleForTesting
    fun isNewVersion(newVersion: String, currentVersion: String = BuildConfig.VERSION_NAME): Boolean =
        try {
            Version.parse(newVersion) > Version.parse(currentVersion)
        } catch (e: IllegalArgumentException) {
            false
        }
}

val RELEASE_TAG: String by lazy {
    if (BuildConfig.NIGHTLY) {
        "r${BuildConfig.COMMIT_COUNT}"
    } else {
        "v${BuildConfig.VERSION_NAME}"
    }
}

val GITHUB_REPO: String = "maxmasquarade11/YomU"

const val API_ACCEPT: String = "application/vnd.github+json"
const val DOWNLOAD_ACCEPT: String = "application/octet-stream"

internal fun githubHeaders(accept: String): Headers = Headers.Builder()
    .add("Accept", accept)
    .add("X-GitHub-Api-Version", "2022-11-28")
    .build()
