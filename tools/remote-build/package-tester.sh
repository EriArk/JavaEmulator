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
signer=${ABYSSME_TEST_SIGNER:?Configure the isolated tester signing command}
[[ "$signer" = /* && -f "$signer" && -x "$signer" ]]
expected=423f8da5052f68305da02b329b7b67aafb8294bcdd08c6c1f4997a9779bca2db
output="$ABYSSME_ARTIFACTS/AbyssME-testers-arm64.apk"
engines="$(dirname "$0")/../../engines"

verify_tester_runtimes() {
    python3 -B "$engines/symbian/runtime_assets.py" "$1"
    python3 -B "$engines/boards/runtime.py" verify --apk "$1"
}

"$bt/aapt" dump badging "$input" > "$ABYSSME_EVIDENCE/badging.txt"
grep -Fq "package: name='io.github.eriark.abyssme.app.dingoocheck.debug' " "$ABYSSME_EVIDENCE/badging.txt"
grep -Fxq "native-code: 'arm64-v8a'" "$ABYSSME_EVIDENCE/badging.txt"
feed=()
if [[ -n ${ABYSSME_TEST_FEED_FILE:-} ]]; then
    [[ "$ABYSSME_TEST_FEED_FILE" = /* && -f "$ABYSSME_TEST_FEED_FILE" ]]
    feed=(--feed-file "$ABYSSME_TEST_FEED_FILE")
fi
python3 -B "$(dirname "$0")/verify_tester.py" --for-signing "${feed[@]}" "$input" > "$ABYSSME_EVIDENCE/tester-platforms.tsv"
verify_tester_runtimes "$input"
"$bt/zipalign" -f -p 4 "$input" aligned.apk
"$signer" "$PWD/aligned.apk" "$output"
"$bt/apksigner" verify --verbose --print-certs "$output" > "$ABYSSME_EVIDENCE/certificate.txt"
grep -Fxq "Number of signers: 1" "$ABYSSME_EVIDENCE/certificate.txt"
grep -Fxq "Signer #1 certificate SHA-256 digest: $expected" "$ABYSSME_EVIDENCE/certificate.txt"
"$bt/zipalign" -c -p 4 "$output"
"$bt/aapt" dump badging "$output" | cmp - "$ABYSSME_EVIDENCE/badging.txt"
python3 -B "$(dirname "$0")/verify_tester.py" --for-signing "${feed[@]}" "$output" | cmp - "$ABYSSME_EVIDENCE/tester-platforms.tsv"
verify_tester_runtimes "$output"
(cd "$ABYSSME_ARTIFACTS" && sha256sum "$(basename "$output")") > "$ABYSSME_EVIDENCE/SHA256SUMS"
