#ifndef YOMU_ENHANCE_POOL_H
#define YOMU_ENHANCE_POOL_H

#include <sys/resource.h>

#include <algorithm>
#include <atomic>
#include <condition_variable>
#include <functional>
#include <mutex>
#include <thread>
#include <vector>

namespace yomu {

// Shared lazy thread pool for CPU image enhancement (resampling and guided denoise).
// Avoids spawning/joining pthreads on every page. Workers run at nice +10 so they do
// not preempt Android UI or RenderThread work. If another thread is already running a
// parallel batch, callers fall back inline to prevent deadlock.
class EnhanceThreadPool {
public:
  static EnhanceThreadPool &instance() {
    static EnhanceThreadPool pool;
    return pool;
  }

  int maxWorkers() const { return worker_count_ + 1; }

  template <typename F>
  void parallelFor(int count, F &&fn) {
    if (count <= 0) return;
    const int threads = std::min(maxWorkers(), count);
    if (threads <= 1 || count <= threads * 2) {
      fn(0, count);
      return;
    }
    const int chunk = (count + threads - 1) / threads;
    parallelTasks(threads, [count, chunk, &fn](int worker_id) {
      const int start = worker_id * chunk;
      const int end = std::min(count, start + chunk);
      if (start < end) {
        fn(start, end);
      }
    });
  }

  // Runs `fn(worker_id)` on up to `requested_workers` threads (worker_id in [0, active)).
  // Calling thread executes worker_id == 0.
  template <typename F>
  void parallelTasks(int requested_workers, F &&fn) {
    const int active = std::clamp(requested_workers, 1, maxWorkers());
    if (active <= 1) {
      fn(0);
      return;
    }

    if (!busy_.try_lock()) {
      // Another page enhancement is already using the pool; execute inline safely.
      fn(0);
      return;
    }
    struct BusyUnlock {
      std::mutex &m;
      ~BusyUnlock() { m.unlock(); }
    } busy_guard{busy_};

    ensureWorkersStarted();
    const int bg_workers = active - 1;
    std::function<void(int)> task_ref = std::ref(fn);
    {
      std::lock_guard<std::mutex> lock(mutex_);
      current_task_ = &task_ref;
      active_bg_workers_ = bg_workers;
      remaining_.store(bg_workers, std::memory_order_release);
      ++epoch_;
    }
    cv_work_.notify_all();

    fn(0);

    {
      std::unique_lock<std::mutex> lock(mutex_);
      cv_done_.wait(lock, [this]() { return remaining_.load(std::memory_order_acquire) == 0; });
      current_task_ = nullptr;
      active_bg_workers_ = 0;
    }
  }

private:
  EnhanceThreadPool() {
    const unsigned int hw = std::thread::hardware_concurrency();
    const int total = static_cast<int>(std::clamp(hw == 0u ? 1u : hw, 1u, 4u));
    worker_count_ = std::max(0, total - 1);
  }

  ~EnhanceThreadPool() {
    if (workers_.empty()) return;
    {
      std::lock_guard<std::mutex> lock(mutex_);
      stopping_ = true;
    }
    cv_work_.notify_all();
    for (std::thread &th : workers_) {
      if (th.joinable()) th.join();
    }
  }

  EnhanceThreadPool(const EnhanceThreadPool &) = delete;
  EnhanceThreadPool &operator=(const EnhanceThreadPool &) = delete;

  void ensureWorkersStarted() {
    if (!workers_.empty() || worker_count_ <= 0) return;
    workers_.reserve(static_cast<size_t>(worker_count_));
    for (int i = 0; i < worker_count_; ++i) {
      const int worker_id = i + 1;
      workers_.emplace_back([this, worker_id]() {
        setpriority(PRIO_PROCESS, 0, 10);
        uint64_t seen_epoch = 0;
        for (;;) {
          std::function<void(int)> *task = nullptr;
          {
            std::unique_lock<std::mutex> lock(mutex_);
            cv_work_.wait(lock, [this, seen_epoch]() {
              return stopping_ || epoch_ != seen_epoch;
            });
            if (stopping_) return;
            seen_epoch = epoch_;
            if (worker_id <= active_bg_workers_ && current_task_) {
              task = current_task_;
            }
          }
          if (task) {
            (*task)(worker_id);
            if (remaining_.fetch_sub(1, std::memory_order_acq_rel) == 1) {
              std::lock_guard<std::mutex> lock(mutex_);
              cv_done_.notify_one();
            }
          }
        }
      });
    }
  }

  int worker_count_ = 0;
  std::mutex busy_;
  std::mutex mutex_;
  std::condition_variable cv_work_;
  std::condition_variable cv_done_;
  std::vector<std::thread> workers_;
  std::function<void(int)> *current_task_ = nullptr;
  int active_bg_workers_ = 0;
  std::atomic<int> remaining_{0};
  uint64_t epoch_ = 0;
  bool stopping_ = false;
};

}  // namespace yomu

#endif  // YOMU_ENHANCE_POOL_H
