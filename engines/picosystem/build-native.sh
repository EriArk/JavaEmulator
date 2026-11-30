#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -eu
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}" "${SDL_HEADERS:?Set SDL_HEADERS to SDL2 headers}"
src=$(realpath "${1:?Supply pinned DERP checkout}")
out=$(realpath -m "${2:?Supply arm64-v8a output directory}")
module=$(cd "$(dirname "$0")" && pwd)
mkdir -p "$out"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cd "$tmp"
# Notify the host when the panel transfer reaches the end of the selected display window.
python3 - "$src" <<'PY'
from pathlib import Path
import sys,re
s=(Path(sys.argv[1])/'minsdl/board/PicoSystem.cpp').read_text()
s,n=re.subn(r'if\(screenDataOffY\+\+ == windowMaxY\)\s+screenDataOffY = windowMinY;', 'if(screenDataOffY++ == windowMaxY) { screenDataOffY = windowMinY; picoWindowCompleted(); }',s)
if n!=2:raise SystemExit('Unexpected DERP board revision')
# The emulated panel is 240 pixels wide even if guest commands select a larger window.
s=s.replace('windowMinX = start;', 'windowMinX = std::min(start, 239);').replace('windowMaxX = end;', 'windowMaxX = std::clamp(end, int(windowMinX), 239);')
s=s.replace('windowMinY = start;', 'windowMinY = std::min(start, 239);').replace('windowMaxY = end;', 'windowMaxY = std::clamp(end, int(windowMinY), 239);')
s=s.replace('screenData[offset++] =', 'if (offset < 240 * 240) screenData[offset++] =')
s=s.replace('if(screenDataOffX++ == windowMaxX)', 'if(screenDataOffX++ >= windowMaxX)')
mem=(Path(sys.argv[1])/'core/MemoryBus.cpp').read_text()
mem=mem.replace('qspiFlash[flashAddr + (flashCmdOff - 4)]', 'qspiFlash[(flashAddr + (flashCmdOff - 4)) & 0xffffff]')
mem=mem.replace('qspiFlash + flashAddr, 0xFF, 4 * 1024', 'qspiFlash + (flashAddr & 0xfff000), 0xFF, 4 * 1024')
Path('MemoryBus.cpp').write_text(mem)
Path('PicoSystem.cpp').write_text('void picoWindowCompleted();\n'+s)
PY
bin="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
cc="$bin/aarch64-linux-android29-clang"
cxx="$cc++"
inc=(-I"$src/core" -I"$src/minsdl" -I"$src/minsdl/board" -I"$SDL_HEADERS" -I"$src/usbip-server" -I"$src/pico-sdk/src/rp2040/hardware_regs/include" -I"$src/pico-sdk/src/rp2040/hardware_structs/include")
for unit in "$src"/core/*.cpp PicoSystem.cpp "$module/native/machine.cpp"; do
    if [ "$(basename "$unit")" = MemoryBus.cpp ]; then unit=MemoryBus.cpp; fi
    "$cxx" -O3 -DNDEBUG -fPIC -std=c++17 -include sys/time.h "${inc[@]}" -c "$unit" -o "$(basename "$unit").o"
done
"$cc" -O2 -fPIC -c "$src/usbip-server/usbip.c" -o usbip.o
"$cc" -O2 -fPIC -c "$module/native/frontend.c" -o frontend.o
"$cxx" -shared -static-libstdc++ -Wl,-z,defs,-z,max-page-size=16384 -o "$out/libabysspicosystem.so" ./*.o -laaudio -llog
"$bin/llvm-strip" --strip-unneeded "$out/libabysspicosystem.so"
