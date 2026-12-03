# Symbian guest screen drivers

The two DLLs in `patch/` are the EKA2L1 general and v8.1a SCDV guest drivers from commit `d66227df7e0d0b41e53b61a9b50101ecb2e64254` (GPL-3.0-or-later). Their scanline readers copy the requested number of pixels. The export map is identical to the one in the locked engine source. [Upstream fix and binaries](https://github.com/EKA2L1/EKA2L1/commit/d66227df7e0d0b41e53b61a9b50101ecb2e64254)

| File | SHA-256 |
| --- | --- |
| scdv_general.dll | `9679ad617ce800aacea945ef685aafd3a500e79425da0cc8689cb84b050312e8` |
| scdv_v81a.dll | `0ff54248adfe6f08b6b56735ddded0387b3f5a984fc47a9508a5994fa0074276` |

To obtain the matching driver source, apply `source.patch` from the root of a clean copy of the [locked Symbian sources](../DISTRIBUTION.md#building-the-published-source) with `git apply /path/to/source.patch`. The original SDK project files and dependencies are in `src/patch/scdv` and `src/patch/priv`. Upstream built the general driver with Belle GCCE 4.4.1 UREL and the v8.1a driver with S60 2nd FP3 ARMI UREL. Android builds package the pinned binaries directly.
