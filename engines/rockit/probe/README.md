# RockIt Twist firmware probe

Use Python 3 and Unicorn 2.1.4 on a development machine. Pass the original RockIt Twist system update ZIPs (LeapFrog uses the LFP extension).

```sh
python3 engines/rockit/probe/firmware.py /path/to/rockit/*.lfp
```

The probe checks the PocketPlay manifest and the vendor's bundled MD5 values for the manifest and its named binary. For Boot, System, MfgTest and Surgeon it executes the ARM reset vector and reports the first access outside the loaded image. This identifies the first hardware register needed for independent emulation. FileSys and NandUsbBin receive package integrity checks only.

[Observed firmware versions, reference boot and required game files](../../../docs/checks/2026-12-04-rockit-twist.md)
