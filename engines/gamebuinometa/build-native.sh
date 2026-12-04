#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -eu
src=$(realpath "${1:?gm0 checkout at 152ebe5c5021450c2b20f771b493312c68d03adc}")
out=$(realpath -m "${2:?arm64-v8a output directory}")
here=$(cd "$(dirname "$0")" && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
# Use Android presentation, audio and sector persistence instead of the upstream desktop frontend.
python3 - "$src/gm0.c" "$tmp/gm0.c" <<'PY'
from pathlib import Path
import hashlib,sys
source=Path(sys.argv[1]).read_bytes()
if hashlib.sha256(source).hexdigest() != "bb7178e9c9472c2088ddc5d37db4eab22476c0aa183d16f23246be041f872aa7":
 raise ValueError("Use the documented gm0 revision")
s=source.decode()
def subst(old,new):
 global s
 if s.count(old)!=1: raise ValueError(old)
 s=s.replace(old,new)
subst('static void lcd_put_pixel(uint16_t p) {','static unsigned meta_pixels;\nstatic void lcd_put_pixel(uint16_t p) {\n    meta_pixels++;')
subst('if (card && sd_writeBuf[0] == 0xfe)', 'if (card && (uint32_t)sd_writeLba < sd_card_size()/512 && sd_writeBuf[0] == 0xfe)')
subst('sd_write_persist(sd_writeLba, card + (size_t)sd_writeLba * 512);','meta_store_sector(sd_writeLba, card + (size_t)sd_writeLba * 512);')
subst('static void sd_process(uint8_t v)', 'static void meta_store_sector(uint32_t, const uint8_t *);\nstatic void sd_process(uint8_t v)')
# This frontend instantiates only the META board.
import re
s=s.replace('static int emuTarget = TGT_META;', 'static const int emuTarget = TGT_META;')
s=re.sub(r'(?<!int )emuTarget\s*=\s*TGT_\w+;', '(void)0;', s)
Path(sys.argv[2]).write_text(s)
PY
module=gamebuinometa
board_flags=()
if [[ ${3:-} == tinyarcade ]]; then
    module=tinyarcade
    python3 "$here/../tinyarcade/native/prepare.py" "$tmp/gm0.c"
    board_flags=(-DABYSS_TINY_ARCADE -I"$here/../tinyarcade/native")
fi
cc="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang"
mkdir -p "$out"
"$cc" -O3 -fPIC -ffunction-sections -fdata-sections -DEMU_NODE_HEADLESS "${board_flags[@]}" -I"$tmp" -I"$src" -I"$SDL_HEADERS" -shared -Wl,--gc-sections,-z,defs,-z,max-page-size=16384 -fvisibility=hidden "$here/native/machine.c" "$here/native/frontend.c" -o "$out/libabyss${module}.so" -laaudio -llog -lm
