#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Generated Qtopia IPK -> shared Play setup -> real sparse disk -> cold open and recovery."""
from hashlib import sha256
import os
from pathlib import Path
import shlex
import subprocess
import sys
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
sys.path[:0] = [str(HERE.parent / "resource-probe"), str(HERE.parent / "linux-guest-probe")]
from check import sources
from disk import archive

JARS = {
    'commons-codec-1.17.0.jar': 'f700de80ac270d0344fdea7468201d8b9c805e5c648331c3619f2ee067ccfc59',
    'commons-compress-1.26.2.jar': '9168a03141d8fc7eda21a2360d83cc0412bcbb1d6204d992bd48c2573cb3c6b8',
    'commons-io-2.16.1.jar': 'f41f7baacd716896447ace9758621f62c1c6b0a91d89acee488da26fc477c84f',
    'commons-lang3-3.14.0.jar': '7b96bf3ee68949abb5bc465559ac270e0551596fa34523fddf890ec418dde13c',
    'xz-1.9.jar': '211b306cfc44f8f96df3a0a3ddaf75ba8c5289eed77d60d72f889bb855f535e5',
}


def verify(jar, expected):
    if sha256(jar.read_bytes()).hexdigest() != expected:
        raise ValueError(f"Unexpected jar: {jar}")
    return str(jar)


def exercise(work, disk):
    jars = ROOT / 'build/continuation-moto/jars'
    cp = [verify(jars / name, pin) for name, pin in JARS.items()]
    cp.append(verify(ROOT / 'build/retroid-check/tools/android.jar',
                     '6cea1df3efb77103ac3e2beb9bf4718964b0e0869ab16d39d29d5cbae1c147ad'))
    classes = work / "classes"
    classes.mkdir()
    cp = os.pathsep.join([str(classes)] + cp)
    jdk = Path(os.environ["JAVA_HOME"]) / "bin" if os.getenv("JAVA_HOME") else Path()
    files = sources(work, zaurus=True)
    subprocess.run([jdk / "javac", "--release", "11", "-proc:none", "-encoding", "UTF-8",
                    "-cp", cp, "-d", classes, *files, HERE / "DiskProbe.java"], check=True)
    name = "opt/QtPalmtop/"
    game = archive({name + "apps/Games/Probe.desktop": b"[Desktop Entry]\nName=Card probe\nExec=abyss-probe\n",
                    name + "bin/abyss-probe": b"generated marker, not an executable"})
    (work / 'probe.ipk').write_bytes(archive({"data.tar.gz": game}))
    seed = archive({"hdd2/QtPalmtop/qpe.sh": b"nice survive -l 6 runqpe $QPEUSER $QPEGROUP >/dev/null 2>&1\n",
                    "hdd3/marker": b"generated"})
    (work / "hdd1.tgz").write_bytes(archive({"hdd1/.sys/hdlist1.dat": b"generated", "hdd1/.sys/hdimage2.tgz": seed}))
    # Adapt the two-argument test builder to the native runner's --prepare CLI.
    runner = work / "runner"
    runner.write_text('#!/bin/sh\nset -eu\ntest "$1" = --prepare\necho prepared >> ' +
                      shlex.quote(str(work / "builds")) + '\nexec ' + shlex.quote(str(disk)) + ' "$2" "$3"\n')
    runner.chmod(0o700)
    for stage in ("import", "cold", "recovery"):
        subprocess.run([jdk / "java", "-ea", "-cp", cp, "io.github.eriark.abyssme.zaurus.DiskProbe",
                        work, stage], check=True)
        assert (work / "builds").read_text() == "prepared\n"
        if stage == "import":
            drive, = work.glob("lib/zaurus/packages/*/machine/microdrive.img")
            assert drive.stat().st_blocks * 512 < 64 << 20


if __name__ == "__main__":
    disk = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else ROOT / 'build/continuation-linux/host-zaurus/disk-test'
    if not disk.is_file():
        sys.exit("Pass the disk-test executable built by tools/linux-guest-probe/host.sh")
    with tempfile.TemporaryDirectory(dir=ROOT / 'build', prefix="zaurus-probe-") as temp:
        exercise(Path(temp), disk)
