package eu.kanade.tachiyomi

import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.core.preference.Preference
import eu.kanade.tachiyomi.data.backup.restore.restorers.isProtectedBackupPreferenceKey
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.download.DownloadProvider
import eu.kanade.tachiyomi.data.download.Downloader
import eu.kanade.tachiyomi.data.track.suwayomi.TachideskApi
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.ui.setting.track.OAuthStateManager
import eu.kanade.tachiyomi.ui.setting.track.PendingOAuth
import eu.kanade.tachiyomi.ui.setting.track.validateOAuthState
import eu.kanade.tachiyomi.util.system.extension
import eu.kanade.tachiyomi.util.system.isHttpOrHttpsScheme
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import yokai.domain.extension.repo.service.ExtensionRepoService
import yokai.domain.extension.repo.service.ExtensionRepoService.Companion.normalizedValidFingerprint
import yokai.presentation.settings.screen.data.computeStorageUsedProgress

class Slice1010RegressionTest {

    @Test
    fun `findUnmatchedChapterDirs keeps valid dirs without id and flags unmatched or tmp`() {
        val chapter = mockk<Chapter> {
            every { id } returns 42L
            every { name } returns "Ch. 1"
            every { scanlator } returns "Scan"
        }
        val matchedNoId = mockk<UniFile> { every { name } returns "Scan_Ch. 1" }
        val matchedCbz = mockk<UniFile> { every { name } returns "Scan_Ch. 1_42.cbz" }
        val tmpDir = mockk<UniFile> { every { name } returns "Scan_Ch. 1${Downloader.TMP_DIR_SUFFIX}" }
        val orphanDir = mockk<UniFile> { every { name } returns "OtherScan_Ch. 99" }

        val mangaDir = mockk<UniFile> {
            every { listFiles() } returns arrayOf(matchedNoId, matchedCbz, tmpDir, orphanDir)
        }
        val manga = mockk<Manga>()
        val source = mockk<Source>()

        val provider = mockk<DownloadProvider>()
        every { provider.findMangaDir(manga, source) } returns mangaDir
        every { provider.getChapterDirName(any(), any(), any()) } answers { callOriginal() }
        every { provider.getValidChapterDirNames(any()) } answers { callOriginal() }
        every { provider.findUnmatchedChapterDirs(any(), any(), any()) } answers { callOriginal() }

        val unmatched = provider.findUnmatchedChapterDirs(listOf(chapter), manga, source)
        assertEquals(listOf(tmpDir, orphanDir), unmatched)
    }

    @Test
    fun `normalizedValidFingerprint validates 64 hex chars and fetchRepoDetails rejects http`() = runTest {
        val upperHex = "ABCDEF0123456789".repeat(4)
        assertEquals(upperHex.lowercase(), upperHex.normalizedValidFingerprint())
        assertEquals(upperHex.lowercase(), "  $upperHex \n".normalizedValidFingerprint())
        assertNull("".normalizedValidFingerprint())
        assertNull("1234".normalizedValidFingerprint())
        assertNull(("G".repeat(64)).normalizedValidFingerprint())
        assertNull((upperHex + "0").normalizedValidFingerprint())

        val service = ExtensionRepoService(OkHttpClient())
        assertNull(service.fetchRepoDetails("http://example.com/repo/index.min.json"))
        assertNull(service.fetchRepoDetails("not a url"))
    }

    @Test
    fun `TachideskApi isSameOrigin requires matching scheme host and port`() {
        assertTrue(TachideskApi.isSameOrigin("https://manga.example.com:443", "https://manga.example.com/api/v1"))
        assertTrue(TachideskApi.isSameOrigin("http://192.168.1.5:4567/", "HTTP://192.168.1.5:4567/graphql"))

        assertFalse(TachideskApi.isSameOrigin("https://manga.example.com", "http://manga.example.com"))
        assertFalse(TachideskApi.isSameOrigin("https://manga.example.com", "https://evil.example.com"))
        assertFalse(TachideskApi.isSameOrigin("https://manga.example.com:443", "https://manga.example.com:8443"))
        assertFalse(TachideskApi.isSameOrigin("", "https://manga.example.com"))
    }

    @Test
    fun `isHttpOrHttpsScheme allows only http and https`() {
        assertTrue(isHttpOrHttpsScheme("http"))
        assertTrue(isHttpOrHttpsScheme("https"))
        assertTrue(isHttpOrHttpsScheme("HTTPS"))

        assertFalse(isHttpOrHttpsScheme("javascript"))
        assertFalse(isHttpOrHttpsScheme("file"))
        assertFalse(isHttpOrHttpsScheme("intent"))
        assertFalse(isHttpOrHttpsScheme("content"))
        assertFalse(isHttpOrHttpsScheme(""))
        assertFalse(isHttpOrHttpsScheme(null))
    }

    @Test
    fun `UniFile extension handles multi-dot no-extension and leading-dot names`() {
        val multiDot = mockk<UniFile> { every { name } returns "foo.bar.cbz" }
        val noExt = mockk<UniFile> { every { name } returns "chapter1" }
        val trailingDot = mockk<UniFile> { every { name } returns "chapter1." }
        val leadingDot = mockk<UniFile> { every { name } returns ".hidden" }
        val nullName = mockk<UniFile> { every { name } returns null }

        assertEquals("cbz", multiDot.extension)
        assertNull(noExt.extension)
        assertNull(trailingDot.extension)
        assertEquals("hidden", leadingDot.extension)
        assertNull(nullName.extension)
    }

    @Test
    fun `computeStorageUsedProgress guards zero negative total and clamps range`() {
        assertEquals(0f, computeStorageUsedProgress(available = 100L, total = 0L))
        assertEquals(0f, computeStorageUsedProgress(available = 100L, total = -50L))
        assertEquals(0.25f, computeStorageUsedProgress(available = 75L, total = 100L), 0.0001f)
        assertEquals(0f, computeStorageUsedProgress(available = 150L, total = 100L))
        assertEquals(1f, computeStorageUsedProgress(available = -10L, total = 100L))
    }

    @Test
    fun `backup restore protection blocks security keys and private preferences`() {
        assertTrue(isProtectedBackupPreferenceKey("use_shizuku"))
        assertTrue(isProtectedBackupPreferenceKey("auto_update_extensions"))
        assertTrue(isProtectedBackupPreferenceKey("automatic_ext_updates"))
        assertTrue(isProtectedBackupPreferenceKey("verbose_logging"))
        assertTrue(Preference.isPrivate("__PRIVATE_tracker_token"))
        assertFalse(Preference.isPrivate("library_columns"))
        assertFalse(isProtectedBackupPreferenceKey("library_columns"))
    }

    @Test
    fun `OAuthStateManager STATE_LESS_TTL_MS enforces 2-minute boundary`() {
        val createdAt = 1_000_000L
        val pending = PendingOAuth(state = "s1", createdAtMs = createdAt)

        assertEquals(2L * 60L * 1000L, OAuthStateManager.STATE_LESS_TTL_MS)
        assertTrue(
            validateOAuthState(
                pending = pending,
                returnedState = null,
                requireStateParam = false,
                nowMs = createdAt + OAuthStateManager.STATE_LESS_TTL_MS - 1L,
                ttlMs = OAuthStateManager.STATE_LESS_TTL_MS,
            ),
        )
        assertFalse(
            validateOAuthState(
                pending = pending,
                returnedState = null,
                requireStateParam = false,
                nowMs = createdAt + OAuthStateManager.STATE_LESS_TTL_MS + 1L,
                ttlMs = OAuthStateManager.STATE_LESS_TTL_MS,
            ),
        )
    }
}
