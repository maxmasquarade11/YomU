#include <android/bitmap.h>
#include "bitmap_guard.h"
#include "bitmap_jni_cache.h"
#include "enhance_pool.h"
#include "yomu_log.h"
#include <jni.h>

#include <algorithm>
#include <array>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <functional>
#include <vector>

#if defined(__ARM_NEON) || defined(__ARM_NEON__)
#include <arm_neon.h>
#endif

#define TAG "YomUEnhance"
#define LOGE(...) YOMU_LOGE(TAG, __VA_ARGS__)
#define LOGD(...) YOMU_LOGD(TAG, __VA_ARGS__)

namespace {

constexpr int LANCZOS_A = 3;
constexpr int KERNEL_LUT_N = 2048;
constexpr int KQ = 14;
constexpr int KQ_ONE = 1 << KQ;

inline float lanczosKernel(float x) {
  if (x == 0.0f) return 1.0f;
  if (x <= -LANCZOS_A || x >= LANCZOS_A) return 0.0f;
  const float pix = static_cast<float>(M_PI * x);
  return (LANCZOS_A * std::sin(pix) * std::sin(pix / LANCZOS_A)) / (pix * pix);
}

inline float catmullRomKernel(float x) {
  x = std::fabs(x);
  if (x >= 2.0f) return 0.0f;
  if (x < 1.0f) return 1.5f * x * x * x - 2.5f * x * x + 1.0f;
  return -0.5f * x * x * x + 2.5f * x * x - 4.0f * x + 2.0f;
}

// Mitchell-Netravali (B=C=1/3) cubic filter — ringing-free downscaling.
inline float mitchellKernel(float x) {
  constexpr float B = 1.0f / 3.0f;
  constexpr float C = 1.0f / 3.0f;
  x = std::fabs(x);
  if (x >= 2.0f) return 0.0f;
  const float x2 = x * x;
  const float x3 = x2 * x;
  if (x < 1.0f) {
    return ((12.0f - 9.0f * B - 6.0f * C) * x3 +
            (-18.0f + 12.0f * B + 6.0f * C) * x2 +
            (6.0f - 2.0f * B)) / 6.0f;
  }
  return ((-B - 6.0f * C) * x3 +
          (6.0f * B + 30.0f * C) * x2 +
          (-12.0f * B - 48.0f * C) * x +
          (8.0f * B + 24.0f * C)) / 6.0f;
}

// Soft-edge box (area) filter.
constexpr float AREA_KERNEL_EDGE = 1.0f / 256.0f;

inline float areaKernel(float x) {
  x = std::fabs(x);
  const float edge = 0.5f + AREA_KERNEL_EDGE;
  if (x >= edge) return 0.0f;
  if (x <= 0.5f - AREA_KERNEL_EDGE) return 1.0f;
  return (edge - x) / (2.0f * AREA_KERNEL_EDGE);
}

using KernelFn = std::function<float(float)>;

struct KernelLUT {
  std::vector<int16_t> tbl;
  float invStep;
  float radius;

  KernelLUT(KernelFn fn, float radius) : radius(radius) {
    tbl.resize(KERNEL_LUT_N);
    invStep = static_cast<float>(KERNEL_LUT_N - 1) / (2.0f * radius);
    const int scale = KQ_ONE;
    for (int i = 0; i < KERNEL_LUT_N; ++i) {
      const float t = (static_cast<float>(i) / (KERNEL_LUT_N - 1)) * 2.0f * radius - radius;
      int v = static_cast<int>(fn(t) * scale);
      if (v > 32767) v = 32767;
      if (v < -32768) v = -32768;
      tbl[i] = static_cast<int16_t>(v);
    }
  }

