package eu.kanade.tachiyomi.ui.setting.track

import android.net.Uri
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.materialAlertDialog
import eu.kanade.tachiyomi.util.system.withUIContext
import yokai.i18n.*
import yokai.util.lang.getString
import android.R as AR

class AnilistLoginActivity : BaseOAuthLoginActivity() {

    private var confirmDialog: AlertDialog? = null

    override fun onDestroy() {
        confirmDialog?.dismiss()
        confirmDialog = null
        super.onDestroy()
    }

    override fun handleResult(data: Uri?) {
        val fragment = data?.fragment.orEmpty()
        val tokenRegex = "(?:^|&)access_token=([^&]+)".toRegex()
        val stateRegex = "(?:^|&)state=([^&]+)".toRegex()
        val token = tokenRegex.find(fragment)?.groupValues?.getOrNull(1)
        val returnedState = stateRegex.find(fragment)?.groupValues?.getOrNull(1)
            ?: data?.getQueryParameter("state")
        val validState = OAuthStateManager.consumeAndValidate(
            context = this,
            provider = OAuthStateManager.PROVIDER_ANILIST,
            returnedState = returnedState,
            requireStateParam = false,
        )
        if (!token.isNullOrBlank() && validState) {
            if (returnedState.isNullOrBlank()) {
                lifecycleScope.launchIO {
                    val accountInfo = trackManager.aniList.fetchAccountInfo(token)
                    withUIContext {
                        if (isFinishing || isDestroyed) return@withUIContext
                        val accountLabel = accountInfo?.let { (id, name) ->
                            name.ifBlank { id.toString() }
                        } ?: return@withUIContext run {
                            Logger.w { "AniList OAuth callback rejected: unable to verify account" }
                            returnToSettings()
                        }
                        confirmDialog = materialAlertDialog()
                            .setTitle(getString(MR.strings.anilist_confirm_link_title))
                            .setMessage(getString(MR.strings.anilist_confirm_link_message, accountLabel))
                            .setCancelable(false)
                            .setNegativeButton(AR.string.cancel) { _, _ ->
                                returnToSettings()
                            }
                            .setPositiveButton(getString(MR.strings.anilist_confirm_link_action)) { _, _ ->
                                lifecycleScope.launchIO {
                                    trackManager.aniList.login(token)
                                    returnToSettings()
                                }
                            }
                            .show()
                    }
                }
            } else {
                lifecycleScope.launchIO {
                    trackManager.aniList.login(token)
                    returnToSettings()
                }
            }
        } else {
            Logger.w { "AniList OAuth callback rejected (missing token or invalid state); keeping existing session" }
            returnToSettings()
        }
    }
}
