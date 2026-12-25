package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.extension.api.parseIndexJsonV2
import eu.kanade.tachiyomi.extension.util.isNsfwExtensionMetadata
import eu.kanade.tachiyomi.extension.util.parseExtensionLibVersion
import eu.kanade.tachiyomi.extension.util.verifyExtensionSigner
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class Slice106Stage2Test {

    @Test
    fun `isNsfwExtensionMetadata handles integer and string tachiyomix contentWarning`() {
        assertFalse(isNsfwExtensionMetadata(0, 0))
        assertTrue(isNsfwExtensionMetadata(0, 1))
        assertTrue(isNsfwExtensionMetadata(0, 2))
        assertFalse(isNsfwExtensionMetadata(0, "SAFE"))
        assertTrue(isNsfwExtensionMetadata(0, "MIXED"))
        assertTrue(isNsfwExtensionMetadata(0, "NSFW"))
        assertTrue(isNsfwExtensionMetadata(0, "CONTENT_WARNING_MIXED"))
        assertTrue(isNsfwExtensionMetadata(0, "CONTENT_WARNING_NSFW"))
        assertTrue(isNsfwExtensionMetadata(1, null))
        assertFalse(isNsfwExtensionMetadata(0, null))
    }

    @Test
    fun `parseExtensionLibVersion handles float, string, and fallback versionName`() {
        assertEquals(1.6, parseExtensionLibVersion(1.6f, "1.4.1"))
        assertEquals(1.6, parseExtensionLibVersion("1.6", "1.4.1"))
        assertEquals(1.5, parseExtensionLibVersion(null, "1.5.22"))
        assertEquals(1.6, parseExtensionLibVersion("bad", "1.6.37"))
    }

    @Test
    fun `parseIndexJsonV2 decodes signingKey, filters nag entries, and reads contentWarning`() {
        val raw = """
            {
              "name": "Keiyoushi",
              "badgeLabel": "KEI",
              "signingKey": "9ADD655A",
              "extensionList": {
                "extensions": [
                  {
                    "name": "Sample",
                    "packageName": "eu.kanade.tachiyomi.extension.en.sample",
                    "resources": {
                      "apkUrl": "https://example.com/sample.apk",
                      "iconUrl": "https://example.com/sample.png"
                    },
                    "extensionLib": "1.6",
                    "versionCode": "106001",
                    "versionName": "1.6.1",
                    "contentWarning": "CONTENT_WARNING_MIXED",
                    "sources": [
                      { "id": "42", "name": "Sample", "language": "en", "homeUrl": "https://example.com" }
                    ]
                  },
                  {
                    "name": "Nag",
                    "packageName": "eu.kanade.tachiyomi.extension.nag",
                    "resources": { "apkUrl": "https://example.com/nag.apk", "iconUrl": "" },
                    "extensionLib": "1.6",
                    "versionCode": 1,
                    "versionName": "1.6.0",
                    "sources": []
                  }
                ]
              }
            }
        """.trimIndent()

        val result = parseIndexJsonV2(raw, "https://repo.example.com", Json { ignoreUnknownKeys = true })
        assertEquals(1, result.size)
        val ext = result.first()
        assertEquals("9ADD655A", ext.signingKey)
        assertEquals(1.6, ext.libVersion)
        assertEquals(106001L, ext.versionCode)
        assertTrue(ext.isNsfw)
        assertEquals("en", ext.lang)
    }

    @Test
    fun `verifyExtensionSigner checks case-insensitive match and rejects mismatch or unsigned`() {
        assertTrue(verifyExtensionSigner(null, null))
        assertTrue(verifyExtensionSigner(listOf("abc123"), ""))
        assertFalse(verifyExtensionSigner(null, "abc123"))
        assertFalse(verifyExtensionSigner(emptyList(), "abc123"))
        assertTrue(verifyExtensionSigner(listOf("ABC123"), "abc123"))
        assertFalse(verifyExtensionSigner(listOf("deadbeef"), "abc123"))
    }
}
