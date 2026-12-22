package yokai.core.migration.migrations

import eu.kanade.tachiyomi.core.preference.PreferenceStore
import yokai.core.migration.Migration
import yokai.core.migration.MigrationContext

/**
 * YomU 1.13 persisted a list of extensions to be loaded against a bundled kotlinx-serialization
 * 1.7.3 copy. That workaround is gone (the real cause was minSdk-driven desugaring, see
 * AndroidConfig.kt), so the leftover list is dropped.
 *
 * Runs on every start instead of being tied to a version: App.initializeMigrator() resets any
 * last_version_code below 141 to 0, so version-gated migrations never fire for YomU's own
 * version codes. Deleting an absent key is a no-op, so this costs nothing once it has run.
 */
class LegacySerializationCleanupMigration : Migration {
    override val version: Float = Migration.ALWAYS

    override suspend fun invoke(migrationContext: MigrationContext): Boolean {
        val preferenceStore = migrationContext.get<PreferenceStore>() ?: return false
        val legacyList = preferenceStore.getStringSet("legacy_serialization_extensions", emptySet())
        if (legacyList.isSet()) legacyList.delete()
        return true
    }
}
