package eu.kanade.tachiyomi.ui.setting.track

import android.net.Uri
import androidx.lifecycle.lifecycleScope
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.util.system.launchIO

class BangumiLoginActivity : BaseOAuthLoginActivity() {

    override fun handleResult(data: Uri?) {
        val code = data?.getQueryParameter("code")
        if (code != null) {
            lifecycleScope.launchIO {
                trackManager.bangumi.login(code)
                returnToSettings()
            }
        } else {
            Logger.w { "Bangumi OAuth callback missing code; keeping existing session" }
            returnToSettings()
        }
    }
}
