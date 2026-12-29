#include <android/bitmap.h>
#include <jni.h>

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cstdint>
#include <cstring>
#include <mutex>
#include <string>

#include "bitmap_guard.h"
#include "gpu.h"
#include "waifu2x.h"
#include "yomu_log.h"

#define TAG "YomUUpscalerJNI"

namespace {

constexpr int VULKAN_PROBE_HAS_GPU = 1 << 0;
constexpr int VULKAN_PROBE_FP16_STORAGE = 1 << 1;
constexpr int VULKAN_PROBE_FP16_ARITHMETIC = 1 << 2;

std::mutex g_engine_mutex;
Waifu2x *g_engine = nullptr;

std::atomic<int> g_progress{0};
std::atomic<bool> g_abort_requested{false};
std::atomic<int> g_active_page_id{-1};
std::atomic<int> g_keep_min_page_id{-1};
std::atomic<int> g_keep_max_page_id{-1};
std::atomic<int> g_priority_page_id{-1};
std::atomic<int> g_last_aborted_page_id{-1};
std::atomic<int64_t> g_last_inference_ms{0};

bool isPageInKeepWindow(int page_id) {
  if (page_id < 0) return true;
  const int min_id = g_keep_min_page_id.load();
  const int max_id = g_keep_max_page_id.load();
  if (min_id < 0 || max_id < 0) return true;
  return page_id >= min_id && page_id <= max_id;
}

std::string jstringToStdString(JNIEnv *env, jstring jstr) {
  if (!env || !jstr) return {};
  const char *chars = env->GetStringUTFChars(jstr, nullptr);
  if (!chars) return {};
  std::string out(chars);
  env->ReleaseStringUTFChars(jstr, chars);
  return out;
}

bool ensureGpuInstance() {
  static std::mutex gpu_init_mutex;
  std::lock_guard<std::mutex> lock(gpu_init_mutex);
  if (ncnn::get_gpu_count() > 0) return true;
  const int ret = ncnn::create_gpu_instance();
  if (ret != 0) {
    YOMU_LOGW(TAG, "create_gpu_instance returned %d", ret);
    return false;
  }
  return ncnn::get_gpu_count() > 0;
}

void releaseEngineLocked() {
  delete g_engine;
  g_engine = nullptr;
  g_progress.store(0);
}

bool hasNonOpaqueAlpha(const uint8_t *rgba, int width, int height, size_t stride) {
  for (int y = 0; y < height; y += 2) {
    const uint8_t *row = rgba + static_cast<size_t>(y) * stride;
    for (int x = 0; x < width; x += 2) {
      if (row[x * 4 + 3] != 255) return true;
    }
  }
  return false;
}

}  // namespace

