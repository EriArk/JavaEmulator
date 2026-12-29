"""Build the guest image and put its complete buildable sources beside it in the APK."""
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED
import argparse
import hashlib
import shutil
import subprocess

parser = argparse.ArgumentParser(description="Build both guest ROMs with Arm GNU Toolchain 15.3.Rel2 "
                                  "(GCC 15.3.1). See engines/boards/README.md for the offline build.")
parser.add_argument("bootrom", type=Path, help="pinned Raspberry Pi checkout with pico_sdk populated")
parser.add_argument("qfplib", type=Path, help="original extracted Qfplib-M0-full 20240105")
parser.add_argument("assets", type=Path)
args = parser.parse_args()
upstream = args.bootrom.resolve()
own = Path(__file__).resolve().parent
dest = args.assets / "rp2040"
dest.mkdir(parents=True, exist_ok=True)
for tree, revision in [(upstream, "ef22cd8ede5bc007f81d7f2416b48db90f313434"),
                       (upstream / "pico_sdk", "26653ea81e340cacee55025d110c3e014a252a87")]:
    if subprocess.check_output(["git", "-C", tree, "rev-parse", "HEAD"], text=True).strip() != revision:
        parser.error(f"Unexpected source revision in {tree}")
    subprocess.run(["git", "-C", tree, "diff", "--quiet", "HEAD", "--", "."], check=True)
math = args.qfplib / "qfplib-m0-full.s"
if hashlib.sha256(math.read_bytes()).hexdigest() != "4495dec08942c7f5ecc003f01f60b2321f019c4dc12112a06b1323862c3559f0":
    parser.error("Expected unmodified Qfplib-M0-full release 20240105")
with TemporaryDirectory() as tmp:
    src = Path(tmp) / "src"
    src.mkdir()
    # README.md is a member of the reviewed guest source ZIP. Keep builder
    # configuration in engines/boards/README.md so it cannot change this input.
    files = {name: own / name for name in ("build.sh", "guest.S", "math.S", "README.md")}
    files.update({"qfplib-m0-full.s": math, "COPYING": args.qfplib / "LICENCE",
                  "bootrom/LICENSE.TXT": upstream / "LICENSE.TXT",
                  "pico_sdk/LICENSE.TXT": upstream / "pico_sdk/LICENSE.TXT"})
    for name, path in files.items():
        if "/" not in name:
            shutil.copyfile(path, src / name)
    for tree in ("bootrom", "pico_sdk"):
        (src / tree).symlink_to(upstream / tree, target_is_directory=True)
    work = Path(tmp) / "build"
    subprocess.run(["bash", src / "build.sh", src, work], check=True)
    # Include original assembly, the linker script and every SDK header used by GCC.
    for path in ("bootrom/bootrom_rt0.S", "bootrom/bootrom.ld"):
        files[path] = upstream / path
    for depfile in work.glob("*.d"):
        for token in depfile.read_text().replace("\\\n", " ").split():
            path = Path(token)
            if path.is_relative_to(src):
                files[str(path.relative_to(src))] = path
    archive = Path(tmp) / "guest-source.zip"
    with ZipFile(archive, "w") as package:
        for name, path in sorted(files.items()):
            package.writestr(ZipInfo(name), path.read_bytes(), compress_type=ZIP_DEFLATED)
    shutil.copyfile(archive, dest / archive.name)
    shutil.copyfile(work / "rp2040.rom", dest / "guest.rom")
    subprocess.run(["bash", src / "build.sh", src, work, "thumby"], check=True)
    shutil.copyfile(work / "rp2040.rom", dest / "thumby.rom")
