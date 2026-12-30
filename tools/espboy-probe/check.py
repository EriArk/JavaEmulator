#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Run the real ESPboy card, setup queue and native board resource routes with JVM stand-ins."""
import argparse
import os
from pathlib import Path
import runpy
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
APP = 'ru.playsoftware.j2meloader'
JAVA = ROOT / 'app/src/main/java' / APP.replace('.', '/')
ENGINE = 'io.github.eriark.abyssme.espboy'
HOST = ROOT / 'engines/espboy/host' / ENGINE.replace('.', '/')


def stubs(work):
    api = runpy.run_path(str(HERE.parent / 'resource-probe/check.py'))
    api['HOSTS'].clear()
    api['HOSTS']['espboy'] = ('EspboyLibrary', 'EspboyActivity')
    api['sources'](work)
    src = work / 'src'
    (src / ENGINE.replace('.', '/') / 'EspboyActivity.java').unlink()
    (src / APP.replace('.', '/') / 'applist/SetupDialog.java').unlink()

    def stub(name, body):
        package, _, short = name.rpartition('.')
        path = src / (name.replace('.', '/') + '.java')
        path.parent.mkdir(parents=True, exist_ok=True)
        if short == 'DialogFragment':
            body = body.replace('return String.valueOf(key);',
                                'return args.length == 1 ? String.valueOf(args[0]) : String.valueOf(key);')
        path.write_text(f'package {package};\nimport java.io.*;\npublic {body}\n')

    def extend(name, body):
        path = src / (name.replace('.', '/') + '.java')
        path.write_text(path.read_text().rsplit('}', 1)[0] + body + '\n}\n')

    runpy.run_path(str(HERE.parent / 'nokiageos-probe/setup.py'))['dialog_stubs'](stub)
    extend('android.content.Context', """
        public Context getApplicationContext() { return this; }
        public android.content.res.AssetManager getAssets() { return new android.content.res.AssetManager(); }
        public File getCacheDir() { return new File("cache").getAbsoluteFile(); }""")
    extend('android.util.AtomicFile', 'public void delete() { if (!file.delete()) throw new AssertionError(); }')
    stub('android.content.res.AssetManager', """class AssetManager {
        public InputStream open(String path) throws IOException { return new FileInputStream(new File("assets", path)); }
    }""")
    stub('android.widget.Toast', """class Toast {
        public static int LENGTH_LONG, LENGTH_SHORT;
        public static Toast makeText(Object... args) { return new Toast(); }
        public void show() {}
    }""")
    stub('android.graphics.Bitmap', """class Bitmap {
        public enum Config { ARGB_8888 }
        public enum CompressFormat { PNG }
        public static Bitmap createBitmap(int[] data,int w,int h,Config c) { throw new AssertionError(); }
        public boolean compress(CompressFormat f,int v,OutputStream o) { throw new AssertionError(); }
        public void recycle() {}
    }""")
    stub('android.util.Base64', """class Base64 {
        public static int NO_WRAP = 2;
        public static byte[] decode(String s, int f) { return java.util.Base64.getDecoder().decode(s); }
    }""")
    stub('android.webkit.JsPromptResult', 'class JsPromptResult { public void confirm(String s) {} }')
    stub(APP + '.applist.GameArtwork', '''class GameArtwork {
        public static final String USER_COVER="cover", USER_ICON="icon";
        public static void extractArchive(Object... args) throws IOException {}
    }''')
    extend('org.json.JSONArray', 'public void put(int n) {}')
    stub('javax.microedition.lcdui.Canvas', """class Canvas {
        public static final int KEY_LEFT=-1, KEY_UP=-2, KEY_DOWN=-3, KEY_RIGHT=-4, KEY_FIRE=-5, KEY_SOFT_RIGHT=-6;
    }""")
    stub(APP + '.handheld.PackagedWebActivity', """abstract class PackagedWebActivity extends android.app.Activity {
        protected abstract String engine();
        protected abstract String platformTitle();
        protected abstract int[][] sizes();
        protected abstract boolean usesStylus();
        protected abstract boolean exited();
        protected abstract boolean artworkReady();
        protected abstract void more(ru.playsoftware.j2meloader.input.GameMenuDialog menu);
        protected abstract String openGame(String id) throws IOException;
        protected abstract InputStream openResource(String path) throws IOException;
        protected abstract void key(int code, boolean down);
        protected void evaluate(String js) {}
        protected boolean gamePrompt(String name, String value, android.webkit.JsPromptResult result) { return false; }
    }""")
    return sorted(src.rglob('*.java'))