extern "C" JNIEXPORT jint JNICALL
Java_eu_kanade_tachiyomi_util_upscale_NativeUpscaler_nativeProbeVulkan(
    JNIEnv * /*env*/, jobject /*thiz*/) {
  if (!ensureGpuInstance()) {
    return 0;
  }
  const int gpu_count = ncnn::get_gpu_count();
  if (gpu_count <= 0) {
    return 0;
  }
  const int gpu_id = ncnn::get_default_gpu_index();
  const ncnn::GpuInfo &info = ncnn::get_gpu_info(gpu_id);
  int mask = VULKAN_PROBE_HAS_GPU;
  if (info.support_fp16_storage()) {
    mask |= VULKAN_PROBE_FP16_STORAGE;
  }
  if (info.support_fp16_arithmetic()) {
    mask |= VULKAN_PROBE_FP16_ARITHMETIC;
  }
  YOMU_LOGI(TAG, "Vulkan probe: gpu_count=%d default_gpu=%d mask=%d",
            gpu_count, gpu_id, mask);
  return mask;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_eu_kanade_tachiyomi_util_upscale_NativeUpscaler_nativeInit(
    JNIEnv *env, jobject /*thiz*/,
    jstring param_path, jstring model_path,
    jint scale, jint prepadding, jint tile_size,
    jboolean grayscale_check, jboolean is_rgb) {
  const std::string param = jstringToStdString(env, param_path);
  const std::string model = jstringToStdString(env, model_path);
  if (param.empty() || model.empty()) {
    YOMU_LOGE(TAG, "nativeInit: empty param or model path");
    return JNI_FALSE;
  }
  if (scale < 1 || scale > 4) {
    YOMU_LOGE(TAG, "nativeInit: invalid scale %d", scale);
    return JNI_FALSE;
  }

  g_abort_requested.store(true);
  std::lock_guard<std::mutex> lock(g_engine_mutex);
  releaseEngineLocked();
  g_abort_requested.store(false);
  g_last_aborted_page_id.store(-1);

  if (!ensureGpuInstance()) {
    YOMU_LOGE(TAG, "nativeInit: Vulkan GPU unavailable");
    return JNI_FALSE;
  }

  const int gpu_id = ncnn::get_default_gpu_index();
  const ncnn::GpuInfo &info = ncnn::get_gpu_info(gpu_id);
  if (!info.support_fp16_storage()) {
    YOMU_LOGE(TAG, "nativeInit: GPU does not support FP16 storage");
    return JNI_FALSE;
  }

  Waifu2x *engine = new Waifu2x(gpu_id, 0, 0, info.support_fp16_arithmetic());
  engine->scale = static_cast<int>(scale);
  engine->prepadding = std::clamp(static_cast<int>(prepadding), 0, 48);
  engine->tilesize = std::clamp(static_cast<int>(tile_size), 64, 512);
  engine->is_rgb = (is_rgb == JNI_TRUE);
  engine->disable_grayscale_check = grayscale_check != JNI_TRUE;
  engine->progress_ptr = &g_progress;
  engine->should_abort_ptr = &g_abort_requested;

  if (engine->load(param, model) != 0) {
    YOMU_LOGE(TAG, "nativeInit: failed to load model %s", param.c_str());
    delete engine;
    return JNI_FALSE;
  }

  g_engine = engine;
  YOMU_LOGI(TAG, "nativeInit ok: scale=%d pad=%d tile=%d gray=%d rgb=%d",
            engine->scale, engine->prepadding, engine->tilesize,
            engine->disable_grayscale_check ? 0 : 1,
            engine->is_rgb ? 1 : 0);
  return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_eu_kanade_tachiyomi_util_upscale_NativeUpscaler_nativeUpdateTileSize(
    JNIEnv * /*env*/, jobject /*thiz*/, jint tile_size) {
  std::lock_guard<std::mutex> lock(g_engine_mutex);
  if (!g_engine) return;
  const int clamped = std::clamp(static_cast<int>(tile_size), 64, 512);
  if (g_engine->tilesize != clamped) {
    g_engine->tilesize = clamped;
    g_engine->batch_target_hint = 0;
    g_engine->batch_target_ceiling = 0;
  }
}

extern "C" JNIEXPORT jobject JNICALL
Java_eu_kanade_tachiyomi_util_upscale_NativeUpscaler_nativeProcess(
    JNIEnv *env, jobject /*thiz*/, jobject input_bitmap, jint page_id, jboolean bitmap_has_alpha) {
  if (!env || !input_bitmap) return nullptr;

  std::lock_guard<std::mutex> lock(g_engine_mutex);
  if (!g_engine) {
    return nullptr;
  }

  const int priority_id = g_priority_page_id.load();
  if (g_abort_requested.load() &&
      (!isPageInKeepWindow(page_id) || (priority_id >= 0 && page_id != priority_id))) {
    g_last_aborted_page_id.store(page_id);
    return nullptr;
  }

  g_active_page_id.store(page_id);
  g_abort_requested.store(false);
  g_progress.store(0);

  AndroidBitmapInfo info;
  if (AndroidBitmap_getInfo(env, input_bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
      info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
    YOMU_LOGE(TAG, "nativeProcess: unsupported input bitmap format");
    g_active_page_id.store(-1);
    return nullptr;
  }

  const int w = static_cast<int>(info.width);
  const int h = static_cast<int>(info.height);
  if (w <= 0 || h <= 0) {
    g_active_page_id.store(-1);
    return nullptr;
  }
  const int64_t out_w = static_cast<int64_t>(w) * g_engine->scale;
  const int64_t out_h = static_cast<int64_t>(h) * g_engine->scale;
  if (out_w <= 0 || out_h <= 0 || out_w > 16384 || out_h > 65536 ||
      out_w * out_h > YOMU_MAX_BITMAP_PIXELS) {
    YOMU_LOGW(TAG, "nativeProcess: output %lldx%lld exceeds safety limit",
              static_cast<long long>(out_w), static_cast<long long>(out_h));
    g_active_page_id.store(-1);
    return nullptr;
  }

  BitmapLockGuard in_guard;
  if (!in_guard.lock(env, input_bitmap)) {
    YOMU_LOGE(TAG, "nativeProcess: failed to lock input pixels");
    g_active_page_id.store(-1);
    return nullptr;
  }

  const auto *src_bytes = static_cast<const uint8_t *>(in_guard.pixels);
  const size_t src_stride = info.stride;
  const bool has_alpha =
      (bitmap_has_alpha == JNI_TRUE) && hasNonOpaqueAlpha(src_bytes, w, h, src_stride);

  // Copy packed RGBA before creating/locking output bitmap.
  ncnn::Mat packed_input(w, h, static_cast<size_t>(4u), 1);
  if (packed_input.empty()) {
    YOMU_LOGE(TAG, "nativeProcess: failed to allocate packed input buffer");
    g_active_page_id.store(-1);
    return nullptr;
  }
  auto *packed_bytes = static_cast<uint8_t *>(packed_input.data);
  const size_t row_bytes = static_cast<size_t>(w) * 4u;
  for (int y = 0; y < h; ++y) {
    std::memcpy(packed_bytes + static_cast<size_t>(y) * row_bytes,
                src_bytes + static_cast<size_t>(y) * src_stride,
                row_bytes);
  }
  in_guard.unlock();

  jclass bitmap_class = env->FindClass("android/graphics/Bitmap");
  jclass config_class = env->FindClass("android/graphics/Bitmap$Config");
  if (!bitmap_class || !config_class) {
    g_active_page_id.store(-1);
    return nullptr;
  }
  jmethodID create_bitmap = env->GetStaticMethodID(
      bitmap_class, "createBitmap",
      "(IILandroid/graphics/Bitmap$Config;)Landroid/graphics/Bitmap;");
  jfieldID argb8888_field = env->GetStaticFieldID(
      config_class, "ARGB_8888", "Landroid/graphics/Bitmap$Config;");
  if (!create_bitmap || !argb8888_field) {
    g_active_page_id.store(-1);
    return nullptr;
  }
  jobject argb8888 = env->GetStaticObjectField(config_class, argb8888_field);
  jobject out_bitmap = env->CallStaticObjectMethod(
      bitmap_class, create_bitmap,
      static_cast<jint>(out_w), static_cast<jint>(out_h), argb8888);
  if (env->ExceptionCheck() || !out_bitmap) {
    env->ExceptionClear();
    YOMU_LOGE(TAG, "nativeProcess: Bitmap.createBitmap failed");
    g_active_page_id.store(-1);
    return nullptr;
  }

  AndroidBitmapInfo out_info;
  if (AndroidBitmap_getInfo(env, out_bitmap, &out_info) != ANDROID_BITMAP_RESULT_SUCCESS ||
      out_info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
    jmethodID recycle_method = env->GetMethodID(bitmap_class, "recycle", "()V");
    if (recycle_method) env->CallVoidMethod(out_bitmap, recycle_method);
    g_active_page_id.store(-1);
    return nullptr;
  }

  BitmapLockGuard out_guard;
  if (!out_guard.lock(env, out_bitmap)) {
    jmethodID recycle_method = env->GetMethodID(bitmap_class, "recycle", "()V");
    if (recycle_method) env->CallVoidMethod(out_bitmap, recycle_method);
    g_active_page_id.store(-1);
    return nullptr;
  }

  const auto start = std::chrono::steady_clock::now();
  int ret = -1;
  if (g_engine->has_gpu_pipeline() &&
      out_info.stride == static_cast<uint32_t>(out_w * 4)) {
    ret = g_engine->process_gpu(
        packed_input, out_guard.pixels, static_cast<int>(out_info.stride),
        has_alpha, &g_progress);
  }
  if (ret != 0 && !g_abort_requested.load()) {
    ncnn::Mat planar_in = ncnn::Mat::from_pixels(
        packed_bytes, ncnn::Mat::PIXEL_RGBA, w, h);
    if (!planar_in.empty()) {
      ret = g_engine->process(
          planar_in, out_guard.pixels, static_cast<int>(out_info.stride),
          has_alpha, &g_progress);
    }
  }
  const int64_t elapsed_ms =
      std::chrono::duration_cast<std::chrono::milliseconds>(
          std::chrono::steady_clock::now() - start)
          .count();
  g_last_inference_ms.store(elapsed_ms);

  out_guard.unlock();

  const bool was_aborted = g_abort_requested.load();
  g_active_page_id.store(-1);

  if (ret != 0) {
    if (was_aborted) {
      g_last_aborted_page_id.store(page_id);
      YOMU_LOGD(TAG, "nativeProcess aborted: page=%d after %lld ms",
                page_id, static_cast<long long>(elapsed_ms));
    } else {
      YOMU_LOGE(TAG, "nativeProcess failed: page=%d after %lld ms",
                page_id, static_cast<long long>(elapsed_ms));
    }
    jmethodID recycle_method = env->GetMethodID(bitmap_class, "recycle", "()V");
    if (recycle_method) env->CallVoidMethod(out_bitmap, recycle_method);
    return nullptr;
  }

  YOMU_LOGD(TAG, "nativeProcess ok: page=%d %dx%d -> %lldx%lld in %lld ms",
            page_id, w, h, static_cast<long long>(out_w),
            static_cast<long long>(out_h), static_cast<long long>(elapsed_ms));
  return out_bitmap;
}

extern "C" JNIEXPORT void JNICALL
Java_eu_kanade_tachiyomi_util_upscale_NativeUpscaler_nativeRequestAbortOutside(
    JNIEnv * /*env*/, jobject /*thiz*/, jint min_page_id, jint max_page_id) {
  g_keep_min_page_id.store(min_page_id);
  g_keep_max_page_id.store(max_page_id);
  g_priority_page_id.store(-1);
  const int active = g_active_page_id.load();
  if (min_page_id < 0 || max_page_id < 0) {
    g_abort_requested.store(true);
  } else if (active >= 0 && (active < min_page_id || active > max_page_id)) {
    g_abort_requested.store(true);
  }
}

extern "C" JNIEXPORT void JNICALL
Java_eu_kanade_tachiyomi_util_upscale_NativeUpscaler_nativePreemptNonVisible(
    JNIEnv * /*env*/, jobject /*thiz*/, jint priority_page_id) {
  g_priority_page_id.store(priority_page_id);
  const int active = g_active_page_id.load();
  if (active >= 0 && active != priority_page_id) {
    g_abort_requested.store(true);
  }
}

extern "C" JNIEXPORT void JNICALL
Java_eu_kanade_tachiyomi_util_upscale_NativeUpscaler_nativeClearAbort(
    JNIEnv * /*env*/, jobject /*thiz*/) {
  g_abort_requested.store(false);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_eu_kanade_tachiyomi_util_upscale_NativeUpscaler_nativeWasAborted(
    JNIEnv * /*env*/, jobject /*thiz*/, jint page_id) {
  return g_last_aborted_page_id.load() == page_id ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jlong JNICALL
Java_eu_kanade_tachiyomi_util_upscale_NativeUpscaler_nativeGetLastInferenceMs(
    JNIEnv * /*env*/, jobject /*thiz*/) {
  return static_cast<jlong>(g_last_inference_ms.load());
}

extern "C" JNIEXPORT void JNICALL
Java_eu_kanade_tachiyomi_util_upscale_NativeUpscaler_nativeRelease(
    JNIEnv * /*env*/, jobject /*thiz*/) {
  g_abort_requested.store(true);
  std::lock_guard<std::mutex> lock(g_engine_mutex);
  releaseEngineLocked();
  g_abort_requested.store(false);
  g_active_page_id.store(-1);
  g_keep_min_page_id.store(-1);
  g_keep_max_page_id.store(-1);
  g_priority_page_id.store(-1);
  YOMU_LOGI(TAG, "nativeRelease completed");
}
