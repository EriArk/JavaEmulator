#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# snapshot REPO NEW_DIR is light. run SNAPSHOT_SHA256 is for the isolated Linux builder only.
set -euo pipefail
umask 077
input_rev=8debde73cde971fd5c702cd60258174ec17bf191
image=sha256:3db4b8e3035901252417131a8aa695ba0a9bbcdbe8490d9fcd4e58f7814e7c3d
here=$(cd -- "$(dirname -- "$0")" && pwd -P)
fail() { echo "$*" >&2; exit 2; }

# No worktree copy, remote fetch, release files, existing build/ or .git in /work.
snapshot() {
    local rev
    rev=$(git --no-replace-objects -C "$1" rev-parse --verify 'HEAD^{commit}')
    [[ $rev =~ ^[a-f0-9]{40}$ ]] || fail 'Expected a fixed Git revision'
    mkdir -m700 -- "$2"
    GIT_ALLOW_PROTOCOL= GIT_NO_LAZY_FETCH=1 git --no-replace-objects -C "$1" archive "$rev" -- \
        tools/remote-build/{Dockerfile,Dockerfile.portable,portable-rust.sha256,platform-archives.sha256,iphone-pair.sh,iphone_pair.py,iphone_link.py,iphone_candidate.py,restore_platform.py,verify_platform.py} \
        tools/portable-distribution/ndk.py tools/iphone-probe/{cargo-inputs.sha256,cargo_cache.py,cargo_graph.py} \
        engines/boards/{kit,runtime,support}.py engines/thumby/{prepare.py,rp2040.sources} \
        engines/{picopad/runtime-files.sha256,symbian/source-lock.json} \
        engines/iphone/{arguments,compatibility,sdl-host,dynarmic,armv7,arm64-halt,playback,display,opensl-pause,openal-archive}.patch \
        engines/iphone/{android_host.rs,build-sdl.sh,build-core.sh,offline.py,prepare.py} \
        engines/iphone/tests/{check_sdl_rebuild.py,SdlHostCheck.java} \
        engines/iphone/host/io/github/eriark/abyssme/iphone/Iphone{Activity,Library}.java \
        app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldActivity.java |
        tar -xf - -C "$2"
    printf '%s\n' "$rev" >"$2/revision"
}

manifest() {
    (cd "$1" && find . -type f -print0 | LC_ALL=C sort -z | xargs -0 sha256sum)
}
if [[ $# == 3 && $1 == snapshot ]]; then
    snapshot "$2" "$3"
    manifest "$3" | sha256sum
    exit
fi
[[ $# == 2 && $1 == run && $2 =~ ^[a-f0-9]{64}$ && $(id -u) != 0 ]] ||
    fail 'Expected snapshot REPO NEW_DIR or (builder only) run SNAPSHOT_SHA256'
root=$HOME/abyssme-build
pins=$root/sources/iphone-16k/$input_rev
src=$root/sources/iphone-16k/snapshots/$2
[[ -d $src && $(realpath -e "$src") == "$src" && $here == "$src/tools/remote-build" ]] ||
    fail 'Run the launcher from its immutable snapshot'
[[ $(realpath -e "$pins") == "$pins" && ! -L "$root/build.lock" ]] || fail "Missing or linked input root: $pins"
exec 9>>"$root/build.lock"
flock -n 9 || fail 'Builder busy'
mounts=()
for name in AbyssME-0.8.0-beta.1-platform-sources.zip platform-inputs.zip 12-src_external_ext-boost.zip templates cargo; do
    p=$pins/$name
    [[ ! -L $p && ( ( $name == *.zip && -f $p ) || ( $name != *.zip && -d $p ) ) ]] ||
        fail "Missing, linked or wrong input type: $name"
    mounts+=(--mount "type=bind,src=$p,dst=/sources/$name,readonly")
done
# Require the reviewed warm portable image by ID. Do not build or pull an image.
[[ $(docker image inspect --format '{{.Id}} {{.Os}}/{{.Architecture}}' "$image") == "$image linux/amd64" ]] ||
    fail 'Missing or unexpected portable image'
job=$(mktemp -d "$root/iphone-16k.XXXXXXXX")
echo "Retain $job"
mkdir "$job"/{cache,tmp,out}
cp -R -P -- "$src" "$job/work"
[[ -z $(find "$job/work" ! -type f ! -type d -print -quit) ]] || fail 'Linked or special snapshot member'
manifest "$job/work" > "$job/work.sha256"
echo "$2  $job/work.sha256" | sha256sum --quiet -c - || fail 'Snapshot does not match reviewed files'
cmp -s "$0" "$job/work/tools/remote-build/iphone-pair.sh" || fail 'Unexpected launcher'
rev=$(cat "$job/work/revision")
[[ $rev =~ ^[a-f0-9]{40}$ ]] || fail 'Unexpected snapshot revision'
printf '%s\n' "$rev" "$image" "$input_rev" "$2" > "$job/builder.txt"
awk '/^MemAvailable:/ && $2 >= 4608000 {ok=1} END {exit !ok}' /proc/meminfo || fail 'Insufficient host memory'
docker run --rm --pull=never --network none --cpus=1 --cpu-shares=128 --memory=4g --memory-swap=4g \
    --pids-limit=512 --cap-drop=ALL --security-opt=no-new-privileges --read-only --user "$(id -u):$(id -g)" \
    -v "$job/work:/work:ro" -w /work -v "$job/cache:/cache" -v "$job/tmp:/tmp" -v "$job/out:/out" \
    "${mounts[@]}" --entrypoint /usr/bin/python3 "$image" -B tools/remote-build/iphone_pair.py build \
    > "$job/build.log" 2>&1 || fail "Stopped. See $job/build.log"
(cd "$job"
    sha256sum builder.txt work.sha256 build.log out/evidence/*
    find out/candidate -type f -print0 | LC_ALL=C sort -z | xargs -0 sha256sum
) > "$job/SHA256SUMS"
echo "Pair checks passed. Retain $job, including /out/touchHLE and /out/candidate."
