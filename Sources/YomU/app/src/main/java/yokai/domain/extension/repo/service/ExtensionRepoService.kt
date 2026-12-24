package yokai.domain.extension.repo.service

import androidx.core.net.toUri
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.extension.api.NetworkExtensionStore
import eu.kanade.tachiyomi.extension.api.decompressIfGzipped
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.util.storage.readByteArrayLimited
import eu.kanade.tachiyomi.util.system.withIOContext
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import okhttp3.OkHttpClient
import uy.kohesive.injekt.injectLazy
import yokai.domain.extension.repo.model.ExtensionRepo

class ExtensionRepoService(
    private val client: OkHttpClient,
) {

    private val json: Json by injectLazy()
    private val protoBuf: ProtoBuf by injectLazy()

    suspend fun fetchRepoDetails(
        repo: String,
    ): ExtensionRepo? {
        return withIOContext {
            fetchJsonRepoDetails(repo) ?: fetchProtobufRepoDetails(repo)
        }
    }

    private suspend fun fetchJsonRepoDetails(repo: String): ExtensionRepo? {
        val url = "$repo/repo.json".toUri()
        return try {
            val response = client.newCall(GET(url.toString())).awaitSuccess()
            val bytes = response.body.source().decompressIfGzipped().use {
                it.readByteArrayLimited(MAX_JSON_REPO_BYTES)
            }
            json.decodeFromString<ExtensionRepoMetaDto>(bytes.decodeToString())
                .toExtensionRepo(baseUrl = repo)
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
            val response = client.newCall(GET("$repo/index.pb")).awaitSuccess()
            val bytes = response.body.source().decompressIfGzipped().use {
                it.readByteArrayLimited(MAX_PROTO_REPO_BYTES)
            }
            val store = protoBuf.decodeFromByteArray<NetworkExtensionStore>(bytes)
            if (store.name.isBlank() || store.signingKey.isBlank()) return null
            ExtensionRepo(
                baseUrl = repo,
                name = store.name,
                shortName = store.badgeLabel.ifBlank { null },
                website = store.contact.website,
                signingKeyFingerprint = store.signingKey,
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
    }
}
