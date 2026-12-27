package eu.kanade.tachiyomi.util.system

import android.content.Context
import android.os.Build
import android.os.FileUtils
import android.os.ParcelFileDescriptor
import com.hippo.unifile.UniFile
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.nio.channels.SeekableByteChannel

val UniFile.nameWithoutExtension: String?
    get() = name?.substringBeforeLast('.')

val UniFile.extension: String?
    get() = name?.substringAfterLast('.', "")?.takeIf { it.isNotEmpty() }

val UniFile.displayablePath: String
    get() = filePath ?: uri.toString()

fun UniFile.toTempFile(context: Context): File {
    val inputStream = context.contentResolver.openInputStream(uri)
        ?: throw IOException("Unable to open input stream for $uri")
    val prefix = nameWithoutExtension.orEmpty().padEnd(3, '_')
    val tempFile = File.createTempFile(prefix, null)

    inputStream.use { input ->
        tempFile.outputStream().use { output ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                FileUtils.copy(input, output)
            } else {
                BufferedOutputStream(output).use { tmpOut ->
                    val buffer = ByteArray(8192)
                    var count: Int
                    while (input.read(buffer).also { count = it } > 0) {
                        tmpOut.write(buffer, 0, count)
                    }
                }
            }
        }
    }

    return tempFile
}

fun UniFile.writeText(string: String, onComplete: () -> Unit = {}) {
    this.openOutputStream().use {
        it.write(string.toByteArray())
        onComplete()
    }
}

fun UniFile.openFileDescriptor(context: Context, mode: String): ParcelFileDescriptor =
    context.contentResolver.openFileDescriptor(uri, mode) ?: error("Failed to open file descriptor: $displayablePath")
