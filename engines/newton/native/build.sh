#!/bin/sh
# Run with CXX set to the NDK arm64 clang++. Inputs must match the pinned upstream Android APK.
set -eu
core=$1
cdcl=$2
libs=$3
out=$4
mkdir -p "$out"
cat > "$out/EinsteinGeneratedConfig.h" <<END
#define HAVE_PTY 0
#define HAVE_SOCKETS 1
#define HAVE_COREAUDIO 0
#define HAVE_PULSEAUDIO 0
#define HAVE_WAVEOUT 0
#define HAVE_LIBFFI 0
#define EINSTEIN_SHARED_LIBRARY_SUFFIX ".so"
END
"$CXX" -std=c++20 -O2 -fPIC -shared -DEINSTEIN_HAVE_GENERATED_CONFIG -DTARGET_UI_SDL=1 -I"$core" -I"$cdcl" -I"$out" \
    "$(dirname "$0")/guest.cpp" -L"$libs" -leinstein -llog -Wl,-z,max-page-size=16384 -o "$out/libabyssnewton.so"
