package eu.kanade.tachiyomi.ui.security

import android.os.Bundle
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.ui.base.activity.BaseThemedActivity
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil
import eu.kanade.tachiyomi.util.system.materialAlertDialog
import eu.kanade.tachiyomi.util.view.setNegativeButton
import eu.kanade.tachiyomi.util.view.setPositiveButton
import uy.kohesive.injekt.injectLazy
import yokai.i18n.*
import yokai.util.lang.getString
import java.util.*

class BiometricActivity : BaseThemedActivity() {
    private val securityPreferences: SecurityPreferences by injectLazy()
    private var fromSearch: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fromSearch = intent.getBooleanExtra("fromSearch", false)
        AuthenticatorUtil.isAuthenticating = true
        if (intent.getBooleanExtra(EXTRA_UNAVAILABLE, false)) {
            showUnavailableDialog()
        } else {
            showBiometricPrompt()
        }
    }

    private fun showBiometricPrompt() {
        val biometricPrompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    AuthenticatorUtil.isAuthenticating = false
                    closeLockedScreen()
                }

                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    SecureActivityDelegate.locked = false
                    AuthenticatorUtil.isAuthenticating = false
                    preferences.lastUnlock().set(Date().time)
                    finish()
                }
            },
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(MR.strings.unlock_library))
            .setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL or BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .build()

        biometricPrompt.authenticate(promptInfo)
    }

    private fun showUnavailableDialog() {
        materialAlertDialog()
            .setTitle(getString(MR.strings.biometric_temporarily_unavailable_title))
            .setMessage(getString(MR.strings.biometric_temporarily_unavailable_message))
            .setCancelable(false)
            .setPositiveButton(MR.strings.retry) { _, _ ->
                val status = BiometricManager.from(this).canAuthenticate(
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL or BiometricManager.Authenticators.BIOMETRIC_WEAK,
                )
                when {
                    status == BiometricManager.BIOMETRIC_SUCCESS -> showBiometricPrompt()
                    shouldDisableBiometricsForStatus(status) -> {
                        securityPreferences.useBiometrics().set(false)
                        SecureActivityDelegate.locked = false
                        AuthenticatorUtil.isAuthenticating = false
                        finish()
                    }
                    else -> showUnavailableDialog()
                }
            }
            .setNegativeButton(MR.strings.close) { _, _ ->
                AuthenticatorUtil.isAuthenticating = false
                closeLockedScreen()
            }
            .show()
    }

    private fun closeLockedScreen() {
        if (fromSearch) {
            finish()
        } else {
            finishAffinity()
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            AuthenticatorUtil.isAuthenticating = false
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_UNAVAILABLE = "biometric_unavailable"
    }
}
