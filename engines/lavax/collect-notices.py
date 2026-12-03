"""Collect license files for the locked Android core dependency tree."""
import os
import re
import subprocess
import sys
from pathlib import Path

package = sys.argv[3] if len(sys.argv) > 3 else "lavaxemu-libretro"
tree = subprocess.check_output([
    "cargo", "tree", "--locked", "--manifest-path", sys.argv[1], "--target", "aarch64-linux-android",
    "-p", package, "-e", "normal", "--prefix", "none", "--format", "{p}|{l}",
], text=True)
registry = Path(os.environ.get("CARGO_HOME", Path.home() / ".cargo")) / "registry/src"
seen = set()
with Path(sys.argv[2]).open("w") as out:
    for line in sorted(tree.splitlines()):
        name, version = re.match(r"(\S+) v([^ |]+)", line).groups()
        if name.startswith(package.removesuffix("libretro")) or (name, version) in seen:
            continue
        seen.add((name, version))
        directory = next(registry.glob(f"*/{name}-{version}"))
        files = [p for p in directory.iterdir() if p.is_file()
                 and p.name.upper().startswith(("LICENSE", "LICENCE", "COPYRIGHT", "COPYING", "NOTICE"))]
        if not files:
            raise RuntimeError(f"No license files found for {name} {version}")
        for path in sorted(files):
            out.write(f"\n{name} {version} — {path.name}\n\n")
            out.write(path.read_text())
