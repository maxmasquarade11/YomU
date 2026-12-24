package yokai.domain.extension.repo.service

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import yokai.domain.extension.repo.model.ExtensionRepo

@Serializable
data class ExtensionRepoMetaDto(
    val meta: ExtensionRepoDto,
    // Present on repos that also publish a binary "index.pb" (e.g. Keiyoushi/Mihon's repo).
    // Points at the full URL of that protobuf index; null on repos that only ship legacy JSON.
    @SerialName("index_v2") val indexV2: String? = null,
)

@Serializable
data class ExtensionRepoDto(
    val name: String,
    val shortName: String? = null,
    val website: String,
    val signingKeyFingerprint: String,
)

fun ExtensionRepoMetaDto.toExtensionRepo(baseUrl: String): ExtensionRepo {
    return ExtensionRepo(
        baseUrl = baseUrl,
        name = meta.name,
        shortName = meta.shortName,
        website = meta.website,
        signingKeyFingerprint = meta.signingKeyFingerprint,
    )
}
