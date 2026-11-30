// SPDX-License-Identifier: GPL-3.0-only
// The guest owns a single fullscreen SDL surface. Android routes pointer events
// directly to it and keeps system gestures and orientation in the host.
int PDL_Init(unsigned flags) { (void)flags; return 0; }
void PDL_Quit(void) {}
int PDL_GesturesEnable(int enabled) { (void)enabled; return 0; }
int PDL_SetTouchAggression(int level) { (void)level; return 0; }
int PDL_SetOrientation(int direction) { return direction >= 0 && direction <= 3 ? 0 : 1; }
