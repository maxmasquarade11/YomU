package eu.kanade.tachiyomi.util.upscale

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Path
import java.security.MessageDigest

class UpscaleModelDownloaderTest {

    @TempDir
    lateinit var tempDir: Path

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun `allows only pinned https raw github model prefixes`() {
        assertTrue(
            UpscaleModelDownloader.isAllowedUrl(
                "https://raw.githubusercontent.com/HaoweiLi97/mihon_img_upscale/b69635f62bc06add90e9780654a50b6ad3597dc0/app/src/main/assets/realcugan-pro-models/up2x-denoise3x.bin",
            ),
        )
        assertTrue(
            UpscaleModelDownloader.isAllowedUrl(
                "https://raw.githubusercontent.com/ruzhe85/MihonSY/de14d9dce62f3d45d80dbd0038906348d642f345/app/src/main/assets/w2xex-esrgan/Omni-MiniV2-W2xEX/Omni-MiniV2-W2xEX.bin",
            ),
        )
        assertTrue(
            UpscaleModelDownloader.isAllowedUrl(
                "https://raw.githubusercontent.com/Justin62628/animejanai-ncnn-vulkan/72453df3f2c0316e2c468364e3d1ef0cf756dce3/models/animejanai-v2-ultra-compact-x2/animejanai-v2-ultra-compact-x2.bin",
            ),
        )
        assertFalse(UpscaleModelDownloader.isAllowedUrl("https://raw.githubusercontent.com/user/repo/abc/model.bin"))
        assertFalse(UpscaleModelDownloader.isAllowedUrl("https://raw.githubusercontent.com/HaoweiLi97/mihon_img_upscale/main/app/src/main/assets/model.bin"))
        assertFalse(UpscaleModelDownloader.isAllowedUrl("https://github.com/user/repo/releases/download/v1/model.bin"))
        assertFalse(UpscaleModelDownloader.isAllowedUrl("http://raw.githubusercontent.com/HaoweiLi97/mihon_img_upscale/b69635f62bc06add90e9780654a50b6ad3597dc0/app/src/main/assets/model.bin"))
        assertFalse(UpscaleModelDownloader.isAllowedUrl("https://raw.githubusercontent.com/HaoweiLi97/mihon_img_upscale/b69635f62bc06add90e9780654a50b6ad3597dc0/app/src/main/assets/../secret.bin"))
        assertFalse(UpscaleModelDownloader.isAllowedUrl("https://raw.githubusercontent.com/HaoweiLi97/mihon_img_upscale/b69635f62bc06add90e9780654a50b6ad3597dc0/app/src/main/assets/model.bin?x=1"))
        assertFalse(UpscaleModelDownloader.isAllowedUrl("https://raw.githubusercontent.com/HaoweiLi97/mihon_img_upscale/b69635f62bc06add90e9780654a50b6ad3597dc0/app/src/main/assets/model.bin#frag"))
        assertFalse(UpscaleModelDownloader.isAllowedUrl("https://evil.example.com/model.bin"))
        assertFalse(UpscaleModelDownloader.isAllowedUrl("file:///etc/passwd"))
        assertFalse(UpscaleModelDownloader.isAllowedUrl(""))
    }

    @Test
    fun `rejects path traversal model ids`() {
        val root = File(tempDir.toFile(), "models").apply { mkdirs() }
        assertFalse(UpscaleModelDownloader.isSafeModelId("../escape"))
        assertFalse(UpscaleModelDownloader.isSafeModelId("a/b"))
        assertFalse(UpscaleModelDownloader.isSafeModelId("a\\b"))
        assertFalse(UpscaleModelDownloader.isSafeModelId(".."))
        assertFalse(UpscaleModelDownloader.isSafeModelId(""))
        assertNull(UpscaleModelDownloader.modelDir(root, "../escape"))
        assertTrue(UpscaleModelDownloader.isSafeModelId("realcugan-pro-2x-conservative"))
    }

    @Test
    fun `verifies matching sha256 and keeps tmp file`() = runTest {
        val data = "sample-model-content".toByteArray()
        val tmp = File(tempDir.toFile(), "model.bin.tmp")
        UpscaleModelDownloader.writeAndVerifyStream(
            input = ByteArrayInputStream(data),
            expectedSha256 = sha256(data),
            tmpFile = tmp,
        )
        assertTrue(tmp.exists())
        assertEquals(data.size.toLong(), tmp.length())
    }

    @Test
    fun `deletes tmp file on sha256 mismatch`() = runTest {
        val data = "tampered-model".toByteArray()
        val tmp = File(tempDir.toFile(), "bad.bin.tmp")
        val wrongHash = "0".repeat(64)
        var failed = false
        try {
            UpscaleModelDownloader.writeAndVerifyStream(
                input = ByteArrayInputStream(data),
                expectedSha256 = wrongHash,
                tmpFile = tmp,
            )
        } catch (_: SecurityException) {
            failed = true
        }
        assertTrue(failed)
        assertFalse(tmp.exists())
    }

    @Test
    fun `deletes tmp file when stream exceeds size limit`() = runTest {
        val data = ByteArray(1024) { 1 }
        val tmp = File(tempDir.toFile(), "big.bin.tmp")
        var failed = false
        try {
            UpscaleModelDownloader.writeAndVerifyStream(
                input = ByteArrayInputStream(data),
                expectedSha256 = sha256(data),
                tmpFile = tmp,
                maxBytes = 512L,
            )
        } catch (_: IOException) {
            failed = true
        }
        assertTrue(failed)
        assertFalse(tmp.exists())
    }

    @Test
    fun `rethrows cancellation and deletes tmp file`() = runTest {
        val tmp = File(tempDir.toFile(), "cancel.bin.tmp")
        val cancellingStream = object : InputStream() {
            private var called = false
            override fun read(): Int {
                if (!called) {
                    called = true
                    return 'a'.code
                }
                throw CancellationException("cancelled")
            }
        }
        var cancelled = false
        try {
            UpscaleModelDownloader.writeAndVerifyStream(
                input = cancellingStream,
                expectedSha256 = "0".repeat(64),
                tmpFile = tmp,
            )
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertFalse(tmp.exists())
    }

    @Test
    fun `caches installed status and invalidates on delete`() {
        val filesRoot = File(tempDir.toFile(), "files").apply { mkdirs() }
        val context = io.mockk.mockk<android.content.Context>(relaxed = true)
        io.mockk.every { context.filesDir } returns filesRoot

        val spec = UpscaleModelCatalog.downloadableModels.first()
        UpscaleModelDownloader.clearInstalledCacheForTests()

        // Initially absent -> cached false.
        assertFalse(UpscaleModelDownloader.isInstalled(context, spec))

        // Create files on disk without updating cache: cached value still returns false.
        val dir = requireNotNull(UpscaleModelDownloader.modelDir(UpscaleModelDownloader.modelsRootDir(context), spec.id))
        dir.mkdirs()
        File(dir, "model.param").writeText("p")
        File(dir, "model.bin").writeBytes(byteArrayOf(1, 2, 3))
        assertFalse(UpscaleModelDownloader.isInstalled(context, spec))

        // resolveDownloadedFiles refreshes cache to true.
        UpscaleModelDownloader.resolveDownloadedFiles(context, spec)
        assertTrue(UpscaleModelDownloader.isInstalled(context, spec))

        // deleteModel invalidates cache back to false.
        assertTrue(UpscaleModelDownloader.deleteModel(context, spec))
        assertFalse(UpscaleModelDownloader.isInstalled(context, spec))

        UpscaleModelDownloader.clearInstalledCacheForTests()
    }
}
