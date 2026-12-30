#ifndef YOMU_BITMAP_JNI_CACHE_H
#define YOMU_BITMAP_JNI_CACHE_H

#include <jni.h>

#include <mutex>

namespace yomu {

struct BitmapJniCache {
  jclass bitmap_class = nullptr;
  jclass config_class = nullptr;
  jmethodID create_bitmap = nullptr;
  jmethodID recycle_method = nullptr;
  jobject argb_8888 = nullptr;
  bool initialized = false;

  static BitmapJniCache &get(JNIEnv *env) {
    static BitmapJniCache instance;
    static std::once_flag once_flag;
    std::call_once(once_flag, [env]() {
      if (!env) return;
      jclass local_bmp = env->FindClass("android/graphics/Bitmap");
      jclass local_cfg = env->FindClass("android/graphics/Bitmap$Config");
      if (!local_bmp || !local_cfg) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        if (local_bmp) env->DeleteLocalRef(local_bmp);
        if (local_cfg) env->DeleteLocalRef(local_cfg);
        return;
      }
      jmethodID create_mid = env->GetStaticMethodID(
          local_bmp, "createBitmap",
          "(IILandroid/graphics/Bitmap$Config;)Landroid/graphics/Bitmap;");
      jmethodID recycle_mid = env->GetMethodID(local_bmp, "recycle", "()V");
      jfieldID argb_fid = env->GetStaticFieldID(
          local_cfg, "ARGB_8888", "Landroid/graphics/Bitmap$Config;");
      if (!create_mid || !recycle_mid || !argb_fid) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(local_bmp);
        env->DeleteLocalRef(local_cfg);
        return;
      }
      jobject local_argb = env->GetStaticObjectField(local_cfg, argb_fid);
      if (!local_argb) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        env->DeleteLocalRef(local_bmp);
        env->DeleteLocalRef(local_cfg);
        return;
      }

      instance.bitmap_class = static_cast<jclass>(env->NewGlobalRef(local_bmp));
      instance.config_class = static_cast<jclass>(env->NewGlobalRef(local_cfg));
      instance.argb_8888 = env->NewGlobalRef(local_argb);
      instance.create_bitmap = create_mid;
      instance.recycle_method = recycle_mid;

      env->DeleteLocalRef(local_argb);
      env->DeleteLocalRef(local_bmp);
      env->DeleteLocalRef(local_cfg);

      instance.initialized =
          (instance.bitmap_class && instance.config_class && instance.argb_8888);
    });
    return instance;
  }

  static jobject createArgb8888Bitmap(JNIEnv *env, jint width, jint height) {
    if (!env || width <= 0 || height <= 0) return nullptr;
    const BitmapJniCache &cache = get(env);
    if (!cache.initialized) return nullptr;
    jobject out = env->CallStaticObjectMethod(
        cache.bitmap_class, cache.create_bitmap, width, height, cache.argb_8888);
    if (env->ExceptionCheck() || !out) {
      if (env->ExceptionCheck()) env->ExceptionClear();
      return nullptr;
    }
    return out;
  }

  static void recycleBitmap(JNIEnv *env, jobject bitmap) {
    if (!env || !bitmap) return;
    const BitmapJniCache &cache = get(env);
    if (!cache.initialized || !cache.recycle_method) return;
    env->CallVoidMethod(bitmap, cache.recycle_method);
    if (env->ExceptionCheck()) env->ExceptionClear();
  }
};

}  // namespace yomu

#endif  // YOMU_BITMAP_JNI_CACHE_H
