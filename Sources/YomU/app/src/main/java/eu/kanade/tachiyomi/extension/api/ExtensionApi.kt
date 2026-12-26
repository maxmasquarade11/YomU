package eu.kanade.tachiyomi.extension.api

import android.content.Context
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.extension.model.LoadResult
import eu.kanade.tachiyomi.extension.util.ExtensionLoader
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.parseAs
import eu.kanade.tachiyomi.util.storage.readByteArrayLimited
import eu.kanade.tachiyomi.util.system.withIOContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import yokai.domain.extension.repo.interactor.GetExtensionRepo
import yokai.domain.extension.repo.interactor.UpdateExtensionRepo
import yokai.domain.extension.repo.model.ExtensionRepo
import yokai.domain.extension.repo.service.ExtensionRepoMetaDto

internal class ExtensionApi {

    private val json: Json by injectLazy()
    private val protoBuf: ProtoBuf by injectLazy()
    private val networkService: NetworkHelper by injectLazy()
    private val getExtensionRepo: GetExtensionRepo by injectLazy()
    private val updateExtensionRepo: UpdateExtensionRepo by injectLazy()
    private val httpsClient by lazy {
        networkService.client.newBuilder()
            .followSslRedirects(false)
            .addInterceptor { chain ->
                val request = chain.request()
                if (!request.url.isHttps) {
                    throw SecurityException("Cleartext HTTP blocked for extension repository: ${request.url.host}")
                }
                chain.proceed(request)
            }
            .build()
    }

    suspend fun findExtensions(): List<Extension.Available> {
        return withIOContext {
            val all = getExtensionRepo.getAll()
                .map { async { getExtensions(it) } }
                .awaitAll()
                .flatten()
            deduplicateExtensions(all)
        }
    }

