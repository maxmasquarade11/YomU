package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.data.updater.isAllowedUpdateUrl
import eu.kanade.tachiyomi.extension.api.resolvePinnedSigningKey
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
}
