package eu.kanade.tachiyomi.extension.api

import eu.kanade.tachiyomi.extension.model.Extension
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.protobuf.ProtoNumber
import okio.BufferedSource
import okio.buffer
import okio.gzip

/**
 * Binary protobuf format used by repos (e.g. Keiyoushi, the official Mihon extension repo) that
 * serve an `index.pb` alongside/instead of the legacy `index.min.json`. Field numbers must match
 * the producer's schema exactly — this mirrors the schema Mihon itself uses to read its own repo.
 */
@Serializable
internal data class NetworkExtensionStore(
    @ProtoNumber(1) val name: String,
    @ProtoNumber(2) val badgeLabel: String,
    @ProtoNumber(3) val signingKey: String,
    @ProtoNumber(4) val contact: Contact,
    @ProtoNumber(5) val iconUrl: String? = null,
    @ProtoNumber(101) val extensionList: ExtensionList? = null,
    @ProtoNumber(102) val extensionListUrl: String? = null,
) {
    @Serializable
    data class Contact(
        @ProtoNumber(1) val website: String,
        @ProtoNumber(2) val discord: String? = null,
    )

    @Serializable
    data class ExtensionList(@ProtoNumber(1) val extensions: List<ExtensionEntry> = emptyList())

    @Serializable
    data class ExtensionEntry(
        @ProtoNumber(1) val name: String,
        @ProtoNumber(2) val packageName: String,
        @ProtoNumber(3) val resources: Resources,
        @ProtoNumber(4) val extensionLib: String,
        @ProtoNumber(5) val versionCode: Long,
        @ProtoNumber(6) val versionName: String,
        @ProtoNumber(7) val contentWarning: ContentWarning = ContentWarning.UNSPECIFIED,
        @ProtoNumber(8) val sources: List<SourceEntry> = emptyList(),
    )

    @Serializable
    data class Resources(
        @ProtoNumber(1) val apkUrl: String,
        @ProtoNumber(2) val iconUrl: String,
    )

    @Serializable
    data class SourceEntry(
        @ProtoNumber(1) val id: Long,
        @ProtoNumber(2) val name: String,
        @ProtoNumber(3) val language: String,
        @ProtoNumber(4) val homeUrl: String = "",
        @ProtoNumber(5) val mirrorUrls: List<String> = emptyList(),
        @ProtoNumber(7) val message: String? = null,
    )

    @Suppress("unused")
    enum class ContentWarning {
        @ProtoNumber(0) UNSPECIFIED,
        @ProtoNumber(1) SAFE,
        @ProtoNumber(2) MIXED,
        @ProtoNumber(3) NSFW,
    }
}

/**
 * Maps a decoded protobuf index straight to this app's [Extension.Available] model. Mirrors
 * [ExtensionApi.toExtensions] (JSON path): same lib-version gate and nag-entry filtering apply
 * to whoever calls this, since neither format is exempt from a repo shipping junk entries.
 */
internal fun NetworkExtensionStore.ExtensionList.toAvailableExtensions(
    repoUrl: String,
    signingKey: String? = null,
): List<Extension.Available> {
    val normalizedKey = signingKey?.trim()?.takeIf { it.isNotEmpty() }
    return extensions
        .filter { it.sources.isNotEmpty() }
        .map { entry ->
            val lang = entry.sources.map { it.language }.toSet()
            Extension.Available(
                name = entry.name,
                pkgName = entry.packageName,
                // Absolute URL from the repo itself (may point at a CDN mirror, not necessarily
                // this repo's own host) — kept as-is; getApkUrl() below returns it unmodified
                // when it already looks like a full URL instead of re-deriving "$repoUrl/apk/...".
                apkName = entry.resources.apkUrl,
                iconUrl = entry.resources.iconUrl,
                versionName = entry.versionName,
                versionCode = entry.versionCode,
                libVersion = entry.extensionLib.toDoubleOrNull() ?: 0.0,
                lang = if (lang.size == 1) lang.first() else "all",
                isNsfw = entry.contentWarning == NetworkExtensionStore.ContentWarning.MIXED ||
                    entry.contentWarning == NetworkExtensionStore.ContentWarning.NSFW,
                sources = entry.sources.map {
                    Extension.AvailableSource(
                        name = it.name,
                        id = it.id,
                        lang = it.language,
                        baseUrl = it.homeUrl,
                    )
                },
                repoUrl = repoUrl,
                signingKey = normalizedKey,
            )
        }
}

