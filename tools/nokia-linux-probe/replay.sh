#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Keep each burst short on a shared workstation. Reopen the package and
# restore the last checkpoint in a fresh process for every slice.
set -euo pipefail
if [[ -f build/continuation-1229/environment ]]; then
    source build/continuation-1229/environment
else
    cold_job() { nice -n 18 "$@"; }
fi
out=build/continuation-nokia
inputs=${1:-"$out/inputs"}
work=$(mktemp -d "$out/replay-XXXXXXXX")
echo "Replay evidence in $work"
export TMPDIR="$PWD/$out/tmp"
for game in alien quest13; do
    end=5
    if [[ $game == quest13 ]]; then end=9; fi
    for ((i=0;i<=end;i++)); do
        cold_job python3 -B tools/nokia-linux-probe/replay.py "$inputs" "$work" "$game" "$i"
    done
done