  inline int16_t at(float x) const {
    if (x <= -radius) return tbl[0];
    if (x >= radius) return tbl[KERNEL_LUT_N - 1];
    const float f = (x + radius) * invStep;
    const int i0 = static_cast<int>(f);
    if (i0 >= KERNEL_LUT_N - 1) return tbl[KERNEL_LUT_N - 1];
    const float frac = f - static_cast<float>(i0);
    const int a = tbl[i0];
    const int b = tbl[i0 + 1];
    return static_cast<int16_t>(a + static_cast<int>((b - a) * frac));
  }
};

inline int16_t alphaQ8(int a) {
  static const std::array<int16_t, 256> table = [] {
    std::array<int16_t, 256> t{};
    for (int i = 0; i < 256; ++i) {
      t[i] = static_cast<int16_t>((i * 256 + 127) / 255);
    }
    return t;
  }();
  return table[static_cast<size_t>(a)];
}

// Precomputed sampling plan. The old implementation still calculated floor/ceil,
// clamping and LUT interpolation for every output pixel/tap. This moves all of that
// work out of the hot loop.
struct ResamplePlan {
  int dstSize = 0;
  int taps = 0;
  std::vector<int32_t> indices;
  std::vector<int16_t> weights;
  std::vector<int32_t> weightSums;

  ResamplePlan() = default;

