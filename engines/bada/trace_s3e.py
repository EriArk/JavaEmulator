# SPDX-License-Identifier: GPL-3.0-only
"""Trace a bada Marmalade game with the external VectorVita research host."""

import argparse
import importlib.util
import struct
import time
import xml.etree.ElementTree as ET
import zlib
from pathlib import Path, PurePosixPath
from shutil import copyfileobj
from tempfile import TemporaryDirectory
from zipfile import ZipFile


def stage_data(archive, directory, prefix=""):
    payloads = []
    for member in archive.infolist():
        if not member.filename.startswith(prefix):
            continue
        path = PurePosixPath(member.filename[len(prefix):])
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
    # OS and ID both select devices. ID=ANY ends an OS-specific block,
    # including at the boundary between the SDK defaults and the game's ICF.
    lines = []
    for line in data.decode("latin1").splitlines():
        condition = line.strip()
        if condition.startswith("{OS=") and condition.endswith("}"):
            os_name, *version = condition[4:-1].split()
            active = os_name == "BADA" and (not version or version == ["==", api])
            # The upstream parser tracks ID independently of class and runtime.
            lines.append("{ID=ANY}" if active else "{ID=UNMATCHED}")
        else:
            lines.append(line)
    return host.parse_icf("\n".join(lines), pixels)


