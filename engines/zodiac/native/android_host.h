// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <cstddef>
#include <cstdint>
struct HostInput;
void android_input(HostInput& input);
void android_frame(const uint8_t* pixels, int width, int height);
void android_pcm(const int16_t* pcm, size_t samples);
void android_exit(bool failed);
void android_failed(const char* message);
