// SPDX-License-Identifier: GPL-3.0-only
#pragma once

#include <cstddef>

namespace exn {
// Both EXP1 and EXP2 store these lazy native words after the declared
// exen.Math statics. The first is a positive period, the second the RNG accumulator.
constexpr std::size_t mathClass = 21;
constexpr std::size_t mathStateWords = 2;
}
