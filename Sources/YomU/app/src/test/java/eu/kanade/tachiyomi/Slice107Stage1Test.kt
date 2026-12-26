package eu.kanade.tachiyomi

import androidx.biometric.BiometricManager
import eu.kanade.tachiyomi.data.backup.create.creators.isSensitiveSourcePreferenceKey
import eu.kanade.tachiyomi.data.backup.restore.restorers.isProtectedBackupPreferenceKey
import eu.kanade.tachiyomi.data.updater.isValidSha256Digest
import eu.kanade.tachiyomi.ui.security.shouldDisableBiometricsForStatus
import eu.kanade.tachiyomi.ui.setting.track.PendingOAuth
import eu.kanade.tachiyomi.ui.setting.track.shouldClearPendingOAuthState
import eu.kanade.tachiyomi.util.redactSensitiveLogLines
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class Slice107Stage1Test {

    @Test
    fun `isValidSha256Digest requires 64 hex chars with optional sha256 prefix`() {
        val hex = "a1".repeat(32)
        assertTrue(isValidSha256Digest(hex))
        assertTrue(isValidSha256Digest("sha256:$hex"))
        assertTrue(isValidSha256Digest("SHA256:${hex.uppercase()}"))
        assertFalse(isValidSha256Digest(null))
        assertFalse(isValidSha256Digest(""))
        assertFalse(isValidSha256Digest("   "))
        assertFalse(isValidSha256Digest("sha256:abcd"))
        assertFalse(isValidSha256Digest("z".repeat(64)))
    }

    @Test
    fun `shouldDisableBiometricsForStatus ignores transient unavailability`() {
        assertTrue(shouldDisableBiometricsForStatus(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED))
        assertTrue(shouldDisableBiometricsForStatus(BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE))
        assertTrue(shouldDisableBiometricsForStatus(BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED))
        assertFalse(shouldDisableBiometricsForStatus(BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE))
        assertFalse(shouldDisableBiometricsForStatus(BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED))
    }

    @Test
    fun `protected and sensitive backup preference filters catch update state and source secrets`() {
        assertTrue(isProtectedBackupPreferenceKey("pending_update_json"))
        assertTrue(isProtectedBackupPreferenceKey("last_app_check"))
        assertTrue(isProtectedBackupPreferenceKey("last_prompted_update_version"))
        assertTrue(isProtectedBackupPreferenceKey("alt_source_update_hints_json"))
        assertFalse(isProtectedBackupPreferenceKey("library_columns_portrait"))

        assertTrue(isSensitiveSourcePreferenceKey("user_password"))
        assertTrue(isSensitiveSourcePreferenceKey("auth_token"))
        assertTrue(isSensitiveSourcePreferenceKey("sessionCookie"))
        assertTrue(isSensitiveSourcePreferenceKey("api_key"))
        assertTrue(isSensitiveSourcePreferenceKey("client_secret"))
        assertFalse(isSensitiveSourcePreferenceKey("preferred_quality"))
        assertFalse(isSensitiveSourcePreferenceKey("base_url"))
    }

    @Test
    fun `shouldClearPendingOAuthState keeps live state on mismatch and clears on match or expiry`() {
        val now = 1_000_000L
        val pending = PendingOAuth(state = "expected", createdAtMs = now - 1_000L)

        assertFalse(shouldClearPendingOAuthState(pending, isValid = false, nowMs = now))
        assertTrue(shouldClearPendingOAuthState(pending, isValid = true, nowMs = now))
        assertTrue(shouldClearPendingOAuthState(null, isValid = false, nowMs = now))
        assertTrue(shouldClearPendingOAuthState(pending, isValid = false, nowMs = now + 11 * 60_000L))
    }

    @Test
    fun `redactSensitiveLogLines masks query strings headers and token parameters`() {
        val raw = "GET https://api.example.com/v1/auth?code=abc123&state=xyz\n" +
            "Authorization: Bearer topsecretvalue\n" +
            "Cookie: sid=mycookie; theme=dark\n" +
            "access_token=tok123&other=ok"
        val redacted = redactSensitiveLogLines(raw)

        assertEquals(
            "GET https://api.example.com/v1/auth?<redacted>\n" +
                "Authorization: <redacted>\n" +
                "Cookie: <redacted>\n" +
                "access_token=<redacted>&other=ok",
            redacted,
        )
    }
}
