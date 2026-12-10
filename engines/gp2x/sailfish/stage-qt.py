"""Stage the optional ARM hard-float Qt Quick guest from a pinned Debian sysroot."""
import argparse
from gzip import GzipFile
from pathlib import Path
import re
import shutil
import subprocess
from tempfile import NamedTemporaryFile

HERE = Path(__file__).resolve().parent
ARCH = 'arm-linux-gnueabihf'


class Initramfs:
    def __init__(self, stream):
        self.stream = stream
        self.names = set()

    def add(self, name, source=None):
        if name in self.names:
            return
        if '/' in name:
            self.add(name.rsplit('/', 1)[0])
        self.names.add(name)
        path = name.encode() + b'\0'
        size = source.stat().st_size if source else 0
        mode = 0o100755 if source else 0o40755
        fields = (len(self.names), mode, 0, 0, 1, 0, size, 0, 0, 0, 0, len(path), 0)
        self.stream.write(b'070701' + b''.join(f'{v:08x}'.encode() for v in fields) + path)
        self.stream.write(b'\0' * (-(110 + len(path)) % 4))
        if source:
            with source.open('rb') as data:
                shutil.copyfileobj(data, self.stream)
            self.stream.write(b'\0' * (-size % 4))


def stage(root, panel, archive):
    libs = root / 'usr/lib' / ARCH
    qt = libs / 'qt5'
    modules, = root.glob('usr/lib/pulse-*/modules')
    directories = [libs, root / 'lib' / ARCH, libs / 'pulseaudio', modules]

    def add_file(name, path):
        if name in archive.names:
            return
        archive.add(name, path)
        with path.open('rb') as source:
            if source.read(4) != b'\x7fELF':
                return
        dynamic = subprocess.check_output(['readelf', '-d', path], text=True)
        for lib in re.findall(r'\(NEEDED\).*?\[(.*?)\]', dynamic):
            dependency = next((d / lib for d in directories if (d / lib).is_file()), None)
            if not dependency:
                raise FileNotFoundError(f'{path.name} requires {lib}')
            add_file('qt/lib/' + lib, dependency)

    add_file('qt/lib/libstdc++.so.6', libs / 'libstdc++.so.6')
    for plugin in ('platforms/libqxcb.so', 'imageformats/libqsvg.so'):
        add_file('qt/plugins/' + plugin, qt / 'plugins' / plugin)
    for name in ('QtQuick.2', 'QtQuick/Particles.2', 'QtQuick/Window.2', 'QtMultimedia', 'QtSensors'):
        directory = qt / 'qml' / name
        if not directory.is_dir():
            raise FileNotFoundError(directory)
        for path in sorted(directory.rglob('*')):
            if path.is_file():
                add_file('qt/' + str(path.relative_to(qt)), path)
    for name in ('Xvfb', 'xkbcomp', 'pulseaudio'):
        add_file('qt/' + name, root / 'usr/bin' / name)
    xkb = root / 'usr/share/X11/xkb'
    for path in sorted(xkb.rglob('*')):
        if path.is_file():
            archive.add('qt/xkb/' + str(path.relative_to(xkb)), path)
    for name in ('module-pipe-sink.so', 'module-native-protocol-unix.so'):
        add_file('qt/modules/' + name, modules / name)
    archive.add('qt/fonts/DejaVuSans.ttf', root / 'usr/share/fonts/truetype/dejavu/DejaVuSans.ttf')
    archive.add('qt/fonts.conf', HERE / 'qt-fonts.conf')
    add_file('qt/panel', panel)
    archive.add('qt/start', HERE / 'qt-start')
    for line in (HERE / 'qt-debian.tsv').read_text().splitlines():
        package = line.split('\t')[0]
        archive.add('qt/licenses/' + package, root / 'usr/share/doc' / package / 'copyright')
    archive.add('TRAILER!!!')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    for arg in ('sysroot', 'panel', 'output'):
        parser.add_argument(arg, type=Path)
    args = parser.parse_args()
    with NamedTemporaryFile(dir=args.output.parent, delete=False) as output:
        try:
            with GzipFile(filename='', mode='wb', fileobj=output, compresslevel=6, mtime=0) as gz:
                stage(args.sysroot, args.panel, Initramfs(gz))
            output.close()
            Path(output.name).replace(args.output)
        finally:
            Path(output.name).unlink(missing_ok=True)
