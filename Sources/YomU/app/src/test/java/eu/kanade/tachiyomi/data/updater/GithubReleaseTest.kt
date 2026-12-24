package eu.kanade.tachiyomi.data.updater

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class GithubReleaseTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `Deserializes release with null body`() {
        val raw = """
            {
              "tag_name": "v1.0.3",
              "body": null,
              "html_url": "https://github.com/maxmasquarade11/YomU/releases/tag/v1.0.3",
              "prerelease": false,
              "assets": [
                {
                  "browser_download_url": "https://github.com/maxmasquarade11/YomU/releases/download/v1.0.3/YomU-1.0.3-universal.apk"
                }
              ]
            }
        """.trimIndent()

        val release = json.decodeFromString<GithubRelease>(raw)
        assertEquals("v1.0.3", release.version)
        assertNull(release.info)
        assertEquals(
            "https://github.com/maxmasquarade11/YomU/releases/download/v1.0.3/YomU-1.0.3-universal.apk",
            release.selectDownloadLink(arrayOf("arm64-v8a")),
        )
    }

    @Test
    fun `Prefers matching ABI then universal then first apk`() {
        val release = GithubRelease(
            version = "v1.0.3",
            info = "notes",
            releaseLink = "https://example.com/release",
            preRelease = false,
            assets = listOf(
                GithubRelease.Assets("https://example.com/YomU-1.0.3-armeabi-v7a.apk"),
                GithubRelease.Assets("https://example.com/YomU-1.0.3-universal.apk"),
                GithubRelease.Assets("https://example.com/YomU-1.0.3-arm64-v8a.apk"),
                GithubRelease.Assets("https://example.com/checksums.txt"),
            ),
        )

        assertEquals(
            "https://example.com/YomU-1.0.3-arm64-v8a.apk",
            release.selectDownloadLink(arrayOf("arm64-v8a", "armeabi-v7a")),
        )
        assertEquals(
            "https://example.com/YomU-1.0.3-universal.apk",
            release.selectDownloadLink(arrayOf("x86_64")),
        )

        val noUniversal = GithubRelease(
            version = "v1.0.3",
            info = null,
            releaseLink = "https://example.com/release",
            preRelease = false,
            assets = listOf(
                GithubRelease.Assets("https://example.com/notes.txt"),
                GithubRelease.Assets("https://example.com/YomU-1.0.3-armeabi-v7a.apk"),
            ),
        )
        assertEquals(
            "https://example.com/YomU-1.0.3-armeabi-v7a.apk",
            noUniversal.selectDownloadLink(arrayOf("x86_64")),
        )
    }

    @Test
    fun `Matches ABI as exact filename token and handles underscore and empty assets`() {
        val x8664Only = GithubRelease(
            version = "v1.0.4",
            info = null,
            releaseLink = "https://example.com/release",
            preRelease = false,
            assets = listOf(
                GithubRelease.Assets("https://example.com/YomU-1.0.4-x86_64.apk"),
                GithubRelease.Assets("https://example.com/YomU-1.0.4-universal.apk"),
            ),
        )
        assertEquals(
            "https://example.com/YomU-1.0.4-universal.apk",
            x8664Only.selectDownloadLink(arrayOf("x86")),
        )

        val armv7Only = GithubRelease(
            version = "v1.0.4",
            info = null,
            releaseLink = "https://example.com/release",
            preRelease = false,
            assets = listOf(
                GithubRelease.Assets("https://example.com/YomU-1.0.4-armeabi-v7a.apk"),
                GithubRelease.Assets("https://example.com/YomU-1.0.4-universal.apk"),
            ),
        )
        assertEquals(
            "https://example.com/YomU-1.0.4-universal.apk",
            armv7Only.selectDownloadLink(arrayOf("armeabi")),
        )

        val underscoreAsset = GithubRelease(
            version = "v1.0.4",
            info = null,
            releaseLink = "https://example.com/release",
            preRelease = false,
            assets = listOf(
                GithubRelease.Assets("https://example.com/YomU_universal_release.apk"),
                GithubRelease.Assets("https://example.com/YomU_arm64-v8a_release.apk"),
            ),
        )
        assertEquals(
            "https://example.com/YomU_arm64-v8a_release.apk",
            underscoreAsset.selectDownloadLink(arrayOf("arm64-v8a")),
        )

        val emptyAssets = GithubRelease(
            version = "v1.0.4",
            info = null,
            releaseLink = "https://example.com/release",
            preRelease = false,
            assets = emptyList(),
        )
        assertEquals("", emptyAssets.selectDownloadLink(arrayOf("arm64-v8a")))
    }
}
