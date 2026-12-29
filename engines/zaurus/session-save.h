// SPDX-License-Identifier: GPL-3.0-only
#pragma once

#include <cstdint>
#include <stdexcept>

// S(0) saves in place. S(1) exits only on success. Q means the host has already left.
template<class Save, class Send>
bool zaurusSave(char command, bool exitRequested, Save save, Send send) {
    constexpr char error[] = "Could not save the Zaurus checkpoint";
    if (!save()) {
        if (command == 'Q') throw std::runtime_error(error);
        send('s', error, uint32_t(sizeof(error) - 1));
        return false;
    }
    bool done = command == 'Q' || exitRequested;
    send(done ? 'X' : 's', nullptr, 0);
    return done;
}
