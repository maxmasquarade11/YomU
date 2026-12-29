package eu.kanade.tachiyomi.util.upscale

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UpscaleModelCatalogTest {

    @Test
    fun `default model is bundled NomosUni SPAN 2x BGR`() {
        assertEquals("nomosuni-span-2x", UpscaleModelCatalog.DEFAULT_MODEL_ID)
        val def = UpscaleModelCatalog.getOrDefault(UpscaleModelCatalog.DEFAULT_MODEL_ID)
        assertTrue(def.bundled)
        assertEquals(2, def.scale)
        assertEquals(21, def.prepadding)
        assertEquals(ChannelOrder.BGR, def.channelOrder)
    }

    @Test
    fun `three FP16 SPAN models are bundled first and legacy models are optional`() {
        val bundled = UpscaleModelCatalog.models.filter { it.bundled }
        assertEquals(
            listOf("nomosuni-span-2x", "modern-spanimation-v1-2x", "hfa2k-ludvae-span-2x"),
            bundled.map { it.id },
        )
        assertEquals(bundled.map { it.id }, UpscaleModelCatalog.models.take(3).map { it.id })

        val expectedOptional = setOf(
            "animejanai-v2-ultra-compact-2x",
            "sudo-ultracompact-2x",
            "w2xex-omni-mini-v2",
            "w2xex-animevideo-mini-v18",
            "w2xex-omni-turbo-v15",
            "realcugan-pro-2x-denoise3x",
            "realcugan-pro-2x-conservative",
            "realcugan-pro-2x-no-denoise",
            "realesrgan-v3-anime-2x",
        )
        val optional = UpscaleModelCatalog.downloadableModels.map { it.id }.toSet()
        assertEquals(expectedOptional, optional)
        assertEquals(12, UpscaleModelCatalog.models.size)
    }

    @Test
    fun `channel orders match converted model expectations`() {
        assertEquals(ChannelOrder.BGR, UpscaleModelCatalog.findById("nomosuni-span-2x")?.channelOrder)
        assertEquals(ChannelOrder.RGB, UpscaleModelCatalog.findById("modern-spanimation-v1-2x")?.channelOrder)
        assertEquals(ChannelOrder.RGB, UpscaleModelCatalog.findById("hfa2k-ludvae-span-2x")?.channelOrder)
        assertEquals(ChannelOrder.RGB, UpscaleModelCatalog.findById("animejanai-v2-ultra-compact-2x")?.channelOrder)
        assertEquals(ChannelOrder.BGR, UpscaleModelCatalog.findById("sudo-ultracompact-2x")?.channelOrder)
        assertEquals(ChannelOrder.BGR, UpscaleModelCatalog.findById("w2xex-omni-mini-v2")?.channelOrder)
        assertEquals(ChannelOrder.BGR, UpscaleModelCatalog.findById("realcugan-pro-2x-denoise3x")?.channelOrder)
    }

    @Test
    fun `all downloadable models have valid pinned urls, hashes, sizes, and safe ids`() {
        val uniqueIds = UpscaleModelCatalog.models.map { it.id }.toSet()
        assertEquals(UpscaleModelCatalog.models.size, uniqueIds.size)

        UpscaleModelCatalog.downloadableModels.forEach { spec ->
            assertFalse(spec.bundled)
            assertTrue(UpscaleModelDownloader.isSafeModelId(spec.id), "unsafe id: ${spec.id}")
            val param = spec.paramFile
            val bin = spec.binFile
            assertNotNull(param, "missing paramFile for ${spec.id}")
            assertNotNull(bin, "missing binFile for ${spec.id}")
            requireNotNull(param)
            requireNotNull(bin)
            assertTrue(UpscaleModelDownloader.isAllowedUrl(param.url), "disallowed param url: ${param.url}")
            assertTrue(UpscaleModelDownloader.isAllowedUrl(bin.url), "disallowed bin url: ${bin.url}")
            assertNotNull(UpscaleModelDownloader.normalizeSha256(param.sha256), "bad param sha256: ${spec.id}")
            assertNotNull(UpscaleModelDownloader.normalizeSha256(bin.sha256), "bad bin sha256: ${spec.id}")
            assertTrue(param.sizeBytes in 1L..UpscaleModelDownloader.MAX_MODEL_FILE_BYTES)
            assertTrue(bin.sizeBytes in 1L..UpscaleModelDownloader.MAX_MODEL_FILE_BYTES)
            assertEquals(spec.approxSizeBytes, param.sizeBytes + bin.sizeBytes, "size mismatch for ${spec.id}")
        }
    }

    @Test
    fun `resolveAvailableModelId migrates un-downloaded legacy ids and preserves installed ones`() {
        assertEquals(
            "nomosuni-span-2x",
            UpscaleModelCatalog.resolveAvailableModelId("w2xex-omni-mini-v2") { false },
        )
        assertEquals(
            "nomosuni-span-2x",
            UpscaleModelCatalog.resolveAvailableModelId("realcugan-pro-2x-denoise3x") { false },
        )
        assertEquals(
            "nomosuni-span-2x",
            UpscaleModelCatalog.resolveAvailableModelId("unknown-model-id") { false },
        )
        assertEquals(
            "w2xex-omni-mini-v2",
            UpscaleModelCatalog.resolveAvailableModelId("w2xex-omni-mini-v2") { it.id == "w2xex-omni-mini-v2" },
        )
        assertEquals(
            "animejanai-v2-ultra-compact-2x",
            UpscaleModelCatalog.resolveAvailableModelId("animejanai-v2-ultra-compact-2x") {
                it.id == "animejanai-v2-ultra-compact-2x"
            },
        )
        assertEquals(
            "modern-spanimation-v1-2x",
            UpscaleModelCatalog.resolveAvailableModelId("modern-spanimation-v1-2x") { false },
        )
        assertEquals(
            "hfa2k-ludvae-span-2x",
            UpscaleModelCatalog.resolveAvailableModelId("hfa2k-ludvae-span-2x") { false },
        )
    }
}
