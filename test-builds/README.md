# Build archive

For normal installation, use [GitHub Releases](https://github.com/EriArk/JavaEmulator/releases),
not one of the old experimental APKs in this directory.

## Current published beta

[AbyssME 0.9.0 Beta 6](https://github.com/EriArk/JavaEmulator/releases/tag/v0.9.0-beta.6) ships two signed APKs for Android 10 and newer (build 339). ARM64 offers 59 platforms. The ARMv7 edition offers Java ME and Mophun. Install over the matching public Beta 5 to retain the library and saves. Beta 6 adds a signed update check under Archive → App updates.

[Release notes](../docs/releases/v0.9.0-beta.6.md) · [SHA-256 checksums](../docs/releases/v0.9.0-beta.6/SHA256SUMS)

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
