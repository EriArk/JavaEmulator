#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Run from any directory. Host-only, no downloads, no persistent processes.
set -euo pipefail
ulimit -c 0
root=$(cd "$(dirname "$0")/../.." && pwd)
src="$root/engines/gameking/portable"
testdir="$root/tools/leapster-probe"
scratch="$root/build/continuation-leapster"
work="$scratch/test${SANITIZE:+-san}"
mkdir -p "$work"
export TMPDIR="$scratch"
lock="$root/build/continuation-1229/cpu.lock"
if [[ ! -f "$lock" ]]; then lock="$scratch/cpu.lock"; touch "$lock"; fi
job() (
    sensor=/sys/class/thermal/thermal_zone0/temp
    if [[ -r "$sensor" ]]; then
        # Leave the lock available while the machine cools.
        for attempt in 1 2 3 4; do
            read -r temp <"$sensor"
            if ((temp < 68000 || attempt == 4)); then break; fi
            sleep 1
        done
        if ((temp >= 68000)); then echo "Cooling needed ($temp)" >&2; exit 75; fi
    fi
    flock -w 45 8 || exit 75
    if [[ -r "$sensor" ]]; then
        read -r temp <"$sensor"
        if ((temp >= 68000)); then echo "Cooling needed ($temp)" >&2; exit 75; fi
        echo "$temp  ${1##*/} ${2:-}"
    fi
    nice -n 18 "$@"
) 8<"$lock"

cxx=${CXX:-c++}
flags=(-std=c++17 -Wall -Wextra -Wpedantic -Werror -O1 -I"$src")
if [[ -n ${SANITIZE:-} ]]; then
    flags+=(-O0 -fsanitize=undefined,address -fno-sanitize-recover=all -fno-omit-frame-pointer -no-pie)
fi
objects=()
compile() {
    local path=$1 obj="$work/$(basename "$1" .cpp).o"
    local headers=("$src/board.h" "$src/leapster/"*.h)
    if [[ "$path" == "$testdir/"* ]]; then headers+=("$testdir/program.h"); fi
    for file in "$path" "${headers[@]}" "$testdir/check.sh"; do
        if [[ ! -f "$obj" || "$file" -nt "$obj" ]]; then
            echo "Compiling ${path##*/}"
            job "$cxx" "${flags[@]}" -c "$path" -o "$obj.tmp"
            mv "$obj.tmp" "$obj"
            break
        fi
    done
    objects+=("$obj")
}
for unit in cpu io audio flash storage leapster; do compile "$src/leapster/$unit.cpp"; done
if [[ $# == 0 ]]; then
    compile "$testdir/check.cpp"
    compile "$testdir/components.cpp"
    exe="$work/check"
else
    compile "$testdir/player.cpp"
    exe="$work/player"
fi
for obj in "${objects[@]}"; do
    if [[ ! -x "$exe" || "$obj" -nt "$exe" ]]; then
        job "$cxx" "${flags[@]}" "${objects[@]}" -lz -o "$exe.tmp"
        mv "$exe.tmp" "$exe"
        break
    fi
done
if [[ $# == 0 ]]; then
    cd "$(mktemp -d "$work/run-XXXXXXXX")"
    echo "$PWD"
    job "$exe" create
    job "$exe" replay
else
    job "$exe" "$@"
fi
