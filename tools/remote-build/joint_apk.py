# SPDX-License-Identifier: GPL-3.0-only
"""Confirm the packaged application identity and ABI directly from the joint debug APK."""
import re
import subprocess

APP_ID = 'io.github.eriark.abyssme.jointcheck.debug'
WP7 = 'io.github.eriark.abyssme.wp7.'
FACTORY = WP7 + 'EngineFactory'


def check_manifest(tree):
    """Read aapt dump xmltree. Keep attributes on their own element, including nested intent filters."""
    path = []
    applications = []
    components = []
    for line in tree.splitlines():
        event = re.fullmatch(r'( *)E: ([\w.-]+).*', line)
        if event:
            indent = len(event[1])
            while path and path[-1][0] >= indent:
                path.pop()
            attrs = {}
            tag = event[2]
            parent = [node[1] for node in path]
            if tag == 'application' and parent == ['manifest']:
                applications.append(attrs)
            elif parent == ['manifest', 'application'] and tag in ('activity', 'receiver'):
                components.append((tag, attrs))
            path.append((indent, tag, attrs))
            continue
        attr = re.fullmatch(r' *A: android:(appComponentFactory|name|process|exported)\(0x[\da-fA-F]+\)=(.*)', line)
        if path and attr:
            attrs = path[-1][2]
            if attr[1] in attrs:
                raise ValueError(f'Ambiguous manifest attribute {attr[1]}')
            attrs[attr[1]] = attr[2].split(' (Raw:', 1)[0]
    if len(applications) != 1 or applications[0].get('appComponentFactory') != f'"{FACTORY}"':
        raise ValueError('Expected the WP7 application component factory')
    for tag, name, process in [('activity', 'Wp7Launch', None), ('activity', 'runtime.Player', '":wp7"'),
                               ('receiver', 'Wp7Close', '":wp7"')]:
        entries = [a for kind, a in components if kind == tag and a.get('name') == f'"{WP7}{name}"']
        if (len(entries) != 1 or entries[0].get('exported') != '(type 0x12)0x0'
                or entries[0].get('process') != process):
            raise ValueError(f'Missing or misconfigured WP7 component {name}')
    return FACTORY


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
                  appComponentFactory=check_manifest(tree))
    return validate(report, code, version)


def inspect(apk, element):
    # Build Tools 34.0.0. The ordinary ZIP alignment check does not test 16 KiB ELF pages.
    subprocess.check_call(['zipalign', '-c', '-p', '4', apk])
    certificates = subprocess.check_output(['apksigner', 'verify', '--print-certs', apk], text=True)
    badging = subprocess.check_output(['aapt', 'dump', 'badging', apk], text=True)
    tree = subprocess.check_output(['aapt', 'dump', 'xmltree', apk, 'AndroidManifest.xml'], text=True)
    return parse(badging, certificates, element['versionCode'], element['versionName'], tree)
