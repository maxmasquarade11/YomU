package yokai.core.archive

import me.zhanghai.android.libarchive.Archive
import me.zhanghai.android.libarchive.ArchiveEntry
import me.zhanghai.android.libarchive.ArchiveException
import java.nio.ByteBuffer
import kotlin.concurrent.Volatile

class AndroidArchiveInputStream(buffer: Long, size: Long) : ArchiveInputStream() {
    private val lock = Any()
    @Volatile
    private var isClosed = false

    private val archive = Archive.readNew()

    init {
        try {
            Archive.setCharset(archive, Charsets.UTF_8.name().toByteArray())
            Archive.readSupportFilterAll(archive)
            Archive.readSupportFormatAll(archive)
            Archive.readOpenMemoryUnsafe(archive, buffer, size)
        } catch (e: ArchiveException) {
            close()
            throw e
        }
    }

    private val oneByteBuffer = ByteBuffer.allocateDirect(1)

    override fun read(): Int {
        oneByteBuffer.clear()
        Archive.readData(archive, oneByteBuffer)
        oneByteBuffer.flip()
        return if (oneByteBuffer.hasRemaining()) oneByteBuffer.get().toUByte().toInt() else -1
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        val buffer = ByteBuffer.wrap(b, off, len)
        Archive.readData(archive, buffer)
        val bytesRead = buffer.position() - off
        return if (bytesRead > 0) bytesRead else -1
    }

    override fun close() {
        synchronized(lock) {
            if (isClosed) return
            isClosed = true
        }

        Archive.readFree(archive)
    }

    fun getNextEntry() = Archive.readNextHeader(archive).takeUnless { it == 0L }?.let { entry ->
        val name = ArchiveEntry.pathnameUtf8(entry) ?: ArchiveEntry.pathname(entry)?.decodeToString() ?: return null
        val isFile = ArchiveEntry.filetype(entry) == ArchiveEntry.AE_IFREG
        ArchiveEntry(name, isFile)
    }
}
