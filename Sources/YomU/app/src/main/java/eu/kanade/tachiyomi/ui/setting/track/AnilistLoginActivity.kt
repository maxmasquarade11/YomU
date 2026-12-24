package eu.kanade.tachiyomi.ui.setting.track

import android.net.Uri
import androidx.lifecycle.lifecycleScope
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.util.system.launchIO

class AnilistLoginActivity : BaseOAuthLoginActivity() {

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
            lifecycleScope.launchIO {
                trackManager.aniList.login(token)
                returnToSettings()
            }
        } else {
            Logger.w { "AniList OAuth callback rejected (missing token or invalid state); keeping existing session" }
            returnToSettings()
        }
    }
}
