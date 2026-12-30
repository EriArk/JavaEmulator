# Joint ARM64 debug Java API check, 30 December 2026

For #161, I found no confirmed API 29 incompatibility in the launch, profile
and file operations checked below. I compiled two files on Linux. The wider
source review was a search for specific calls and overloads. The joint app
has not been compiled or run by this check.

## Source selection

The selected files matched `07ad5937294a` on `main`. The [root settings](../../build.gradle)
give API 34 for compilation and API 29 as the minimum. I followed
[settings.gradle](../../settings.gradle), [the public host selection](../../app/build.gradle)
and [the debug overlay](../../engines/handheld/preview.gradle) for `fdroidDebug`.

* 106 Java files came from the `host` directories for gp32, gameking, mre,
  gizmondo, zodiac, gp2x, nokiageos, bada, picosystem, exen, zaurus, didj,
  gamebuinometa, tinyarcade and pocketpc, plus `gp2x/mobile/java` and
  `gp2x/motorola-portable/java` under `engines`. This includes the shared
  public GP2X and ExEn hosts. GameKing's `Ball*.java` was excluded.
* 57 files under `app/src/main/java/ru/playsoftware/j2meloader` covered
  handheld launch and storage, input, profiles, format detection and import,
  file utilities and the library. The local file list is `scope.sha256`.
  Its SHA-256 is `c626ea950afcd427cbe294329c267724df73fb12cc6f66a0efcf5c19e08a31b1`.

<details>
<summary>Shared Java files by package, without the .java suffix</summary>

| Package | Files |
| --- | --- |
| handheld | HandheldActivity, ManagedGameLibrary, CartridgeLibrary, NativeHandheldProcess, NativeGameArchive, SamdLibrary, GuestTouchEvents, HandheldScreen |
| input | PlatformControls, ControllerInput, ControllerMotion, RightStickAxes, NativeTouchControls, TouchDeck, TouchPlacement, TouchMappings, GameMenuDialog, GameMenuPages |
| config | SharedProfiles, SharedProfileDialog, ProfileModel, ProfilesManager, GameSettingsPages, GameSettingsActivity, GameRestartActivity |
| catalog | HandheldFormat, HandheldOpenDialog, LibraryImporter, LauncherLink, SourceIdentity, SourceHints, BadaPackage, BrickSet, DidjFat, DidjPackage, ExenPackage, GameComMedia, GeosPackage, LcdMachineSet, LeapsterMedia, LinuxPhoneDeb, MicrovisionCatalog, MotoEzxPackage, MotoMagxPackage, PicoSystemUf2, PocketPcFormat, RZoneCartridge, VSmileMedia, ZaurusDiskBackup, ZaurusMedia, ZodiacMedia |
| util | AppUtils, FileUtils, IOUtils |
| applist | AppListModel, AppsListFragment, LibraryQuery |

</details>

## Results

