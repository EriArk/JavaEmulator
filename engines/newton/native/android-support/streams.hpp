// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include "types.hpp"
#include <algorithm>
#include <bit>
#include <cstring>
#include <stdexcept>
#include <string>
#include <unistd.h>
#include <vector>

class TStream {
protected:
    enum class Mode { Read, Write, Reset };
    explicit TStream(Mode mode) : mode(mode) {}
private:
    Mode mode;
    uint32_t version = 0, flags = 0;
public:
    virtual ~TStream() = default;
    virtual void Read(void*, uint32_t*) = 0;
    virtual void Write(const void*, uint32_t*) = 0;
    virtual int64_t GetBytesLeft() const { return -1; }
    bool IsReading() const { return mode == Mode::Read; }
    bool IsWriting() const { return mode == Mode::Write; }
    bool IsResetting() const { return mode == Mode::Reset; }
    uint32_t Version() const { return version; }
    void Version(uint32_t value) { version = value; }
    uint32_t TransferFlags() const { return flags; }
    void TransferFlags(uint32_t value) { flags = value; }
    void CheckLimit(uint32_t n, uint32_t max, const char* what) const {
        if (IsReading() && n > max) throw std::length_error(what);
    }
    void CheckDataSize(uint32_t n, uint32_t max, const char* what) const {
        CheckLimit(n, max, what);
        if (IsReading() && GetBytesLeft() >= 0 && n > GetBytesLeft())
            throw std::length_error(what);
    }
    void Transfer(void* data, uint32_t* n) {
        if (IsWriting()) Write(data, n);
        if (IsReading()) Read(data, n);
    }
    uint32_t GetInt32BE() {
        uint32_t value, size = sizeof(value);
        Read(&value, &size);
        return be32toh(value);
    }
    void PutInt32BE(uint32_t value) {
        value = htobe32(value);
        uint32_t size = sizeof(value);
        Write(&value, &size);
    }
    void TransferInt32BE(uint32_t& value) {
        if (IsWriting()) PutInt32BE(value);
        if (IsReading()) value = GetInt32BE();
    }
    void TransferInt32BE(int32_t& value) {
        uint32_t bits = std::bit_cast<uint32_t>(value);
        TransferInt32BE(bits);
        value = std::bit_cast<int32_t>(bits);
    }
    template<class Word> void TransferInt32BE(Word& value, std::type_identity_t<Word> reset) {
        if (IsResetting()) value = reset;
        else TransferInt32BE(value);
    }
    void TransferByte(uint8_t& value) {
        uint32_t size = 1;
        Transfer(&value, &size);
    }
    void TransferByte(uint8_t& value, uint8_t reset) {
        if (IsResetting()) value = reset;
        else TransferByte(value);
    }
    void TransferBoolean(bool& value) {
        uint8_t byte = value;
        TransferByte(byte);
        if (IsReading()) value = byte != 0;
    }
    void TransferBoolean(bool& value, bool reset) {
        if (IsResetting()) value = reset;
        else TransferBoolean(value);
    }
    void TransferInt32ArrayBE(uint32_t* values, uint32_t count) {
        for (uint32_t i = 0; i < count; ++i) TransferInt32BE(values[i]);
    }
    void TransferInt32ArrayBE(uint32_t* values, uint32_t count, uint32_t reset) {
        if (IsResetting()) std::fill_n(values, count, reset);
        else TransferInt32ArrayBE(values, count);
    }
};

class TRandomAccessStream : public TStream {
protected:
    using TStream::TStream;
public:
    virtual int64_t GetCursor() const = 0;
};

class TMemoryStream : public TRandomAccessStream {
    std::vector<uint8_t> bytes;
    size_t pos = 0;
public:
    TMemoryStream() : TRandomAccessStream(Mode::Write) {}
    explicit TMemoryStream(std::vector<uint8_t> data) : TRandomAccessStream(Mode::Read), bytes(std::move(data)) {}
    TMemoryStream(const uint8_t* data, size_t size) : TRandomAccessStream(Mode::Read), bytes(data, data + size) {}
    const std::vector<uint8_t>& GetData() const { return bytes; }
    int64_t GetCursor() const override { return pos; }
    int64_t GetBytesLeft() const override { return bytes.size() - pos; }
    void Read(void* output, uint32_t* size) override {
        if (!IsReading() || *size > bytes.size() - pos) throw std::runtime_error("Truncated Newton state");
        if (*size) std::memcpy(output, bytes.data() + pos, *size);
        pos += *size;
    }
    void Write(const void* input, uint32_t* size) override {
        if (!IsWriting()) throw std::logic_error("Read-only Newton state");
        if (!*size) return;
        auto data = static_cast<const uint8_t*>(input);
        bytes.insert(bytes.end(), data, data + *size);
        pos += *size;
    }
};

class TResetStream : public TStream {
public:
    TResetStream() : TStream(Mode::Reset) {}
    void Read(void*, uint32_t* size) override { *size = 0; }
    void Write(const void*, uint32_t*) override {}
};

class TFileStream {
public:
    static bool Exists(const char* path) { return access(path, F_OK) == 0; }
};
