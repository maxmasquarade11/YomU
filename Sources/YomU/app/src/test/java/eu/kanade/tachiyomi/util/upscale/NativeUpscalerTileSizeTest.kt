package eu.kanade.tachiyomi.util.upscale

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class NativeUpscalerTileSizeTest {

    @Test
    fun `auto and non-positive values normalize to zero`() {
        assertEquals(0, NativeUpscaler.normalizeTileSize(0))
        assertEquals(0, NativeUpscaler.normalizeTileSize(-1))
        assertEquals(0, NativeUpscaler.normalizeTileSize(-256))
    }

    @Test
    fun `explicit positive values clamp to supported range`() {
        assertEquals(64, NativeUpscaler.normalizeTileSize(1))
        assertEquals(64, NativeUpscaler.normalizeTileSize(32))
        assertEquals(64, NativeUpscaler.normalizeTileSize(64))
        assertEquals(128, NativeUpscaler.normalizeTileSize(128))
        assertEquals(192, NativeUpscaler.normalizeTileSize(192))
        assertEquals(256, NativeUpscaler.normalizeTileSize(256))
        assertEquals(384, NativeUpscaler.normalizeTileSize(384))
        assertEquals(512, NativeUpscaler.normalizeTileSize(512))
        assertEquals(512, NativeUpscaler.normalizeTileSize(1024))
    }
}
