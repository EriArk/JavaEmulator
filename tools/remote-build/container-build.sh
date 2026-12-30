#!/usr/bin/env bash
set -euo pipefail
mode=${1:?Expected unsigned or debug}
target=${2:-combined}
pins=()
case "$target" in
  combined|platform)
    engine=(-PsymbianRelease=true -PsymbianSourceDir=/sources/symbian)
    build_dir=symbian-release
    if [[ "$target" == platform ]]; then
      engine+=(-PplatformRelease=true)
      pins=("${3:?Expected inputs SHA-256}" "${4:?Expected sources SHA-256}")
    fi ;;
  armv7) engine=(-Parmv7=true); build_dir=armv7 ;;
  pmb)
    [[ "$mode" == debug && $# == 3 && ${3:-} =~ ^[0-9a-f]{64}$ ]] || exit 2
    pins=("$3")
    engine=(-Ppmb887xProbe=true -PpmbCore=portable)
    build_dir=. ;;
  portable|joint)
    [[ "$mode" == debug && ${3:-} =~ ^[0-9a-f]{64}$ ]] || exit 2
    if [[ "$target" == joint ]]; then
      [[ $# == 5 && ${4:-} =~ ^[0-9a-f]{64}$ && ${5:-} =~ ^[0-9a-f]{64}$ ]] || exit 2
      pins=("$3" "$4" "$5")
    else
      [[ $# == 3 ]] || exit 2
      pins=("$3")
    fi
    engine=(-PpicosystemProbe=true -PpicosystemCore=portable
            -PgamekingProbe=true -PgamekingCore=portable
            -Pgp32Probe=true -Pgp32Core=portable -PmreProbe=true -PmreCore=portable
            -PgamebuinometaProbe=true -PgamebuinometaCore=portable
            -PtinyarcadeProbe=true -PtinyarcadeCore=portable
            -Pgp2xProbe=true -Pgp2xCore=portable -PnokiaCore=portable -PmotoCore=portable
            -PzodiacProbe=true -PzodiacCore=portable
            -PnokiageosProbe=true -PgeosCore=portable
            -Pwp7Probe=true -Pwp7Core=portable
            -PgizmondoProbe=true -PwinceCore=portable
            -PexenProbe=true -PexenCore=portable
            -PzaurusProbe=true -PzaurusCore=portable -PdidjProbe=true -PdidjCore=portable
            -PbadaProbe=true -PbadaCore=osp)
    build_dir=.
    if [[ "$target" == joint ]]; then
      engine+=(-PportablePreview=true -PsymbianRelease=true -PsymbianSourceDir=/sources/symbian)
      build_dir=symbian-release
    fi ;;
  *) echo 'Expected combined, platform, portable, joint, pmb or armv7 target' >&2; exit 2 ;;
esac
case "$mode" in
  unsigned) variant=Release; extra=(-PunsignedRelease=true); guard=(:app:verifyProductionApks) ;;
  debug) variant=Debug; extra=(); guard=() ;;
  *) echo 'Expected unsigned or debug' >&2; exit 2 ;;
esac
if [[ "$target" == joint ]]; then umask 077; fi
test ! -e keystore.properties || { echo 'Signing configuration must not enter the builder' >&2; exit 2; }
mkdir -p "$HOME" "$GRADLE_USER_HOME" /out
# Java resolves UID 1000 through /etc/passwd, independently of the HOME variable.
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Duser.home=$HOME -Djava.io.tmpdir=/tmp"
export ANDROID_USER_HOME="$HOME/.android"
revision=$(git rev-parse HEAD)
test -z "$(git status --porcelain --untracked-files=normal)" || { echo 'Source checkout is dirty' >&2; exit 2; }
if [[ "$target" == platform ]]; then
  python3 -B tools/remote-build/restore_platform.py /sources "${pins[@]}"
fi
if [[ "$target" == portable || "$target" == joint ]]; then
  export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358"
  if [[ "$target" == joint ]]; then
    python3 -B tools/remote-build/joint.py restore /sources "${pins[0]}" "${pins[1]}" /sources/portable-kit.zip "${pins[2]}"
    python3 -B tools/remote-build/test_joint.py
    python3 -B tools/test_restore_symbian_sources.py
    bash tools/remote-build/verify-build-guards.sh
  else
    python3 -B tools/remote-build/portable_kit.py restore /sources/portable-kit.zip "${pins[0]}"
  fi
  python3 -B tools/test_portable_cores.py
  bash tools/remote-build/build-portable.sh
  # Compile the instrumentation code even though this builder has no device.
  extra+=(:app:compileFdroidDebugAndroidTestJavaWithJavac)
elif [[ "$target" == pmb ]]; then
  # A fresh checkout must not contain artifacts from a previous private run.
  [[ ! -e build && ! -L build ]]
  python3 -B tools/pmb887x-probe/receipt.py verify /sources/pmb-stage /out/PMB-BUILD.json "${pins[0]}"
  mkdir build
  cp -a /sources/pmb-stage build/pmb887x-portable
  python3 -B tools/portable_cores.py verify --staged --core pmb887x
elif [[ "$target" != armv7 ]]; then
  python3 tools/test_restore_symbian_sources.py
  bash tools/remote-build/verify-build-guards.sh
else
  bash tools/remote-build/verify-armv7-guards.sh /out
fi
bash ./gradlew --no-daemon --console=plain --max-workers=1 \
  '-Dorg.gradle.jvmargs=-Xmx1536m -XX:MaxMetaspaceSize=512m -Djava.io.tmpdir=/tmp' \
  "${engine[@]}" -PnativeBuildJobs=1 \
  "${extra[@]}" ":app:assembleFdroid${variant}" "${guard[@]}" \
  :app:testFdroidDebugUnitTest --rerun :dexlib:testDebugUnitTest --rerun
python3 - "$mode" "$revision" "$target" "$build_dir" "${pins[@]}" <<'PY'
import hashlib, json, pathlib, shutil, subprocess, sys, xml.etree.ElementTree as ET
mode, revision, target_name, build_dir, *pins = sys.argv[1:]
base = pathlib.Path("app/build") / build_dir
variant = 'release' if mode == 'unsigned' else 'debug'
folder = base / 'outputs/apk/fdroid' / variant
meta = json.loads((folder / 'output-metadata.json').read_text())
assert len(meta['elements']) == 1
source = folder / meta['elements'][0]['outputFile']
provenance = {}
if target_name == 'platform':
    subprocess.run([sys.executable, '-B', 'tools/remote-build/verify_platform.py',
                    '--inputs', '/sources/platform-inputs.zip', '--inputs-sha256', pins[0],
                    '--apk', source], check=True)
    provenance = dict(platformInputsSha256=pins[0], platformSourcesSha256=pins[1])
elif target_name in ('portable', 'joint', 'pmb'):
    config_dir = base / 'generated/source/buildConfig'
    configs = [path for path in config_dir.glob('**/ru/playsoftware/j2meloader/BuildConfig.java')
               if path.relative_to(config_dir).parts[:-4] in (('fdroid', 'debug'), ('fdroidDebug',))]
    if len(configs) != 1:
        raise ValueError(f'Expected a single F-Droid debug BuildConfig, found {configs}')
    pmb = target_name == 'pmb'
    if target_name == 'joint':
        sys.path.insert(0, 'tools/remote-build')
        import joint_apk
        if meta['applicationId'] != joint_apk.APP_ID:
            raise ValueError('Unexpected integration preview application ID')
        provenance['android'] = joint_apk.inspect(source, meta['elements'][0])
        subprocess.run([sys.executable, '-B', 'tools/remote-build/joint.py', 'verify',
                        '--inputs', '/sources/platform-inputs.zip', '--inputs-sha256', pins[0],
                        '--apk', source, '--config', configs[0], '--symbian', '/sources/symbian',
                        *('--component=' + name for name in provenance['android']['platformComponents'])], check=True)
        provenance.update(platformInputsSha256=pins[0], platformSourcesSha256=pins[1])
    else:
        flag = '--pmb-config' if pmb else '--config'
        subprocess.run([sys.executable, '-B', 'tools/portable_matrix.py', flag, configs[0]], check=True)
        subset = ['--core', 'pmb887x'] if pmb else []
        subprocess.run([sys.executable, '-B', 'tools/portable_cores.py', 'verify', *subset, '--apk', source], check=True)
    if pmb:
        subprocess.run([sys.executable, '-B', 'tools/pmb887x-probe/receipt.py', 'verify',
                        'build/pmb887x-portable', '/out/PMB-BUILD.json', pins[0]], check=True)
        receipt = pathlib.Path('/out/PMB-BUILD.json')
        provenance = dict(pmbSourcesSha256=pins[0], pmbBuildSha256=hashlib.sha256(receipt.read_bytes()).hexdigest())
    else:
        links = pathlib.Path('/out/NDK-LINKS.json')
        subprocess.run([sys.executable, '-B', 'tools/portable-distribution/ndk.py', 'verify',
                        source, links, pins[-1]], check=True)
        provenance.update(portableKitSha256=pins[-1], ndkLinksSha256=hashlib.sha256(links.read_bytes()).hexdigest())
target = pathlib.Path('/out') / source.name
shutil.copy2(source, target)
mapping = base / 'outputs/mapping/fdroidRelease/mapping.txt'
if mode == 'unsigned':
    assert mapping.is_file(), 'Missing release deobfuscation mapping'
    shutil.copy2(mapping, pathlib.Path('/out/mapping.txt'))
counts = dict(tests=0, failures=0, errors=0, skipped=0)
for folder in (base / 'test-results/testFdroidDebugUnitTest',
               'dexlib/build/test-results/testDebugUnitTest'):
    reports = list(pathlib.Path(folder).glob('TEST-*.xml'))
    assert reports, folder
    for report in reports:
        root = ET.parse(report).getroot()
        for name in counts:
            counts[name] += int(root.attrib.get(name, 0))
        shutil.copy2(report, pathlib.Path('/out') / report.name)
assert counts['tests'] and not counts['failures'] and not counts['errors']
digest = hashlib.sha256(target.read_bytes()).hexdigest()
pathlib.Path('/out/SHA256SUMS.txt').write_text(f'{digest}  {target.name}\n')
pathlib.Path('/out/BUILD-INFO.json').write_text(json.dumps(dict(
    revision=revision, mode=mode, target=target_name, apk=target.name, sha256=digest,
    applicationId=meta['applicationId'], version=meta['elements'][0]['versionName'],
    versionCode=meta['elements'][0]['versionCode'], size=target.stat().st_size,
    tests=counts, device_tested=False, production_signed=False, **provenance), indent=2) + '\n')
print(json.dumps(counts))
PY
