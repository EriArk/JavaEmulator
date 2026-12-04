# SPDX-License-Identifier: GPL-3.0-only
"""Android entry points for an imported COD suite."""

import hashlib
import json
import re
import os
import tempfile
import zipfile
from pathlib import Path

from cod_runtime import Module, word
from inspect_cod import inspect, modules_in
from midp_host import GuestException, SessionEnded
from run_cod import Runtime, start_application


def read_suite(path):
    file = Path(path)
    parts = {}
    for data in modules_in(file.name, file.read_bytes(), recover=True):
        name = inspect(data)["name"]
        if name in parts and parts[name] != data:
            raise ValueError(f"Conflicting game module {name}")
        parts[name] = data
    if not parts:
        raise ValueError("Choose a COD game or ZIP with its sibling modules")
    return parts


def metadata(path):
    parts = read_suite(path)
    editions = set()
    title = None
    for name, data in parts.items():
        code_size = word(data, 38)
        section = data[44 + code_size :]
        at = 52 + 2 * (section[4] + section[5])
        version = word(section, at)
        base = re.sub(r"-[0-9]+$", "", name)
        editions.add((base, section[version : section.index(0, version)]))
        field = re.search(rb"(?:^|[\r\n])MIDlet-Name: *([^\r\n\x00]+)", data)
        if field:
            value = field[1].decode("utf-8", errors="replace").strip()
            if title is not None and title != value:
                raise ValueError("Import each game with its own sibling modules")
            title = value
    if len(editions) != 1:
        raise ValueError("Choose one game with its companion COD modules")
    module, version = editions.pop()
    identity = hashlib.sha256(module.encode("latin1") + b"\0" + version)
    match = re.search(
        r"(?<![0-9])([1-9][0-9]{2})x([1-9][0-9]{2})(?![0-9])",
        re.sub(
            r"\$(..)",
            lambda m: chr(int(m[1], 16))
            if re.fullmatch("[0-9a-fA-F]{2}", m[1])
            else m[0],
            module,
        ),
        re.I,
    )
    native_touch = any("net.rim.device.api.ui.TouchEvent" in names
                       for data in parts.values() for names in inspect(data)["class_imports"].values())
    width, height = map(int, match.groups()) if match else (480, 360 if native_touch else 320)
    return json.dumps(
        {
            "id": identity.hexdigest(),
            "title": title or module,
            "width": str(width),
            "height": str(height),
        }
    )


def merge(existing, addition):
    parts = read_suite(existing)
    incoming = read_suite(addition)
    for name, data in incoming.items():
        if name in parts and parts[name] != data:
            raise ValueError(f"Different editions of {name} cannot be mixed")
    if parts.keys() >= incoming.keys():
        return
    parts.update(incoming)
    # Write next to the installed file so failure cannot leave a partial suite.
    with tempfile.NamedTemporaryFile(dir=Path(existing).parent, delete=False) as tmp:
        temp_name = tmp.name
    try:
        with zipfile.ZipFile(temp_name, "w") as archive:
            for name, data in sorted(parts.items()):
                if not name or any(c in name for c in "/\\:\x00"):
                    raise ValueError("Invalid COD module name")
                archive.writestr(name + ".cod", data)
        os.replace(temp_name, existing)
    finally:
        Path(temp_name).unlink(missing_ok=True)


def play(path, database, width, height, device):
    vm = Runtime([Module(b) for b in read_suite(path).values()], width, height)
    vm.device = device
    try:
        start_application(vm, database)
        if not vm.threads and vm.rim is None:
            raise NotImplementedError("This application has no supported game thread")
        icon = vm.manifest.get("MIDlet-Icon", "").strip().lstrip("/")
        if icon in vm.resources:
            device.icon(bytes(vm.resources[icon]))
        vm.run_threads()
    except SessionEnded:
        pass
    except GuestException as exc:
        # Chaquopy forwards the message to the Android error dialog.
        sites = getattr(exc, "__notes__", ())
        if sites:
            raise RuntimeError(f"{exc} in {sites[0]}") from exc
        raise
    finally:
        vm.close_threads()
        if hasattr(vm, "gles"):
            vm.gles.close()
        if hasattr(vm, "stores"):
            vm.stores.db.close()
