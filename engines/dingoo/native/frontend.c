/* SPDX-License-Identifier: GPL-3.0-only */
#define JNI_METHOD(name) Java_io_github_eriark_abyssme_dingoo_DingooCore_##name
#define CORE_TAG "AbyssDingoo"
enum { W = 320, H = 240, RATE = 22050 };
#include "../../handheld/native/frontend.h"

/* The pinned core stores an LZ4 payload length at byte 16 of its 32-byte state header. */
#define STATE_MAGIC "DINGSTAT"
#define STATE_FILENAME "slot.dingstate"
#include "../../handheld/native/lz4-checkpoint.h"
