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

    const val DEFAULT_MODEL_ID = "w2xex-omni-mini-v2"

    // Pinned upstream commit so downloadable raw URLs are immutable and SHA-256 hashes cannot drift.
    private const val UPSTREAM_MODEL_BASE =
        "https://raw.githubusercontent.com/HaoweiLi97/mihon_img_upscale/b69635f62bc06add90e9780654a50b6ad3597dc0/app/src/main/assets"

    val models: List<UpscaleModelSpec> = listOf(
        UpscaleModelSpec(
            id = "w2xex-animevideo-mini-v18",
            titleRes = MR.strings.upscale_model_w2xex_animevideo_mini,
            summaryRes = MR.strings.upscale_model_w2xex_animevideo_mini_summary,
            scale = 2,
            prepadding = 10,
            bundled = true,
            approxSizeBytes = 92_929L,
        ),
        UpscaleModelSpec(
            id = DEFAULT_MODEL_ID,
            titleRes = MR.strings.upscale_model_w2xex_omni_mini,
            summaryRes = MR.strings.upscale_model_w2xex_omni_mini_summary,
            scale = 2,
            prepadding = 10,
            bundled = true,
            approxSizeBytes = 182_353L,
        ),
        UpscaleModelSpec(
            id = "w2xex-omni-turbo-v15",
            titleRes = MR.strings.upscale_model_w2xex_omni_turbo,
            summaryRes = MR.strings.upscale_model_w2xex_omni_turbo_summary,
            scale = 2,
            prepadding = 10,
            bundled = true,
            approxSizeBytes = 613_498L,
        ),
        UpscaleModelSpec(
            id = "realcugan-pro-2x-denoise3x",
            titleRes = MR.strings.upscale_model_realcugan_pro_denoise3x,
            summaryRes = MR.strings.upscale_model_realcugan_pro_denoise3x_summary,
            scale = 2,
            prepadding = 18,
            bundled = true,
            approxSizeBytes = 2_578_413L,
        ),
        UpscaleModelSpec(
            id = "realcugan-pro-2x-conservative",
            titleRes = MR.strings.upscale_model_realcugan_pro_conservative,
            summaryRes = MR.strings.upscale_model_realcugan_pro_conservative_summary,
            scale = 2,
            prepadding = 18,
            bundled = false,
            approxSizeBytes = 2_578_413L,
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
}
