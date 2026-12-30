#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Compile or exercise the board storage routes with a JDK and generated files."""
import argparse
from pathlib import Path
import resource
import subprocess

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
APP = 'ru.playsoftware.j2meloader'
JAVA = ROOT / 'app/src/main/java' / APP.replace('.', '/')
THUMBY = 'io.github.eriark.abyssme.thumby'
HOST = ROOT / 'engines/thumby/host' / THUMBY.replace('.', '/')


def stubs(src):
    def stub(name, body):
        package, _, short = name.rpartition('.')
        file = src / (name.replace('.', '/') + '.java')
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(f'package {package};\nimport java.io.*;\npublic class {short} {{\n{body}\n}}\n')

    stub('android.webkit.JsPromptResult', '''
        public String reply;
        public void confirm(String s) {
            if (reply != null) throw new AssertionError("Two prompt replies");
            reply = s;
        }''')
    stub('android.util.Base64', '''
        public static final int NO_WRAP = 2, DEFAULT = 0;
        public static byte[] decode(String s, int f) { return java.util.Base64.getDecoder().decode(s); }''')
    # Ordinary file operations model a legacy backup and an unreported rename or delete failure.
    stub('android.util.AtomicFile', '''
        private final File file, backup, pending;
        public AtomicFile(File f) { file = f; backup = new File(f+".bak"); pending = new File(f+".new"); }
        public FileInputStream openRead() throws FileNotFoundException {
            if (backup.exists()) backup.renameTo(file);
            return new FileInputStream(file);
        }
        public FileOutputStream startWrite() throws IOException { return new FileOutputStream(pending); }
        public void finishWrite(FileOutputStream out) throws IOException { out.close(); pending.renameTo(file); }
        public void failWrite(FileOutputStream out) {
            try { out.close(); } catch (IOException ignored) {}
            pending.delete();
        }
        public void delete() { file.delete(); backup.delete(); pending.delete(); }''')
    stub('org.json.JSONArray', '''
        private final java.util.List<Object> entries = new java.util.ArrayList<>();
        public JSONArray() {}
        public JSONArray(java.util.Collection<?> values) { entries.addAll(values); }
        public JSONArray put(int n) { entries.add(n); return this; }
        public String toString() { return entries.toString(); }''')
    # Only the sector list of the original Thumby manifest is observed.
    stub('org.json.JSONObject', '''
        private Object sectors;
        public JSONObject put(String key, Object value) {
            if ("sectors".equals(key)) sectors = value;
            return this;
        }
        public String toString() { return String.valueOf(sectors); }''')
    exception = src / 'org/json/JSONException.java'
    exception.write_text('package org.json; public class JSONException extends Exception {}\n')
    stub('javax.microedition.lcdui.Canvas', '''
        public static final int KEY_LEFT=-1, KEY_UP=-2, KEY_DOWN=-3, KEY_RIGHT=-4, KEY_FIRE=-5, KEY_SOFT_RIGHT=-6;''')
    stub('io.github.eriark.abyssme.storage.StoragePaths', '''
        public static File library(Object host) { return new File("library"); }''')
    stub(APP + '.input.GameMenuDialog', '')
    stub(APP + '.catalog.Rp2040Boot', '''
        public static InputStream open(Object... args) { throw new AssertionError(); }''')
    stub(THUMBY + '.ThumbyFirmware', '''
        static final String BOOT = "bootrom.bin", FLASH = "emulator-firmware.uf2";
        static File directory(Object host) { throw new AssertionError(); }''')
    stub(APP + '.handheld.PackagedWebActivity', '''
        protected String engine() { throw new AssertionError(); }
        protected String platformTitle() { throw new AssertionError(); }
        protected int[][] sizes() { throw new AssertionError(); }
        protected boolean usesStylus() { return false; }
        protected boolean exited() { return false; }
        protected boolean artworkReady() { return false; }
        protected void more(ru.playsoftware.j2meloader.input.GameMenuDialog menu) {}
        protected String openGame(String id) throws IOException, org.json.JSONException { throw new AssertionError(); }
        protected InputStream openResource(String path) throws IOException { throw new AssertionError(); }
        protected boolean gamePrompt(String name, String value, android.webkit.JsPromptResult r) { return false; }
        protected void key(int code, boolean down) {}
        protected void evaluate(String js) {}
        protected void closeGame() {}
        protected PackagedWebActivity getAssets() { return this; }
        public InputStream open(String path) {
            return new ByteArrayInputStream(new byte[] {0,97,115,109,1,0,0,0,0});
        }''')
    return sorted(src.rglob('*.java'))


def compile_probe(work, before):
    work.mkdir(parents=True)
    files = stubs(work / 'src')
    files += [JAVA / 'catalog/BoardFirmware.java', JAVA / 'catalog/ThumbyPackage.java']
    files += [(before or JAVA / 'handheld') / (name + '.java') for name in ('BoardRuntime', 'BoardWebActivity')]
    files += [(before or HOST) / (name + '.java') for name in ('ThumbyGameActivity', 'ThumbyColorActivity')]
    if not before:
        files.append(HERE / 'FlashWriteProbe.java')
    classes = work / 'classes'
    classes.mkdir()
    subprocess.run(['javac', '-J-XX:ActiveProcessorCount=1', '-J-Xmx160m', '-J-XX:+UseSerialGC',
                    '--release', '11', '-proc:none', '-encoding', 'UTF-8', '-classpath', classes,
                    '-d', classes, *files, HERE / 'BoardStorageProbe.java'], check=True)


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('action', choices=('compile', 'run', 'short-write'))
    cli.add_argument('work', type=Path, help='Fresh directory for this compile and run')
    cli.add_argument('--before', type=Path, help='Directory with the four previous host sources')
    args = cli.parse_args()
    if args.action == 'compile':
        compile_probe(args.work.resolve(), args.before)
    else:
        probe = 'BoardStorageProbe'
        if args.action == 'short-write':
            probe = 'FlashWriteProbe'
            flash = args.work / 'esp-flash'
            flash.mkdir()
            for name in ('0', '1023.bak', '1024'):
                (flash / name).write_bytes(bytes(range(256)) * 16)
            (flash / '1023').write_bytes(b'incomplete')
            (flash / '0.new').write_bytes(b'pending')
            resource.setrlimit(resource.RLIMIT_FSIZE, (1024, 1024))
        raise SystemExit(subprocess.call(['java', '-XX:ActiveProcessorCount=1', '-Xmx160m', '-XX:+UseSerialGC',
                                         '-ea', '-cp', 'classes', APP + '.handheld.' + probe],
                                        cwd=args.work, restore_signals=False))
