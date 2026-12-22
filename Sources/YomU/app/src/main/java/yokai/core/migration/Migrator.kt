package yokai.core.migration

import co.touchlab.kermit.Logger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

object Migrator {
    private var result: Deferred<Boolean>? = null
    val scope = CoroutineScope(Dispatchers.IO + Job())

    // MainActivity used to block on awaitAndRelease() before showing any content, so a migration
    // that never completed froze the app on the splash screen. It is now awaited off the main
    // thread (see MainActivity.onCreate), and this bounds that wait for any remaining caller.
    private const val AWAIT_TIMEOUT_MS = 8_000L

    fun initialize(
        old: Int,
        new: Int,
        migrations: List<Migration>,
        dryRun: Boolean = false,
        onMigrationComplete: () -> Unit
    ) {
        val migrationContext = MigrationContext(dryRun)
        val migrationJobFactory = MigrationJobFactory(migrationContext, scope)
        val migrationStrategyFactory = MigrationStrategyFactory(migrationJobFactory, onMigrationComplete)
        val strategy = migrationStrategyFactory.create(old, new)
        result = strategy(migrations)
    }

    suspend fun await(): Boolean {
        val result = result ?: CompletableDeferred(false)
        return result.await()
    }

    fun release() {
        result = null
    }

    fun awaitAndRelease(): Boolean = runBlocking {
        val startedAt = System.currentTimeMillis()
        try {
            withTimeout(AWAIT_TIMEOUT_MS) { await() }.also { release() }
        } catch (e: TimeoutCancellationException) {
            Logger.e(e) {
                "Migrator.awaitAndRelease() timed out after " +
                    "${System.currentTimeMillis() - startedAt}ms, continuing without waiting"
            }
            release()
            false
        }
    }
}
