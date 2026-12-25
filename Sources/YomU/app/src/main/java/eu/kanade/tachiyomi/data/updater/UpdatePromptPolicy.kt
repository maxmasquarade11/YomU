package eu.kanade.tachiyomi.data.updater

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import yokai.domain.base.models.Version

private val updatePolicyJson = Json { ignoreUnknownKeys = true }

@Serializable
data class PendingAppUpdate(
    val version: String,
    val info: String,
    val downloadLink: String,
    val releaseLink: String,
    val downloadDigest: String? = null,
    val preRelease: Boolean = false,
)

fun parseAvailablePendingUpdate(
    rawJson: String,
    currentVersion: String,
): PendingAppUpdate? {
    if (rawJson.isBlank()) return null
    val pending = try {
        updatePolicyJson.decodeFromString(PendingAppUpdate.serializer(), rawJson)
    } catch (_: Exception) {
        return null
    }
    if (pending.version.isBlank()) return null
    return try {
        if (Version.parse(pending.version) > Version.parse(currentVersion)) pending else null
    } catch (_: IllegalArgumentException) {
        null
    }
}

fun hasAvailablePendingUpdate(
    rawJson: String,
    currentVersion: String,
): Boolean = parseAvailablePendingUpdate(rawJson, currentVersion) != null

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
