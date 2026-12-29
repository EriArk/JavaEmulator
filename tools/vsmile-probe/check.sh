#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
set -euo pipefail
root=$(cd "$(dirname "$0")/../.." && pwd)
cd "$root"
work=$root/build/continuation-vsmile
lock=$root/build/continuation-1229
mkdir -p "$work" "$lock"
export TMPDIR=$work
ulimit -c 0
umask 077
port=$root/engines/gameking/portable/vsmile
probe=$root/tools/vsmile-probe
flags=(-std=c++17 -Wall -Wextra -Wpedantic -Werror -I"$port")
case "${1:-host}" in
    host) mode=host ;;
    sanitize)
        mode=sanitize
        flags+=(-fsanitize=address,undefined -fno-sanitize-recover=all -fno-omit-frame-pointer -no-pie)
        ;;
    *) echo "Usage: bash tools/vsmile-probe/check.sh [host|sanitize]" >&2; exit 2 ;;
esac

# Keep only one compiler or probe active and release the common lock
# between units. A hot host can resume the same command after cooling.
limited() {
    nice -n 18 flock -w 10 "$lock/cpu.lock" bash -euc '
        sensor=/sys/class/thermal/thermal_zone0/temp
        if [[ -r $sensor ]]; then
            read -r temperature < "$sensor"
            # Let a brief spike from the previous unit settle for up to
            # one second without submitting more compiler work.
            for attempt in 1 2 3 4; do
                if ((temperature < 75000)); then break; fi
                sleep 0.25
                read -r temperature < "$sensor"
            done
            if ((temperature >= 75000)); then
                echo "Deferring $1 at $temperature millidegrees. Retry after cooling." >&2
                exit 75
            fi
        fi
        exec "$@"
    ' _ "$@"
}

build=$work/$mode
mkdir -p "$build"
objects=()
for src in "$port"/{audio,cpu,io,video,vsmile}.cpp "$probe"/{units,probe}.cpp; do
    obj=$build/$(basename "$src").o
    objects+=("$obj")
    inputs=("$src" "$port"/{spg,vsmile}.h "$port/../board.h" "$probe/check.sh")
    if [[ $src == "$probe/"* ]]; then inputs+=("$probe/program.h"); fi
    for input in "${inputs[@]}"; do
        if [[ ! -f $obj || $input -nt $obj ]]; then
            limited "${CXX:-c++}" "${flags[@]}" -c "$src" -o "$obj.tmp"
            mv "$obj.tmp" "$obj"
            break
        fi
    done
done
limited "${CXX:-c++}" "${flags[@]}" "${objects[@]}" -o "$build/probe"
run=$(mktemp -d "$build/run-XXXXXXXX")
cd "$run"
printf 'Generated inputs and results in %s\n' "$run"
limited "$build/probe" "$run" create
limited "$build/probe" "$run" restore
