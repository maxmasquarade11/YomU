package eu.kanade.tachiyomi

import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.data.backup.models.BackupExtensionRepo
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.extension.api.isJsonPayload
import eu.kanade.tachiyomi.ui.reader.loader.PageLoader
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import io.mockk.mockk
import io.mockk.verify
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class Slice105StabilityTest {

    @Test
    fun `ReaderChapter ref and unref recycle loader exactly once when count hits zero`() {
        val loader = mockk<PageLoader>(relaxed = true)
        val chapter = ReaderChapter(Chapter.create().apply { name = "Ch 1" }).apply {
            pageLoader = loader
        }

        chapter.ref()
        chapter.ref()
        chapter.unref()
        verify(exactly = 0) { loader.recycle() }

        chapter.unref()
        verify(exactly = 1) { loader.recycle() }
        assertNull(chapter.pageLoader)
    }

    @Test
    fun `isJsonPayload detects json object array whitespace and BOM vs protobuf`() {
        assertTrue(isJsonPayload("[{\"pkg\":\"a\"}]".toByteArray()))
        assertTrue(isJsonPayload("  \n\t{\"name\":\"Repo\"}".toByteArray()))
        val bomJson = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "[]".toByteArray()
        assertTrue(isJsonPayload(bomJson))

        assertFalse(isJsonPayload(byteArrayOf(0x0A, 0x05, 0x68, 0x65)))
        assertFalse(isJsonPayload(byteArrayOf()))
        assertFalse(isJsonPayload("   ".toByteArray()))
    }

    @Test
    fun `BackupExtensionRepo round-trips through protobuf Backup field 106`() {
        val original = Backup(
            backupManga = emptyList(),
            backupExtensionRepo = listOf(
                BackupExtensionRepo(
                    baseUrl = "https://example.com/repo",
                    name = "Example Repo",
                    shortName = "EX",
                    website = "https://example.com",
                    signingKeyFingerprint = "abc123",
                ),
            ),
        )
        val bytes = ProtoBuf.encodeToByteArray(original)
        val decoded = ProtoBuf.decodeFromByteArray<Backup>(bytes)
        assertEquals(original.backupExtensionRepo, decoded.backupExtensionRepo)
    }
}
