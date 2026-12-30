#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check the iPhone core link recipe on a small offline Linux Rust library."""
import json
import os
from pathlib import Path
import subprocess
import tempfile

FRONTEND = Path(__file__).resolve().parents[1]
TARGET = "aarch64-linux-android"
WRAPPER = "touchHLE_openal_soft_wrapper"


def main():
    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp).resolve()
        tools = root / "bin"
        tools.mkdir()
        # Capture the unmodified shell command. Never invoke an Android compiler.
        cargo = tools / "cargo"
        cargo.write_text("#!/usr/bin/env python3\n"
                         "import json, sys\n"
                         "with open('argv.json', 'x') as out: json.dump(sys.argv[1:], out)\n")
        cargo.chmod(0o700)
        env = {k: os.environ[k] for k in ("PATH", "LD_LIBRARY_PATH") if k in os.environ}
        env.update(HOME=str(root), CARGO_HOME=str(root / "cargo-home"),
                   CARGO_NET_OFFLINE="true", CARGO_BUILD_JOBS="1",
                   RUSTFLAGS="-Clinker-features=-lld -Ccodegen-units=1")
        subprocess.run(["sh", FRONTEND / "build-core.sh"], check=True, cwd=root,
                       env=dict(env, ANDROID_NDK_HOME=str(root / "unused-ndk"),
                                PATH=str(tools) + os.pathsep + env["PATH"]))
        args = json.loads((root / "argv.json").read_text())
        if (args[args.index("--target") + 1] != TARGET or
                args[args.index("--features") + 1] != WRAPPER + "/static" or
                not set(("--locked", "--release", "--lib", "--no-default-features")) <= set(args)):
            raise ValueError("Unexpected touchHLE Android build options")
        version = subprocess.check_output(["rustc", "-vV"], env=env, text=True)
        host = next(line.split()[1] for line in version.splitlines() if line.startswith("host:"))
        if "-linux-" not in host:
            raise ValueError("Use a Linux host with readelf")
        # Only the target changes. Exercise both crate types and the feature selector.
        args[args.index("--target") + 1] = host
        (root / "Cargo.toml").write_text(
            '[package]\nname="link_probe"\nversion="0.1.0"\nedition="2021"\n'
            '[lib]\ncrate-type=["cdylib","rlib"]\npath="lib.rs"\n'
            '[features]\ndefault=["bundled"]\nbundled=[]\n'
            '[dependencies]\n' + WRAPPER + '={path="audio"}\n')
        (root / "lib.rs").write_text(
            '#[cfg(feature="bundled")] compile_error!("Unexpected SDL bundling");\n'
            '#[no_mangle] pub extern "C" fn sample() -> u32 { ' + WRAPPER + '::LEVEL }\n')
        audio = root / "audio"
        audio.mkdir()
        (audio / "Cargo.toml").write_text(
            '[package]\nname="' + WRAPPER + '"\nversion="0.1.0"\nedition="2021"\n'
            '[lib]\npath="lib.rs"\n[features]\nstatic=[]\n')
        (audio / "lib.rs").write_text('#[cfg(feature="static")] pub const LEVEL: u32 = 1;\n')
        subprocess.run(["cargo", "generate-lockfile", "--offline"], env=env, cwd=root, check=True)
        subprocess.run(["cargo", *args], env=env, cwd=root, check=True)
        library = root / "target" / host / "release" / "liblink_probe.so"
        table = subprocess.check_output(["readelf", "-lW", library], env=dict(env, LC_ALL="C"), text=True)
        loads = [line.split() for line in table.splitlines() if line.strip().startswith("LOAD ")]
        alignments = [int(row[-1], 0) for row in loads]
        print(host, "host-only LOAD alignment", alignments)
        if not loads or any(align < 16384 or align & (align - 1) or
                            (int(row[1], 0) - int(row[2], 0)) % align
                            for row, align in zip(loads, alignments)):
            raise ValueError("Link recipe did not request 16 KiB compatible segments")


if __name__ == "__main__":
    main()
