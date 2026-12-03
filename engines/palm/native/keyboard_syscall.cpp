// SPDX-License-Identifier: GPL-3.0-only
// Compile the pinned dispatcher here so the keyboard trap shares its private
// PACE stack and register save/restore implementation with the other traps.
#include "syscall_dispatch.cpp"

bool enqueuePalmCharacter(SyscallDispatch* dispatch, uint16_t character) {
    return syscall68k(dispatch, SC_EXECUTE_FULL, SYSCALL_68K_EVT_ENQUEUE_KEY, false, [=]() {
        pacePush16(0); // modifiers
        pacePush16(0); // keyCode
        pacePush16(character);
    }) == 0;
}
