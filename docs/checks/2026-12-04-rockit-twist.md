# LeapFrog RockIt Twist

## System software

The [preservation archive](https://archive.org/details/leapfrog-rockit-twist-apps) includes six US system updates. Each downloaded LFP matched the archive's SHA-1. Each package contains a PocketPlay manifest, a named binary, and the vendor's MD5 list. The [independent reset probe](../../engines/rockit/probe/README.md) verified all six packages.

| Binary | Version | Bytes |
| --- | --- | ---: |
| Boot | 1.0.48.0 | 30,000 |
| System | 1.0.50.0 | 766,808 |
| MfgTest | 1.0.48.0 | 538,928 |
| FileSys | 1.0.44.0 | 31,891,456 |
| Surgeon | 1.0.48.0 | 230,476 |
| NandUsbBin | 1.0.72.0 | 37,720 |

In the independent Linux probe, Boot, System, MfgTest and Surgeon each reached the same 32-bit write from PC 0x48 to 0xC00000C4, with value 0x2400. A changed payload failed checksum verification, and an unrelated device identifier failed manifest identification. The factory FAT image contains diagnostic screens, startup videos and factory audio. Its Applications directory contains only a placeholder.

## Reference boot on Linux

The unmodified Ribbit 1.10.1 headless test runner at revision `72f424ae20fcc373267b3616eb887856ce37829f` booted the original images in a separate desktop experiment. With an empty content directory the firmware displayed its own request to connect to LeapFrog Connect. A second cold boot with Switch Right, D-pad Right, Volume Up and Confirm held at reset opened the manufacturer's nine-item MFG Test menu. These captures establish that the firmware files suffice for factory diagnostics. The runner and firmware stay outside AbyssME. [Normal boot](../../screenshots/development/2026-12-04-rockit-twist/reference-normal-boot.png) · [Factory menu](../../screenshots/development/2026-12-04-rockit-twist/reference-factory.png)

## Game verification input

Supply one ZIP of the installed content from a configured RockIt Twist, preserving the following directories, manifests and resources. An outer PCKT directory is fine.

- `Applications/Bundle/` including `main.bin` and the installed game resources for the built-in Arcade station (Nom-Nom).
- `Music/Bundle/` and `Trailers/Bundle/` from the same installation; the original launcher checks both.
- If the backup uses separate installer package folders, preserve their original `meta.inf` files and full directory structure.

The downloadable US Included Games package is PCKT-0x00500001-000000. The preservation collection offers it as an encrypted LF3. The six verified firmware packages are already available for testing. [Console setup and installation](https://www.leapfrog.com/en-us/support/products/rockit_twist) · [Reference system and content layout](https://github.com/MotifMixes/ribbit/blob/72f424ae20fcc373267b3616eb887856ce37829f/docs/rockit-twist.md)

## Integration status

AbyssME has a host-side firmware diagnostic. Android gameplay, sound, the four-sided control layout, saves and the shared FPS overlay remain unverified. The reference emulator's author reserves all rights. Incorporating that implementation requires permission; an independent backend remains an option. [Issue #148](https://github.com/EriArk/JavaEmulator/issues/148) · [Upstream terms](https://github.com/MotifMixes/ribbit/blob/72f424ae20fcc373267b3616eb887856ce37829f/README.md)
