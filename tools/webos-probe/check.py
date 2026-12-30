#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Run the webOS import and launch paths against a generated IPK on a host JDK."""
import hashlib
import io
import os
from pathlib import Path
import subprocess
import sys
import tarfile
import tempfile
import zipfile


HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
PACKAGE = 'io.github.eriark.abyssme.webos'
HOST = ROOT / 'engines/webos/host' / PACKAGE.replace('.', '/')
APP = 'ru.playsoftware.j2meloader'
# Same offline Apache Commons artifacts as tools/zaurus-probe/check.py.
JARS = {
    'commons-compress-1.26.2.jar': '9168a03141d8fc7eda21a2360d83cc0412bcbb1d6204d992bd48c2573cb3c6b8',
    'commons-io-2.16.1.jar': 'f41f7baacd716896447ace9758621f62c1c6b0a91d89acee488da26fc477c84f',
    'commons-lang3-3.14.0.jar': '7b96bf3ee68949abb5bc465559ac270e0551596fa34523fddf890ec418dde13c',
}


def stubs(work):
    def stub(name, body, parent=''):
        package, _, short = name.rpartition('.')
        (work / (short + '.java')).write_text(f'package {package};\nimport java.io.*;\n'
                                             f'public class {short} {parent} {{\n{body}\n}}\n')

    stub('android.content.Context', '''
        public File getCacheDir() { return new File("cache"); }
        public Context getAssets() { return this; }
        public InputStream open(String name) { throw new AssertionError(name); }''')
    stub('android.net.Uri', '''
        public static String encode(String path, String allow) {
            if (!path.matches("[a-z./]+")) throw new AssertionError(path);
            return path;
        }''')
    stub('org.json.JSONException', '', 'extends Exception')
    # Only the compact ASCII string fields written below.
    stub('org.json.JSONObject', r'''
        private final java.util.Map<String, String> fields = new java.util.HashMap<>();
        public JSONObject(String text) throws JSONException {
            if (!text.startsWith("{\"") || !text.endsWith("\"}")) throw new JSONException();
            for (String pair : text.substring(2, text.length() - 2).split("\",\"")) {
                String[] values = pair.split("\":\"");
                if (values.length != 2) throw new JSONException();
                fields.put(values[0], values[1]);
            }
        }
        public String optString(String k, String fallback) { return fields.getOrDefault(k, fallback); }
        public String optString(String k) { return optString(k, ""); }
        public String getString(String k) throws JSONException {
            if (!fields.containsKey(k)) throw new JSONException();
            return fields.get(k);
        }''')
    stub(APP + '.BuildConfig', 'public static final boolean WEBOS_PDK_PROBE = false;')
    stub(APP + '.catalog.SourceIdentity', '''
        public static String sha256(File file) throws IOException {
            try {
                byte[] bytes = java.nio.file.Files.readAllBytes(file.toPath());
                return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
            } catch (java.security.NoSuchAlgorithmException e) { throw new AssertionError(e); }
        }''')
    stub(APP + '.handheld.ManagedGameLibrary', '''
        private final String engine;
        protected ManagedGameLibrary(String e, Class<?> activity) { engine = e; }
        protected File root(android.content.Context c) { return new File(engine, "packages"); }
        protected String inspect(android.content.Context c, File f, String n, java.util.Properties p) throws IOException { throw new AssertionError(); }
        protected String activityName(java.util.Properties p) { throw new AssertionError(); }
        protected String filename(java.util.Properties p) { throw new AssertionError(); }
        protected String variant(java.util.Properties p) { throw new AssertionError(); }
        protected int firstCardId() { throw new AssertionError(); }
        protected int platformId(java.util.Properties p) { throw new AssertionError(); }
        protected String platformName(java.util.Properties p) { throw new AssertionError(); }''')
    stub(APP + '.handheld.PackagedWebActivity', '''
        protected String engine() { throw new AssertionError(); }
        protected String platformTitle() { throw new AssertionError(); }
        protected int[][] sizes() { throw new AssertionError(); }
        protected String openGame(String id) throws IOException, org.json.JSONException { throw new AssertionError(); }
        protected String prepareHtml(String html) { return html; }
        protected InputStream openResource(String path) throws IOException { throw new AssertionError(); }''',
         'extends android.content.Context')


def archive(files):
    output = io.BytesIO()
    with tarfile.open(fileobj=output, mode='w:gz', format=tarfile.USTAR_FORMAT) as tar:
        for name, content in files.items():
            entry = tarfile.TarInfo(name)
            entry.size = len(content)
            tar.addfile(entry, io.BytesIO(content))
    return output.getvalue()


def check(work, jars):
    classpath = [str(work)]
    for name, digest in JARS.items():
        jar = jars / name
        if hashlib.sha256(jar.read_bytes()).hexdigest() != digest:
            raise ValueError(f'Unexpected jar {jar}')
        classpath.append(str(jar))
    cp = os.pathsep.join(classpath)
    stubs(work)
    subprocess.run(['javac', '-J-XX:+UseSerialGC', '-proc:none', '-cp', cp, '-d', work,
                    *work.glob('*.java'), HOST / 'Ipk.java', HOST / 'WebOsLibrary.java',
                    HOST / 'WebOsGameActivity.java', HERE / 'CacheProbe.java'], check=True)
    root = './usr/palm/applications/org.example.probe/'
    payload = archive({
        root + 'appinfo.json': b'{"id":"org.example.probe","type":"web","main":"pages/play.html"}',
        root + 'pages/play.html': b'<title>Cache probe</title>',
    })
    ipk = archive({'./data.tar.gz': payload})
    (work / 'sample.ipk').write_bytes(ipk)
    with zipfile.ZipFile(work / 'sample.zip', 'w') as outer:
        outer.writestr('folder/sample.ipk', ipk)
    for phase in ('import', 'reopen'):
        subprocess.run(['java', '-XX:+UseSerialGC', '-ea', '-cp', cp, PACKAGE + '.CacheProbe',
                        phase, hashlib.sha256(ipk).hexdigest()], cwd=work, check=True)


if __name__ == '__main__':
    deps = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else ROOT / 'build/continuation-moto/jars'
    with tempfile.TemporaryDirectory(prefix='webos-life-', dir=ROOT / 'build') as temp:
        check(Path(temp), deps)
