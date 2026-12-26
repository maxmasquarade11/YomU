package eu.kanade.tachiyomi.data.updater

import android.os.Build
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File
import java.security.MessageDigest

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

    val downloadDigest: String?
        get() = selectAsset(Build.SUPPORTED_ABIS)?.digest

    fun selectDownloadLink(supportedAbis: Array<String>): String =
        selectAsset(supportedAbis)?.downloadLink.orEmpty()

    fun selectAsset(supportedAbis: Array<String>): Assets? {
        val apkAssets = assets.filter { it.downloadLink.endsWith(".apk", ignoreCase = true) }
        for (abi in supportedAbis) {
            val match = apkAssets.firstOrNull { asset ->
                val fileName = asset.downloadLink.substringAfterLast('/')
                val detectedAbis = ABI_TOKEN_REGEX.findAll(fileName)
                    .map { it.groupValues[2].lowercase() }
                    .toSet()
                abi.lowercase() in detectedAbis
            }
            if (match != null) return match
        }
        return apkAssets.firstOrNull {
            it.downloadLink.contains("universal", ignoreCase = true)
        } ?: apkAssets.firstOrNull()
    }

    companion object {
        // Order longer tokens before prefixes (x86_64 before x86, armeabi-v7a before armeabi).
        private val ABI_TOKEN_REGEX = Regex(
            """(^|[-_.])(arm64-v8a|armeabi-v7a|x86_64|armeabi|x86)(?=$|[-_.])""",
            RegexOption.IGNORE_CASE,
        )
    }

    /**
     * Assets class containing download url and optional SHA-256 digest (e.g. "sha256:<hex>").
     * @param downloadLink download url.
     */
    @Serializable
    data class Assets(
        @SerialName("browser_download_url") val downloadLink: String,
        @SerialName("digest") val digest: String? = null,
    )
}

internal fun isValidSha256Digest(expectedDigest: String?): Boolean {
    if (expectedDigest.isNullOrBlank()) return false
    val expectedHex = expectedDigest.trim().removePrefix("sha256:").removePrefix("SHA256:").lowercase()
    return expectedHex.length == 64 && expectedHex.all { it in '0'..'9' || it in 'a'..'f' }
}

internal fun verifySha256Digest(file: File, expectedDigest: String?): Boolean {
    if (!isValidSha256Digest(expectedDigest)) return false
    val expectedHex = expectedDigest!!.trim().removePrefix("sha256:").removePrefix("SHA256:").lowercase()
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            digest.update(buffer, 0, read)
        }
    }
    val actualHex = digest.digest().joinToString("") { "%02x".format(it) }
    return actualHex == expectedHex
}
