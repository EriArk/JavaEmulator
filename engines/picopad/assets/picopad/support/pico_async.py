# SPDX-License-Identifier: GPL-3.0-only
import bridge
from pico_time import sleep_until

def sleep(seconds):
    yield bridge.clock() + max(0, seconds * 1000)

def gather(*coroutines):
    return coroutines

class _Loop:
    def run_until_complete(self, tasks):
        import sys
        if not isinstance(tasks, tuple):
            tasks = (tasks,)
        pending = [(task, 0) for task in tasks]
        while pending:
            ready = []
            for task, deadline in pending:
                if deadline <= bridge.clock():
                    try:
                        deadline = task.send(None)
                    except StopIteration:
                        continue
                ready.append((task, deadline))
            pending = ready
            if pending:
                display = sys.modules.get("displayio")
                if display:
                    display.service()
                now = bridge.clock()
                sleep_until(max(now + 8, min(deadline for _, deadline in pending)))

def get_event_loop():
    return _Loop()
