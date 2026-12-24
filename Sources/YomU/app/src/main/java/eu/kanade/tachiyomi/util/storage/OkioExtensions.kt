package eu.kanade.tachiyomi.util.storage

import okio.BufferedSource
import okio.buffer
import okio.sink
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream

/**
 * Reads up to [maxBytes] bytes from this source, throwing [IOException] if the stream exceeds the cap.
 */
fun BufferedSource.readByteArrayLimited(maxBytes: Long): ByteArray {
    val output = ByteArrayOutputStream()
    val chunk = ByteArray(DEFAULT_BUFFER_SIZE)
    var totalRead = 0L
    while (true) {
        val read = read(chunk, 0, chunk.size)
        if (read == -1) break
        totalRead += read
        if (totalRead > maxBytes) {
            throw IOException("Decompressed payload exceeds limit of $maxBytes bytes")
        }
        output.write(chunk, 0, read)
    }
    return output.toByteArray()
}

/**
 * Saves the given source to a file and closes it. Directories will be created if needed.
 *
 * @param file the file where the source is copied.
 */
fun BufferedSource.saveTo(file: File) {
    try {
        // Create parent dirs if needed
        file.parentFile?.mkdirs()

        // Copy to destination
        saveTo(file.outputStream())
    } catch (e: Exception) {
        close()
        file.delete()
        throw e
    }
}

/**
 * Saves the given source to an output stream and closes both resources.
 *
 * @param stream the stream where the source is copied.
 */
fun BufferedSource.saveTo(stream: OutputStream) {
    use { input ->
        stream.sink().buffer().use {
            it.writeAll(input)
            it.flush()
        }
    }
}
