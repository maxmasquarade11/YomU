package yokai.domain.extension.repo.service

import androidx.core.net.toUri
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.extension.api.NetworkExtensionStore
import eu.kanade.tachiyomi.extension.api.decompressIfGzipped
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.util.storage.readByteArrayLimited
import eu.kanade.tachiyomi.util.system.withIOContext
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import uy.kohesive.injekt.injectLazy
import yokai.domain.extension.repo.model.ExtensionRepo

class ExtensionRepoService(
    private val client: OkHttpClient,
) {

    private val json: Json by injectLazy()
    private val protoBuf: ProtoBuf by injectLazy()

    private val httpsClient: OkHttpClient = client.newBuilder()
        .followSslRedirects(false)
        .addInterceptor { chain ->
            val req = chain.request()
            if (!req.url.isHttps) {
                throw SecurityException("Cleartext HTTP blocked for extension repo metadata: ${req.url.host}")
            }
            chain.proceed(req)
        }
        .build()

    suspend fun fetchRepoDetails(
        repo: String,
    ): ExtensionRepo? {
        val parsed = repo.trim().toHttpUrlOrNull() ?: return null
        if (!parsed.isHttps) return null
        return withIOContext {
            fetchJsonRepoDetails(repo) ?: fetchProtobufRepoDetails(repo)
        }
    }

    private suspend fun fetchJsonRepoDetails(repo: String): ExtensionRepo? {
        val url = "$repo/repo.json".toUri()
        return try {
            val response = httpsClient.newCall(GET(url.toString())).awaitSuccess()
            val bytes = response.body.source().decompressIfGzipped().use {
                it.readByteArrayLimited(MAX_JSON_REPO_BYTES)
            }
            val meta = json.decodeFromString<ExtensionRepoMetaDto>(bytes.decodeToString())
            val fingerprint = meta.meta.signingKeyFingerprint.normalizedValidFingerprint() ?: return null
            if (meta.meta.name.isBlank()) return null
            meta.toExtensionRepo(baseUrl = repo).copy(signingKeyFingerprint = fingerprint)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Repos following the layout introduced by Keiyoushi in December 2026 no longer publish
     * `repo.json`; their metadata lives in the protobuf `index.pb` itself.
     */
    private suspend fun fetchProtobufRepoDetails(repo: String): ExtensionRepo? {
        return try {
            val response = httpsClient.newCall(GET("$repo/index.pb")).awaitSuccess()
            val bytes = response.body.source().decompressIfGzipped().use {
                it.readByteArrayLimited(MAX_PROTO_REPO_BYTES)
            }
            val store = protoBuf.decodeFromByteArray<NetworkExtensionStore>(bytes)
            val fingerprint = store.signingKey.normalizedValidFingerprint() ?: return null
            if (store.name.isBlank()) return null
            ExtensionRepo(
                baseUrl = repo,
                name = store.name,
                shortName = store.badgeLabel.ifBlank { null },
                website = store.contact.website,
                signingKeyFingerprint = fingerprint,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.e(e) { "Failed to fetch repo details" }
            null
        }
    }

    companion object {
        private const val MAX_JSON_REPO_BYTES = 2L * 1024 * 1024
        private const val MAX_PROTO_REPO_BYTES = 32L * 1024 * 1024
        private val SHA256_HEX_REGEX = Regex("^[0-9a-f]{64}$")

        internal fun String.normalizedValidFingerprint(): String? =
            trim().lowercase(Locale.ROOT).takeIf { SHA256_HEX_REGEX.matches(it) }
    }
}
