package eu.kanade.tachiyomi.util.upscale

import dev.icerock.moko.resources.StringResource
import yokai.i18n.*

data class UpscaleModelFileSpec(
    val fileName: String,
    val url: String,
    val sha256: String,
    val sizeBytes: Long,
)

enum class ChannelOrder {
    BGR,
    RGB,
}

data class UpscaleModelSpec(
    val id: String,
    val titleRes: StringResource,
    val summaryRes: StringResource,
    val scale: Int,
    val prepadding: Int,
    val bundled: Boolean,
    val approxSizeBytes: Long,
    val channelOrder: ChannelOrder = ChannelOrder.BGR,
    val paramFile: UpscaleModelFileSpec? = null,
    val binFile: UpscaleModelFileSpec? = null,
)

object UpscaleModelCatalog {

    const val DEFAULT_MODEL_ID = "nomosuni-span-2x"

    // Pinned immutable commit bases so raw download URLs and SHA-256 hashes cannot drift.
    private const val UPSTREAM_MODEL_BASE =
        "https://raw.githubusercontent.com/HaoweiLi97/mihon_img_upscale/b69635f62bc06add90e9780654a50b6ad3597dc0/app/src/main/assets"
    private const val UPSTREAM_W2XEX_BASE =
        "https://raw.githubusercontent.com/ruzhe85/MihonSY/de14d9dce62f3d45d80dbd0038906348d642f345/app/src/main/assets"
    private const val UPSTREAM_ANIMEJANAI_BASE =
        "https://raw.githubusercontent.com/Justin62628/animejanai-ncnn-vulkan/72453df3f2c0316e2c468364e3d1ef0cf756dce3/models"

    internal val ALLOWED_DOWNLOAD_URL_PREFIXES: List<String> = listOf(
        "$UPSTREAM_MODEL_BASE/",
        "$UPSTREAM_W2XEX_BASE/",
        "$UPSTREAM_ANIMEJANAI_BASE/",
    )

