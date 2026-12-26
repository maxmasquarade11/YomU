package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.data.backup.create.creators.isSensitiveSourcePreferenceKey
import eu.kanade.tachiyomi.data.backup.formatBackupExtensionReposPreview
import eu.kanade.tachiyomi.data.backup.models.BackupExtensionRepo
import eu.kanade.tachiyomi.data.backup.restore.isValidBackupExtensionRepo
import eu.kanade.tachiyomi.data.backup.restore.restorers.isProtectedBackupPreferenceKey
import eu.kanade.tachiyomi.data.backup.restore.restorers.isValidSourcePreferenceFileKey
import eu.kanade.tachiyomi.data.download.legacySourceDirNameForLookup
import eu.kanade.tachiyomi.data.preference.PreferenceKeys
import eu.kanade.tachiyomi.data.updater.isAllowedUpdateUrl
import eu.kanade.tachiyomi.extension.api.resolvePinnedSigningKey
import eu.kanade.tachiyomi.extension.parseShizukuSessionId
import eu.kanade.tachiyomi.source.isSafeLocalSegment
import eu.kanade.tachiyomi.ui.security.isLockTimerExpired
import yokai.core.redactSensitiveLogLines
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class Slice108SecurityTest {

    @Test
    fun isAllowedUpdateUrlAllowsOnlyOfficialGitHubReleaseOrigins() {
        assertTrue(isAllowedUpdateUrl("https://github.com/maxmasquarade11/YomU/releases/download/v1.0.8/YomU-1.0.8-arm64-v8a.apk"))
        assertTrue(isAllowedUpdateUrl("https://objects.githubusercontent.com/github-production-release-asset-2e65be/123"))
        assertTrue(isAllowedUpdateUrl("https://release-assets.githubusercontent.com/github-production-release-asset/123"))

        assertFalse(isAllowedUpdateUrl("http://github.com/maxmasquarade11/YomU/releases/download/v1.0.8/app.apk"))
        assertFalse(isAllowedUpdateUrl("https://github.com/attacker/YomU/releases/download/v1.0.8/evil.apk"))
        assertFalse(isAllowedUpdateUrl("https://attacker.invalid/evil.apk"))
        assertFalse(isAllowedUpdateUrl("not-a-url"))
    }

    @Test
    fun resolvePinnedSigningKeyEnforcesPinnedKeyAndRejectsConflicts() {
        val pinned = "9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2"
        val other = "1111111111111111111111111111111111111111111111111111111111111111"

        assertEquals(pinned, resolvePinnedSigningKey(pinned, pinned.uppercase()))
        assertEquals(pinned, resolvePinnedSigningKey(pinned, null))
        assertEquals(pinned, resolvePinnedSigningKey(pinned, "  "))
        assertNull(resolvePinnedSigningKey(pinned, other))
        assertEquals(other, resolvePinnedSigningKey(null, other))
        assertEquals(other, resolvePinnedSigningKey("NOFINGERPRINT", other))
        assertNull(resolvePinnedSigningKey("", " "))
    }

    @Test
    fun backupKeyValidationProtectsSecurityPrefsAndAllowsBenignAuthorKey() {
        assertTrue(isValidSourcePreferenceFileKey("source_123456"))
        assertTrue(isValidSourcePreferenceFileKey("source_-42"))
        assertFalse(isValidSourcePreferenceFileKey("oauth_pending_state"))
        assertFalse(isValidSourcePreferenceFileKey("app.yomu_preferences"))
        assertFalse(isValidSourcePreferenceFileKey("../source_1"))

        assertTrue(isProtectedBackupPreferenceKey("trust_builtin_keiyoushi"))
        assertTrue(isProtectedBackupPreferenceKey("secure_screen_v2"))
        assertTrue(isProtectedBackupPreferenceKey("extension_installer"))
        assertTrue(isProtectedBackupPreferenceKey(PreferenceKeys.autoCheckAppUpdates))
        assertTrue(isProtectedBackupPreferenceKey(PreferenceKeys.shouldAutoUpdate))
        assertTrue(isProtectedBackupPreferenceKey(PreferenceKeys.dohProvider))

        assertFalse(isSensitiveSourcePreferenceKey("author"))
        assertFalse(isSensitiveSourcePreferenceKey("author_filter"))
        assertFalse(isSensitiveSourcePreferenceKey("default_author_sort"))
        assertFalse(isSensitiveSourcePreferenceKey("sort_order"))
        assertFalse(isSensitiveSourcePreferenceKey("preferred_quality"))
        assertFalse(isSensitiveSourcePreferenceKey("base_url"))

        val sensitiveKeys = listOf(
            "authtoken",
            "accesstoken",
            "sessionid",
            "cookies",
            "tokens",
            "apiKey",
            "private_key",
            "access_key",
            "bearer",
            "jwt",
            "oauth",
            "authorization",
            "password",
            "passwd",
            "secret",
            "credential",
            "auth",
            "user_auth",
            "authToken",
            "userPassword",
            "auth_token",
            "session_id",
            "api_key",
        )
        sensitiveKeys.forEach { key ->
            assertTrue(isSensitiveSourcePreferenceKey(key), "Expected sensitive key to be excluded: $key")
        }

        val validFp = "9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2"
        assertTrue(isValidBackupExtensionRepo("https://example.com/repo", validFp))
        assertFalse(isValidBackupExtensionRepo("http://example.com/repo", validFp))
        assertFalse(isValidBackupExtensionRepo("https://example.com/repo", "short"))
    }

    @Test
    fun isSafeLocalSegmentBlocksPathTraversalAndSeparators() {
        assertTrue(isSafeLocalSegment("One Piece"))
        assertTrue(isSafeLocalSegment("Chapter 01.cbz"))
        assertFalse(isSafeLocalSegment(""))
        assertFalse(isSafeLocalSegment("  "))
        assertFalse(isSafeLocalSegment("."))
        assertFalse(isSafeLocalSegment(".."))
        assertFalse(isSafeLocalSegment("../secret"))
        assertFalse(isSafeLocalSegment("dir/file"))
        assertFalse(isSafeLocalSegment("dir\\file"))
        assertFalse(isSafeLocalSegment("file\u0000name"))
    }

    @Test
    fun isLockTimerExpiredHandlesImmediateTimeoutAndClockRollback() {
        assertTrue(isLockTimerExpired(nowMs = 1_000L, lastUnlockMs = 1_000L, lockAfterMinutes = 0))
        assertTrue(isLockTimerExpired(nowMs = 999L, lastUnlockMs = 1_000L, lockAfterMinutes = 5))
        assertFalse(isLockTimerExpired(nowMs = 1_000L + 4 * 60_000L, lastUnlockMs = 1_000L, lockAfterMinutes = 5))
        assertTrue(isLockTimerExpired(nowMs = 1_000L + 5 * 60_000L, lastUnlockMs = 1_000L, lockAfterMinutes = 5))
    }

    @Test
    fun redactSensitiveLogLinesMasksHeadersFragmentsBearersAndJsonSecrets() {
        val sample = """
            GET https://example.com/api?token=abc123&page=1
            Callback yokai://anilist-auth#access_token=secretFrag&token_type=Bearer
            Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig
            Set-Cookie: sid=xyz999; HttpOnly
            X-Api-Key: topsecretkey
            auth=Bearer standAloneToken123
            body={"access_token":"jsonSecret","ok":true}
            code=oauthCode456
        """.trimIndent()

        val redacted = redactSensitiveLogLines(sample)
        assertFalse(redacted.contains("abc123"))
        assertFalse(redacted.contains("secretFrag"))
        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(redacted.contains("xyz999"))
        assertFalse(redacted.contains("topsecretkey"))
        assertFalse(redacted.contains("standAloneToken123"))
        assertFalse(redacted.contains("jsonSecret"))
        assertFalse(redacted.contains("oauthCode456"))
    }

    @Test
    fun parseShizukuSessionIdAcceptsOnlyNumericIds() {
        assertEquals("12345", parseShizukuSessionId("Success: created install session [12345]"))
        assertNull(parseShizukuSessionId("Success [123; rm -rf /]"))
        assertNull(parseShizukuSessionId("Failure [INSTALL_FAILED_INTERNAL_ERROR]"))
        assertNull(parseShizukuSessionId("no brackets"))
    }

    @Test
    fun formatBackupExtensionReposPreviewIncludesUrlsAndMissingFingerprintLabel() {
        val validFp = "9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2"
        val preview = formatBackupExtensionReposPreview(
            repos = listOf(
                BackupExtensionRepo(
                    baseUrl = "https://example.com/repo",
                    name = "Example Repo",
                    signingKeyFingerprint = validFp,
                ),
                BackupExtensionRepo(
                    baseUrl = "https://missing-key.example/repo",
                    name = "  ",
                    signingKeyFingerprint = "   ",
                ),
            ),
            missingFingerprintLabel = "missing (will be skipped)",
        )
        assertTrue(preview.contains("- Example Repo (https://example.com/repo)"))
        assertTrue(preview.contains("SHA-256: $validFp"))
        assertTrue(preview.contains("- https://missing-key.example/repo"))
        assertTrue(preview.contains("SHA-256: missing (will be skipped)"))
    }

    @Test
    fun legacySourceDirNameForLookupAllowsSafeLegacyCharsAndBlocksTraversal() {
        assertNull(legacySourceDirNameForLookup("MangaDex (EN)", "MangaDex (EN)"))
        assertEquals(
            "Source: Name (EN)",
            legacySourceDirNameForLookup("Source: Name (EN)", "Source_ Name (EN)"),
        )
        assertEquals(
            "Manga? (RU)",
            legacySourceDirNameForLookup("Manga? (RU)", "Manga_ (RU)"),
        )
        assertEquals(
            "Source* \"Test\".",
            legacySourceDirNameForLookup("Source* \"Test\".", "Source_ _Test_"),
        )

        val unsafeNames = listOf(
            "",
            "   ",
            ".",
            "..",
            "../secret",
            "a/b",
            "a\\b",
            "foo..bar",
            "bad\u0000name",
        )
        unsafeNames.forEach { unsafe ->
            assertNull(
                legacySourceDirNameForLookup(unsafe, "sanitized"),
                "Expected unsafe legacy segment to be rejected: $unsafe",
            )
        }
    }
}
