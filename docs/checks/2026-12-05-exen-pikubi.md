# Pikubi 2 Rainbow Attack on ExEn

The Beta 5 ARM64 refresh for [#165](https://github.com/EriArk/JavaEmulator/issues/165) restores the game's Play menu and first level. Both the signed public build on the Android 11 phone emulator and the combined tester on the Android 14 Retroid Pocket Classic ran the level. The Retroid also resumed a saved level after terminating and restarting AbyssME.

| Retroid before | After selecting Play | Action after cold restore |
| --- | --- | --- |
| ![Empty stage and premature Great message](../../screenshots/checks/exen-pikubi2/before.png) | ![Platforms and the movement tutorial](../../screenshots/checks/exen-pikubi2/tutorial.png) | ![Uppercut animation in the restored level](../../screenshots/checks/exen-pikubi2/restored.png) |

## Reproduction

The two locally held packages labelled Pikubi 2 in the SDK collection and EXENME 1.3.0 were byte-identical. The NEXE title is `Pikubi2`, gamelet ID 128, with 167 directory entries. The file is 118,908 bytes, SHA-256 `ab52e56272e1907bcb49cbf9ba2a0ff4b39076dfe7f80853128afb67d07827f6`. The handset used by the original reporter is unknown. We used a 132 × 176 color LCD in AbyssME and the original Win32 simulator. A separate ExEn Reloaded evaluation ran the same input at 132 × 176 and at its database estimate of 101 × 80. The reference requested a 125 ms timer and played no melodies during the sampled level sequence.

Before this change the title and menu opened. Menu labels were nearly black. Choosing Play selected the wrong scene, drew a mostly black field and prematurely displayed “Great!”. The original simulator showed the platform tiles and the “4/6: Move” tutorial.

## What changed

* The guest stores a menu destination in the upper byte of a short-array element. The bytecode sequence `saload; bipush 8; ishr` should yield 11. The old VM discarded the upper byte and yielded 0. Short-only arrays now preserve both bytes and sign-extend their elements on load.
* The resource API now unpacks type `0x81` byte arrays before returning them, honors the requested read length, and sign-extends scalar byte reads. The monochrome importer reads the resulting bitmap one byte-aligned row at a time.
* Indexed images preserve palette entries and source indices. Drawing responds to changes made to the guest's attached palette. This restores menu lettering and lets the tutorial draw its colored text. The checkpoint serialization already stores the backing arrays.

The generic fixtures exercise short values above index 63, signed loads, neighboring elements, padded bitmap rows, both directions of palette synchronization, signed resource bytes, short reads and a packed literal block. The test data is generated. The public APK contains the existing patched Handyplay backend.

## Scope and artifacts

The additional local game inputs were Pikubi (`883a11fc983cb99677bd1201591094af4a4bd93effe0967e4ba2566ed21b58c6`), Crazy Cobra (`1b99017473850da0c36a1b6fa07ec0974d6f6b57932f3d272273cfbbe6e495bb`) and Nightmare Buster / Flynn (`e1656e04a8b75811248f9ec9a7917c3829811aa70cba9218765fd732350c6428`). The in-place Retroid install preserved the pre-update library card list and the checked save hashes. Device inputs were sent through Android; coverage stops at the sampled scenes.

A Crazy Cobra checkpoint from the earlier Beta 5 loaded on Retroid and the game accepted another direction. The signed phone build produced nonzero PCM for Crazy Cobra during input (absolute 16-bit peak 309), Nightmare Buster (313) and the first Pikubi (312). The main Pikubi 2 check was silent on the sampled tutorial, consistent with the reference trace. All three generic VM fixtures passed on the uninstrumented patched core.

The GitHub and Nextcloud downloads were fetched after replacement and matched the hashes below. The website’s unified download still redirects to the same GitHub ARM64 asset.

| Beta 5 artifact | SHA-256 before | SHA-256 after |
| --- | --- | --- |
| Signed public ARM64 | `2e4cb427519b797b4071683fda287f31d9ddece9590a9df2c1cdf8a367240f33` | `b1d471b487152dd74b39e9dd1cee572bc34609bd84dc7fc8d03cdb5a10ea7d40` |
| Combined ARM64 tester | `57924da7f84f3b6ff16d4d25b73acb7d715f69011511b09c3391e4f6db5df8f1` | `ba7706baa4e1e2a157f90f34790214aeacd81d2d27a71740e9de6a7743200311` |
