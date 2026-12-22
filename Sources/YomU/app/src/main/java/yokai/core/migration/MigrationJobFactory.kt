package yokai.core.migration

import co.touchlab.kermit.Logger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async

class MigrationJobFactory(
    private val migrationContext: MigrationContext,
    private val scope: CoroutineScope
) {

    fun create(migrations: List<Migration>): Deferred<Boolean> = with(scope) {
        return migrations.sortedBy { it.version }
            .fold(CompletableDeferred(true)) { acc: Deferred<Boolean>, migration: Migration ->
                val name = migration::class.simpleName
                if (!migrationContext.dryRun) {
                    async(start = CoroutineStart.UNDISPATCHED) {
                        val prev = acc.await()
                        // Logged right before/after the actual call (not at chain-build time,
                        // when every migration's name would print at once regardless of which
                        // one is still running) so a stuck migration is identifiable in logcat:
                        // it's the last "Running migration" line with no matching "Finished".
                        Logger.i { "Running migration: { name = $name, version = ${migration.version} }" }
                        val migrationResult = migration(migrationContext) || prev
                        Logger.i { "Finished migration: { name = $name }" }
                        migrationResult
                    }
                } else {
                    Logger.i { "(Dry-run) Running migration: { name = $name, version = ${migration.version} }" }
                    CompletableDeferred(true)
                }
            }
    }
}
