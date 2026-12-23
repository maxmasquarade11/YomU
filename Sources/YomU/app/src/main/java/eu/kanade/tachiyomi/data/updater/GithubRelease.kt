package eu.kanade.tachiyomi.data.updater

import android.os.Build
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Release object.
 * Contains information about the latest release from GitHub.
 *
 * @param version version of latest release.
 * @param info log of latest release.
 * @param assets assets of latest release.
 */
@Serializable
data class GithubRelease(
    @SerialName("tag_name") val version: String,
    @SerialName("body") val info: String? = null,
    @SerialName("html_url") val releaseLink: String,
    @SerialName("prerelease") val preRelease: Boolean?,
    @SerialName("assets") private val assets: List<Assets>,
) {

    /**
     * Get download link of latest release from the assets.
     * Prefers an APK matching the device's primary ABI, falling back to universal, then first APK.
     */
    val downloadLink: String
        get() = selectDownloadLink(Build.SUPPORTED_ABIS)

    fun selectDownloadLink(supportedAbis: Array<String>): String {
        val apkAssets = assets.filter { it.downloadLink.endsWith(".apk", ignoreCase = true) }
        for (abi in supportedAbis) {
            val match = apkAssets.firstOrNull {
                it.downloadLink.contains(abi, ignoreCase = true)
            }
            if (match != null) return match.downloadLink
        }
        val apkAsset = apkAssets.firstOrNull {
            it.downloadLink.contains("universal", ignoreCase = true)
        } ?: apkAssets.firstOrNull()
        return apkAsset?.downloadLink.orEmpty()
    }

    /**
     * Assets class containing download url.
     * @param downloadLink download url.
     */
    @Serializable
    data class Assets(@SerialName("browser_download_url") val downloadLink: String)
}
