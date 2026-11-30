# SPDX-License-Identifier: GPL-3.0-only
"""Bind the S3E music player and mono PCM channels to the probe's native mixer."""

import ctypes as C
import io
import wave
from pathlib import Path

CHANNELS = 16
MUSIC = CHANNELS


class Sound:
    def __init__(self, path):
        self.lib = C.CDLL(str(path.resolve()))
        self.lib.voice_play.argtypes = [
            C.c_int,
            C.c_void_p,
            C.c_size_t,
            C.c_int,
            C.c_uint,
        ]
        self.lib.voice_mix.argtypes = [C.c_int, C.c_float, C.c_float, C.c_float]
        self.lib.voice_stop.argtypes = [C.c_int]
        self.lib.voice_pause.argtypes = [C.c_int, C.c_int]
        for name in ("voice_mix", "voice_stop", "voice_pause", "audio_close"):
            getattr(self.lib, name).restype = None
        if not self.lib.audio_open():
            raise RuntimeError("Could not open the native audio device")
        self.rates = [22050] * CHANNELS
        self.volumes = [256] * CHANNELS
        self.pans = [0] * CHANNELS
        self.user = [0] * CHANNELS
        self.music_gain = 256
        self.master_gain = 256

    def install(self, emu, capture, read_path):
        lib, h = self.lib, emu.handlers

        def repeats(word):
            return 0 if word == 0xFFFFFFFF else word

        def music_play(g):
            capture(g)
            data = bytes(g.uc.mem_read(g.reg(0), g.reg(1)))
            result = lib.voice_play(MUSIC, data, len(data), repeats(g.reg(2)), 0)
            lib.voice_mix(MUSIC, self.music_gain / 256, 0, 1)
            return result

        def play_file(g):
            path = read_path(g.cstr(g.reg(0)))
            if not path or not Path(path).is_file():
                return 1
            data = Path(path).read_bytes()
            result = lib.voice_play(MUSIC, data, len(data), repeats(g.reg(1)), 0)
            lib.voice_mix(MUSIC, self.music_gain / 256, 0, 1)
            return result

        h["s3eAudioPlay"] = play_file
        h["s3eAudioIsPlaying"] = lambda g: int(lib.voice_status(MUSIC) == 1)

        def music_volume(g):
            if g.reg(0) != 0:
                return 1
            self.music_gain = min(256, g.reg(1))
            lib.voice_mix(MUSIC, self.music_gain / 256, 0, 1)
            return 0

        h["s3eAudioPlayFromBuffer"] = music_play
        h["s3eAudioSetInt"] = music_volume
        h["s3eAudioGetInt"] = lambda g: {
            0: self.music_gain,
            1: lib.voice_status(MUSIC),
        }.get(g.reg(0), 0)
        h["s3eAudioStop"] = lambda g: self.stop(MUSIC)
        h["s3eAudioPause"] = lambda g: self.pause(MUSIC, True)
        h["s3eAudioResume"] = lambda g: self.pause(MUSIC, False)

        def sound_property(g):
            key = g.reg(0)
            if key == 4:
                mask = sum((lib.voice_status(i) != 0) << i for i in range(CHANNELS))
                return mask | (0xFFFFFFFF << CHANNELS & 0xFFFFFFFF)
            return {
                0: self.master_gain,
                1: 44100,
                2: 22050,
                3: CHANNELS,
                5: 1,
                7: 1,
            }.get(key, 0)

        def sound_volume(g):
            if g.reg(0) != 0 or g.reg(1) > 256:
                return 1
            self.master_gain = g.reg(1)
            for ch in range(CHANNELS):
                self.apply(ch)
            return 0

        h["s3eSoundSetInt"] = sound_volume
        h["s3eSoundGetInt"] = sound_property
        h["s3eSoundGetFreeChannel"] = lambda g: next(
            (i for i in range(CHANNELS) if not lib.voice_status(i)), 0xFFFFFFFF
        )

        def play(g):
            ch, ptr, samples, repeats, loop_from = g.args(5)
            if ch >= CHANNELS or not ptr or not samples or loop_from >= samples:
                return 1
            wav = io.BytesIO()
            with wave.open(wav, "wb") as stream:
                stream.setparams((1, 2, 22050, 0, "NONE", ""))
                stream.writeframes(bytes(g.uc.mem_read(ptr, samples * 2)))
            data = wav.getvalue()
            result = lib.voice_play(ch, data, len(data), repeats, loop_from)
            self.apply(ch)
            return result

        def set_prop(g):
            ch, key, raw = g.args(3)
            v = C.c_int(raw).value
            if ch >= CHANNELS:
                return 1
            if key in (0, 1) and v > 0:
                self.rates[ch] = 22050 * v / 65536 if key == 0 else v
            elif key == 2:
                self.user[ch] = raw
            elif key == 3 and 0 <= v <= 256:
                self.volumes[ch] = v
            elif key == 4 and -256 <= v <= 256:
                self.pans[ch] = v
            else:
                return 1
            self.apply(ch)
            return 0

        def get_prop(g):
            ch, key = g.args(2)
            if ch >= CHANNELS:
                return 0xFFFFFFFF
            return {
                0: int(self.rates[ch] * 65536 / 22050),
                1: int(self.rates[ch]),
                2: self.user[ch],
                3: self.volumes[ch],
                4: self.pans[ch],
                5: lib.voice_status(ch),
            }.get(key, 0)

        h["s3eSoundChannelPlay"] = play
        h["s3eSoundChannelSetInt"] = set_prop
        h["s3eSoundChannelGetInt"] = get_prop
        h["s3eSoundChannelStop"] = lambda g: self.stop(g.reg(0))
        h["s3eSoundChannelPause"] = lambda g: self.pause(g.reg(0), True)
        h["s3eSoundChannelResume"] = lambda g: self.pause(g.reg(0), False)

    def apply(self, ch):
        self.lib.voice_mix(
            ch,
            self.volumes[ch] * self.master_gain / (256 * 256),
            self.pans[ch] / 256,
            self.rates[ch] / 22050,
        )

    def stop(self, ch):
        self.lib.voice_stop(ch)
        return 0

    def pause(self, ch, state):
        self.lib.voice_pause(ch, state)
        return 0

    def close(self):
        print(
            "Audio mixer peak (signed 16-bit scale):", self.lib.audio_peak(), flush=True
        )
        self.lib.audio_close()