    val models: List<UpscaleModelSpec> = listOf(
        // Bundled FP16 SPAN models (displayed first).
        UpscaleModelSpec(
            id = DEFAULT_MODEL_ID,
            titleRes = MR.strings.upscale_model_nomosuni_span_2x,
            summaryRes = MR.strings.upscale_model_nomosuni_span_2x_summary,
            scale = 2,
            prepadding = 21,
            bundled = true,
            approxSizeBytes = 829_586L,
            channelOrder = ChannelOrder.BGR,
        ),
        UpscaleModelSpec(
            id = "modern-spanimation-v1-2x",
            titleRes = MR.strings.upscale_model_modern_spanimation_v1_2x,
            summaryRes = MR.strings.upscale_model_modern_spanimation_v1_2x_summary,
            scale = 2,
            prepadding = 21,
            bundled = true,
            approxSizeBytes = 1_462_451L,
            channelOrder = ChannelOrder.RGB,
        ),
        UpscaleModelSpec(
            id = "hfa2k-ludvae-span-2x",
            titleRes = MR.strings.upscale_model_hfa2k_ludvae_span_2x,
            summaryRes = MR.strings.upscale_model_hfa2k_ludvae_span_2x_summary,
            scale = 2,
            prepadding = 21,
            bundled = true,
            approxSizeBytes = 829_586L,
            channelOrder = ChannelOrder.RGB,
        ),
        // Optional on-demand downloadable models (SHA-256 verified).
        UpscaleModelSpec(
            id = "animejanai-v2-ultra-compact-2x",
            titleRes = MR.strings.upscale_model_animejanai_v2_ultra_compact_2x,
            summaryRes = MR.strings.upscale_model_animejanai_v2_ultra_compact_2x_summary,
            scale = 2,
            prepadding = 10,
            bundled = false,
            approxSizeBytes = 1_221_810L,
            channelOrder = ChannelOrder.RGB,
            paramFile = UpscaleModelFileSpec(
                fileName = "model.param",
                url = "$UPSTREAM_ANIMEJANAI_BASE/animejanai-v2-ultra-compact-x2/animejanai-v2-ultra-compact-x2.param",
                sha256 = "1eee13b95a5a8e4483930cebdf79400623339f01ce10dcd1eeef8606286f3631",
                sizeBytes = 2_906L,
            ),
            binFile = UpscaleModelFileSpec(
                fileName = "model.bin",
                url = "$UPSTREAM_ANIMEJANAI_BASE/animejanai-v2-ultra-compact-x2/animejanai-v2-ultra-compact-x2.bin",
                sha256 = "e473422edc397a3062318f6f696e6025fc83db4edf98630e4356bd39e8f320fa",
                sizeBytes = 1_218_904L,
            ),
        ),
        UpscaleModelSpec(
            id = "sudo-ultracompact-2x",
            titleRes = MR.strings.upscale_model_sudo_ultracompact_2x,
            summaryRes = MR.strings.upscale_model_sudo_ultracompact_2x_summary,
            scale = 2,
            prepadding = 10,
            bundled = false,
            approxSizeBytes = 1_220_737L,
            channelOrder = ChannelOrder.BGR,
            paramFile = UpscaleModelFileSpec(
                fileName = "model.param",
                url = "$UPSTREAM_MODEL_BASE/sudo-ultracompact/2x-sudo-UltraCompact/2x-sudo-UltraCompact.param",
                sha256 = "30a9bc6a315d27206fd9835b05dc1c8b22d038a40d427bcbb909fc1868081cf8",
                sizeBytes = 1_833L,
            ),
            binFile = UpscaleModelFileSpec(
                fileName = "model.bin",
                url = "$UPSTREAM_MODEL_BASE/sudo-ultracompact/2x-sudo-UltraCompact/2x-sudo-UltraCompact.bin",
                sha256 = "9ed1184eeaad5993d56bce6679d6c0c755e1109ef7fb6285f09c1cb5cd1f2e96",
                sizeBytes = 1_218_904L,
            ),
        ),
        UpscaleModelSpec(
            id = "w2xex-omni-mini-v2",
            titleRes = MR.strings.upscale_model_w2xex_omni_mini,
            summaryRes = MR.strings.upscale_model_w2xex_omni_mini_summary,
            scale = 2,
            prepadding = 10,
            bundled = false,
            approxSizeBytes = 182_353L,
            channelOrder = ChannelOrder.BGR,
            paramFile = UpscaleModelFileSpec(
                fileName = "model.param",
                url = "$UPSTREAM_W2XEX_BASE/w2xex-esrgan/Omni-MiniV2-W2xEX/Omni-MiniV2-W2xEX.param",
                sha256 = "9009d23617381276db3a9c7e265bf9a4bce043b50b901b84d6f721b975746313",
                sizeBytes = 1_689L,
            ),
            binFile = UpscaleModelFileSpec(
                fileName = "model.bin",
                url = "$UPSTREAM_W2XEX_BASE/w2xex-esrgan/Omni-MiniV2-W2xEX/Omni-MiniV2-W2xEX.bin",
                sha256 = "85a03106e15fbf4b0db837bde4da2a7728fb206e3989f645198914e3fe3c2b20",
                sizeBytes = 180_664L,
            ),
        ),
        UpscaleModelSpec(
            id = "w2xex-animevideo-mini-v18",
            titleRes = MR.strings.upscale_model_w2xex_animevideo_mini,
            summaryRes = MR.strings.upscale_model_w2xex_animevideo_mini_summary,
            scale = 2,
            prepadding = 10,
            bundled = false,
            approxSizeBytes = 92_929L,
            channelOrder = ChannelOrder.BGR,
            paramFile = UpscaleModelFileSpec(
                fileName = "model.param",
                url = "$UPSTREAM_W2XEX_BASE/w2xex-esrgan/AnimeVideo-MiniV1.8-W2xEX/AnimeVideo-MiniV1.8-W2xEX.param",
                sha256 = "9009d23617381276db3a9c7e265bf9a4bce043b50b901b84d6f721b975746313",
                sizeBytes = 1_689L,
            ),
            binFile = UpscaleModelFileSpec(
                fileName = "model.bin",
                url = "$UPSTREAM_W2XEX_BASE/w2xex-esrgan/AnimeVideo-MiniV1.8-W2xEX/AnimeVideo-MiniV1.8-W2xEX.bin",
                sha256 = "918bbd3a728f14c7c240e206629d80a141ce7ebc53a94123177aa1ee5b4c0f67",
                sizeBytes = 91_240L,
            ),
        ),
        UpscaleModelSpec(
            id = "w2xex-omni-turbo-v15",
            titleRes = MR.strings.upscale_model_w2xex_omni_turbo,
            summaryRes = MR.strings.upscale_model_w2xex_omni_turbo_summary,
            scale = 2,
            prepadding = 10,
            bundled = false,
            approxSizeBytes = 613_498L,
            channelOrder = ChannelOrder.BGR,
            paramFile = UpscaleModelFileSpec(
                fileName = "model.param",
                url = "$UPSTREAM_W2XEX_BASE/w2xex-esrgan/Omni-TurboV1.5-W2xEX/Omni-TurboV1.5-W2xEX.param",
                sha256 = "a276dba9514fb8b5c37d95eb8011eaac1cc205732bd8d53f2f928011739a5fa5",
                sizeBytes = 1_698L,
            ),
            binFile = UpscaleModelFileSpec(
                fileName = "model.bin",
                url = "$UPSTREAM_W2XEX_BASE/w2xex-esrgan/Omni-TurboV1.5-W2xEX/Omni-TurboV1.5-W2xEX.bin",
                sha256 = "295a8d5bd4fa3fe1b48103923e0e9350db6223d09e0fc5da5affbb01fe1dd992",
                sizeBytes = 611_800L,
            ),
        ),
        UpscaleModelSpec(
            id = "realcugan-pro-2x-denoise3x",
            titleRes = MR.strings.upscale_model_realcugan_pro_denoise3x,
            summaryRes = MR.strings.upscale_model_realcugan_pro_denoise3x_summary,
            scale = 2,
            prepadding = 18,
            bundled = false,
            approxSizeBytes = 2_578_413L,
            channelOrder = ChannelOrder.BGR,
            paramFile = UpscaleModelFileSpec(
                fileName = "model.param",
                url = "$UPSTREAM_MODEL_BASE/realcugan-pro-models/up2x-denoise3x.param",
                sha256 = "0ce323af8f840a68f7d43df195cb413184583f8ee3c43a3c1fdcb1c7b7f56821",
                sizeBytes = 4_765L,
            ),
            binFile = UpscaleModelFileSpec(
                fileName = "model.bin",
                url = "$UPSTREAM_MODEL_BASE/realcugan-pro-models/up2x-denoise3x.bin",
                sha256 = "815fe3bf3f14f010f4f7a26ab6d2c47330d80c789720639088ccfaf013cec651",
                sizeBytes = 2_573_648L,
            ),
        ),
        UpscaleModelSpec(
            id = "realcugan-pro-2x-conservative",
            titleRes = MR.strings.upscale_model_realcugan_pro_conservative,
            summaryRes = MR.strings.upscale_model_realcugan_pro_conservative_summary,
            scale = 2,
            prepadding = 18,
            bundled = false,
            approxSizeBytes = 2_578_413L,
            channelOrder = ChannelOrder.BGR,
            paramFile = UpscaleModelFileSpec(
                fileName = "model.param",
                url = "$UPSTREAM_MODEL_BASE/realcugan-pro-models/up2x-conservative.param",
                sha256 = "0ce323af8f840a68f7d43df195cb413184583f8ee3c43a3c1fdcb1c7b7f56821",
                sizeBytes = 4_765L,
            ),
            binFile = UpscaleModelFileSpec(
                fileName = "model.bin",
                url = "$UPSTREAM_MODEL_BASE/realcugan-pro-models/up2x-conservative.bin",
                sha256 = "087b4f1836a084f432752503c9e12246a4f8446cfa2c5c919fcf490961b5b4f1",
                sizeBytes = 2_573_648L,
            ),
        ),
        UpscaleModelSpec(
            id = "realcugan-pro-2x-no-denoise",
            titleRes = MR.strings.upscale_model_realcugan_pro_no_denoise,
            summaryRes = MR.strings.upscale_model_realcugan_pro_no_denoise_summary,
            scale = 2,
            prepadding = 18,
            bundled = false,
            approxSizeBytes = 2_578_413L,
            channelOrder = ChannelOrder.BGR,
            paramFile = UpscaleModelFileSpec(
                fileName = "model.param",
                url = "$UPSTREAM_MODEL_BASE/realcugan-pro-models/up2x-no-denoise.param",
                sha256 = "0ce323af8f840a68f7d43df195cb413184583f8ee3c43a3c1fdcb1c7b7f56821",
                sizeBytes = 4_765L,
            ),
            binFile = UpscaleModelFileSpec(
                fileName = "model.bin",
                url = "$UPSTREAM_MODEL_BASE/realcugan-pro-models/up2x-no-denoise.bin",
                sha256 = "d99abb3266d08b04aadd6008b8855eee06b78055f202c7b93fbf34ab8365cbc9",
                sizeBytes = 2_573_648L,
            ),
        ),
        UpscaleModelSpec(
            id = "realesrgan-v3-anime-2x",
            titleRes = MR.strings.upscale_model_realesrgan_v3_anime,
            summaryRes = MR.strings.upscale_model_realesrgan_v3_anime_summary,
            scale = 2,
            prepadding = 10,
            bundled = false,
            approxSizeBytes = 1_250_541L,
            channelOrder = ChannelOrder.BGR,
            paramFile = UpscaleModelFileSpec(
                fileName = "model.param",
                url = "$UPSTREAM_MODEL_BASE/realesrgan-models/v3-anime/x2.param",
                sha256 = "b88ff4f00ebf019a7fdac17fdd45a7fd3665d37509efc5baf2e4da2e24420a04",
                sizeBytes = 3_173L,
            ),
            binFile = UpscaleModelFileSpec(
                fileName = "model.bin",
                url = "$UPSTREAM_MODEL_BASE/realesrgan-models/v3-anime/x2.bin",
                sha256 = "548a36f9c3f4ab8da56cd3b13badf23968bee207b396dad14d04b830e5f2ab2d",
                sizeBytes = 1_247_368L,
            ),
        ),
    )

    val downloadableModels: List<UpscaleModelSpec> = models.filter { !it.bundled }

    fun findById(id: String): UpscaleModelSpec? = models.firstOrNull { it.id == id }

    fun getOrDefault(id: String): UpscaleModelSpec =
        findById(id) ?: requireNotNull(findById(DEFAULT_MODEL_ID))

    fun resolveAvailableModelId(
        currentId: String,
        isDownloaded: (UpscaleModelSpec) -> Boolean,
    ): String {
        val spec = findById(currentId)
        return if (spec != null && (spec.bundled || isDownloaded(spec))) {
            spec.id
        } else {
            DEFAULT_MODEL_ID
        }
    }
}
