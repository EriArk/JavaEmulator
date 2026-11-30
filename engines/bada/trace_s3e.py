#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Trace a bada Marmalade game with the external VectorVita research host."""
import argparse
import importlib.util
from pathlib import Path, PurePosixPath
from shutil import copyfileobj
from tempfile import TemporaryDirectory
from zipfile import ZipFile
import xml.etree.ElementTree as ET


def stage_data(archive, directory):
    payloads = []
    for member in archive.infolist():
        path = PurePosixPath(member.filename)
        if path.parts[:1] != ("Data",) or member.is_dir():
            continue
        if ".." in path.parts:
            raise ValueError("Invalid Data member path")
        target = directory.joinpath(*path.parts[1:])
        target.parent.mkdir(parents=True, exist_ok=True)
        with archive.open(member) as source, target.open("xb") as output:
            copyfileobj(source, output)
        if target.suffix.lower() == ".s3e":
            payloads.append(target)
    if len(payloads) != 1:
        raise ValueError(f"Expected one S3E payload, found {len(payloads)}")
    return payloads[0]


def asset_lookup(directory):
    paths = {}
    for path in directory.rglob("*"):
        key = path.relative_to(directory).as_posix().casefold()
        paths[key] = None if key in paths else path

    def lookup(name):
        exact = directory / name
        if exact.exists():
            return exact
        return paths.get(name.as_posix().casefold())

    return lookup


def bada_config(host, data, api, pixels):
    # Let the upstream ICF parser handle groups, comments and non-OS predicates.
    # Its built-in OS selector is fixed to Android. Select bada blocks first.
    lines = []
    active = True
    for line in data.decode("latin1").splitlines():
        condition = line.strip()
        if condition.startswith("{OS=") and condition.endswith("}"):
            os_name, *version = condition[4:-1].split()
            active = os_name == "BADA" and (not version or version == ["==", api])
            continue
        if condition == "{}":
            active = True
        if active:
            lines.append(line)
    return host.parse_icf("\n".join(lines), pixels)


def trace(package, tool, frames, calls, audio_sample):
    spec = importlib.util.spec_from_file_location("s3e_trace_host", tool)
    host = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(host)
    with TemporaryDirectory() as temp, ZipFile(package) as archive:
        assets, saves = Path(temp) / "assets", Path(temp) / "save"
        saves.mkdir()
        app = ET.fromstring(archive.read("Info/application.xml"))
        manifest = ET.fromstring(archive.read("Info/manifest.xml"))
        api = manifest.findtext("DeviceProfile/APIVersion")
        payload = stage_data(archive, assets)
        lookup = asset_lookup(assets)
        host.ROM, host.SAVE = str(assets), str(saves)
        host.DUMP_DIR = None

        def read_path(request):
            drive, rest = host.strip_drive(request)
            name = PurePosixPath(rest.lstrip("/"))
            if drive == "raw" or ".." in name.parts:
                return None
            if drive in (None, "ram") and (saves / name).exists():
                return str(saves / name)
            if drive in (None, "rom"):
                match = lookup(name)
                return str(match) if match else None
            return None

        host.read_path = read_path
        host.DEVICE_STR[0] = "BADA"
        host.DEVICE_STR.pop(1, None)
        host.DEVICE_INT[0] = 18  # S3E_OS_ID_BADA
        width, height = 480, 800  # Wave WVGA portrait profile
        host.SURFACE_INT.update({0: width, 1: height, 2: width * 2, 4: width, 5: height})
        info = host.parse(payload.read_bytes())
        print(app.findtext("Name"), manifest.findtext("AppVersion"),
              "bada API", api)
        print(payload.name, len(info["names"]), "imports")
        emu = host.Emu(info)
        emu.handlers = host.H.copy()
        surface = emu.malloc(width * height * 2)
        emu.handlers["s3eSurfacePtr"] = lambda guest: surface
        captured_audio = False

        def capture_audio(guest):
            nonlocal captured_audio
            length = guest.reg(1)
            if audio_sample and length and not captured_audio:
                data = guest.uc.mem_read(guest.reg(0), length)
                with audio_sample.open("xb") as sample:
                    sample.write(data)
                captured_audio = True
            return 1  # The diagnostic host has no playback device.

        emu.handlers["s3eAudioPlayFromBuffer"] = capture_audio
        emu.config = bada_config(host, info["cfg"], api,
                                 width * height)
        emu.verbose = False
        emu.max_frames = frames
        emu.run(calls)
        emu.summary()
        return emu.frames >= frames


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("package", type=Path)
    parser.add_argument("host", type=Path, help="VectorVita tools/emu_boot.py")
    parser.add_argument("--frames", type=int, default=5)
    parser.add_argument("--calls", type=int, default=400000)
    parser.add_argument("--audio-sample", type=Path, help="Save the first submitted encoded audio buffer")
    args = parser.parse_args()
    raise SystemExit(0 if trace(args.package, args.host, args.frames, args.calls, args.audio_sample) else 1)
