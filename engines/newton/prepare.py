"""Stage the pinned Einstein Android core for the private Newton feature."""
from pathlib import Path
import argparse
import hashlib
import shutil
import subprocess
import zipfile

root = Path(__file__).resolve().parents[2]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("apk", type=Path)
parser.add_argument("einstein", type=Path)
parser.add_argument("cdcl", type=Path)
args = parser.parse_args()
digest = hashlib.sha256(args.apk.read_bytes()).hexdigest()
if digest != "8ad1a2f30bcae71af2d809e3e117695145d7dcc9571723b2fb5b37f12c69c155":
    parser.error("Expected the Einstein 2026.11.29 Android ARM64 preview APK")
for repo, rev in [(args.einstein, "ad5f2ff40b6ce4e3a7d631789a61bae3c8016d18"),
                  (args.cdcl, "6fe3f238fb67c316a37d666ff9c8eafb188e181e")]:
    actual = subprocess.check_output(["git", "-C", str(repo), "rev-parse", "HEAD"], text=True).strip()
    if actual != rev:
        parser.error(f"Expected revision {rev} in {repo}")
base = root / "build/newton"
libs = base / "jni/arm64-v8a"
libs.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(args.apk) as apk:
    for name in ("libeinstein.so", "libSDL3.so"):
        with apk.open("lib/arm64-v8a/" + name) as src, (libs / name).open("wb") as dst:
            shutil.copyfileobj(src, dst)
subprocess.run(["sh", str(root / "engines/newton/native/build.sh"), str(args.einstein.resolve()),
                str(args.cdcl.resolve()), str(libs), str(base / "adapter")], check=True)
shutil.copy2(base / "adapter/libabyssnewton.so", libs)
res = base / "res/drawable-nodpi"
res.mkdir(parents=True, exist_ok=True)
shutil.copy2(root / "design-concepts/platform-stickers/newton.webp", res / "sticker_newton.webp")
