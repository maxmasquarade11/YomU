// Luminance-guided filter denoiser (He et al., ECCV 2010) — CPU implementation.
//
// Banded luminance-guided smoothing that preserves hue by scaling all three RGB
// channels by the same factor (qL / max(I, 1)). Uses a pre-smoothed guide plane
// so noise variance does not inflate a = cov(gI, I) / (var(gI) + eps).
//
// Optimizations:
// - Reuses a shared lazy thread pool (nice +10) instead of spawning threads per page.
// - Allocates all band scratch planes once per worker instead of per 64-row band.
// - Vertical boxBlur pass iterates row-major with a 1-row column accumulator for
//   sequential memory access and NEON auto-vectorization.
// - Horizontal boxBlur splits border and interior loops to remove per-pixel clamps.
// - Caches Bitmap/Config JNI refs via BitmapJniCache.

#include <android/bitmap.h>
#include <jni.h>

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <vector>

#include "bitmap_guard.h"
#include "bitmap_jni_cache.h"
#include "enhance_pool.h"
#include "yomu_log.h"

#define LOG_TAG "YomUGuidedDenoise"
#define LOGE(...) YOMU_LOGE(LOG_TAG, __VA_ARGS__)
#define LOGI(...) YOMU_LOGI(LOG_TAG, __VA_ARGS__)

namespace {

inline int clampi(int v, int lo, int hi) { return v < lo ? lo : (v > hi ? hi : v); }

// Separable sliding-window box filter (O(1)/pixel).
// src/dst/tmp are tightly packed W x H float planes; col_sum has at least W floats.
void boxBlur(const float *src, float *dst, float *tmp, float *col_sum, int W, int H, int r) {
    const int win = 2 * r + 1;
    // Horizontal pass: tmp[y][x] = sum_{k=-r..r} src[y][clamp(x+k)]
    for (int y = 0; y < H; ++y) {
        const float *row = src + static_cast<size_t>(y) * W;
        float *out = tmp + static_cast<size_t>(y) * W;
        float sum = 0.0f;
        for (int k = -r; k <= r; ++k) {
            sum += row[clampi(k, 0, W - 1)];
        }
        if (W <= win) {
            for (int x = 0; x < W; ++x) {
                out[x] = sum;
                sum += row[clampi(x + r + 1, 0, W - 1)] - row[clampi(x - r, 0, W - 1)];
            }
        } else {
            const float first_px = row[0];
            const float last_px = row[W - 1];
            const int left_end = std::min(r, W);
            for (int x = 0; x < left_end; ++x) {
                out[x] = sum;
                sum += row[x + r + 1] - first_px;
            }
            const int mid_end = W - r - 1;
            for (int x = left_end; x < mid_end; ++x) {
                out[x] = sum;
                sum += row[x + r + 1] - row[x - r];
            }
            for (int x = mid_end; x < W; ++x) {
                out[x] = sum;
                sum += last_px - row[x - r];
            }
        }
    }

    // Vertical pass (row-major): sequential access over x with one column accumulator row.
    const float invArea = 1.0f / (static_cast<float>(win) * static_cast<float>(win));
    std::fill_n(col_sum, W, 0.0f);
    for (int k = -r; k <= r; ++k) {
        const float *trow = tmp + static_cast<size_t>(clampi(k, 0, H - 1)) * W;
        for (int x = 0; x < W; ++x) {
            col_sum[x] += trow[x];
        }
    }
    for (int y = 0; y < H; ++y) {
        float *drow = dst + static_cast<size_t>(y) * W;
        const float *add_row = tmp + static_cast<size_t>(clampi(y + r + 1, 0, H - 1)) * W;
        const float *sub_row = tmp + static_cast<size_t>(clampi(y - r, 0, H - 1)) * W;
        for (int x = 0; x < W; ++x) {
            drow[x] = col_sum[x] * invArea;
            col_sum[x] += add_row[x] - sub_row[x];
        }
    }
}

struct GuidedScratch {
    std::vector<float> col_sum;
    std::vector<float> I, pR, pG, pB;
    std::vector<float> qR, qG, qB;
    std::vector<float> work;
    std::vector<float> gI, meanI, sq, varI;
    std::vector<float> meanP, IP, corrIP;
    std::vector<float> a, b, meanA, meanB;
    std::vector<float> qL;

