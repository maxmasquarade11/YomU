package eu.kanade.tachiyomi.data.updater

import kotlinx.serialization.Serializable
import yokai.domain.base.models.Version

@Serializable
data class PendingAppUpdate(
    val version: String,
    val info: String,
    val downloadLink: String,
    val releaseLink: String,
    val downloadDigest: String? = null,
    val preRelease: Boolean = false,
)

fun shouldCheckForUpdatesNow(
    nowMs: Long,
    lastCheckMs: Long,
    minIntervalMs: Long,
    isUserPrompt: Boolean,
): Boolean {
    if (isUserPrompt) return true
    return nowMs >= lastCheckMs + minIntervalMs
}

fun shouldShowPendingUpdateDialog(
    pendingVersion: String,
    currentVersion: String,
    lastPromptedVersion: String,
): Boolean {
    if (pendingVersion.isBlank() || pendingVersion == lastPromptedVersion) return false
    return try {
        Version.parse(pendingVersion) > Version.parse(currentVersion)
    } catch (_: IllegalArgumentException) {
        false
    }
}

fun clampCustomLibraryUpdateHours(raw: String): Int? {
    val value = raw.trim().toIntOrNull() ?: return null
    return value.takeIf { it in 1..168 }
}
