// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include <cstdint>
#include <cstddef>
#include <endian.h>

using KUInt8 = uint8_t;
using KUInt16 = uint16_t;
using KUInt32 = uint32_t;
using KUInt64 = uint64_t;
using KSInt8 = int8_t;
using KSInt16 = int16_t;
using KSInt32 = int32_t;
using KSInt64 = int64_t;
using KUIntPtr = uintptr_t;
#define FOUR_CHAR_CODE(x) (x)
namespace UByteSex {
inline uint16_t Swap(uint16_t x) { return __builtin_bswap16(x); }
inline uint32_t Swap(uint32_t x) { return __builtin_bswap32(x); }
inline uint64_t Swap(uint64_t x) { return __builtin_bswap64(x); }
}
static_assert(__BYTE_ORDER == __LITTLE_ENDIAN);
#define UByteSex_FromBigEndian(x) UByteSex::Swap(x)
#define UByteSex_ToBigEndian(x) UByteSex::Swap(x)

namespace UUTF16CStr {
inline size_t StrLen(const uint16_t* text) {
    size_t count = 0;
    while (text[count]) ++count;
    return count;
}
}
