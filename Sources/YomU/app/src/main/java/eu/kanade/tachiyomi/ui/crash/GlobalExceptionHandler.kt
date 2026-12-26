package eu.kanade.tachiyomi.ui.crash

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Process
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.util.system.e
import eu.kanade.tachiyomi.util.system.toast
import java.io.File
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import yokai.i18n.*
import yokai.util.lang.getString
import kotlin.system.exitProcess

class GlobalExceptionHandler private constructor(
    private val applicationContext: Context,
    private val defaultHandler: Thread.UncaughtExceptionHandler?,
    private val activityToBeLaunched: Class<*>,
) : Thread.UncaughtExceptionHandler {

    object ThrowableSerializer : KSerializer<Throwable> {
        override val descriptor: SerialDescriptor =
            PrimitiveSerialDescriptor("Throwable", PrimitiveKind.STRING)

        override fun deserialize(decoder: Decoder): Throwable =
            Throwable(message = decoder.decodeString())

        override fun serialize(encoder: Encoder, value: Throwable) =
            encoder.encodeString(value.stackTraceToString().take(MAX_STACK_TRACE_CHARS))
    }

    override fun uncaughtException(thread: Thread, exception: Throwable) {
        // A LinkageError (AbstractMethodError/NoSuchMethodError/etc.) escaping on a background
        // thread (e.g. a coroutine `launch{}` with no local try/catch on a Dispatchers.IO worker)
        // is almost always one extension call built against an API this app doesn't have. Killing
        // the whole app for it is worse than dropping that one call: the worker just ends and the
        // pool replaces it. ExceptionInInitializerError is excluded - it's also a LinkageError,
        // but it means one of *our* classes failed its static init and is now unusable for the
        // rest of the process, so it has to surface as a real crash.
        // Main-thread errors are never swallowed: the Looper has already unwound by the time we
        // get here, so there is no safe way to keep that thread running.
        if (
            thread != Looper.getMainLooper()?.thread &&
            exception is LinkageError &&
            exception !is ExceptionInInitializerError
        ) {
            persistCrashReport(thread, exception, CrashReportKind.RECOVERED)
            Logger.e(exception) { "Recovered from a background LinkageError (likely an outdated extension/source)" }
            Handler(Looper.getMainLooper()).post {
                applicationContext.toast(
                    applicationContext.getString(MR.strings.ext_incompatible_update_toast),
                )
            }
            return
        }

        try {
            // Write the report synchronously and before anything else: the process dies a few
            // milliseconds later, and the rolling log writer may still have this line buffered.
            // Crashlytics is disabled in this fork, so this file is the only post-mortem artifact
            // left on the device.
            persistCrashReport(thread, exception, CrashReportKind.FATAL)
            Logger.e(exception)
            launchActivity(applicationContext, activityToBeLaunched, exception)
            exitProcess(0)
        } catch (_: Throwable) {
            // Anything thrown from here is silently dropped by the runtime and would leave a
            // half-dead process behind, so always hand over to the platform handler (or kill).
            if (defaultHandler != null) {
                defaultHandler.uncaughtException(thread, exception)
            } else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }

    /**
     * Writes the stack trace to `filesDir/crash/<kind.fileName>`, overwriting the previous report.
     *
     * Deliberately swallowed: this runs inside the uncaught-exception handler, and an exception
     * here would turn a reported crash into a silent process kill.
     */
    private fun persistCrashReport(
        thread: Thread,
        exception: Throwable,
        kind: CrashReportKind = CrashReportKind.FATAL,
    ) {
        try {
            val dir = File(applicationContext.filesDir, "crash")
            dir.mkdirs()
            File(dir, kind.fileName).writeText(
                yokai.core.redactSensitiveLogLines(
                    buildString {
                        append("time=").append(System.currentTimeMillis()).append('\n')
                        append("thread=").append(thread.name).append('\n')
                        append(exception.stackTraceToString().take(MAX_STACK_TRACE_CHARS))
                    },
                ),
            )
        } catch (_: Throwable) {
            // Reporting must never break the crash path.
        }
    }

    private fun launchActivity(
        applicationContext: Context,
        activity: Class<*>,
        exception: Throwable,
    ) {
        val intent = Intent(applicationContext, activity).apply {
            putExtra(INTENT_EXTRA, Json.encodeToString(ThrowableSerializer, exception))
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        applicationContext.startActivity(intent)
    }

    companion object {
        private const val INTENT_EXTRA = "Throwable"

        // Intent extras travel through a Binder transaction capped at ~1 MB for the whole process
        // (strings are UTF-16, so this is ~200 KB). A StackOverflowError or a deep cause chain can
        // exceed that, and TransactionTooLargeException here would lose the crash screen entirely.
        private const val MAX_STACK_TRACE_CHARS = 100_000

        fun initialize(
            applicationContext: Context,
            activityToBeLaunched: Class<*>,
        ) {
            val handler = GlobalExceptionHandler(
                applicationContext,
                Thread.getDefaultUncaughtExceptionHandler(),
                activityToBeLaunched,
            )
            Thread.setDefaultUncaughtExceptionHandler(handler)
        }

        fun getThrowableFromIntent(intent: Intent): Throwable? {
            val serialized = intent.getStringExtra(INTENT_EXTRA) ?: return null
            return try {
                Json.decodeFromString(ThrowableSerializer, serialized)
            } catch (e: Exception) {
                Logger.e(e) { "Wasn't able to retrieve throwable from intent" }
                null
            }
        }
    }
}

internal enum class CrashReportKind(val fileName: String) {
    FATAL("last_crash.txt"),
    RECOVERED("last_recovered_error.txt"),
}
