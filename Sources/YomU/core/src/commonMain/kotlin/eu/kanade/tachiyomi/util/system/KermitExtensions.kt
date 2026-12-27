package eu.kanade.tachiyomi.util.system

import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import co.touchlab.kermit.platformLogWriter
import yokai.core.redactSensitiveLogLines

fun Logger.w(e: Throwable) = w(e) { "Something is not right..." }
fun Logger.e(e: Throwable) = e(e) { "Something went wrong!" }

private class RedactingLogWriter(
    private val delegate: LogWriter,
    private val minSeverity: Severity = Severity.Verbose,
) : LogWriter() {
    override fun isLoggable(tag: String, severity: Severity): Boolean =
        severity >= minSeverity && delegate.isLoggable(tag, severity)

    override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
        val redactedMessage = redactSensitiveLogLines(message)
        val redactedThrowable = throwable?.let {
            RedactedLogException(redactSensitiveLogLines(it.stackTraceToString()))
        }
        delegate.log(severity, redactedMessage, tag, redactedThrowable)
    }
}

private class RedactedLogException(private val redactedTrace: String) : Throwable(redactedTrace.lineSequence().firstOrNull()) {
    override fun toString(): String = redactedTrace
    override fun fillInStackTrace(): Throwable = this
}

fun Logger.setToDefault(writersToAdd: List<LogWriter>) {
    Logger.setLogWriters(listOf(RedactingLogWriter(platformLogWriter())) + writersToAdd)
    Logger.setTag("YomU")
}
