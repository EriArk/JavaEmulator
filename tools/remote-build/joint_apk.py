# SPDX-License-Identifier: GPL-3.0-only
"""Confirm the packaged application identity and ABI directly from the joint debug APK."""
import re
import subprocess

APP_ID = 'io.github.eriark.abyssme.jointcheck.debug'


def one(lines, prefix):
    values = [s[len(prefix):] for s in lines if s.startswith(prefix)]
    if len(values) != 1:
        raise ValueError(f'Expected exactly one {prefix!r} in Android build tool output')
    return values[0]


def validate(report, code, version):
    expected = dict(applicationId=APP_ID, versionCode=str(code), versionName=version, abi='arm64-v8a',
                    minSdk='29', targetSdk='34', debug=True, zipalign='-c -p 4')
    if (not isinstance(report, dict) or any(report.get(k) != v for k, v in expected.items()) or
            report.get('debug') is not True or
            not re.fullmatch(r'[0-9a-f]{64}', str(report.get('certificateSha256', '')))):
        raise ValueError('Unexpected joint debug APK identity, ABI, platform or certificate')
    return report


def parse(badging, certs, code, version):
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
                  debug=lines.count('application-debuggable') == 1, zipalign='-c -p 4', certificateSha256=cert)
    return validate(report, code, version)


def inspect(apk, element):
    # Build Tools 34.0.0. The ordinary ZIP alignment check does not test 16 KiB ELF pages.
    subprocess.check_call(['zipalign', '-c', '-p', '4', apk])
    certificates = subprocess.check_output(['apksigner', 'verify', '--print-certs', apk], text=True)
    badging = subprocess.check_output(['aapt', 'dump', 'badging', apk], text=True)
    return parse(badging, certificates, element['versionCode'], element['versionName'])
