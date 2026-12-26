package eu.kanade.tachiyomi.ui.security

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.biometric.BiometricManager
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.data.preference.PreferenceValues
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.main.SearchActivity
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil
import uy.kohesive.injekt.injectLazy
import java.util.*

object SecureActivityDelegate {

    private val preferences: PreferencesHelper by injectLazy()
    private val securityPreferences: SecurityPreferences by injectLazy()

    var locked: Boolean = true

    fun setSecure(activity: Activity?) {
        val incognitoMode = preferences.incognitoMode().get()
        val enabled = when (preferences.secureScreen().get()) {
            PreferenceValues.SecureScreenMode.ALWAYS -> true
            PreferenceValues.SecureScreenMode.INCOGNITO -> incognitoMode
            else -> false
        }
        activity?.window?.setSecureScreen(enabled)
    }

    private fun Window.setSecureScreen(enabled: Boolean) {
        if (enabled) {
            setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    @Suppress("DEPRECATION")
    fun promptLockIfNeeded(activity: Activity?, requireSuccess: Boolean = false) {
        if (activity == null || AuthenticatorUtil.isAuthenticating) return
        val lockApp = securityPreferences.useBiometrics().get()
        if (!lockApp) return
        val status = BiometricManager.from(activity).canAuthenticate(
            BiometricManager.Authenticators.DEVICE_CREDENTIAL or BiometricManager.Authenticators.BIOMETRIC_WEAK,
        )
        if (status == BiometricManager.BIOMETRIC_SUCCESS) {
            if (isAppLocked()) {
                launchBiometricActivity(activity, requireSuccess, unavailable = false)
            }
        } else if (shouldDisableBiometricsForStatus(status)) {
            securityPreferences.useBiometrics().set(false)
        } else if (isAppLocked()) {
            launchBiometricActivity(activity, requireSuccess, unavailable = true)
        }
    }

    @Suppress("DEPRECATION")
    private fun launchBiometricActivity(activity: Activity, requireSuccess: Boolean, unavailable: Boolean) {
        val intent = Intent(activity, BiometricActivity::class.java)
            .putExtra("fromSearch", (activity is SearchActivity) && !requireSuccess)
            .putExtra(BiometricActivity.EXTRA_UNAVAILABLE, unavailable)
        AuthenticatorUtil.isAuthenticating = true
        try {
            activity.startActivity(intent)
        } catch (_: Exception) {
            AuthenticatorUtil.isAuthenticating = false
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            activity.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, 0, 0)
        } else {
            activity.overridePendingTransition(0, 0)
        }
    }

    fun shouldBeLocked(): Boolean {
        val lockApp = securityPreferences.useBiometrics().get()
        if (lockApp && isAppLocked()) return true
        return false
    }

    private fun isAppLocked(): Boolean = locked && isLockTimerExpired(
        nowMs = Date().time,
        lastUnlockMs = preferences.lastUnlock().get(),
        lockAfterMinutes = preferences.lockAfter().get(),
    )
}

internal fun isLockTimerExpired(
    nowMs: Long,
    lastUnlockMs: Long,
    lockAfterMinutes: Int,
): Boolean = lockAfterMinutes <= 0 ||
    nowMs < lastUnlockMs ||
    nowMs >= lastUnlockMs + lockAfterMinutes * 60_000L

internal fun shouldDisableBiometricsForStatus(status: Int): Boolean =
    status == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ||
        status == BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ||
        status == BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED
