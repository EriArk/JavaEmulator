# SPDX-License-Identifier: GPL-3.0-only
"""Check the joint debug APK and the webOS assets supplied by its Android bridge."""
import argparse
from pathlib import Path
import re
import subprocess
from xml.etree.ElementTree import Element
from zipfile import BadZipFile, ZipFile

WEBOS_ASSETS = Path(__file__).resolve().parents[2] / 'engines/webos/bridge/src/main/assets'
APP_ID = 'io.github.eriark.abyssme.jointcheck.debug'
PREFIX = 'io.github.eriark.abyssme.'
FACTORY = PREFIX + 'wp7.EngineFactory'
LAYOUT = 'ru.playsoftware.j2meloader.config.LayoutExchange$'
PRIVATE = (
    ('activity', 'wp7.Wp7Launch', None),
    ('activity', 'wp7.runtime.Player', '":wp7"'),
    ('receiver', 'wp7.Wp7Close', '":wp7"'),
    ('activity', 'thumby.ThumbyGameActivity', '":thumby"'),
    ('activity', 'thumby.ThumbyColorActivity', '":thumby_color"'),
    ('activity', 'espboy.EspboyActivity', '":espboy"'),
)
TRUE = '(type 0x12)0xffffffff'
FALSE = '(type 0x12)0x0'
COMPONENT_TAGS = ('activity', 'receiver', 'provider', 'service')


def check_webos(apk, assets=WEBOS_ASSETS):
    """The staged Enyo comparison skips the desktop applet and never sees these bridge files."""
    with ZipFile(apk) as package:
        names = package.namelist()
        for name in names:
            if name.startswith('assets/webos/') and name.endswith('/webOSconnect_1_3.jar'):
                raise ValueError(f'Unexpected webOS desktop applet {name}')
        for relative in ('webos/mojo.js', 'licenses/webos-art.txt'):
            name = 'assets/' + relative
            expected = (assets / relative).read_bytes()
            if (not expected or names.count(name) != 1 or package.getinfo(name).file_size != len(expected)
                    or package.read(name) != expected):
                raise ValueError(f'Missing, duplicate or changed webOS asset {name}')


def check_manifest(tree):
    """Extract registered players and check the entry points in aapt dump xmltree."""
    root = Element('document')
    stack = [(-1, root)]
    for line in tree.splitlines():
        event = re.fullmatch(r'( *)E: ([\w.-]+).*', line)
        if event:
            indent = len(event[1])
            while stack[-1][0] >= indent:
                stack.pop()
            node = Element(event[2])
            stack[-1][1].append(node)
            stack.append((indent, node))
            continue
        attr = re.fullmatch(r' *A: android:(\w+)\(0x[\da-fA-F]+\)=(.*)', line)
        if attr:
            node = stack[-1][1]
            if attr[1] in node.attrib:
                raise ValueError(f'Ambiguous manifest attribute {attr[1]}')
            node.set(attr[1], attr[2].split(' (Raw:', 1)[0])
    apps = root.findall('manifest/application')
    if len(apps) != 1 or apps[0].get('appComponentFactory') != f'"{FACTORY}"':
        raise ValueError('Expected the WP7 application component factory')
    app = apps[0]

    def entry(kind, name, label, exported=FALSE, process=None):
        found = [e for e in app if e.tag == kind and e.get('name') == f'"{name}"']
        if (len(found) != 1 or found[0].get('exported') != exported or found[0].get('process') != process
                or found[0].get('enabled', TRUE) != TRUE):
            raise ValueError(f'Missing or misconfigured {label} component {name}')
        return found[0]

    for tag, name, process in PRIVATE:
        entry(tag, PREFIX + name, 'WP7' if name.startswith('wp7.') else 'board', process=process)
    provider = entry('provider', LAYOUT + 'Provider', 'layout')
    if provider.get('authorities') != f'"{APP_ID}.layouts"' or provider.get('grantUriPermissions') != TRUE:
        raise ValueError('Missing layout share authority or URI grants')
    receive = entry('activity', LAYOUT + 'Receive', 'layout', exported=TRUE)
    for intent in receive.findall('intent-filter'):
        if ({'"android.intent.action.VIEW"', '"android.intent.action.SEND"'} <=
                {a.get('name') for a in intent.findall('action')}
                and any(c.get('name') == '"android.intent.category.DEFAULT"' for c in intent.findall('category'))
                and any(d.get('mimeType') == '"application/vnd.abyssme.layout+json"' for d in intent.findall('data'))):
            break
    else:
        raise ValueError('Missing layout import intent filter')
    # Only component declarations are DEX requirements. Actions, permissions and metadata
    # may also use the app namespace but are not class names.
    return sorted({node.get('name')[1 + len(PREFIX):-1].replace('.', '/') for node in app
                   if node.tag in COMPONENT_TAGS and node.get('name', '').startswith('"' + PREFIX)})


def one(lines, prefix):
    values = [s[len(prefix):] for s in lines if s.startswith(prefix)]
    if len(values) != 1:
        raise ValueError(f'Expected exactly one {prefix!r} in Android build tool output')
    return values[0]


def validate(report, code, version):
    expected = dict(applicationId=APP_ID, versionCode=str(code), versionName=version, abi='arm64-v8a',
                    minSdk='29', targetSdk='34', debug=True, zipalign='-c -p 4', appComponentFactory=FACTORY)
    if (not isinstance(report, dict) or any(report.get(k) != v for k, v in expected.items()) or
            report.get('debug') is not True or
            not re.fullmatch(r'[0-9a-f]{64}', str(report.get('certificateSha256', '')))):
        raise ValueError('Unexpected joint debug APK identity, ABI, platform or certificate')
    players = report.get('platformComponents')
    if (not isinstance(players, list) or
            not all(isinstance(p, str) and re.fullmatch(r'[\w$]+(?:/[\w$]+)+', p) for p in players) or
            players != sorted(set(players)) or
            not all(name.replace('.', '/') in players for _, name, _ in PRIVATE)):
        raise ValueError('Missing or invalid Android platform component inventory')
    return report


def parse(badging, certs, code, version, tree):
    lines = badging.splitlines()
    package = one(lines, 'package: ')
    fields = re.findall(r"(\w+)='([^']*)'", package)
    if len(dict(fields)) != len(fields):
        raise ValueError('Ambiguous APK metadata')
    meta = dict(fields)
    abi = one(lines, 'native-code:').split()
    if abi != ["'arm64-v8a'"]:
        raise ValueError(f'Expected only ARM64 native code, got {abi}')
    signers = [s for s in certs.splitlines() if re.match(r'Signer #\d+ certificate SHA-256 digest:', s)]
    if len(signers) != 1:
        raise ValueError('Expected a single APK signer')
    cert = one(signers, 'Signer #1 certificate SHA-256 digest: ').strip().lower()
    report = dict(applicationId=meta.get('name'), versionCode=meta.get('versionCode'),
                  versionName=meta.get('versionName'), abi=abi[0].strip("'"),
                  minSdk=one(lines, 'sdkVersion:').strip("'"), targetSdk=one(lines, 'targetSdkVersion:').strip("'"),
                  debug=lines.count('application-debuggable') == 1, zipalign='-c -p 4', certificateSha256=cert,
                  appComponentFactory=FACTORY, platformComponents=check_manifest(tree))
    return validate(report, code, version)


def inspect(apk, element):
    # Build Tools 34.0.0. The ordinary ZIP alignment check does not test 16 KiB ELF pages.
    subprocess.check_call(['zipalign', '-c', '-p', '4', apk])
    certificates = subprocess.check_output(['apksigner', 'verify', '--print-certs', apk], text=True)
    badging = subprocess.check_output(['aapt', 'dump', 'badging', apk], text=True)
    tree = subprocess.check_output(['aapt', 'dump', 'xmltree', apk, 'AndroidManifest.xml'], text=True)
    report = parse(badging, certificates, element['versionCode'], element['versionName'], tree)
    check_webos(apk)
    return report


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description='Check webOS bridge assets in an unsigned or debug APK without Android tools.')
    cli.add_argument('--check-webos', required=True, type=Path, metavar='APK')
    args = cli.parse_args()
    try:
        check_webos(args.check_webos)
    except (OSError, BadZipFile, ValueError) as exc:
        cli.error(str(exc))
