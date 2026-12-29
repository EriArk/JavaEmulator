// SPDX-License-Identifier: GPL-3.0-only
// Declarations shared by DOSBox and the single-window Communicator adapter.
#pragma once
#include <libco.h>
#include <libretro.h>
#include <string>
#include <cstring>
#include "config.h"

enum core_timing_mode { CORE_TIMING_UNSYNCED, CORE_TIMING_MATCH_FPS, CORE_TIMING_SYNCED };
extern core_timing_mode core_timing;
extern cothread_t mainThread;
extern retro_environment_t environ_cb;
extern retro_video_refresh_t video_cb;
extern retro_input_poll_t poll_cb;
extern float dosbox_aspect_ratio;
extern Bit8u *dosbox_frontbuffer;
extern bool dosbox_frontbuffer_uploaded;
extern Bitu RDOSGFXwidth, RDOSGFXheight, RDOSGFXpitch;
void GeosPresent(const Bit8u *screen, bool updated, Bitu width, Bitu height, Bitu pitch);
