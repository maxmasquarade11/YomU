package eu.kanade.tachiyomi.ui.setting.track

import android.net.Uri
import androidx.lifecycle.lifecycleScope
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.util.system.launchIO
class ShikimoriLoginActivity : BaseOAuthLoginActivity() {

    override fun handleResult(data: Uri?) {
        val code = data?.getQueryParameter("code")
        val state = data?.getQueryParameter("state")
        val validState = OAuthStateManager.consumeAndValidate(
            context = this,
            provider = OAuthStateManager.PROVIDER_SHIKIMORI,
            returnedState = state,
            requireStateParam = true,
        )
        if (code != null && validState) {
            lifecycleScope.launchIO {
                trackManager.shikimori.login(code)
                returnToSettings()
            }
        } else {
            Logger.w { "Shikimori OAuth callback rejected (missing code or invalid state); keeping existing session" }
            returnToSettings()
        }
    }
}
