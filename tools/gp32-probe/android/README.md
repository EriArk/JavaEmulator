# Two GP32 programs in one Android library

Test-only sources for an offline, disposable install. Use
`tools/remote-build/test-build.py` on Linux. Do not include the test
activities, guest files, saves or private artifacts in the app build.

- Use the real portable GP32 player, platform installer, settings and
  handheld input code. Keep the private `:gp32` process. Set the GP32
  probe and portable build flags, use a fresh ID and set
  `android:testOnly="true"`. Use a dedicated root and check every
  generated data directory belongs to that ID.
- Declare [PairCard](PairCard.java) in the main process, protected by
  `android.permission.DUMP`. Register [PairScreen](PairScreen.java) as an
  activity lifecycle callback only in `:gp32`. The observer reads presented
  frames and the Show FPS label. It does not inject game actions.
- Use a dedicated Android instance and collect threadtime logs for the
  test UID. Keep the PairCard, PairScreen, AndroidRuntime, AAudio and
  AbyssGP32 tags. Keep logs, captures and test programs private.

Pass each command as the string extra `phase` to PairCard. Wait for
the activity to complete and check the log for failures.

1. `prepare` prints the private staging directory. Copy the approved
   [yAnl release](../../../docs/checks/2026-12-30-gp32-compatibility.md)
   there as `yAnl.gxb` and `yAnl.fxe`. Stage the independently
   [source-built GPem diagnostic](../../../docs/checks/2026-12-30-gp32-gpem.md)
   as `GPem.fxe` and `GPem.gxb`. These are aliases of two raw binaries.
   Check all four hashes after transfer. Do not supply a BIOS.
2. `install` creates the two cards and a blank save card for yAnl only.
   `gxb` opens yAnl. Wait for a positive FPS reading. Open the GPETC
   directory with A. Use **More → Save state** and exit through the menu.
   `inspect` should show one play and a slot only on the first card.
3. `fxe` opens GPem at 150,110. Send D-pad Right, then hold Up on the
   screen briefly and release. Check the box has moved and the controls
   are neutral. Save a state with the controller. Exit the player.
4. Stop both processes of only the disposable test install. `aliases`
   reimports the other extensions and checks the installed filenames,
   metadata and both saves. `fxe` should open at 150,110. Choose
   **More → Load state**, verify the box moved back and exit.
5. `gxb` now opens at the card root. Load the checkpoint and verify the
   restored GPETC listing visually. Exit and run `inspect`. Expect two
   plays per program. Run `python3 -B tools/gp32-probe/android/check-pair.py LOG`.
   Separately review errors, audio, actual screenshots and the exit path.
   Remove only this test installation and restore any display overrides.

[Session evidence and scope](../../../docs/checks/2026-12-30-gp32-pair.md).