  ResamplePlan(int srcSize, int dstSize_, float radius, const KernelLUT &lut)
      : dstSize(dstSize_) {
    const float scale = srcSize / static_cast<float>(dstSize_);

    // When downscaling (scale > 1), widen filter support proportionally to prevent aliasing.
    const bool downscaling = scale > 1.0f;
    const float support = downscaling ? radius * scale : radius;
    const float kscale = downscaling ? scale : 1.0f;

    taps = 2 * static_cast<int>(std::ceil(support)) + 2;
    indices.assign(static_cast<size_t>(dstSize_) * taps, 0);
    weights.assign(static_cast<size_t>(dstSize_) * taps, 0);
    weightSums.assign(dstSize_, 0);

    for (int d = 0; d < dstSize_; ++d) {
      const float center = (d + 0.5f) * scale - 0.5f;
      const int first = static_cast<int>(std::floor(center - support));
      const int last = static_cast<int>(std::ceil(center + support));
      const int base = d * taps;

      int sum = 0;
      int k = 0;
      for (int i = first; i <= last && k < taps; ++i, ++k) {
        const int clamped = std::max(0, std::min(srcSize - 1, i));
        const int16_t w = lut.at((center - i) / kscale);
        indices[base + k] = clamped;
        weights[base + k] = w;
        sum += w;
      }
      // Remaining slots are harmless zero taps. Keeping a fixed tap count per
      // plan keeps the hot loops branch-free.
      for (; k < taps; ++k) {
        indices[base + k] = indices[base + (k ? k - 1 : 0)];
        weights[base + k] = 0;
      }
      weightSums[d] = sum;
    }
  }
};

template <typename F>
void parallelRows(int n, F &&fn) {
  yomu::EnhanceThreadPool::instance().parallelFor(n, std::forward<F>(fn));
}

inline unsigned char clampByte(int v) {
  if (v < 0) return 0;
  if (v > 255) return 255;
  return static_cast<unsigned char>(v);
}

#if defined(__ARM_NEON) || defined(__ARM_NEON__)
inline int32x4_t roundToS32(float32x4_t v) {
#if defined(__aarch64__)
  return vcvtnq_s32_f32(v);
#else
  const float32x4_t half = vbslq_f32(
      vcltq_f32(v, vdupq_n_f32(0.0f)),
      vdupq_n_f32(-0.5f),
      vdupq_n_f32(0.5f));
  return vcvtq_s32_f32(vaddq_f32(v, half));
#endif
}

inline uint8x8_t int32ToU8(int32x4_t lo, int32x4_t hi) {
  const int16x4_t lo16 = vqmovn_s32(lo);
  const int16x4_t hi16 = vqmovn_s32(hi);
  return vqmovun_s16(vcombine_s16(lo16, hi16));
}
#endif

// Fast path for the overwhelmingly common manga case: fully opaque RGBA_8888.
// Uses NEON SIMD for vertical resampling (8 pixels/iteration) and integer vector
// accumulation for horizontal resampling when available.
void resizeOpaque(const unsigned char *src, int sw, int sh, unsigned char *dst, int dw,
                  int dh, const ResamplePlan &xPlan, const ResamplePlan &yPlan) {
  std::vector<unsigned char> tmp(static_cast<size_t>(dw) * sh * 4);

  parallelRows(sh, [&](int y0, int y1) {
    for (int y = y0; y < y1; ++y) {
      const unsigned char *srow = src + static_cast<size_t>(y) * sw * 4;
      unsigned char *trow = tmp.data() + static_cast<size_t>(y) * dw * 4;

      for (int x = 0; x < dw; ++x) {
        const int base = x * xPlan.taps;
        const int32_t denom = xPlan.weightSums[x];
        unsigned char *t = trow + static_cast<size_t>(x) * 4;
        if (denom == 0) {
          t[0] = t[1] = t[2] = t[3] = 0;
          continue;
        }
#if defined(__ARM_NEON) || defined(__ARM_NEON__)
        int32x4_t acc = vdupq_n_s32(0);
        for (int k = 0; k < xPlan.taps; ++k) {
          const int32_t w = xPlan.weights[base + k];
          if (w == 0) continue;
          const unsigned char *p = srow + static_cast<size_t>(xPlan.indices[base + k]) * 4;
          const uint8x8_t u8 = vld1_u8(p);
          const uint16x8_t u16 = vmovl_u8(u8);
          const int32x4_t s32 = vreinterpretq_s32_u32(vmovl_u16(vget_low_u16(u16)));
          acc = vmlaq_n_s32(acc, s32, w);
        }
        const float32x4_t inv = vdupq_n_f32(1.0f / static_cast<float>(denom));
        const int32x4_t rounded = roundToS32(vmulq_f32(vcvtq_f32_s32(acc), inv));
        const int32x4_t clamped = vmaxq_s32(vdupq_n_s32(0), vminq_s32(vdupq_n_s32(255), rounded));
        t[0] = static_cast<unsigned char>(vgetq_lane_s32(clamped, 0));
        t[1] = static_cast<unsigned char>(vgetq_lane_s32(clamped, 1));
        t[2] = static_cast<unsigned char>(vgetq_lane_s32(clamped, 2));
        t[3] = 255;
#else
        int32_t r = 0, g = 0, b = 0;
        for (int k = 0; k < xPlan.taps; ++k) {
          const int16_t w = xPlan.weights[base + k];
          if (w == 0) continue;
          const unsigned char *p = srow + static_cast<size_t>(xPlan.indices[base + k]) * 4;
          r += static_cast<int32_t>(p[0]) * w;
          g += static_cast<int32_t>(p[1]) * w;
          b += static_cast<int32_t>(p[2]) * w;
        }
        const int32_t half = denom / 2;
        t[0] = clampByte((r + half) / denom);
        t[1] = clampByte((g + half) / denom);
        t[2] = clampByte((b + half) / denom);
        t[3] = 255;
#endif
      }
    }
  });

  parallelRows(dh, [&](int y0, int y1) {
    for (int y = y0; y < y1; ++y) {
      const int baseY = y * yPlan.taps;
      const int32_t denom = yPlan.weightSums[y];
      unsigned char *drow = dst + static_cast<size_t>(y) * dw * 4;
      if (denom == 0) {
        std::fill_n(drow, static_cast<size_t>(dw) * 4, static_cast<unsigned char>(0));
        continue;
      }

      int x = 0;
#if defined(__ARM_NEON) || defined(__ARM_NEON__)
      const float32x4_t inv = vdupq_n_f32(1.0f / static_cast<float>(denom));
      const uint8x8_t alpha255 = vdup_n_u8(255);
      for (; x + 8 <= dw; x += 8) {
        int32x4_t rLo = vdupq_n_s32(0), rHi = vdupq_n_s32(0);
        int32x4_t gLo = vdupq_n_s32(0), gHi = vdupq_n_s32(0);
        int32x4_t bLo = vdupq_n_s32(0), bHi = vdupq_n_s32(0);
        const size_t xOffset = static_cast<size_t>(x) * 4;
        for (int k = 0; k < yPlan.taps; ++k) {
          const int16_t w = yPlan.weights[baseY + k];
          if (w == 0) continue;
          const int sy = yPlan.indices[baseY + k];
          const unsigned char *p = tmp.data() + (static_cast<size_t>(sy) * dw * 4) + xOffset;
          const uint8x8x4_t px = vld4_u8(p);
          const int16x8_t r16 = vreinterpretq_s16_u16(vmovl_u8(px.val[0]));
          const int16x8_t g16 = vreinterpretq_s16_u16(vmovl_u8(px.val[1]));
          const int16x8_t b16 = vreinterpretq_s16_u16(vmovl_u8(px.val[2]));
          rLo = vmlal_n_s16(rLo, vget_low_s16(r16), w);
          rHi = vmlal_n_s16(rHi, vget_high_s16(r16), w);
          gLo = vmlal_n_s16(gLo, vget_low_s16(g16), w);
          gHi = vmlal_n_s16(gHi, vget_high_s16(g16), w);
          bLo = vmlal_n_s16(bLo, vget_low_s16(b16), w);
          bHi = vmlal_n_s16(bHi, vget_high_s16(b16), w);
        }
        uint8x8x4_t out;
        out.val[0] = int32ToU8(roundToS32(vmulq_f32(vcvtq_f32_s32(rLo), inv)),
                               roundToS32(vmulq_f32(vcvtq_f32_s32(rHi), inv)));
        out.val[1] = int32ToU8(roundToS32(vmulq_f32(vcvtq_f32_s32(gLo), inv)),
                               roundToS32(vmulq_f32(vcvtq_f32_s32(gHi), inv)));
        out.val[2] = int32ToU8(roundToS32(vmulq_f32(vcvtq_f32_s32(bLo), inv)),
                               roundToS32(vmulq_f32(vcvtq_f32_s32(bHi), inv)));
        out.val[3] = alpha255;
        vst4_u8(drow + xOffset, out);
      }
#endif

      const int32_t half = denom / 2;
      for (; x < dw; ++x) {
        int32_t r = 0, g = 0, b = 0;
        const size_t xOffset = static_cast<size_t>(x) * 4;
        for (int k = 0; k < yPlan.taps; ++k) {
          const int16_t w = yPlan.weights[baseY + k];
          if (w == 0) continue;
          const int sy = yPlan.indices[baseY + k];
          const unsigned char *p = tmp.data() +
              (static_cast<size_t>(sy) * dw * 4) + xOffset;
          r += static_cast<int32_t>(p[0]) * w;
          g += static_cast<int32_t>(p[1]) * w;
          b += static_cast<int32_t>(p[2]) * w;
        }
        unsigned char *d = drow + xOffset;
        d[0] = clampByte((r + half) / denom);
        d[1] = clampByte((g + half) / denom);
        d[2] = clampByte((b + half) / denom);
        d[3] = 255;
      }
    }
  });
}

void resizeAlpha(const unsigned char *src, int sw, int sh, unsigned char *dst, int dw, int dh,
                 const ResamplePlan &xPlan, const ResamplePlan &yPlan) {
  std::vector<unsigned char> tmp(static_cast<size_t>(dw) * sh * 4);

  parallelRows(sh, [&](int y0, int y1) {
    for (int y = y0; y < y1; ++y) {
      const unsigned char *srow = src + static_cast<size_t>(y) * sw * 4;
      unsigned char *trow = tmp.data() + static_cast<size_t>(y) * dw * 4;

      for (int x = 0; x < dw; ++x) {
        const int base = x * xPlan.taps;
        int32_t ar = 0, ag = 0, ab = 0, aa = 0;
        for (int k = 0; k < xPlan.taps; ++k) {
          const int16_t wQ = xPlan.weights[base + k];
          if (wQ == 0) continue;
          const unsigned char *p = srow + static_cast<size_t>(xPlan.indices[base + k]) * 4;
          const int32_t fp = (static_cast<int32_t>(alphaQ8(p[3])) * wQ) >> 8;
          ar += static_cast<int32_t>(p[0]) * fp;
          ag += static_cast<int32_t>(p[1]) * fp;
          ab += static_cast<int32_t>(p[2]) * fp;
          aa += fp;
        }

        unsigned char *t = trow + static_cast<size_t>(x) * 4;
        if (aa <= 0) {
          t[0] = t[1] = t[2] = t[3] = 0;
        } else {
          const int32_t half = aa >> 1;
          t[0] = clampByte((ar + half) / aa);
          t[1] = clampByte((ag + half) / aa);
          t[2] = clampByte((ab + half) / aa);
          t[3] = clampByte((aa * 255 + (1 << (KQ - 1))) >> KQ);
        }
      }
    }
  });

  parallelRows(dh, [&](int y0, int y1) {
    for (int y = y0; y < y1; ++y) {
      const int baseY = y * yPlan.taps;
      unsigned char *drow = dst + static_cast<size_t>(y) * dw * 4;

      for (int x = 0; x < dw; ++x) {
        int32_t ar = 0, ag = 0, ab = 0, aa = 0;
        const size_t xOffset = static_cast<size_t>(x) * 4;
        for (int k = 0; k < yPlan.taps; ++k) {
          const int16_t wQ = yPlan.weights[baseY + k];
          if (wQ == 0) continue;
          const int sy = yPlan.indices[baseY + k];
          const unsigned char *p = tmp.data() +
              (static_cast<size_t>(sy) * dw * 4) + xOffset;
          const int32_t fp = (static_cast<int32_t>(alphaQ8(p[3])) * wQ) >> 8;
          ar += static_cast<int32_t>(p[0]) * fp;
          ag += static_cast<int32_t>(p[1]) * fp;
          ab += static_cast<int32_t>(p[2]) * fp;
          aa += fp;
        }

        unsigned char *d = drow + xOffset;
        if (aa <= 0) {
          d[0] = d[1] = d[2] = d[3] = 0;
        } else {
          const int32_t half = aa >> 1;
          d[0] = clampByte((ar + half) / aa);
          d[1] = clampByte((ag + half) / aa);
          d[2] = clampByte((ab + half) / aa);
          d[3] = clampByte((aa * 255 + (1 << (KQ - 1))) >> KQ);
        }
      }
    }
  });
}

void resizeGeneric(const unsigned char *src, int sw, int sh, unsigned char *dst, int dw,
                   int dh, KernelFn kernel, float radius, bool opaque) {
  // Kernel generation remains outside the pixel loops. The important additional
  // optimization here is that all per-destination coordinate math, clamping and
  // LUT interpolation are also moved into these two plans.
  const KernelLUT lut(kernel, radius);
  const ResamplePlan xPlan(sw, dw, radius, lut);
  const ResamplePlan yPlan(sh, dh, radius, lut);

  if (opaque) {
    resizeOpaque(src, sw, sh, dst, dw, dh, xPlan, yPlan);
  } else {
    resizeAlpha(src, sw, sh, dst, dw, dh, xPlan, yPlan);
  }
}

bool isFullyOpaque(const unsigned char *src, int width, int height) {
  const size_t pixels = static_cast<size_t>(width) * height;
  size_t i = 0;
#if defined(__ARM_NEON) || defined(__ARM_NEON__)
  for (; i + 8 <= pixels; i += 8) {
    const uint8x8x4_t px = vld4_u8(src + i * 4);
#if defined(__aarch64__)
    if (vminv_u8(px.val[3]) < 255) return false;
#else
    uint8x8_t m = vmin_u8(px.val[3], vrev64_u8(px.val[3]));
    m = vpmin_u8(m, m);
    m = vpmin_u8(m, m);
    if (vget_lane_u8(m, 0) < 255) return false;
#endif
  }
#endif
  for (; i < pixels; ++i) {
    if (src[i * 4 + 3] != 255) return false;
  }
  return true;
}

void resizeWithKernel(const unsigned char *src, int sw, int sh, unsigned char *dst, int dw,
                      int dh, int kernel, float kparam) {
  switch (kernel) {
    case 1: {
      const bool opaque = isFullyOpaque(src, sw, sh);
      resizeGeneric(src, sw, sh, dst, dw, dh, catmullRomKernel, 2, opaque);
      break;
    }
    case 3: {
      const bool opaque = isFullyOpaque(src, sw, sh);
      resizeGeneric(src, sw, sh, dst, dw, dh, mitchellKernel, 2.0f, opaque);
      break;
    }
    case 4: {
      const bool opaque = isFullyOpaque(src, sw, sh);
      resizeGeneric(src, sw, sh, dst, dw, dh, areaKernel, 0.5f + AREA_KERNEL_EDGE, opaque);
      break;
    }
    // Gaussian anti-moire downscale (kernel 5), sigma = kparam.
    case 5: {
      const float sigma = std::max(0.1f, kparam);
      const bool opaque = isFullyOpaque(src, sw, sh);
      resizeGeneric(
          src, sw, sh, dst, dw, dh,
          [sigma](float x) { return std::exp(-(x * x) / (2.0f * sigma * sigma)); },
          3.0f * sigma, opaque);
      break;
    }
    default: {
      const bool opaque = isFullyOpaque(src, sw, sh);
      resizeGeneric(src, sw, sh, dst, dw, dh, lanczosKernel, static_cast<float>(LANCZOS_A), opaque);
      break;
    }
  }
}

}  // namespace