    private suspend fun getExtensions(
        repo: ExtensionRepo,
    ): List<Extension.Available> {
        val repoBaseUrl = repo.baseUrl
        val repoKey = repo.signingKeyFingerprint.takeIf { it.isNotBlank() }
        return try {
            val meta = fetchRepoMeta(repoBaseUrl)
            val rawIndexV2 = meta?.indexV2
            val indexV2Url = if (rawIndexV2 != null) {
                resolveExtensionIndexUrl(repoBaseUrl, rawIndexV2)
                    ?: throw SecurityException("Rejected unsafe index_v2 URL for $repoBaseUrl")
            } else {
                null
            }
            when {
                // Legacy repos declare a protobuf index via `index_v2` in repo.json.
                indexV2Url != null -> getExtensionsFromProtobuf(indexV2Url, repoBaseUrl, repoKey)
                // Legacy repos without a protobuf index serve `index.min.json` directly.
                meta != null -> getExtensionsFromJson(repoBaseUrl, repoKey)
                // Current repos (e.g. Keiyoushi since 2026-12-16) publish `index.pb` directly
                // at the base URL with no repo.json at all.
                else -> getExtensionsFromNewLayout(repoBaseUrl, repoKey)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Logger.e(e) { "Failed to get extensions from $repoBaseUrl" }
            emptyList()
        }
    }

    private suspend fun fetchRepoMeta(repoBaseUrl: String): ExtensionRepoMetaDto? {
        return try {
            val response = httpsClient
                .newCall(GET("$repoBaseUrl/repo.json"))
                .awaitSuccess()
            val bytes = response.body.source().decompressIfGzipped().use {
                it.readByteArrayLimited(MAX_REPO_META_BYTES)
            }
            json.decodeFromString<ExtensionRepoMetaDto>(decodeUtf8NoBom(bytes))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun getExtensionsFromNewLayout(
        repoBaseUrl: String,
        fallbackSigningKey: String? = null,
    ): List<Extension.Available> {
        return try {
            getExtensionsFromProtobuf("$repoBaseUrl/index.pb", repoBaseUrl, fallbackSigningKey)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            try {
                // Current Keiyoushi repo layout serves index.json alongside index.pb (index.min.json is 404).
                getExtensionsFromIndexJsonV2(repoBaseUrl, fallbackSigningKey)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Repos that never shipped repo.json or index.json but still provide the legacy JSON index.
                getExtensionsFromJson(repoBaseUrl, fallbackSigningKey)
            }
        }
    }

    private suspend fun getExtensionsFromIndexJsonV2(
        repoBaseUrl: String,
        fallbackSigningKey: String? = null,
    ): List<Extension.Available> {
        val response = httpsClient
            .newCall(GET("$repoBaseUrl/index.json"))
            .awaitSuccess()

        val bytes = response.body.source().decompressIfGzipped().use {
            it.readByteArrayLimited(MAX_INDEX_BYTES)
        }
        val hasPinnedKey = fallbackSigningKey?.trim()?.let { it.isNotEmpty() && !it.startsWith("NOFINGERPRINT") } == true
        val parsed = parseIndexJsonV2(decodeUtf8NoBom(bytes), repoBaseUrl, json)
        val resolved = mutableListOf<Extension.Available>()
        for (ext in parsed) {
            val effectiveKey = resolvePinnedSigningKey(fallbackSigningKey, ext.signingKey)
            if (hasPinnedKey && effectiveKey == null) {
                Logger.e { "Signing key mismatch in index.json for $repoBaseUrl (${ext.pkgName})" }
                return emptyList()
            }
            resolved.add(if (effectiveKey != ext.signingKey) ext.copy(signingKey = effectiveKey) else ext)
        }
        return resolved
            .filter {
                it.libVersion >= ExtensionLoader.LIB_VERSION_MIN && it.libVersion <= ExtensionLoader.LIB_VERSION_MAX
            }
    }

    private suspend fun getExtensionsFromJson(
        repoBaseUrl: String,
        signingKey: String? = null,
    ): List<Extension.Available> {
        val response = httpsClient
            .newCall(GET("$repoBaseUrl/index.min.json"))
            .awaitSuccess()

        val bytes = response.body.source().decompressIfGzipped().use {
            it.readByteArrayLimited(MAX_INDEX_BYTES)
        }
        return json.decodeFromString<List<ExtensionJsonObject>>(decodeUtf8NoBom(bytes))
            .toExtensions(repoBaseUrl, signingKey)
    }

    private suspend fun getExtensionsFromProtobuf(
        indexUrl: String,
        repoBaseUrl: String,
        fallbackSigningKey: String? = null,
    ): List<Extension.Available> {
        val response = httpsClient
            .newCall(GET(indexUrl))
            .awaitSuccess()

        val bytes = response.body.source().decompressIfGzipped().use {
            it.readByteArrayLimited(MAX_INDEX_BYTES)
        }
        val store = protoBuf.decodeFromByteArray<NetworkExtensionStore>(bytes)
        val hasPinnedKey = fallbackSigningKey?.trim()?.let { it.isNotEmpty() && !it.startsWith("NOFINGERPRINT") } == true
        val effectiveKey = resolvePinnedSigningKey(fallbackSigningKey, store.signingKey)
        if (hasPinnedKey && effectiveKey == null) {
            Logger.e { "Signing key mismatch in protobuf index for $repoBaseUrl" }
            return emptyList()
        }
        val extensions = store.extensionList?.toAvailableExtensions(repoBaseUrl, effectiveKey) ?: run {
            val rawListUrl = store.extensionListUrl?.takeIf { it.isNotBlank() } ?: return emptyList()
            val resolvedListUrl = resolveExtensionIndexUrl(repoBaseUrl, rawListUrl) ?: return emptyList()
            val listResponse = httpsClient
                .newCall(GET(resolvedListUrl))
                .awaitSuccess()
            val listBytes = listResponse.body.source().decompressIfGzipped().use {
                it.readByteArrayLimited(MAX_INDEX_BYTES)
            }
            if (isJsonPayload(listBytes)) {
                json.decodeFromString<List<ExtensionJsonObject>>(decodeUtf8NoBom(listBytes))
                    .toExtensions(repoBaseUrl, effectiveKey)
            } else {
                protoBuf.decodeFromByteArray<NetworkExtensionStore.ExtensionList>(listBytes)
                    .toAvailableExtensions(repoBaseUrl, effectiveKey)
            }
        }

        return extensions
            .filter {
                it.libVersion >= ExtensionLoader.LIB_VERSION_MIN && it.libVersion <= ExtensionLoader.LIB_VERSION_MAX
            }
    }

    suspend fun checkForUpdates(context: Context, prefetchedExtensions: List<Extension.Available>? = null): List<Extension.Available> {
        return withIOContext {
            val extensions = prefetchedExtensions ?: findExtensions()

            // Update extension repo details
            updateExtensionRepo.awaitAll()

            val extensionManager: ExtensionManager = Injekt.get()
            val installedExtensions = extensionManager.installedExtensionsFlow.value.ifEmpty {
                ExtensionLoader.loadExtensionAsync(context)
                    .filterIsInstance<LoadResult.Success>()
                    .map { it.extension }
            }

            val extensionsWithUpdate = mutableListOf<Extension.Available>()
            for (installedExt in installedExtensions) {
                val pkgName = installedExt.pkgName
                val availableExt = extensions.find { it.pkgName == pkgName } ?: continue
                val hasUpdatedVer = availableExt.versionCode > installedExt.versionCode
                val hasUpdatedLib = availableExt.libVersion > installedExt.libVersion
                val hasUpdate = hasUpdatedVer || hasUpdatedLib
                if (hasUpdate) {
                    extensionsWithUpdate.add(availableExt)
                }
            }

            extensionsWithUpdate
        }
    }

    private fun List<ExtensionJsonObject>.toExtensions(
        repoUrl: String,
        signingKey: String? = null,
    ): List<Extension.Available> {
        val normalizedKey = signingKey?.trim()?.takeIf { it.isNotEmpty() }
        return this
            .filter {
                val libVersion = it.extractLibVersion()
                libVersion >= ExtensionLoader.LIB_VERSION_MIN && libVersion <= ExtensionLoader.LIB_VERSION_MAX
            }
            .filterNot { it.isNagEntry() }
            .map {
                Extension.Available(
                    name = it.name.substringAfter("Tachiyomi: "),
                    pkgName = it.pkg,
                    versionName = it.version,
                    versionCode = it.code,
                    libVersion = it.extractLibVersion(),
                    lang = it.lang,
                    isNsfw = it.nsfw == 1,
                    sources = it.sources ?: emptyList(),
                    apkName = it.apk,
                    iconUrl = "$repoUrl/icon/${it.pkg}.png",
                    repoUrl = repoUrl,
                    signingKey = normalizedKey,
                )
            }
    }

    fun getApkUrl(extension: ExtensionManager.ExtensionInfo): String {
        // Protobuf-sourced extensions carry a full, already-resolved APK URL (which may point at
        // a CDN mirror rather than this repo's own host) — use it as-is. Legacy JSON repos only
        // ever gave us a bare filename, which still needs "$repoUrl/apk/" prefixed.
        if (extension.apkName.startsWith("http://") || extension.apkName.startsWith("https://")) {
            return extension.apkName
        }
        return "${extension.repoUrl}/apk/${extension.apkName}"
    }

    private fun ExtensionJsonObject.extractLibVersion(): Double {
        return version.substringBeforeLast('.').toDoubleOrNull() ?: 0.0
    }

    /**
     * Some repos inject fake "extensions" that aren't real manga sources — they're just an APK
     * (e.g. "Outdated App", "Update to Mihon x.xx") meant to nag users of unofficial forks into
     * installing something else. A genuine Tachiyomi/Mihon-format extension always declares at
     * least one real source; these nag entries never do. Filter them out defensively, plus a
     * name-based fallback in case a repo ever ships one with a non-empty but bogus sources list.
     */
    private fun ExtensionJsonObject.isNagEntry(): Boolean {
        if (sources.isNullOrEmpty()) return true
        val lowerName = name.lowercase()
        return NAG_NAME_KEYWORDS.any { lowerName.contains(it) }
    }

    private companion object {
        const val MAX_REPO_META_BYTES = 2L * 1024L * 1024L
        const val MAX_INDEX_BYTES = 32L * 1024L * 1024L
        val NAG_NAME_KEYWORDS = listOf("outdated app", "update to mihon", "update to tachiyomi")
    }
}

@Serializable
private data class ExtensionJsonObject(
    val name: String,
    val pkg: String,
    val apk: String,
    val lang: String,
    val code: Long,
    val version: String,
    val nsfw: Int,
    val hasReadme: Int = 0,
    val hasChangelog: Int = 0,
    val sources: List<Extension.AvailableSource>?,
)

internal fun decodeUtf8NoBom(bytes: ByteArray): String {
    val hasBom = bytes.size >= 3 &&
        bytes[0] == 0xEF.toByte() &&
        bytes[1] == 0xBB.toByte() &&
        bytes[2] == 0xBF.toByte()
    return if (hasBom) bytes.decodeToString(startIndex = 3) else bytes.decodeToString()
}

internal fun resolveExtensionIndexUrl(repoBaseUrl: String, rawListUrl: String): String? {
    val trimmed = rawListUrl.trim()
    if (trimmed.isEmpty()) return null
    val base = (repoBaseUrl.trimEnd('/') + "/").toHttpUrlOrNull() ?: return null
    val resolved = base.resolve(trimmed) ?: return null
    if (base.isHttps && !resolved.isHttps) return null
    return resolved.toString()
}

internal fun isJsonPayload(bytes: ByteArray): Boolean {
    var i = 0
    if (bytes.size >= 3 &&
        bytes[0] == 0xEF.toByte() &&
        bytes[1] == 0xBB.toByte() &&
        bytes[2] == 0xBF.toByte()
    ) {
        i = 3
    }
    while (i < bytes.size) {
        val b = bytes[i].toInt() and 0xFF
        if (b == ' '.code || b == '\t'.code || b == '\n'.code || b == '\r'.code) {
            i++
            continue
        }
        return b == '{'.code || b == '['.code
    }
    return false
}

internal fun deduplicateExtensions(extensions: List<Extension.Available>): List<Extension.Available> {
    return extensions
        .groupBy { it.pkgName }
        .values
        .map { candidates -> candidates.maxBy { it.versionCode } }
}

internal fun resolvePinnedSigningKey(
    pinnedRepoKey: String?,
    remoteIndexKey: String?,
): String? {
    val pinned = pinnedRepoKey?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("NOFINGERPRINT") }
    val remote = remoteIndexKey?.trim()?.takeIf { it.isNotEmpty() }
    if (pinned != null) {
        if (remote != null && !pinned.equals(remote, ignoreCase = true)) {
            return null
        }
        return pinned
    }
    return remote
}
