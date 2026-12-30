#ifndef YOMU_WAIFU2X_H
#define YOMU_WAIFU2X_H

#include <atomic>
#include <mutex>
#include <string>

#include "gpu.h"
#include "layer.h"
#include "net.h"

class Waifu2x {
public:
  Waifu2x(int gpuid, int num_threads = 0, int precision_mode = 0,
          bool fp16_arithmetic = false);
  ~Waifu2x();

  Waifu2x(const Waifu2x &) = delete;
  Waifu2x &operator=(const Waifu2x &) = delete;

  int load(const std::string &parampath, const std::string &modelpath);

  int process(const ncnn::Mat &inimage, void *out_pixels, int out_stride,
              bool input_has_alpha, bool is_grayscale,
              std::atomic<int> *progress_ptr = nullptr) const;
  int process_gpu(const ncnn::Mat &packed_input, void *out_pixels,
                  int out_stride, bool input_has_alpha, bool is_grayscale,
                  std::atomic<int> *progress_ptr = nullptr) const;
  bool has_gpu_pipeline() const { return gpu_pipeline_available; }

public:
  int scale = 2;
  int tilesize = 192;
  int prepadding = 18;
  bool is_rgb = false;
  std::atomic<int> *progress_ptr = nullptr;
  std::atomic<bool> *should_abort_ptr = nullptr;
  bool disable_grayscale_check = false;
  int num_threads = 1;
  int precision_mode = 0;  // 0 = fp16, 1 = fp32
  bool fp16_arithmetic = false;

  mutable int batch_target_hint = 0;
  mutable int batch_target_ceiling = 0;

private:
  ncnn::VulkanDevice *vkdev = nullptr;
  ncnn::Net net;
  ncnn::Pipeline *waifu2x_preproc = nullptr;
  ncnn::Pipeline *waifu2x_postproc = nullptr;
  bool gpu_pipeline_available = false;

  mutable ncnn::VkAllocator *blob_allocator = nullptr;
  mutable ncnn::VkAllocator *staging_allocator = nullptr;
};

#endif  // YOMU_WAIFU2X_H
