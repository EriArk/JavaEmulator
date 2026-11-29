"""Build the blank FreeDOS boot disk. No Nokia or game files are inputs."""
import argparse
import gzip
from pathlib import Path
import shutil
import struct
import subprocess
import tempfile
import zipfile

def build(source, mbr, output):
    with tempfile.TemporaryDirectory() as tmp, zipfile.ZipFile(source) as archive:
        root = Path(tmp)
        source_image = root / "original.img"
        source_image.write_bytes(archive.read("FD13LITE.img"))
        original = source_image.read_bytes()
        start = struct.unpack_from("<I", original, 454)[0] * 512
        if len(original) != 32 << 20 or start != 63 * 512:
            raise ValueError("Expected the FreeDOS 1.3 LiteUSB disk")
        image = bytearray(len(original))
        boot_code = mbr.read_bytes()
        if len(boot_code) != 440:
            raise ValueError("Expected Syslinux mbr_f.bin")
        image[:440] = boot_code
        image[446:512] = original[446:512]
        image[start:start+512] = original[start:start+512]
        reserved = struct.unpack_from("<H", image, start+14)[0]
        fat_size = struct.unpack_from("<H", image, start+22)[0] * 512
        for index in range(image[start+16]):
            pos = start + 512*reserved + index*fat_size
            image[pos:pos+4] = original[pos:pos+4]
        blank = root / "boot.img"
        blank.write_bytes(image)
        def mcopy(disk, src, dest):
            subprocess.run(["mcopy", "-i", f"{disk}@@{start}", src, dest], check=True)
        for src in ("KERNEL.SYS","COMMAND.COM","FREEDOS/BIN/HIMEMX.EXE"):
            name = src.split("/")[-1]
            mcopy(source_image,"::"+src,str(root/name))
            mcopy(blank,str(root/name),"::"+name)
        for name, lines in {
            "FDCONFIG.SYS": ["FILES=80","BUFFERS=20","DEVICE=HIMEMX.EXE","DOS=HIGH","SHELL=COMMAND.COM /P=FDAUTO.BAT"],
            "FDAUTO.BAT": ["@echo off","cd \\PHONE","LOADER.EXE"]}.items():
            (root/name).write_bytes(("\r\n".join(lines)+"\r\n").encode("ascii"))
            mcopy(blank,str(root/name),"::"+name)
        with blank.open("rb") as f, gzip.GzipFile(filename=str(output),mode="wb",mtime=0) as out:
            shutil.copyfileobj(f,out)
if __name__ == "__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    for arg in ("liteusb_zip","mbr_f_bin","output"):
        parser.add_argument(arg,type=Path)
    a=parser.parse_args()
    build(a.liteusb_zip,a.mbr_f_bin,a.output)
