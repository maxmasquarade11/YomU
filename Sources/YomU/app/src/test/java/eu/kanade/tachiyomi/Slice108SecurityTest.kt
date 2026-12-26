package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.data.updater.isAllowedUpdateUrl
import org.junit.jupiter.api.Assertions.assertFalse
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
}