def trace(
    package,
    tool,
    frames,
    calls,
    audio_sample,
    render_dir=None,
    preview_port=None,
    audio_lib=None,
    size=(480, 800),
    getc_bridge=None,
    save_dir=None,
    player=None,
):
    spec = importlib.util.spec_from_file_location("s3e_trace_host", tool)
    host = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(host)
    with TemporaryDirectory() as temp, ZipFile(package) as archive:
        assets = Path(temp) / "assets"
        saves = save_dir if save_dir else Path(temp) / "save"
        saves.mkdir(parents=True, exist_ok=True)
        manifests = [name for name in archive.namelist()
                     if name == "Info/application.xml" or name.endswith("/Info/application.xml")]
        if len(manifests) != 1:
            raise ValueError("Expected one bada application manifest")
        prefix = manifests[0][:-len("Info/application.xml")]
        app = ET.fromstring(archive.read(manifests[0]))
        manifest = ET.fromstring(archive.read(prefix + "Info/manifest.xml"))
        api = manifest.findtext("DeviceProfile/APIVersion")
        payload = stage_data(archive, assets, prefix)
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

        # Marmalade archive callbacks take a package-relative path.
        user_open = host.user_open

        def open_archive_file(guest, path, mode):
            drive, rest = host.strip_drive(path)
            if drive in (None, "rom"):
                name = PurePosixPath(rest.lstrip("/"))
                if ".." not in name.parts:
                    return (yield from user_open(guest, name.as_posix(), mode))
            return None

        host.user_open = open_archive_file
        host.read_path = read_path
        host.DEVICE_STR[0] = "BADA"
        host.DEVICE_STR.pop(1, None)
        host.DEVICE_INT[0] = 18  # S3E_OS_ID_BADA
        host.DEVICE_INT[4] = 1  # S3E_DEVICE_LANGUAGE_ENGLISH
        width, height = size
        host.SURFACE_INT.update(
            {0: width, 1: height, 2: width * 2, 4: width, 5: height}
        )
        info = host.parse(payload.read_bytes())
        print(app.findtext("Name"), manifest.findtext("AppVersion"), "bada API", api)
        print(payload.name, len(info["names"]), "imports")
        emu = host.Emu(info)
        emu.handlers = host.H.copy()

        # AAPCS returns int64 in r0:r1, including when the high word is zero.
        def timer(read):
            def call(guest):
                value = read()
                guest.uc.reg_write(host.UC_ARM_REG_R1, value >> 32)
                return value

            return call

        file_stat = emu.handlers["s3eFileGetFileInt"]

        def file_int64(guest):
            value = yield from file_stat(guest)
            # The pinned host's generator trampoline only writes r1 when ret >> 32
            # is nonzero. It masks both words to 32 bits when writing them.
            return (1 << 64) | value

        emu.handlers["s3eFileGetFileInt"] = file_int64
        start = time.monotonic_ns()

        def elapsed():
            return player.elapsed_ms() if player else (time.monotonic_ns() - start) // 1_000_000

        emu.handlers["s3eTimerGetMs"] = timer(elapsed)
        emu.handlers["s3eTimerGetUST"] = timer(elapsed)
        emu.handlers["s3eTimerGetUTC"] = timer(lambda: time.time_ns() // 1_000_000)
        from guest_heap import install

        allocate = install(emu, host.sizes)

        def decompress(guest):
            source, length, target_ref, size_ref, codec = guest.args(5)
            if codec not in (2, 3) or not source or not target_ref or not size_ref:
                return 1
            target = struct.unpack("<I", guest.uc.mem_read(target_ref, 4))[0]
            capacity = struct.unpack("<I", guest.uc.mem_read(size_ref, 4))[0]
            limit = (
                capacity if target else host.HEAP + host.HEAP_SIZE - guest.heap_top - 16
            )
            try:
                stream = zlib.decompressobj(15 if codec == 2 else 31)
                data = stream.decompress(
                    bytes(guest.uc.mem_read(source, length)), limit + 1
                )
            except zlib.error:
                return 1
            if len(data) > limit or not stream.eof:
                return 1
            if not target:
                target = allocate(len(data))
                guest.uc.mem_write(target_ref, struct.pack("<I", target))
            guest.uc.mem_write(target, data)
            guest.uc.mem_write(size_ref, struct.pack("<I", len(data)))
            return 0

        emu.handlers["s3eCompressionDecomp"] = decompress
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
        emu.config = bada_config(host, info["cfg"], api, width * height)
        emu.verbose = False
        emu.max_frames = frames
        sound = None
        if audio_lib:
            from sound import Sound

            sound = Sound(audio_lib)
            sound.install(emu, capture_audio, read_path)
        if getc_bridge:
            import file_getc

            file_getc.install(host, emu, info, getc_bridge)
        renderer = None
        preview = None
        if preview_port is not None:
            from preview import Preview

            preview = Preview(preview_port, width, height)
            preview.install(host, emu)
        if player:
            player.install(host, emu)
            player.sound = sound
        if render_dir or preview or player:
            from gles import Renderer

            if render_dir:
                render_dir.mkdir(parents=True, exist_ok=True)

            def save_frame(number, data):
                if preview:
                    preview.frame = number, data
                if not render_dir:
                    return
                frame = render_dir / "frame.tmp"
                frame.write_bytes(data)
                frame.replace(render_dir / "frame.png")
                if number in (1, 10, 30):
                    (render_dir / f"frame-{number}.png").write_bytes(data)

            renderer = Renderer(width, height)
            renderer.install(emu, player.present if player else save_frame, raw=player is not None)
        try:
            emu.run(calls)
        finally:
            if renderer:
                renderer.close()
            if preview:
                preview.close()
            if sound:
                sound.close()
        if player:
            return player.closed or emu.uc.reg_read(host.UC_ARM_REG_PC) == host.EXIT_ADDR
        emu.summary()
        return emu.frames >= frames


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("package", type=Path)
    parser.add_argument("host", type=Path, help="VectorVita tools/emu_boot.py")
    parser.add_argument("--frames", type=int, default=5)
    parser.add_argument("--calls", type=int, default=400000)
    parser.add_argument(
        "--audio-sample",
        type=Path,
        help="Save the first submitted encoded audio buffer",
    )
    parser.add_argument(
        "--render-dir", type=Path, help="Render frames to PNG with native GLES2"
    )
    parser.add_argument(
        "--preview-port",
        type=int,
        help="Show the diagnostic on loopback with touch input",
    )
    parser.add_argument(
        "--audio-lib", type=Path, help="Play music and PCM via the native probe mixer"
    )
    parser.add_argument(
        "--size", type=int, nargs=2, default=(480, 800), metavar=("WIDTH", "HEIGHT")
    )
    parser.add_argument(
        "--getc-bridge",
        type=Path,
        help="Use the assembled guest file_getc.S for byte reads",
    )
    parser.add_argument(
        "--save-dir",
        type=Path,
        help="Keep this game’s saves across diagnostic sessions",
    )
    args = parser.parse_args()
    if min(args.size) <= 0:
        parser.error("Width and height must be positive")
    raise SystemExit(
        0
        if trace(
            args.package,
            args.host,
            args.frames,
            args.calls,
            args.audio_sample,
            args.render_dir,
            args.preview_port,
            args.audio_lib,
            args.size,
            args.getc_bridge,
            args.save_dir,
        )
        else 1
    )
