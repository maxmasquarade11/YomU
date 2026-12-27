package yokai.core

import co.touchlab.kermit.DefaultFormatter
import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Message
import co.touchlab.kermit.MessageStringFormatter
import co.touchlab.kermit.Severity
import co.touchlab.kermit.Tag
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.withIOContext
import java.io.IOException
import java.io.OutputStream
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Copyright (c) 2024 Touchlab
 * SPDX-License-Identifier: Apache-2.0
 *
 * Kermit's RollingFileLogWriter, modified to use UniFile since using KotlinX IO's FileSystem keep throwing
 * "Permission Denied". Also added try-catch, in case "Permission Denied" is back to haunt me
 *
 * REF: https://github.com/touchlab/Kermit/blob/c9af0b7d3344b430f4ed2668e74d02f34ba1905a/kermit-io/src/commonMain/kotlin/co/touchlab/kermit/io/RollingFileLogWriter.kt
 */
class RollingUniFileLogWriter(
    private val logPath: UniFile,
    private val rollOnSize: Long = 10 * 1024 * 1024, // 10MB
    private val maxRolledLogFiles: Int = 5,
    private val maxLogFiles: Int = 5,
    private val messageStringFormatter: MessageStringFormatter = DefaultFormatter,
    private val messageDateFormat: DateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault()),
    private val isVerbose: Boolean = false,
) : LogWriter() {
    @OptIn(ExperimentalCoroutinesApi::class)
    private val logDispatcher = Dispatchers.IO.limitedParallelism(1)

    private val coroutineScope = CoroutineScope(
        logDispatcher +
            SupervisorJob() +
            CoroutineName("RollingUniFileLogWriter") +
            CoroutineExceptionHandler { _, throwable ->
                println("RollingUniFileLogWriter: Uncaught exception in writer coroutine")
                throwable.printStackTrace()
            }
    )

    // Buffered so log calls never wait for the writer coroutine, and trySend() below drops
    // messages instead of blocking the calling thread if the writer stops (e.g. storage
    // permission is not granted yet on a fresh install).
    private val loggingChannel: Channel<ByteArray> = Channel(Channel.BUFFERED)

    init {
        coroutineScope.launch {
            try {
                writer()
            } catch (t: Throwable) {
                println("RollingUniFileLogWriter: writer stopped")
                t.printStackTrace()
                // Close the channel so further log calls fail fast instead of queueing forever.
                loggingChannel.close()
            }
        }
    }

    override fun isLoggable(tag: String, severity: Severity): Boolean =
        severity >= if (isVerbose) Severity.Debug else Severity.Info

    override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
        bufferLog(
            formatMessage(
                severity = severity,
                tag = Tag(tag),
                message = Message(message),
            ), throwable
        )
    }

    private fun bufferLog(message: String, throwable: Throwable?) {
        // YomU fix: log() is invoked from arbitrary threads all over the app, but SimpleDateFormat
        // is not thread-safe. Concurrent format() calls could interleave inside the shared calendar
        // and either produce a garbled timestamp or throw ArrayIndexOutOfBoundsException — which is
        // especially bad here, because it corrupts the very log you would use to debug it.
        // Contention is irrelevant at logging volumes, so a plain lock is enough.
        val timestamp = synchronized(messageDateFormat) { messageDateFormat.format(Date()) }
        val log = redactSensitiveLogLines(
            buildString {
                append(timestamp)
                append(" ")
                appendLine(message)
                if (throwable != null) {
                    appendLine(throwable.stackTraceToString())
                }
            },
        )
        // Never block the calling thread on logging: if the buffer is full or the writer
        // coroutine has stopped, the message is simply dropped.
        loggingChannel.trySend(log.toByteArray())
    }

    private fun formatMessage(severity: Severity, tag: Tag?, message: Message): String =
        messageStringFormatter.formatMessage(severity, tag, message)

    private fun maybeRollLogs(size: Long): Boolean {
        return if (size > rollOnSize) {
            rollLogs()
            true
        } else false
    }

    private fun rollLogs() {
        if (pathForLogIndex(maxRolledLogFiles - 1)?.exists() == true) {
            pathForLogIndex(maxRolledLogFiles - 1)?.delete()
        }

        (0..<(maxRolledLogFiles - 1)).reversed().forEach {
            val sourcePath = pathForLogIndex(it)
            val targetFileName = fileNameForLogIndex(it + 1)
            if (sourcePath?.exists() == true) {
                try {
                    sourcePath.renameTo(targetFileName)
                } catch (e: Exception) {
                    println("RollingUniFileLogWriter: Failed to roll log file ${sourcePath.filePath} to $targetFileName (sourcePath exists=${sourcePath.exists()})")
                    e.printStackTrace()
                }
            }
        }
    }

    private fun fileNameForLogIndex(index: Int): String {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
        val name = "${date}-${BuildConfig.BUILD_TYPE}"
        return if (index == 0) "${name}.log" else "$name (${index}).log"
    }

    private fun pathForLogIndex(index: Int, create: Boolean = false): UniFile? {
        return if (create) logPath.createFile(fileNameForLogIndex(index)) else logPath.findFile(fileNameForLogIndex(index))
    }

    private suspend fun writer() = withIOContext {
        var currentLogFile = pathForLogIndex(0)

        if (currentLogFile?.exists() == true) {
            maybeRollLogs(fileSize(currentLogFile))
        }

        fun openNewOutput(): Pair<UniFile?, OutputStream?> {
            val newLog = pathForLogIndex(0, true)
            val dupes = mutableMapOf<String, List<UniFile>>()
            logPath
                .listFiles { file, filename ->
                    val match = LOG_FILE_REGEX.find(filename)
                    match?.groupValues?.get(1)?.let { key ->
                        dupes["${key}.log"] = dupes["${key}.log"].orEmpty() + listOf(file)
                    }

                    match == null
                }
                .orEmpty()
                .sortedByDescending { it.name }
                .drop(maxLogFiles)
                .forEach {
                    it.delete()
                    dupes[it.name]?.forEach { f -> f.delete() }
                }
            return newLog to newLog?.openOutputStream(true)
        }

        var (openedFile, currentLogSink) = openNewOutput()
        currentLogFile = openedFile

        try {
            while (currentCoroutineContext().isActive) {
                val result = loggingChannel.receiveCatching()
                if (result.isClosed) break

                val rolled = maybeRollLogs(fileSize(currentLogFile))
                if (rolled) {
                    currentLogSink?.close()
                    val reopened = openNewOutput()
                    currentLogFile = reopened.first
                    currentLogSink = reopened.second
                }

                result.getOrNull()?.let {
                    try {
                        currentLogSink?.write(it)
                    } catch (e: IOException) {
                        // Probably "Permission Denied" is back to haunt me
                        println("RollingUniFileLogWriter: Failed to write to log file")
                        e.printStackTrace()
                    }
                }

                currentLogSink?.flush()
            }
        } finally {
            runCatching { currentLogSink?.close() }
        }
    }

    private fun fileSize(path: UniFile?) = path?.length() ?: -1L

    companion object {
        private val LOG_FILE_REGEX = """(\d+-\d+-\d+-${BuildConfig.BUILD_TYPE}) \(\d+\)\.log""".toRegex()
    }
}
