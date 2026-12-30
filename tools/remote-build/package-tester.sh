#!/usr/bin/env bash
# Package an already curated combined debug APK on the Linux workstation.
set -euo pipefail
if [[ ${1:-} != --worker ]]; then
    [[ $# == 1 && -f $1 ]] || { echo "Usage: $0 prepared-tester.apk" >&2; exit 2; }
    here=$(cd "$(dirname "$0")" && pwd)
    exec python3 "$here/test-build.py" -- bash "$here/package-tester.sh" --worker "$(realpath "$1")"
fi

input=${2:?Missing prepared tester APK}
host_tools="$HOME/.cache/abyssme-local/host-tools"
bt=${ANDROID_BUILD_TOOLS:-"$host_tools/build-tools-34"}
export JAVA_HOME=${JAVA_HOME:-"$host_tools/jdk21"}
export PATH="$JAVA_HOME/bin:$PATH"
keystore=${ABYSSME_TEST_KEYSTORE:-"$HOME/.cache/abyssme-local/cache/home/.android/debug.keystore"}
expected=b66b26fbdf717e14106fec613c63feaa2042d711234daf9e01b6d4b0f0ab84a8
output="$ABYSSME_ARTIFACTS/AbyssME-testers-arm64.apk"

"$bt/aapt" dump badging "$input" > "$ABYSSME_EVIDENCE/badging.txt"
grep -q "^package: name='io.github.eriark.abyssme.dingoocheck.debug'" "$ABYSSME_EVIDENCE/badging.txt"
python3 -B "$(dirname "$0")/verify_tester.py" "$input" > "$ABYSSME_EVIDENCE/tester-platforms.tsv"
python3 -B "$(dirname "$0")/../../engines/symbian/runtime_assets.py" "$input"
"$bt/zipalign" -f -p 4 "$input" aligned.apk
"$bt/apksigner" sign --v4-signing-enabled false --ks "$keystore" --ks-key-alias androiddebugkey \
    --ks-pass pass:android --key-pass pass:android --out "$output" aligned.apk
"$bt/apksigner" verify --print-certs "$output" > "$ABYSSME_EVIDENCE/certificate.txt"
grep -Fxq "Signer #1 certificate SHA-256 digest: $expected" "$ABYSSME_EVIDENCE/certificate.txt"
"$bt/zipalign" -c -p 4 "$output"
(cd "$ABYSSME_ARTIFACTS" && sha256sum "$(basename "$output")") > "$ABYSSME_EVIDENCE/SHA256SUMS"