    void allocate(int width, int max_hb) {
        const size_t plane = static_cast<size_t>(width) * max_hb;
        col_sum.resize(static_cast<size_t>(width));
        I.resize(plane);
        pR.resize(plane);
        pG.resize(plane);
        pB.resize(plane);
        qR.resize(plane);
        qG.resize(plane);
        qB.resize(plane);
        work.resize(plane);
        gI.resize(plane);
        meanI.resize(plane);
        sq.resize(plane);
        varI.resize(plane);
        meanP.resize(plane);
        IP.resize(plane);
        corrIP.resize(plane);
        a.resize(plane);
        b.resize(plane);
        meanA.resize(plane);
        meanB.resize(plane);
        qL.resize(plane);
    }
};

void guidedBand(GuidedScratch &s, int W, int Hb, int r, float eps) {
    constexpr int GUIDE_SMOOTH_R = 3;
    const size_t plane = static_cast<size_t>(W) * Hb;
    float *col = s.col_sum.data();
    float *work = s.work.data();

    boxBlur(s.I.data(), s.gI.data(), work, col, W, Hb, GUIDE_SMOOTH_R);

    boxBlur(s.gI.data(), s.meanI.data(), work, col, W, Hb, r);
    for (size_t i = 0; i < plane; ++i) s.sq[i] = s.gI[i] * s.gI[i];
    boxBlur(s.sq.data(), s.varI.data(), work, col, W, Hb, r);
    for (size_t i = 0; i < plane; ++i) {
        const float mi = s.meanI[i];
        s.varI[i] = s.varI[i] - mi * mi + eps;
    }

    boxBlur(s.I.data(), s.meanP.data(), work, col, W, Hb, r);
    for (size_t i = 0; i < plane; ++i) s.IP[i] = s.gI[i] * s.I[i];
    boxBlur(s.IP.data(), s.corrIP.data(), work, col, W, Hb, r);
    for (size_t i = 0; i < plane; ++i) {
        const float cov = s.corrIP[i] - s.meanI[i] * s.meanP[i];
        s.a[i] = cov / s.varI[i];
        s.b[i] = s.meanP[i] - s.a[i] * s.meanI[i];
    }
    boxBlur(s.a.data(), s.meanA.data(), work, col, W, Hb, r);
    boxBlur(s.b.data(), s.meanB.data(), work, col, W, Hb, r);
    for (size_t i = 0; i < plane; ++i) {
        s.qL[i] = s.meanA[i] * s.I[i] + s.meanB[i];
    }

    for (size_t i = 0; i < plane; ++i) {
        const float denom = s.I[i] > 1.0f ? s.I[i] : 1.0f;
        const float factor = s.qL[i] / denom;
        s.qR[i] = s.pR[i] * factor;
        s.qG[i] = s.pG[i] * factor;
        s.qB[i] = s.pB[i] * factor;
    }
}

}  // namespace

