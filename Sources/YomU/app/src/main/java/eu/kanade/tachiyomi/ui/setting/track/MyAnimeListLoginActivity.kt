package eu.kanade.tachiyomi.ui.setting.track

import android.net.Uri
import androidx.lifecycle.lifecycleScope
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.util.system.launchIO

class MyAnimeListLoginActivity : BaseOAuthLoginActivity() {

    override fun handleResult(data: Uri?) {
        val code = data?.getQueryParameter("code")
        val state = data?.getQueryParameter("state")
        val validState = OAuthStateManager.consumeAndValidate(
            context = this,
            provider = OAuthStateManager.PROVIDER_MAL,
            returnedState = state,
            requireStateParam = true,
        )
        if (code != null && validState) {
            OAuthStateManager.consumePkceVerifier(this, OAuthStateManager.PROVIDER_MAL)?.let { verifier ->
                eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeListApi.setCodeVerifier(verifier)
            }
            lifecycleScope.launchIO {
                trackManager.myAnimeList.login(code)
                returnToSettings()
            }
        } else {
            Logger.w { "MyAnimeList OAuth callback rejected (missing code or invalid state); keeping existing session" }
            returnToSettings()
        }
    }
}
