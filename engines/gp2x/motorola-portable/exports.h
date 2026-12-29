// SPDX-License-Identifier: GPL-3.0-only
#pragma once
// The portable GamePark engine may be present in the same process.
#define gph_open moto_open
#define gph_close moto_close
#define gph_frame moto_frame
#define gph_touch moto_touch
#define gph_axes moto_axes
#define gph_error moto_error
#define gph_done moto_done
#define gph_flush moto_flush
#define gph_presented moto_presented
#define gph_checkpoint moto_checkpoint
#define gph_screen moto_screen