internal fun parseIndexJsonV2(
    rawJson: String,
    repoUrl: String,
    json: Json,
): List<Extension.Available> {
    val root = json.parseToJsonElement(rawJson).jsonObject
    val signingKey = root["signingKey"]?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }
    val extensionsArray = root["extensionList"]?.jsonObject?.get("extensions")?.jsonArray ?: return emptyList()

    return extensionsArray.mapNotNull { elem ->
        val obj = elem as? JsonObject ?: return@mapNotNull null
        val sourcesArray = obj["sources"]?.jsonArray ?: return@mapNotNull null
        if (sourcesArray.isEmpty()) return@mapNotNull null

        val resources = obj["resources"]?.jsonObject ?: return@mapNotNull null
        val apkUrl = resources["apkUrl"]?.jsonPrimitive?.content ?: return@mapNotNull null
        val iconUrl = resources["iconUrl"]?.jsonPrimitive?.content.orEmpty()
        val name = obj["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
        val pkgName = obj["packageName"]?.jsonPrimitive?.content ?: return@mapNotNull null
        val versionName = obj["versionName"]?.jsonPrimitive?.content ?: return@mapNotNull null
        val versionCodePrim = obj["versionCode"]?.jsonPrimitive
        val versionCode = versionCodePrim?.longOrNull
            ?: versionCodePrim?.content?.toLongOrNull()
            ?: return@mapNotNull null
        val libVersion = obj["extensionLib"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0

        val warningPrim = obj["contentWarning"]?.jsonPrimitive
        val warningInt = warningPrim?.intOrNull
        val warningStr = warningPrim?.content.orEmpty()
        val isNsfw = warningInt == 2 ||
            warningInt == 3 ||
            warningStr.equals("CONTENT_WARNING_MIXED", ignoreCase = true) ||
            warningStr.equals("CONTENT_WARNING_NSFW", ignoreCase = true) ||
            warningStr.equals("MIXED", ignoreCase = true) ||
            warningStr.equals("NSFW", ignoreCase = true)

        val sources = sourcesArray.mapNotNull { srcElem ->
            val s = srcElem as? JsonObject ?: return@mapNotNull null
            val idPrim = s["id"]?.jsonPrimitive
            val id = idPrim?.longOrNull ?: idPrim?.content?.toLongOrNull() ?: return@mapNotNull null
            val sName = s["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val sLang = s["language"]?.jsonPrimitive?.content.orEmpty()
            val homeUrl = s["homeUrl"]?.jsonPrimitive?.content.orEmpty()
            Extension.AvailableSource(
                name = sName,
                id = id,
                lang = sLang,
                baseUrl = homeUrl,
            )
        }
        if (sources.isEmpty()) return@mapNotNull null
        val langs = sources.map { it.lang }.toSet()

        Extension.Available(
            name = name,
            pkgName = pkgName,
            versionName = versionName,
            versionCode = versionCode,
            libVersion = libVersion,
            lang = if (langs.size == 1) langs.first() else "all",
            isNsfw = isNsfw,
            sources = sources,
            apkName = apkUrl,
            iconUrl = iconUrl,
            repoUrl = repoUrl,
            signingKey = signingKey,
        )
    }
}

/** Decompresses an index response body if it is still gzip-wrapped by the transport. */
internal fun BufferedSource.decompressIfGzipped(): BufferedSource {
    val isGzip = peek().use { peeked ->
        try {
            peeked.readShort().toInt() == 0x1f8b
        } catch (_: Exception) {
            false
        }
    }
    return if (isGzip) gzip().buffer() else this
}
