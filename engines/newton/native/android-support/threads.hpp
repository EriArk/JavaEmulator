// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include "types.hpp"
#include <chrono>
#include <condition_variable>
#include <mutex>
#include <thread>

class TMutex {
    friend class TCondVar;
    std::mutex mutex;
public:
    void Lock() { mutex.lock(); }
    void Unlock() { mutex.unlock(); }
    bool TryLock() { return mutex.try_lock(); }
};

class TCondVar {
    std::condition_variable changed;
public:
    void Signal() { changed.notify_one(); }
    void Wait(TMutex* m) {
        std::unique_lock lock(m->mutex, std::adopt_lock);
        changed.wait(lock);
        lock.release();
    }
    bool TimedWaitRelative(TMutex* m, const timespec* duration) {
        std::unique_lock lock(m->mutex, std::adopt_lock);
        auto interval = std::chrono::seconds(duration->tv_sec) + std::chrono::nanoseconds(duration->tv_nsec);
        auto status = changed.wait_for(lock, interval);
        lock.release();
        return status == std::cv_status::no_timeout;
    }
};

class TThread {
    std::thread worker;
public:
    template<class Task> explicit TThread(Task* task) : worker([task] { task->Run(); }) {}
    ~TThread() { worker.join(); }
};
