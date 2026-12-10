# SPDX-License-Identifier: GPL-3.0-only
import bridge
from time import sleep_ms

def sleep_until(deadline):
    while True:
        bridge.poll()
        remaining = deadline - bridge.clock()
        if remaining <= 0:
            return
        sleep_ms(max(1, min(16, int(remaining / bridge.speed()))))