def compile_probe(work):
    files = stubs(work)
    files.extend(JAVA / (name + '.java') for name in (
        'catalog/ExternalLibrary', 'catalog/SourceIdentity', 'catalog/BoardFirmware',
        'handheld/ManagedGameLibrary', 'handheld/CartridgeLibrary', 'handheld/BoardRuntime',
        'handheld/BoardWebActivity', 'applist/AppItem', 'applist/SetupDialog'))
    files.extend(HOST / (name + '.java') for name in ('EspboyLibrary', 'LgeProgram', 'EspboyActivity'))
    classes = work / 'classes'
    classes.mkdir()
    subprocess.run(['javac', '-J-Xmx160m', '-J-XX:ActiveProcessorCount=1', '-J-XX:+UseSerialGC',
                    '--release', '11', '-proc:none', '-encoding', 'UTF-8', '-classpath', classes, '-d', classes,
                    *files, HERE / 'EspboySetupProbe.java'], check=True)


def assets(work, inputs):
    dest = work / 'assets'
    for name in ('webgames/session.js', 'boards/common/board.html', 'boards/common/screen.js', 'boards/common/worker.js'):
        src = ROOT / 'engines/webgames/assets' if name.startswith('webgames/') else JAVA.parents[3] / 'assets'
        (dest / name).parent.mkdir(parents=True, exist_ok=True)
        (dest / name).write_bytes((src / name).read_bytes())
    for module, board in [('espboy', 'esp'), ('thumby-color', 'pico')]:
        folder = dest / 'boards' / board
        folder.mkdir()
        for name in ('core.js', 'core.wasm'):
            if inputs:
                with ZipFile(inputs) as archive:
                    member = archive.getinfo(f'build/{module}/assets/boards/{board}/{name}')
                    if member.file_size > (16 << 20):
                        raise ValueError('Oversized board asset')
                    data = archive.read(member)
            else:
                data = b'// fixture' if name.endswith('js') else b'\0asm\1\0\0\0\0\1\0'
            (folder / name).write_bytes(data)


def reimport(work, classes):
    # Compile the two library providers against the same JVM services. The
    # current ESPboy source must take priority over any cached probe class.
    tc = ROOT / 'engines/thumby/host/io/github/eriark/abyssme/thumby'
    output = work / 'reimport'
    output.mkdir()
    stubs = HERE / 'reimport'
    subprocess.run(['javac', '-J-Xmx160m', '-J-XX:ActiveProcessorCount=1', '-J-XX:+UseSerialGC',
                    '--release', '11', '-proc:none', '-encoding', 'UTF-8', '-classpath', classes, '-d', output,
                    stubs / 'MediaMetadataRetriever.java', stubs / 'ThumbyStubs.java',
                    HOST / 'EspboyLibrary.java', tc / 'ThumbyLibrary.java', tc / 'ThumbyColorLibrary.java',
                    JAVA / 'catalog/ThumbyPackage.java', HERE / 'BoardReimportProbe.java'], check=True)
    subprocess.run(['java', '-Xmx160m', '-XX:ActiveProcessorCount=1', '-XX:+UseSerialGC', '-ea',
                    '-cp', os.pathsep.join([str(output), str(classes)]), ENGINE + '.BoardReimportProbe',
                    work / 'library-test'], check=True)


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('--inputs', type=Path, help='Local reviewed board-inputs.zip')
    cli.add_argument('--rom', type=Path, help='Optional user-supplied ESP8266 silicon ROM')
    cli.add_argument('--bin', type=Path, help='Optional user-supplied ESPboy firmware game')
    cli.add_argument('--compile', type=Path, help='Compile only, into a fresh directory')
    cli.add_argument('--classes', type=Path, help='Run with a previous compile directory')
    cli.add_argument('--reimport', action='store_true', help='Check ESPboy and Color reimport only')
    args = cli.parse_args()
    if args.reimport and (args.compile or args.inputs or args.rom or args.bin):
        cli.error('--reimport accepts only an optional --classes directory')
    if args.compile:
        args.compile.mkdir()
        compile_probe(args.compile)
    else:
        with TemporaryDirectory(dir=os.environ.get('TMPDIR')) as folder:
            work = Path(folder)
            if not args.classes:
                compile_probe(work)
            if args.reimport:
                reimport(work, (args.classes or work).resolve() / 'classes')
                raise SystemExit(0)
            assets(work, args.inputs)
            values = [str(p.resolve()) if p else '' for p in (args.rom, args.bin)]
            subprocess.run(['java', '-Xmx160m', '-XX:ActiveProcessorCount=1', '-XX:+UseSerialGC', '-ea',
                            '-cp', (args.classes or work).resolve() / 'classes', ENGINE + '.EspboySetupProbe',
                            *values], cwd=work, check=True)
