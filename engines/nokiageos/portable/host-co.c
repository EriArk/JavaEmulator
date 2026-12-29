// SPDX-License-Identifier: GPL-3.0-only
// Linux host smoke tests only. Use the system context API, with no native code arrays.
#include <libco.h>
#include <stdlib.h>
#include <ucontext.h>

static ucontext_t primary;
static ucontext_t *current = &primary;

cothread_t co_active(void) { return current; }

cothread_t co_create(unsigned size, void (*entry)(void)) {
    ucontext_t *guest = calloc(1, sizeof(*guest) + size);
    if (!guest || getcontext(guest) != 0) {
        free(guest);
        return NULL;
    }
    guest->uc_stack.ss_sp = guest + 1;
    guest->uc_stack.ss_size = size;
    guest->uc_stack.ss_flags = 0;
    guest->uc_link = &primary;
    makecontext(guest, entry, 0);
    return guest;
}

void co_switch(cothread_t next) {
    ucontext_t *saved = current;
    current = next;
    if (swapcontext(saved, current) != 0)
        abort();
}

void co_delete(cothread_t handle) { free(handle); }
