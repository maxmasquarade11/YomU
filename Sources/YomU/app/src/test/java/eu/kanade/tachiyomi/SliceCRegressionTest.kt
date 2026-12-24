package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.extension.api.deduplicateExtensions
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.extension.util.isNsfwExtensionMetadata
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SliceCRegressionTest {

    @Test
    fun `isNsfwExtensionMetadata supports legacy flag and tachiyomix contentWarning`() {
        assertTrue(isNsfwExtensionMetadata(legacyNsfwInt = 1, contentWarning = null))
        assertTrue(isNsfwExtensionMetadata(legacyNsfwInt = 0, contentWarning = "NSFW"))
        assertTrue(isNsfwExtensionMetadata(legacyNsfwInt = 0, contentWarning = "mixed"))
        assertFalse(isNsfwExtensionMetadata(legacyNsfwInt = 0, contentWarning = "SAFE"))
        assertFalse(isNsfwExtensionMetadata(legacyNsfwInt = 0, contentWarning = "UNSPECIFIED"))
        assertFalse(isNsfwExtensionMetadata(legacyNsfwInt = 0, contentWarning = null))
    }

    @Test
    fun `deduplicateExtensions keeps highest versionCode per package`() {
        fun ext(pkg: String, code: Long, repo: String) = Extension.Available(
            name = pkg,
            pkgName = pkg,
            versionName = "1.4.$code",
            versionCode = code,
            libVersion = 1.4,
            lang = "en",
            isNsfw = false,
            sources = emptyList(),
            apkName = "https://example.com/$pkg-$code.apk",
            iconUrl = "",
            repoUrl = repo,
        )

        val result = deduplicateExtensions(
            listOf(
                ext("eu.kanade.a", 10L, "https://repo1.example"),
                ext("eu.kanade.a", 15L, "https://repo2.example"),
                ext("eu.kanade.b", 3L, "https://repo1.example"),
                ext("eu.kanade.a", 12L, "https://repo3.example"),
            ),
        )

        assertEquals(2, result.size)
        val a = result.first { it.pkgName == "eu.kanade.a" }
        assertEquals(15L, a.versionCode)
        assertEquals("https://repo2.example", a.repoUrl)
        assertTrue(result.any { it.pkgName == "eu.kanade.b" && it.versionCode == 3L })
    }
}
