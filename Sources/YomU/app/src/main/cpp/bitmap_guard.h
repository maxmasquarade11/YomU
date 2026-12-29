#ifndef YOMU_BITMAP_GUARD_H
#define YOMU_BITMAP_GUARD_H

#include <android/bitmap.h>
#include <jni.h>

#include <cstdint>

constexpr int64_t YOMU_MAX_BITMAP_PIXELS = 36LL * 1000LL * 1000LL;

struct BitmapLockGuard {
  JNIEnv *env = nullptr;
  jobject bitmap = nullptr;
  void *pixels = nullptr;
  bool locked = false;

  BitmapLockGuard() = default;
  BitmapLockGuard(const BitmapLockGuard &) = delete;
  BitmapLockGuard &operator=(const BitmapLockGuard &) = delete;

  bool lock(JNIEnv *e, jobject bmp) {
    if (!e || !bmp) return false;
    void *ptr = nullptr;
    if (AndroidBitmap_lockPixels(e, bmp, &ptr) != ANDROID_BITMAP_RESULT_SUCCESS || !ptr) {
      return false;
    }
    env = e;
    bitmap = bmp;
    pixels = ptr;
    locked = true;
    return true;
  }

  void unlock() {
    if (locked && env && bitmap) {
      AndroidBitmap_unlockPixels(env, bitmap);
    }
    locked = false;
    pixels = nullptr;
    bitmap = nullptr;
    env = nullptr;
  }

  ~BitmapLockGuard() {
    unlock();
  }
};

#endif  // YOMU_BITMAP_GUARD_H
