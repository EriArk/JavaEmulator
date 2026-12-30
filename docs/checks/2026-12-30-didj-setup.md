# Didj system files at Play, 2026-12-30

Local Linux JVM check for [#148](https://github.com/EriArk/JavaEmulator/issues/148)
and [#185](https://github.com/EriArk/JavaEmulator/issues/185), shelf 79 on
`main`. Both Didj debug selections use this host. No change to the build
selection, game activity, shared setup or release status.

## What Play checks

[DidjLibrary](../../engines/didj/host/io/github/eriark/abyssme/didj/DidjLibrary.java)
resolves the current library's `didj/system` references again for every check.
The prepared ZIP (`firmware.ref`) supplies all three paths. The FAT partition
(`os.ref`) takes precedence for Brio and Base_lib. Each individual LFP takes
precedence for its own path, even when that reference is broken. Play lists
only the LFPs still needed. Runtime links the same selected directories into
its temporary cache. Fonts and avatars remain game-specific.

| Player input | Individual reference | Required under `components/<digest>/firmware/` |
| --- | --- | --- |
| LF1000 LFP containing `erootfs.jffs2` | `rootfs.ref` | Nonempty regular `rootfs/lib/libc.so.0` |
| Brio LFP | `base-Brio.ref` | Nonempty regular `os/Base/Brio/lib/libDisplayMPI.so` |
| Base_lib LFP | `base-lib.ref` | Nonempty regular `.so` or versioned `.so.*` file among the first 256 entries of `os/Base/lib` |

The check reads at most five references of 64 lowercase hex characters
with optional LF or CRLF. It rejects host symlinks on the checked paths.
The JFFS2 reader stores guest link text in regular files. No unpacking,
hashing, recursive scan or cache creation occurs in the Play check.

[DidjFiles](../../engines/didj/host/io/github/eriark/abyssme/didj/DidjFiles.java)
checks ZIP payload CRCs on extraction. Setup validates the staged component
before changing its reference. For a repeated digest the worker compares
the staged files with the installed copy. A match leaves the directory in
place. Repair swaps out a damaged copy and restores it if publishing the
reference fails. Other digests and per-card `userdata` stay separate.

## Reproduce

From the checkout root on the maintainer Linux host with OpenJDK 17.0.21.1
and the local shared CPU wrapper, run

```bash
d=build/continuation-1229; source "$d/environment"; "$d/job" python3 -B tools/didj-probe/check.py
```

The wrapper uses nice 18 and `cpu.lock`, starts below 68 °C and pauses at
77 °C. Each JVM uses one processor and a 160 MiB heap limit. The compiler
targets Java 11. The [fixture generator](../../tools/didj-probe/check.py)
creates all inputs in a temporary ignored build directory, including an
ELF magic prefix, small JFFS2 nodes, nine sectors with FAT16 and VFAT fields,
system LFPs and prepared ZIPs. No downloaded files or player material.

## Shared resource audit

The [route table](../../tools/resource-audit/routes.tsv) now records
shared setup on both Didj selections. All 11 audit tests passed. The
follow-up inventory included 126 routes and 220 evidence files, fingerprint
`e9def6f2d050b562c678a0b7025d2fa0aa17c6e82993974ccfc0cf3f264913d7`.
See `build/continuation-1229/logs/audit-didj` and
`build/continuation-1229/didj-paths.json`.

## Result

The final run exited with code 0. All **32 blocked selections** returned
the same missing components to Play and runtime and prevented trial launch.
All **16 ready selections** cleared the hint and resolved the expected
file contents in the runtime directory. These counts include repeated
checks after repair and changes of reference. The three input routes were
individual LFPs, the root LFP with an OS partition, and a prepared ZIP,
including mixed overrides. The setup worker finished one successful import
before the probe removed `rootfs.ref` and dispatched the pending UI callbacks.
The resume check prevented launch and left the play count unchanged.

The [probe](../../tools/didj-probe/DidjSetupProbe.java) runs the production
registry, managed card, importers, [SetupDialog](../../app/src/main/java/ru/playsoftware/j2meloader/applist/SetupDialog.java)
queue, resume check and runtime directory assembly. Android, the picker,
storage selection, fragment callbacks, activity launch and build flags use
test doubles. The checks cover partial installs, accurate remaining hints,
blocked trial launches, settings access, play history, automatic resume,
removal before resume, a library switch and card reimport. They also cover
missing, malformed, oversized, misdirected and linked references, empty
payloads, CRC errors, same-digest repair, rollback, alternate versions,
optional content and preservation of a generated save.

## Limits

This is structural detection. Nonempty incorrect bytes can pass Play.
Only reimport compares extracted bytes. The check does not follow guest
links, verify every library or scan for links outside the checked paths.
A filesystem directory occupying a reference path blocks publication.
The probe checks rollback for this case. Power loss and concurrent external
storage changes during a swap were not simulated. No real firmware, game,
native execution, Android build, rendered UI, hardware, backup, FPS or
release verification. The [December 4 device record](2026-12-04-didj.md)
predates this work.
