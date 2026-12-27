package eu.kanade.tachiyomi.ui.setting.track

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import java.security.SecureRandom

internal data class PendingOAuth(
    val state: String,
    val createdAtMs: Long,
)

internal fun validateOAuthState(
    pending: PendingOAuth?,
    returnedState: String?,
    requireStateParam: Boolean,
    nowMs: Long,
    ttlMs: Long = OAuthStateManager.STATE_TTL_MS,
): Boolean {
    if (pending == null || pending.state.isBlank()) return false
    if (nowMs - pending.createdAtMs > ttlMs || nowMs < pending.createdAtMs) return false
    return if (requireStateParam) {
        !returnedState.isNullOrBlank() && returnedState == pending.state
    } else {
        returnedState.isNullOrBlank() || returnedState == pending.state
    }
}

internal fun shouldClearPendingOAuthState(
    pending: PendingOAuth?,
    isValid: Boolean,
    nowMs: Long,
    ttlMs: Long = OAuthStateManager.STATE_TTL_MS,
): Boolean = isValid || pending == null || nowMs - pending.createdAtMs > ttlMs || nowMs < pending.createdAtMs

internal object OAuthStateManager {
    private const val PREFS_NAME = "oauth_pending_state"
    private const val KEY_STATE_SUFFIX = "_state"
    private const val KEY_TIME_SUFFIX = "_time"
    private const val KEY_PKCE_SUFFIX = "_pkce_verifier"
    internal const val STATE_TTL_MS = 10L * 60L * 1000L
    internal const val STATE_LESS_TTL_MS = 2L * 60L * 1000L

    const val PROVIDER_MAL = "mal"
    const val PROVIDER_ANILIST = "anilist"
    const val PROVIDER_SHIKIMORI = "shikimori"
    const val PROVIDER_BANGUMI = "bangumi"

    private val random = SecureRandom()

    fun createState(context: Context, provider: String): String {
        val bytes = ByteArray(24)
        random.nextBytes(bytes)
        val state = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit {
                putString("$provider$KEY_STATE_SUFFIX", state)
                putLong("$provider$KEY_TIME_SUFFIX", System.currentTimeMillis())
            }
        return state
    }

    fun consumeAndValidate(
        context: Context,
        provider: String,
        returnedState: String?,
        requireStateParam: Boolean,
    ): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storedState = prefs.getString("$provider$KEY_STATE_SUFFIX", null)
        val createdAt = prefs.getLong("$provider$KEY_TIME_SUFFIX", 0L)
        val pending = storedState?.let { PendingOAuth(it, createdAt) }
        val nowMs = System.currentTimeMillis()
        val effectiveTtlMs = if (!requireStateParam && returnedState.isNullOrBlank()) {
            STATE_LESS_TTL_MS
        } else {
            STATE_TTL_MS
        }
        val isValid = validateOAuthState(
            pending = pending,
            returnedState = returnedState,
            requireStateParam = requireStateParam,
            nowMs = nowMs,
            ttlMs = effectiveTtlMs,
        )
        if (shouldClearPendingOAuthState(pending = pending, isValid = isValid, nowMs = nowMs, ttlMs = effectiveTtlMs)) {
            prefs.edit {
                remove("$provider$KEY_STATE_SUFFIX")
                remove("$provider$KEY_TIME_SUFFIX")
            }
        }
        return isValid
    }

    fun savePkceVerifier(context: Context, provider: String, verifier: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit {
                putString("$provider$KEY_PKCE_SUFFIX", verifier)
            }
    }

    fun consumePkceVerifier(context: Context, provider: String): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = "$provider$KEY_PKCE_SUFFIX"
        val value = prefs.getString(key, null)
        prefs.edit { remove(key) }
        return value?.takeIf { it.isNotBlank() }
    }
}
