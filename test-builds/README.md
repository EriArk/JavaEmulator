# Build archive

For normal installation, use [GitHub Releases](https://github.com/EriArk/JavaEmulator/releases),
not one of the old experimental APKs in this directory.

## Current release candidate

[AbyssME 1.0.0 RC 17](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.17) ships an ARM64 APK for Android 10 and newer (build 360, 89 platforms). On public RC 13 through RC 16 use **Archive → ⋮ → App updates**. On public RC 12 install the downloaded APK over your existing app. Keep RC 11 installed if migrating from the old signing identity. [Transfer your library](../docs/LIBRARY_TRANSFER.md#moving-from-rc-11-to-rc-12) before removing anything. For ARMv7, use [RC 11](https://github.com/EriArk/JavaEmulator/releases/tag/v1.0.0-rc.11) for Java ME and Mophun.

[Release notes](../docs/releases/v1.0.0-rc.17.md) · [SHA-256 checksums](../docs/releases/v1.0.0-rc.17/SHA256SUMS)

## Historical files

The 0.1.0 betas and `J2ME_Loader-*-debug.apk` files are historical snapshots, not the
recommended current downloads. Their names reflect earlier development stages;
they may use different package IDs or signing keys. Do not assume they can
update a current installation or preserve its data.

Reports and screenshots describe the particular build and test environment
named in each report; they do not certify later releases. Existing APKs remain
as an archive; they are not removed or rewritten. Git history is preserved.

## Publication policy

As approved in [#6](https://github.com/EriArk/JavaEmulator/issues/6), new APKs
are published only as manually uploaded GitHub Release assets. Do not add new
APKs to Git or replace an archived APK in this directory. The `.gitignore`
rule excludes new APKs, while previously tracked files remain tracked.

Text release notes, checksums and test reports may still be committed. Keep
new release documentation under `docs/releases`, with download links pointing
to Releases. Follow the [manual release checklist](../docs/RELEASING.md).
No APKs are built or published automatically by GitHub Actions.
