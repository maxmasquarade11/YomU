package eu.kanade.tachiyomi.ui.setting.track

import android.net.Uri
import androidx.lifecycle.lifecycleScope
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.util.system.launchIO

class MyAnimeListLoginActivity : BaseOAuthLoginActivity() {

    override fun handleResult(data: Uri?) {
        val code = data?.getQueryParameter("code")
        if (code != null) {
            lifecycleScope.launchIO {
                trackManager.myAnimeList.login(code)
                returnToSettings()
            }
        } else {
            Logger.w { "MyAnimeList OAuth callback missing code; keeping existing session" }
            returnToSettings()
        }
    }
}
