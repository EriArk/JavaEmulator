#!/bin/sh
# Usage: sh build.sh TOUCHHLE_CHECKOUT COMMON_SDK OUTPUT_IPA [touch]
set -eu
src=$(realpath "$1")
sdk=$(realpath "$2")
out=$(realpath -m "$3")
here=$(dirname "$(realpath "$0")")
fixture=${4:-compatibility}
case "$fixture" in compatibility|touch) ;; *) exit 2 ;; esac
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
app="$work/Payload/Compatibility.app"
mkdir -p "$app"
clang -target armv7-apple-ios3.0 -marm -fno-stack-protector -nodefaultlibs \
    -Wl,-U,___CFConstantStringClassReference,-U,_kCFAbsoluteTimeIntervalSince1970 \
    -Wl,-U,_NSKeyValueChangeKindKey,-U,_NSKeyValueChangeNewKey \
    '-Wl,-U,_OBJC_CLASS_$_NSOperation,-U,_OBJC_METACLASS_$_NSOperation,-U,_OBJC_CLASS_$_NSOperationQueue' \
    '-Wl,-U,_OBJC_CLASS_$_CAGradientLayer,-U,_OBJC_CLASS_$_NSURLConnection,-U,_OBJC_CLASS_$_NSURLRequest' \
    -B"$sdk/usr/bin" --sysroot="$sdk" -I"$src/tests/TestApp_source" \
    "$here/$fixture.m" -lSystem -lobjc -framework Foundation -framework UIKit \
    -framework QuartzCore -framework CoreLocation -framework CoreFoundation -framework CoreGraphics \
    -o "$app/Compatibility"
python3 - "$app" "$out" "$fixture" <<'PY'
import pathlib, plistlib, struct, sys, wave, zipfile, zlib
app = pathlib.Path(sys.argv[1])
(app / "Info.plist").write_bytes(plistlib.dumps(dict(
    CFBundleExecutable="Compatibility", CFBundleName="Compatibility",
    CFBundleIdentifier="art.abysstail.runtimecheck" + (".touch" if sys.argv[3] == "touch" else ""), CFBundleVersion="1",
    CFBundlePackageType="APPL", MinimumOSVersion="3.0")))
with wave.open(str(app / "sample.wav"), "wb") as wav:
    wav.setparams((1, 2, 22050, 0, "NONE", ""))
    wav.writeframes(struct.pack("<hhh", -7, 0, 1234))
def chunk(tag, data):
    return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data))
header = struct.pack(">IIBBBBB", 1, 1, 8, 2, 0, 0, 0)
for name, pixel in [("frame.png", b"\xff\0\0"), ("other.png", b"\0\xff\0")]:
    (app / name).write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
    + chunk(b"IDAT", zlib.compress(b"\0" + pixel)) + chunk(b"IEND", b""))
with zipfile.ZipFile(sys.argv[2], "w") as archive:
    for path in sorted(app.iterdir()):
        archive.write(path, path.relative_to(app.parent.parent))
PY