static jobject nativeResampleImpl(JNIEnv *env, jobject bitmap, jfloat scale, jint kernel);
static jobject resampleBitmapTo(JNIEnv *env, jobject bitmap, jint dw, jint dh, jint kernel,
                                jfloat kparam);

extern "C" JNIEXPORT jobject JNICALL
Java_eu_kanade_tachiyomi_util_upscale_PageImageEnhancer_nativeLanczosProcess(
    JNIEnv *env, jobject thiz, jobject bitmap, jfloat scale) {
  return nativeResampleImpl(env, bitmap, scale, 0);
}

extern "C" JNIEXPORT jobject JNICALL
Java_eu_kanade_tachiyomi_util_upscale_PageImageEnhancer_nativeResample(
    JNIEnv *env, jobject thiz, jobject bitmap, jfloat scale, jint kernel) {
  return nativeResampleImpl(env, bitmap, scale, kernel);
}

static jobject nativeResampleImpl(JNIEnv *env, jobject bitmap, jfloat scale, jint kernel) {
  if (scale <= 0.0f || scale == 1.0f) return bitmap;

  AndroidBitmapInfo info;
  if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) {
    LOGE("AndroidBitmap_getInfo failed");
    return bitmap;
  }
  if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
    LOGE("Unsupported bitmap format %d", info.format);
    return bitmap;
  }

  return resampleBitmapTo(
      env, bitmap,
      static_cast<int>(info.width * scale),
      static_cast<int>(info.height * scale),
      kernel, 0.0f);
}