extern "C" JNIEXPORT jobject JNICALL
Java_eu_kanade_tachiyomi_util_upscale_PageImageEnhancer_nativeGuidedDenoise(
    JNIEnv *env, jobject /*thiz*/, jobject bitmap, jint radius, jfloat eps) {
    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) {
        LOGE("AndroidBitmap_getInfo failed");
        return bitmap;
    }
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
        LOGE("Unsupported bitmap format %d", info.format);
        return bitmap;
    }
    const int W = static_cast<int>(info.width);
    const int H = static_cast<int>(info.height);
    const int r = std::max(1, static_cast<int>(radius));
    if (W <= 0 || H <= 0 || static_cast<int64_t>(W) * H > YOMU_MAX_BITMAP_PIXELS) return bitmap;

    BitmapLockGuard inGuard;
    if (!inGuard.lock(env, bitmap)) {
        LOGE("Failed to lock input pixels");
        return bitmap;
    }
    const uint8_t *src = static_cast<const uint8_t *>(inGuard.pixels);
    const size_t srcStride = info.stride;

    const auto start = std::chrono::steady_clock::now();

    jobject outBitmap = yomu::BitmapJniCache::createArgb8888Bitmap(env, W, H);
    if (!outBitmap) {
        LOGE("Failed to create output bitmap");
        return bitmap;
    }
    BitmapLockGuard outGuard;
    if (!outGuard.lock(env, outBitmap)) {
        yomu::BitmapJniCache::recycleBitmap(env, outBitmap);
        LOGE("Failed to lock output pixels");
        return bitmap;
    }
    uint8_t *dst = static_cast<uint8_t *>(outGuard.pixels);
    AndroidBitmapInfo outInfo;
    if (AndroidBitmap_getInfo(env, outBitmap, &outInfo) != ANDROID_BITMAP_RESULT_SUCCESS) {
        outGuard.unlock();
        inGuard.unlock();
        yomu::BitmapJniCache::recycleBitmap(env, outBitmap);
        LOGE("Failed to get output bitmap info");
        return bitmap;
    }
    const size_t dstStride = outInfo.stride;

    constexpr int bandH = 64;
    const int nBands = (H + bandH - 1) / bandH;
    auto &pool = yomu::EnhanceThreadPool::instance();
    const int nWorkers = std::min(pool.maxWorkers(), nBands);
    const int maxHb = std::min(H, bandH + 2 * r);

    std::atomic<int> nextBand{0};
    pool.parallelTasks(nWorkers, [&](int /*worker_id*/) {
        GuidedScratch scratch;
        scratch.allocate(W, maxHb);
        for (;;) {
            const int band = nextBand.fetch_add(1, std::memory_order_relaxed);
            if (band >= nBands) return;
            const int y0 = band * bandH;
            const int y1 = std::min(y0 + bandH, H);
            const int n = y1 - y0;
            const int e0 = clampi(y0 - r, 0, H - 1);
            const int e1 = clampi(y1 + r - 1, 0, H - 1);
            const int Hb = e1 - e0 + 1;
            const int off = y0 - e0;

            for (int y = 0; y < Hb; ++y) {
                const uint8_t *row =
                    src + static_cast<size_t>(clampi(e0 + y, 0, H - 1)) * srcStride;
                const size_t base = static_cast<size_t>(y) * W;
                float *iRow = scratch.I.data() + base;
                float *rRow = scratch.pR.data() + base;
                float *gRow = scratch.pG.data() + base;
                float *bRow = scratch.pB.data() + base;
                for (int x = 0; x < W; ++x) {
                    const int ri = row[x * 4 + 0];
                    const int gi = row[x * 4 + 1];
                    const int bi = row[x * 4 + 2];
                    iRow[x] = 0.299f * ri + 0.587f * gi + 0.114f * bi;
                    rRow[x] = static_cast<float>(ri);
                    gRow[x] = static_cast<float>(gi);
                    bRow[x] = static_cast<float>(bi);
                }
            }

            guidedBand(scratch, W, Hb, r, eps);

            for (int y = 0; y < n; ++y) {
                const int srcY = clampi(y0 + y, 0, H - 1);
                const uint8_t *srow = src + static_cast<size_t>(srcY) * srcStride;
                uint8_t *drow = dst + static_cast<size_t>(srcY) * dstStride;
                const size_t extBase = static_cast<size_t>(off + y) * W;
                for (int x = 0; x < W; ++x) {
                    const size_t idx = extBase + x;
                    drow[x * 4 + 0] = static_cast<uint8_t>(clampi(static_cast<int>(scratch.qR[idx] + 0.5f), 0, 255));
                    drow[x * 4 + 1] = static_cast<uint8_t>(clampi(static_cast<int>(scratch.qG[idx] + 0.5f), 0, 255));
                    drow[x * 4 + 2] = static_cast<uint8_t>(clampi(static_cast<int>(scratch.qB[idx] + 0.5f), 0, 255));
                    drow[x * 4 + 3] = srow[x * 4 + 3];
                }
            }
        }
    });

    outGuard.unlock();
    inGuard.unlock();

    const auto ms =
        std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now() - start)
            .count();
    LOGI("denoised %dx%d r=%d eps=%.0f workers=%d in %lldms", W, H, r, eps, nWorkers,
         static_cast<long long>(ms));
    return outBitmap;
}
