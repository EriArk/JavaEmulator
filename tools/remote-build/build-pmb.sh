#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Called by run.sh under the normal server lock. Keep all Linux objects and
# build reports in a separate per-run directory for subsequent source review.
set -euo pipefail
[[ $# == 5 && $3 =~ ^[0-9a-f]{64}$ ]] || exit 2
repo=$1
archive=$2
pin=$3
work=$4
out=$5
[[ -d $repo && ! -L $repo && -d $out && ! -L $out && -f $archive && ! -L $archive ]]
[[ -d $work && ! -L $work && -z $(find "$work" -mindepth 1 -print -quit) ]]
[[ ! -e $out/PMB-BUILD.json && ! -e $out/PMB-IMAGE-ID.txt ]]
[[ $(sha256sum < "$archive") == "$pin  -" ]] || { echo 'Wrong Siemens archive digest' >&2; exit 2; }
image=abyssme-builder:pmb-linux-trixie-20261230
docker build -t "$image" - < "$repo/engines/pmb887x/portable/Dockerfile"
id=$(docker image inspect "$image" --format '{{.Id}}')
[[ $id =~ ^sha256:[0-9a-f]{64}$ ]] || exit 2
printf '%s\n' "$id" > "$out/PMB-IMAGE-ID.txt"
mkdir "$work/tmp"
docker run --rm --name abyssme-pmb-run --cpus=1 --memory=4g --memory-swap=4g \
  --pids-limit=512 --cap-drop=ALL --security-opt=no-new-privileges --read-only --network=none \
  --user "$(id -u):$(id -g)" --workdir /work --env TMPDIR=/work/tmp \
  -v "$repo:/src:ro" -v "$archive:/pmb-sources.zip:ro" -v "$work:/work" \
  "$id" sh -ec '
    sh /src/engines/pmb887x/portable/build.sh /pmb-sources.zip "$1"
    python3 -B /src/tools/pmb887x-probe/receipt.py create /work "$1" "$2"
  ' _ "$pin" "$id" 2>&1 | tee "$out/pmb-build.log"
[[ -f $work/PMB-BUILD.json && ! -L $work/PMB-BUILD.json ]]
cp "$work/PMB-BUILD.json" "$out/"