static jobject resampleBitmapTo(JNIEnv *env, jobject bitmap, jint dw, jint dh, jint kernel,
                                jfloat kparam) {
  AndroidBitmapInfo info;
  if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) {
    LOGE("AndroidBitmap_getInfo failed");
    return bitmap;
  }
  if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
    LOGE("Unsupported bitmap format %d", info.format);
    return bitmap;
  }

  const int sw = static_cast<int>(info.width);
  const int sh = static_cast<int>(info.height);
  if (sw <= 0 || sh <= 0 || dw <= 0 || dh <= 0 || dw > 16384 || dh > 65536 || static_cast<int64_t>(dw) * dh > YOMU_MAX_BITMAP_PIXELS) {
    LOGE("Output size %dx%d out of bounds", dw, dh);
    return bitmap;
  }

  jobject outBitmap = yomu::BitmapJniCache::createArgb8888Bitmap(env, dw, dh);
  if (!outBitmap) {
    LOGE("Failed to create output bitmap");
    return bitmap;
  }

  BitmapLockGuard inGuard;
  if (!inGuard.lock(env, bitmap)) {
    LOGE("Failed to lock input pixels");
    yomu::BitmapJniCache::recycleBitmap(env, outBitmap);
    return bitmap;
  }
  BitmapLockGuard outGuard;
  if (!outGuard.lock(env, outBitmap)) {
    LOGE("Failed to lock output pixels");
    yomu::BitmapJniCache::recycleBitmap(env, outBitmap);
    return bitmap;
  }

  AndroidBitmapInfo outInfo;
  if (AndroidBitmap_getInfo(env, outBitmap, &outInfo) != ANDROID_BITMAP_RESULT_SUCCESS ||
      outInfo.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
    outGuard.unlock();
    inGuard.unlock();
    yomu::BitmapJniCache::recycleBitmap(env, outBitmap);
    LOGE("Failed to get output bitmap info");
    return bitmap;
  }

  const auto start = std::chrono::steady_clock::now();
  const size_t srcStride = info.stride;
  const size_t dstStride = outInfo.stride;
  const unsigned char *srcPixels = static_cast<const unsigned char *>(inGuard.pixels);
  unsigned char *dstPixels = static_cast<unsigned char *>(outGuard.pixels);

  std::vector<unsigned char> packedSrc;
  if (srcStride != static_cast<size_t>(sw) * 4) {
    packedSrc.resize(static_cast<size_t>(sw) * sh * 4);
    for (int y = 0; y < sh; ++y) {
      std::copy_n(srcPixels + static_cast<size_t>(y) * srcStride,
                  static_cast<size_t>(sw) * 4,
                  packedSrc.data() + static_cast<size_t>(y) * sw * 4);
    }
    srcPixels = packedSrc.data();
  }

  std::vector<unsigned char> packedDst;
  unsigned char *resampleDst = dstPixels;
  if (dstStride != static_cast<size_t>(dw) * 4) {
    packedDst.resize(static_cast<size_t>(dw) * dh * 4);
    resampleDst = packedDst.data();
  }

  resizeWithKernel(srcPixels, sw, sh, resampleDst, dw, dh, kernel, kparam);

  {
    const unsigned char *checkPixels = resampleDst;
    const size_t rowBytes = static_cast<size_t>(dw) * 4;
    size_t step = (static_cast<size_t>(dh) * rowBytes) / 256;
    if (step < 4) step = 4;
    size_t nonZeroRgb = 0;
    size_t nonZeroAlpha = 0;
    size_t pos = 0;
    const size_t total = static_cast<size_t>(dh) * rowBytes;
    while (pos + 3 < total && (nonZeroRgb < 8 || nonZeroAlpha < 8)) {
      const auto *p = checkPixels + pos;
      if (p[0] != 0 || p[1] != 0 || p[2] != 0) ++nonZeroRgb;
      if (p[3] != 0) ++nonZeroAlpha;
      pos += step;
    }

    if (nonZeroRgb == 0 || nonZeroAlpha == 0) {
      LOGE("Resample output is blank (rgb=%zu alpha=%zu), returning original bitmap",
           nonZeroRgb, nonZeroAlpha);
      outGuard.unlock();
      inGuard.unlock();
      yomu::BitmapJniCache::recycleBitmap(env, outBitmap);
      return bitmap;
    }
  }

  if (!packedDst.empty()) {
    for (int y = 0; y < dh; ++y) {
      std::copy_n(packedDst.data() + static_cast<size_t>(y) * dw * 4,
                  static_cast<size_t>(dw) * 4,
                  dstPixels + static_cast<size_t>(y) * dstStride);
    }
  }

  outGuard.unlock();
  inGuard.unlock();
  const auto ms =
      std::chrono::duration_cast<std::chrono::milliseconds>(
          std::chrono::steady_clock::now() - start)
          .count();
  LOGD("resampled %dx%d -> %dx%d kernel=%d in %lldms", sw, sh, dw, dh, kernel,
       static_cast<long long>(ms));
  return outBitmap;
}
