package yokai.core.migration.migrations

import android.app.Application
import eu.kanade.tachiyomi.util.upscale.NativeUpscaler
import eu.kanade.tachiyomi.util.upscale.UpscaleModelCatalog
import eu.kanade.tachiyomi.util.upscale.UpscaleModelDownloader
import yokai.core.migration.Migration
import yokai.core.migration.MigrationContext
import yokai.domain.ui.settings.ReaderPreferences

/**
 * YomU 1.0.13 (versionCode 14): cleans up legacy v1 extracted model cache and switches
 * un-downloaded legacy 1.0.12 AI model selections to the new default FP16 SPAN model.
 */
class UpscaleModelCatalogMigration : Migration {
    override val version: Float = 14f

    override suspend fun invoke(migrationContext: MigrationContext): Boolean {
        val app = migrationContext.get<Application>() ?: return false
        NativeUpscaler.cleanupLegacyCacheOnce(app)

        val readerPreferences = migrationContext.get<ReaderPreferences>() ?: return false
        val pref = readerPreferences.imageEnhancementAiModel()
        val currentId = pref.get()
        val resolvedId = UpscaleModelCatalog.resolveAvailableModelId(currentId) {
            UpscaleModelDownloader.isInstalled(app, it)
        }
        if (resolvedId != currentId) {
            pref.set(resolvedId)
        }
        return true
    }
}
