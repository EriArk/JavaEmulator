# SPDX-License-Identifier: GPL-3.0-only
import _compat, _host, bridge, time
import microcontroller, picopad_nvm
microcontroller.nvm = picopad_nvm.Nvm()
_host.resize(320, 240)
class _Keys:
    pins = ("SW_UP", "SW_DOWN", "SW_LEFT", "SW_RIGHT", "SW_A", "SW_B", "SW_X", "SW_Y")
    def __contains__(self, pin):
        return pin in self.pins and bool(bridge.down(self.pins.index(pin)))
    def clear(self): pass
    def add(self, pin): pass
    def discard(self, pin): pass
_host.pressed_pins = _Keys()
_host.present_cb = bridge.present
import picogame_fx, picogame_clock
picogame_fx.PANEL_INVERTED = False
_tick = picogame_clock.Clock.tick
_sleep = time.sleep
def _paced_sleep(seconds):
    _sleep(seconds / bridge.speed())
def _frame_tick(clock):
    dt = _tick(clock)
    bridge.present()
    return dt
def _frame_sleep(seconds):
    import sys
    from pico_time import sleep_until
    display = sys.modules.get("displayio")
    if display:
        display.service()
    elif "stage" not in sys.modules:
        bridge.present()
    sleep_until(bridge.clock() + seconds * 1000)
picogame_clock._ms = bridge.millis
picogame_clock._sleep = _paced_sleep
picogame_clock.Clock.tick = _frame_tick
time.sleep = _frame_sleep
