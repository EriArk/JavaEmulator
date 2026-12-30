# Shared AAudio pause and resume, 30 December 2026

In the [Android GP32 pair run](2026-12-30-gp32-pair.md), AAudio rejected
15 flushes while the output was still pausing. The shared runner issued
the two requests back to back. The [NDK guide](https://developer.android.com/ndk/guides/audio/aaudio/aaudio)
explains the asynchronous transitions. The [API reference](https://developer.android.com/ndk/reference/group/audio)
lists the states accepted by `AAudioStream_requestFlush`.

The [runner](../../engines/handheld/native/frontend.h) now waits for pause
to complete before requesting the flush and for the flush to finish
before reusing the stream. It verifies the returned states. Each wait is
limited to 50 ms outside the core lock. On rejection, timeout or unexpected
state, the runner closes the output. Resuming uses the existing open and
retry path. The change does not recall audio already played or interrupt
an in-flight write. No game or configuration format changes.

## Focused tests

- With `JAVA_HOME` set, `bash tools/handheld-frame-probe/check.sh audio`
  passed [eight scenarios](../../tools/handheld-frame-probe/audio.c) on
  Linux. Immediate and delayed success, then rejection, timeout and an
  unexpected transition at each of the two requests. A second start and
  write followed each case. The sink checks that no premature flush or
  restart occurs. Its six failure messages are induced. The local log
  is `build/continuation-1229/audio-pause/host.log`.
- Recompiled only the GP32 frontend for Android x86-64, verified the
  unchanged objects and relinked. The ELF gained the wait import.
  DEX and resource inputs matched the previous private test build.
  APK SHA-256 `8e1e6a4b165b10fd7ecc027147e78a46ac260956d27f89b4043ae72158751c21`.
  Private build evidence is in `build/test-runs/20261230-180301-ymq56jni/`.
- Installed that test-only APK fresh in Waydroid Android 13. Played the
  same GPem diagnostic privately. Gamepad Left moved the box to (142, 110).
  A held touch on A lit bit 6 and release cleared it. The 260 ms attempt
  had no sampled transition. The 518 ms hold showed both changes.
- The filtered Android log showed a single stream. The exact sequence
  was 0 → 2, then four cycles of 3 → 4 → 5 → 6 → 7 → 8, then 11 → 12.
  Each flush followed the paused state. Three resumes reused the flushed
  output and exit closed it with result zero. No audio errors, recovery
  warnings or player failures in the captured log. See
  `build/test-runs/20261230-180610-_c_a2d7r/evidence/tone-end.log` and
  `audio-result`. Removed the test package and restored the display.

No repeat of the two-card persistence run. The new behavior applies to
adapters built with this shared header. Other native implementations,
speaker quality, real-time latency, physical controls, ARM64, a live
upgrade and a release build remain outside this check.
