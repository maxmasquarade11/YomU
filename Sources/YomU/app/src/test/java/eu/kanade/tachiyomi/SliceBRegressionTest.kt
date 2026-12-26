package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.data.updater.verifySha256Digest
import eu.kanade.tachiyomi.ui.setting.track.PendingOAuth
import eu.kanade.tachiyomi.ui.setting.track.validateOAuthState
import eu.kanade.tachiyomi.util.storage.readByteArrayLimited
import okio.Buffer
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import yokai.presentation.webview.shouldForwardSourceHeaders
import java.io.File
import java.io.IOException
import java.security.MessageDigest

class SliceBRegressionTest {

    @Test
    fun `validateOAuthState enforces matching non-expired pending state`() {
        val now = 1_000_000L
        val pending = PendingOAuth(state = "abc123", createdAtMs = now - 5_000L)

        assertTrue(validateOAuthState(pending, "abc123", requireStateParam = true, nowMs = now))
        assertFalse(validateOAuthState(pending, null, requireStateParam = true, nowMs = now))
        assertFalse(validateOAuthState(pending, "wrong", requireStateParam = true, nowMs = now))
        assertFalse(validateOAuthState(null, "abc123", requireStateParam = true, nowMs = now))
        assertFalse(validateOAuthState(pending, "abc123", requireStateParam = true, nowMs = now + 11 * 60_000L))

        // Implicit flow (AniList): missing state allowed only with active pending session, wrong state rejected.
        assertTrue(validateOAuthState(pending, null, requireStateParam = false, nowMs = now))
        assertFalse(validateOAuthState(pending, "wrong", requireStateParam = false, nowMs = now))
        assertFalse(validateOAuthState(null, null, requireStateParam = false, nowMs = now))
    }

    @Test
    fun `shouldForwardSourceHeaders allows only same-host main-frame GET`() {
        val headers = mapOf("Cookie" to "sid=1")

        assertTrue(shouldForwardSourceHeaders("https://example.org/manga/1", "https://example.org/home", true, "GET", headers))
        assertFalse(shouldForwardSourceHeaders("http://example.org/manga/1", "https://example.org/home", true, "GET", headers))
        assertFalse(shouldForwardSourceHeaders("https://example.org:8443/manga/1", "https://example.org/home", true, "GET", headers))
        assertFalse(shouldForwardSourceHeaders("https://evil.example/track", "https://example.org/home", true, "GET", headers))
        assertFalse(shouldForwardSourceHeaders("https://example.org/ad", "https://example.org/home", false, "GET", headers))
        assertFalse(shouldForwardSourceHeaders("https://example.org/login", "https://example.org/home", true, "POST", headers))
        assertFalse(shouldForwardSourceHeaders("https://example.org/home", "https://example.org/home", true, "GET", emptyMap()))
    }

    @Test
    fun `readByteArrayLimited enforces exact byte cap`() {
        val payload = "hello world".toByteArray()

        assertArrayEquals(payload, Buffer().write(payload).readByteArrayLimited(payload.size.toLong()))
        assertArrayEquals(payload, Buffer().write(payload).readByteArrayLimited(100L))
        assertThrows(IOException::class.java) {
            Buffer().write(payload).readByteArrayLimited((payload.size - 1).toLong())
        }
    }

    @Test
    fun `verifySha256Digest checks sha256 prefix and handles null or mismatch`(@TempDir tempDir: File) {
        val file = File(tempDir, "update.apk").apply { writeText("yomu-update") }
        val shaHex = MessageDigest.getInstance("SHA-256")
            .digest(file.readBytes())
            .joinToString("") { "%02x".format(it) }

        assertFalse(verifySha256Digest(file, null))
        assertFalse(verifySha256Digest(file, ""))
        assertTrue(verifySha256Digest(file, "sha256:$shaHex"))
        assertTrue(verifySha256Digest(file, "SHA256:${shaHex.uppercase()}"))
        assertFalse(verifySha256Digest(file, "sha256:${"0".repeat(64)}"))
        assertFalse(verifySha256Digest(file, "not-a-digest"))
    }
}