I compared source names and candidate API 34 overloads with the
[AOSP API 29 public signatures](https://android.googlesource.com/platform/prebuilts/sdk/+/refs/heads/main/29/public/api/android.txt).
I checked receiver types and arguments at the relevant call sites. Line
numbers in the final column refer to the decoded AOSP file.

| Code reviewed | API 29 result | Signature lines |
| --- | --- | --- |
| [SharedProfiles](../../app/src/main/java/ru/playsoftware/j2meloader/config/SharedProfiles.java#L455) and import and launch code | All 13 `readAllBytes` calls use [Files.readAllBytes(Path)](https://developer.android.com/reference/java/nio/file/Files#readAllBytes(java.nio.file.Path)) from API 26. No use of [InputStream.readAllBytes()](https://developer.android.com/reference/java/io/InputStream#readAllBytes()) from API 33 was found. | 63631, 58530–58541 |
| [Didj paths](../../engines/didj/host/io/github/eriark/abyssme/didj/DidjFiles.java#L59) and [touch mappings](../../app/src/main/java/ru/playsoftware/j2meloader/input/TouchDeck.java#L323) | `Paths.get(String, String...)` and `Map.computeIfAbsent` are present. | 63720, 70113 |
| [Pocket PC program picker](../../engines/pocketpc/host/io/github/eriark/abyssme/pocketpc/PocketPcActivity.java#L60) | The receiver of `toArray(String[]::new)` is a stream. API 29 has `Stream.toArray(IntFunction)`. The corresponding collection overload is absent. | 73652, 69456–69476 |
| [bada input queue](../../engines/bada/host/OspPlayer.java#L31) | `ArrayDeque.getLast`, `removeFirst` and the inherited `Collection.removeIf` are available. | 69072, 69086, 69469 |
| [Profile rotation](../../app/src/main/java/ru/playsoftware/j2meloader/config/SharedProfileDialog.java#L658) and [launcher links](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/LauncherLink.java#L47) | Rotation uses `Math.floorMod(int, int)`. The link reader passes the charset name to `ByteArrayOutputStream.toString(String)`. Both signatures are present. | 60199, 58222 |

I compiled [MotoProgram](../../engines/gp2x/motorola-portable/java/MotoProgram.java)
and [NativeHandheldProcess](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/NativeHandheldProcess.java)
against the API 34 stubs. Six class files contained **146 distinct Java
and Android member references**. All 113 Java method references, 31 Android
method references and two Java fields matched API 29 declarations by owner
or ancestor, name and erased descriptor. Examples include `InputStream.read(byte[], int, int)`,
`Files.copy(InputStream, Path, CopyOption...)`, `Files.createTempDirectory`,
`AtomicFile.startWrite` and `AudioTrack.write(byte[], int, int, int)`.
I excluded one compiler bootstrap reference to `LambdaMetafactory.metafactory`.
The signature checks distinguished 11 present and eight absent overloads or
methods, including the stream and collection cases above.

## Reproduction and limits

The API 29 text above is the Base64-decoded `?format=TEXT` response,
5,002,845 bytes with SHA-256
`2f889e659ac96e2a37de01ae8dd497995a8a599510993449bd0d5e2447534b63`.
The existing `build/retroid-check/tools/android.jar` from platform 34
has SHA-256 `6cea1df3efb77103ac3e2beb9bf4718964b0e0869ab16d39d29d5cbae1c147ad`.
Only public API metadata was fetched. No game or system image was used.

On the audit workstation, run these from the checkout with the ignored
scratch files in place. The helper scripts and outputs are local only.

```bash
d=build/continuation-1229
source "$d/environment"
s=build/continuation-android-platform
python3 -B "$d/gentle.py" python3 -B "$s/scope.py"
python3 -B "$d/gentle.py" python3 -B "$s/members.py"
python3 -B "$d/gentle.py" python3 -B "$s/gaps.py"
bash "$s/compile.sh"
python3 -B "$d/gentle.py" python3 -B "$s/compiled.py"
python3 -B "$d/gentle.py" python3 -B "$s/finalcheck.py"
```

The compile helper used JDK 17 with one CPU, a 160 MiB heap, Serial GC,
`-proc:none -source 8 -target 8`, empty source and class paths and a boot
path containing only the JDK's `java/lang/invoke/LambdaMetafactory.class`
for javac and the Android jar. To inspect the result independently, read
the `Methodref`, `InterfaceMethodref` and `Fieldref` entries in the six class
files, restrict owners to `java/` and `android/`, exclude the bootstrap above
and compare the distinct entries with the pinned signatures including
superclasses and interfaces.

This was a targeted preflight. It does not establish full source or
dependency resolution, desugaring, runtime behavior, or Android 10 device
compatibility. WP7, duplicate classes, unrelated public engines, Gradle,
D8, native builds, APK packaging, Retroid and release state were outside
this check.

## Follow-up through `0d040d4647cb`

The changed-source check used the same locally verified API 29 and API 34
references. From the 163 earlier paths, 14 changed. The review added 37
modified files previously outside the list and 15 new files. Only the 66
changed files (49 app, 17 engines) required a new evaluation. These include
the new GP32 lock and save setup, profiles, folder management, the Room
model and the installer under `ru/woesss`. The separate PMB887x host
is outside this combined selection.

The name and arity scan raised 83 candidates across 25 files. Source review
found no confirmed link to an unavailable API at those sites. For example,
the image decoder takes a wrapped byte buffer, and the installer calls
project factories named `of`. The 13 changed `readAllBytes` sites are
`Files.readAllBytes(Path)` as provided by API 29. Counting the eight
unchanged sites once gives 21 across the expanded 215 paths. The 90
reference checks covered 75 signatures present in both, 14 in API 34
alone and one negative control in both. The API check for
`Files.getAttribute` does not establish filesystem support for
`unix:nlink`. See the [separate GP32 exercise](2026-12-30-gp32-setup.md)
for the specific Android 13 path that did run.

The local evidence directory under `build/continuation-1229/api-delta`
contains `2026-12-30-api-delta.md`, reference locators, script checksums and
`runs/0d040d4647cb-f1ca117fcc29ba49`. Both sides of this final paired
snapshot reused matching content hashes. Its checked `results.sha256` has
SHA-256 `f1ca117fcc29ba49c0f3f795a229c37d4e3dc92bc9845260eb6c69376c368c6e`.
The expanded scope SHA-256 is
`b5c7b659daeac0b087a6be36058c895a985f6de9dd900e0ec898c8df11b84b3b`.
This is a local source screen. It can miss inferred, generated or
reflective references. Compilation, runtime on API 29, ARM64 packaging
and approval for distribution remain separate checks.
