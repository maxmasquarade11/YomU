package eu.kanade.tachiyomi.data.track.bangumi

import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.track.bangumi.dto.BGMOAuth
import java.io.IOException
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.Interceptor
import okhttp3.Response
import uy.kohesive.injekt.injectLazy

class BangumiInterceptor(val bangumi: Bangumi) : Interceptor {

    private val json: Json by injectLazy()

    /**
     * OAuth object used for authenticated requests.
     */
    @Volatile
    private var oauth: BGMOAuth? = bangumi.restoreToken()
    private val authLock = Any()

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()

        val activeAuth = synchronized(authLock) {
            val currAuth = oauth ?: throw IOException("Not authenticated with Bangumi")
            if (currAuth.isExpired()) {
                val refreshToken = currAuth.refreshToken
                    ?: throw IOException("Bangumi refresh token missing")
                chain.proceed(BangumiApi.refreshTokenRequest(refreshToken)).use { response ->
                    if (response.isSuccessful) {
                        newAuth(json.decodeFromString<BGMOAuth>(response.body.string()))
                    }
                }
            }
            oauth ?: throw IOException("Not authenticated with Bangumi")
        }

        val authRequest = originalRequest.newBuilder()
            .header("User-Agent", "YomU/${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})")
            .header("Authorization", "Bearer ${activeAuth.accessToken}")
            .build()

        return chain.proceed(authRequest)
    }

    fun newAuth(oauth: BGMOAuth?) {
        synchronized(authLock) {
            this.oauth = if (oauth == null) {
                null
            } else {
                BGMOAuth(
                    oauth.accessToken,
                    oauth.tokenType,
                    System.currentTimeMillis() / 1000,
                    oauth.expiresIn,
                    oauth.refreshToken,
                    this.oauth?.userId,
                )
            }

            bangumi.saveToken(oauth)
        }
    }

    private fun addToken(token: String, oidFormBody: FormBody): FormBody {
        val newFormBody = FormBody.Builder()
        for (i in 0 until oidFormBody.size) {
            newFormBody.add(oidFormBody.name(i), oidFormBody.value(i))
        }
        newFormBody.add("access_token", token)
        return newFormBody.build()
    }
}
