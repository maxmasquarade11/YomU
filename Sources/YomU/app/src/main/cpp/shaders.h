#ifndef YOMU_UPSCALE_SHADERS_H
#define YOMU_UPSCALE_SHADERS_H

#include <cstdint>

static const uint32_t waifu2x_fused_preproc_fp16_spv[] =
#include "waifu2x_fused_preproc_fp16.inc"
;
static const uint32_t waifu2x_fused_postproc_fp16_spv[] =
#include "waifu2x_fused_postproc_fp16.inc"
;
static const uint32_t waifu2x_fused_preproc_fp32_spv[] =
#include "waifu2x_fused_preproc_fp32.inc"
;
static const uint32_t waifu2x_fused_postproc_fp32_spv[] =
#include "waifu2x_fused_postproc_fp32.inc"
;

#endif  // YOMU_UPSCALE_SHADERS_H
