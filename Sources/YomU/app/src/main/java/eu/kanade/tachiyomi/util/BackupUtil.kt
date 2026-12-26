package eu.kanade.tachiyomi.util

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import eu.kanade.tachiyomi.data.backup.create.BackupCreator
import eu.kanade.tachiyomi.data.backup.models.Backup
import eu.kanade.tachiyomi.util.storage.readByteArrayLimited
import okio.buffer
import okio.gzip
import okio.source
import yokai.i18n.*
import yokai.util.lang.getString

object BackupUtil {
    private const val MAX_BACKUP_BYTES = 64L * 1024L * 1024L

    /**
     * Decode a potentially-gzipped backup.
     */
    @SuppressLint("Recycle")
    fun decodeBackup(context: Context, uri: Uri): Backup {
        val backupCreator = BackupCreator(context)

        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException(context.getString(MR.strings.backup_file_open_failed, uri.toString()))

        // The outer use {} closes the stream on every path - it used to leak whenever the file
        // was empty or truncated and require() threw before reaching the inner use {}.
        val backupString = input.source().buffer().use { source ->
            // An interrupted backup leaves a 0-byte .tachibk behind; say so instead of EOFException.
            if (!source.peek().request(2)) {
                throw IllegalStateException(context.getString(MR.strings.backup_file_empty_or_truncated))
            }
            if (source.peek().readShort().toInt() == 0x1f8b) { // 0x1f8b is gzip magic bytes
                source.gzip().buffer().use { it.readByteArrayLimited(MAX_BACKUP_BYTES) }
            } else {
                source.readByteArrayLimited(MAX_BACKUP_BYTES)
            }
        }

        return backupCreator.parser.decodeFromByteArray(Backup.serializer(), backupString)
    }
}
