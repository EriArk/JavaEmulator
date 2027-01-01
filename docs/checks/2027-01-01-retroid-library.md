# Retroid library checks, 1 January 2027

A Retroid Pocket Classic running Android 14 used a temporary Android
guest. The files came from the maintainer's local test collection and
a small original save probe. All input below used touch and key events
injected through ADB. No game, firmware or backup is distributed here.

## Published RC 13 Public, ARM64

* Scanned the mobile folder, installed three VXP programs together and
  kept the EXN requiring an extra file under Review. This added no plays.
* **Calculator** accepted numeric keys and touch operators. Saved 5 + 3 = 8,
  changed the display to 9, turned on Show FPS (30), left without saving
  and stopped the process. The new session showed zero. Loading the slot
  recovered the calculation and its answer.
* **Flappy Bird** reached Game Over and A restarted flight. **LittleDues**
  displayed the pet's hearts and an empty Items view. No claim about
  long-term progress.
* **Crazy Cobra** had the filename stem in Review. Opening the EXN found
  the real title. Supplied the authorized local companion file, started
  level 001 and saved on exit. After a process stop the loaded snake was
  moving near the top. Down changed its direction. Exited without saving.
  The FPS overlay showed 8–9.
* With no Symbian phone configured, three opens including a cold start and
  D-pad/A reached the missing-phone screen and returned to the library.
  No guest operating system or Symbian game was run.
* AAudio logs recorded stream setup and release at 44.1 kHz for MRE and
  48 kHz for ExEn. The device was muted. Listening and physical controls
  remain untested.

## Private ARM64 development builds

Restored the original **Last Move** probe via Library transfer. After a
cold start it remained a favorite and showed `RESTORED X7` from RMS.
The single imported PilotRC13 touch profile was still the default.
Individual button positions remained in the editor. Folder installation
of two more entries left the count at three and added no history.
The empty Symbian setup returned to the shelf here too.

At `192ad9f2`, [assignment](../../screenshots/development/2027-01-01-library/assign.png)
used Last Move instead of the imported identifier. A opened the
[profile options](../../screenshots/development/2027-01-01-library/profiles.png)
with Global default and PilotRC13. The new EXN
[Review row](../../screenshots/development/2027-01-01-library/review.png)
showed Crazy Cobra before installation. The
[detail](../../screenshots/development/2027-01-01-library/detail.png)
retained the filename and system-file requirement. Four label and five
EXN title tests passed on the device. At `9b02de2c` the instrumented library
check again found the original title, inherited profile and saved geometry.

Local evidence is in `build/continue-0101/device/` under `public-*`,
`mre-*`, `exen-*`, `dev-*`, `dev2-*` and `dev4-started.log`. These
checks do not certify a signed upgrade or whole-game compatibility.
