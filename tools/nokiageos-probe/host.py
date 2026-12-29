#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Small host checks. No Android toolchain, guest software or full core build."""
import argparse
from pathlib import Path
import subprocess
import sys
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
ENGINE = ROOT / 'engines/nokiageos'
PACKAGE = 'io.github.eriark.abyssme.nokiageos'
JAVA = ENGINE / 'host' / PACKAGE.replace('.', '/')
CATALOG = ROOT / 'app/src/main/java/ru/playsoftware/j2meloader/catalog'
sys.path.insert(0, str(ENGINE / 'portable'))
import prepare
import plan
import check


STUBS = {
    'android.net.Uri': '''
import java.io.*;
public class Uri {
    public File file;
    public static Uri fromFile(File f) { Uri u = new Uri(); u.file = f; return u; }
    public static Uri parse(String s) { throw new UnsupportedOperationException(); }
    public String getScheme() { return "file"; }
    public String getPath() { return file.getPath(); }
    public String getAuthority() { throw new UnsupportedOperationException(); }
    public String getEncodedQuery() { throw new UnsupportedOperationException(); }
    public java.util.List<String> getPathSegments() { throw new UnsupportedOperationException(); }
    public Uri normalizeScheme() { return this; }
    public Uri buildUpon() { return this; }
    public Uri fragment(String s) { return this; }
    public Uri build() { return this; }
}''',
    'android.provider.DocumentsContract': '''
import android.net.Uri;
public class DocumentsContract {
    public static Uri buildDocumentUri(String a, String b) { throw new UnsupportedOperationException(); }
}''',
    'android.content.Context': '''
import java.io.*;
import android.net.Uri;
public class Context {
    public String nativeLibraryDir = new File("bin").getAbsolutePath();
    public String getString(int id) { throw new UnsupportedOperationException(); }
    public Context getApplicationInfo() { return this; }
    public Context getContentResolver() { return this; }
    public Context getAssets() { return this; }
    public File getCacheDir() { return new File("."); }
    public InputStream open(String s) throws IOException { return new FileInputStream(new File("assets", s)); }
    public InputStream openInputStream(Uri u) throws IOException { return new FileInputStream(u.file); }
}''',
    'ru.playsoftware.j2meloader.R': '''
public class R {
    public static class string { public static int platform_files_nokiageos; }
}''',
    'android.os.SystemClock': '''
public class SystemClock {
    public static long uptimeMillis() { return System.currentTimeMillis(); }
}''',
    'io.github.eriark.abyssme.storage.StoragePaths': '''
import java.io.*;
public class StoragePaths {
    public static File library(android.content.Context c) { return new File("library"); }
}''',
    'ru.playsoftware.j2meloader.handheld.ManagedGameLibrary': '''
import android.content.Context;
import java.io.*;
public abstract class ManagedGameLibrary {
    protected ManagedGameLibrary(String s, Class<?> cl) {}
    protected String missingSystemFile(Context c, String id, String format) { return null; }
    protected File root(Context c) { throw new UnsupportedOperationException(); }
    protected static java.util.Properties load(File d) { throw new UnsupportedOperationException(); }
    public abstract void installSystemFile(Context c, android.net.Uri u, String s) throws IOException;
}''',
    PACKAGE + '.GeosActivity': 'public class GeosActivity {}',
    PACKAGE + '.bridge.BuildConfig': '''
public final class BuildConfig {
    public static final boolean PORTABLE = !Boolean.getBoolean("geos.private");
}''',
}


def run(*args):
    subprocess.run(args, cwd=WORK, check=True, timeout=20)


def compile_java():
    files = []
    for name, body in STUBS.items():
        path = WORK / 'stubs' / (name.replace('.', '/') + '.java')
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text('package ' + name.rsplit('.', 1)[0] + ';\n' + body + '\n')
        files.append(path)
    run('javac', '-J-XX:ActiveProcessorCount=1', '-J-Xmx160m', '-proc:none', '-d', 'classes',
        *files, CATALOG / 'GeosPackage.java', CATALOG / 'SourceIdentity.java',
        *(JAVA / f'Geos{x}.java' for x in ['Library', 'Disk', 'Portable', 'Fat16', 'Session']),
        HERE / 'GeosProbe.java')


def fixtures(source):
    prepare.verify(source)
    boot = WORK / check.BOOT
    boot.parent.mkdir(parents=True, exist_ok=True)
    (WORK / 'bin').mkdir(exist_ok=True)
    for asm, out in [(ENGINE / 'portable/boot16.S', boot), (HERE / 'diagnostic.S', 'diagnostic.exe')]:
        run('as', '--32', asm, '-o', 'guest.o')
        run('objcopy', '-O', 'binary', '--only-section=.text', 'guest.o', out)
    run('gcc', '-std=gnu11', '-DGEOS_HOST', '-DGEOS_PORTABLE', '-I', source / 'libretro-common/include',
        ENGINE / 'native/runner.c', HERE / 'test-core.c', '-o', 'bin/libnokiageos_run.so')


def native_probe(phase, source):
    (WORK / 'bin').mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=WORK) as temp:
        root = Path(temp)
        if phase == 'sectors':
            prepare.prepare(source, root)
            units = [root / 'dosbox-svn/src/ints/bios_disk.cpp']
        else:
            prepare.verify(source)
            root = source
            units = [ENGINE / 'portable/strings.cpp', ENGINE / 'portable/text.cpp']
        includes = [(ENGINE / 'portable' if name.startswith('local/') else root) / name.split('/', 1)[1]
                    for name in plan.INCLUDES]
        run('g++', '-std=gnu++14', '-ffunction-sections', '-fdata-sections', '-Wl,--gc-sections',
            *plan.DEFINES, '-UNDEBUG', '-DGEOS_HOST', *('-I' + str(path) for path in includes),
            '-include', 'retro_endianness.h', *units, HERE / (phase + '.cpp'), '-o', 'bin/' + phase)
        if phase == 'adapters':
            run('bin/adapters')


def java(mode):
    run('java', '-XX:ActiveProcessorCount=1', '-Xmx160m', '-ea', '-cp', 'classes',
        '-Dgeos.private=' + str(mode == 'private').lower(), PACKAGE + '.GeosProbe', mode)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('phase', choices=['fixtures', 'sectors', 'adapters', 'compile', 'disks',
                                          'exercise', 'reopen', 'private', 'inspect'])
    parser.add_argument('work', type=Path)
    parser.add_argument('sources', type=Path, nargs='?')
    args = parser.parse_args()
    WORK = args.work.resolve()
    WORK.mkdir(parents=True, exist_ok=True)
    if args.phase == 'compile':
        compile_java()
    elif args.phase == 'fixtures':
        fixtures(args.sources.resolve())
    elif args.phase in ('sectors', 'adapters'):
        native_probe(args.phase, args.sources.resolve())
    elif args.phase == 'inspect':
        import inspect_disk
        inspect_disk.exercise(WORK)
    else:
        java(args.phase)
        if args.phase == 'reopen':
            import inspect_disk
            inspect_disk.check_saved(WORK)
