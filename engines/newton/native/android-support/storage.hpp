// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include "types.hpp"
#include <algorithm>
#include <array>
#include <deque>
#include <fcntl.h>
#include <stdexcept>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

inline uint32_t GetCRC32(const void* data, uint32_t size) {
    // Einstein records CRC-32C in session headers and ROM identities.
    static constexpr auto table = [] {
        std::array<uint32_t, 256> values{};
        for (unsigned i = 0; i < values.size(); ++i) {
            unsigned v = i;
            for (unsigned bit = 0; bit < 8; ++bit)
                v = (v >> 1) ^ ((v & 1) ? 0x82f63b78u : 0);
            values[i] = v;
        }
        return values;
    }();
    auto bytes = static_cast<const uint8_t*>(data);
    uint32_t crc = UINT32_MAX;
    for (uint32_t i = 0; i < size; ++i)
        crc = table[(crc ^ bytes[i]) & 255] ^ (crc >> 8);
    return ~crc;
}

class TMappedFile {
    size_t size;
    void* buffer;
    bool created;
public:
    TMappedFile(const char* path, size_t length, int flags) : size(length) {
        int fd = open(path, flags, 0600);
        if (fd < 0) throw std::runtime_error("Cannot open Newton flash");
        struct stat info{};
        if (fstat(fd, &info) != 0 || (info.st_size != (off_t)length && ftruncate(fd, length) != 0)) {
            close(fd);
            throw std::runtime_error("Cannot size Newton flash");
        }
        created = info.st_size == 0;
        buffer = mmap(nullptr, length, PROT_READ | PROT_WRITE, MAP_SHARED, fd, 0);
        close(fd);
        if (buffer == MAP_FAILED) throw std::runtime_error("Cannot map Newton flash");
    }
    TMappedFile(const TMappedFile&) = delete;
    ~TMappedFile() { munmap(buffer, size); }
    void* GetBuffer() const { return buffer; }
    bool GetCreated() const { return created; }
    void Sync() const { msync(buffer, size, MS_SYNC); }
};

class TCircleBuffer {
    std::deque<uint8_t> bytes;
public:
    explicit TCircleBuffer(size_t = 0) {}
    size_t AvailableBytes() const { return bytes.size(); }
    bool IsEmpty() const { return bytes.empty(); }
    void Produce(const void* data, size_t count) {
        if (!count) return;
        auto source = static_cast<const uint8_t*>(data);
        bytes.insert(bytes.end(), source, source + count);
    }
    size_t Peek(void* dest, size_t count) const {
        count = std::min(count, bytes.size());
        std::copy_n(bytes.begin(), count, static_cast<uint8_t*>(dest));
        return count;
    }
    void Discard(size_t count) { bytes.erase(bytes.begin(), bytes.begin() + std::min(count, bytes.size())); }
    size_t Consume(void* dest, size_t count) {
        size_t copied = Peek(dest, count);
        Discard(copied);
        return copied;
    }
};
