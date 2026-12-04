# SPDX-License-Identifier: GPL-3.0-only
"""Run sleeping guest Runnables cooperatively, preserving each guest call stack."""

import threading


class GuestTask:
    def __init__(self, callback):
        self.callback = callback
        self.ready = threading.Event()
        self.resume = threading.Event()
        self.wake = 0
        self.finished = False
        self.cancelled = False
        self.error = None
        self.thread = threading.Thread(target=self.run, daemon=True)

    def run(self):
        try:
            self.callback(self)
        except BaseException as exc:
            if not self.cancelled:
                self.error = exc
        finally:
            self.finished = True
            self.ready.set()

    def step(self):
        self.ready.clear()
        if self.thread.ident is None:
            self.thread.start()
        else:
            self.resume.set()
        self.ready.wait()
        if self.error is not None:
            raise self.error

    def sleep_until(self, deadline):
        self.wake = deadline
        self.ready.set()
        self.resume.wait()
        self.resume.clear()
        if self.cancelled:
            raise SystemExit

    def close(self):
        self.cancelled = True
        if self.thread.ident is not None:
            self.resume.set()
            self.thread.join()
