/* SPDX-License-Identifier: GPL-3.0-only */
/* Motorola SDL ports construct a ZApplication before initializing SDL. The
 * Android transport owns the window and input queue for this guest profile. */
void _ZN12ZApplicationC1ERiPPcN12QApplication4TypeE(void *self, int *argc, char **argv, int type) {}
void _ZN12ZApplicationD1Ev(void *self) {}
