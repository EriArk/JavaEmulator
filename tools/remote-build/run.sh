#!/usr/bin/env bash
set -euo pipefail
revision=${1:?Pass a full committed revision}
mode=${2:-unsigned}
target=${3:-combined}
[[ "$revision" =~ ^[0-9a-f]{40}$ ]] || { echo 'Expected full Git SHA' >&2; exit 2; }
[[ "$mode" == unsigned || "$mode" == debug ]] || exit 2
pins=()
warm=false
pull_options=()
base_image=abyssme-builder:android34-jdk21-v1
portable_image=abyssme-builder:android34-jdk21-portable-rust1911
case "$target" in
  combined|armv7) (( $# <= 3 )) || exit 2 ;;
  platform)
    [[ $# == 5 && ${4:-} =~ ^[0-9a-f]{64}$ && ${5:-} =~ ^[0-9a-f]{64}$ ]] || {
      echo 'Pass reviewed platform inputs and sources SHA-256 values' >&2; exit 2;
    }
    pins=("$4" "$5") ;;
  joint)
    [[ "$mode" == debug && ( $# == 6 || $# == 10 ) && ${4:-} =~ ^[0-9a-f]{64}$ &&
       ${5:-} =~ ^[0-9a-f]{64}$ && ${6:-} =~ ^[0-9a-f]{64}$ ]] || {
      echo 'Use debug joint with the reviewed platform input, source and portable kit digests' >&2; exit 2;
    }
    pins=("$4" "$5" "$6")
    if [[ $# == 10 ]]; then
      [[ "$7" == --require-warm-images && ${ABYSSME_JOINT_BASE:-} =~ ^[0-9a-f]{40}$ &&
         ${ABYSSME_JOINT_SHA256:-} =~ ^[0-9a-f]{64}$ ]] || exit 2
      declare -F stage_joint_input >/dev/null || exit 2
      warm=true
      pull_options=(--pull=never)
      recipe=$8
      base_record=$9
      portable_record=${10}
    fi ;;
  portable)
    [[ "$mode" == debug && $# == 4 && ${4:-} =~ ^[0-9a-f]{64}$ ]] || {
      echo 'Use debug portable with the reviewed portable kit SHA-256' >&2; exit 2;
    }
    pins=("$4") ;;
  pmb)
    [[ "$mode" == debug && $# == 4 && ${4:-} =~ ^[0-9a-f]{64}$ ]] || {
      echo 'Use debug pmb with the verified Siemens sources SHA-256' >&2; exit 2;
    }
    pins=("$4") ;;
  *) exit 2 ;;
esac
cpu_limits=(--cpus=2)
root=${ABYSSME_BUILD_ROOT:-"$HOME/abyssme-build"}
if [[ "$target" == joint && -n ${ABYSSME_JOINT_BASE:-} ]]; then
  # Private previews share the host with live services. Keep new files
  # private even if the login shell has a permissive default umask.
  umask 077
  cpu_limits=(--cpus=1 --cpu-shares=128)
  for path in "$root" "$root"/{build.lock,cache,cache/home,cache/gradle,tmp,sources,out} \
              "$root/sources"/{symbian-rc11.zip,symbian-rc11.zip.part,joint,joint/"$revision"}; do
    [[ ! -L "$path" ]] || { echo 'Expected dedicated build directories' >&2; exit 2; }
  done
fi
mkdir -p "$root"
root=$(realpath "$root")
[[ "$root" != / && "$root" != "$HOME" ]] || exit 2
exec 9>"$root/build.lock"
flock -n 9 || { echo 'An AbyssME build already holds the lock' >&2; exit 2; }
inspect_warm_image() {
  local observed
  observed=$(docker image inspect "$1" --format '{{.Id}} {{.Os}}/{{.Architecture}}') || {
    echo "Required local image unavailable: $1" >&2; return 2;
  }
  [[ "$observed" =~ ^sha256:[0-9a-f]{64}\ linux/amd64$ && "$1 ${observed%% *}" == "$2" ]] || {
    echo "Unexpected local image or architecture: $1" >&2; return 2;
  }
  printf '%s\n' "${observed%% *}"
}
check_warm_images() {
  local android
  android=$(inspect_warm_image "$base_image" "$base_record")
  image=$(inspect_warm_image "$portable_image" "$portable_record")
  [[ "$android" != "$image" ]] || { echo 'Missing distinct portable Rust image' >&2; exit 2; }
}
if "$warm"; then
  # The Linux client supplies the same atomic receiver used for regular
  # uploads. Keep fd 9 open from the first inspection through docker run.
  check_warm_images
  stage_joint_input "$revision" platform-inputs.zip "${pins[0]}" stream
  stage_joint_input "$revision" platform-sources.zip "${pins[1]}" stream
  stage_joint_input "$revision" portable-kit.zip "${pins[2]}" stream
  stage_joint_input "$revision" app.bundle "$ABYSSME_JOINT_SHA256" stream
fi
wait_for_memory() {
  for ((attempt=0; attempt<30; attempt++)); do
    local available
    available=$(awk '/MemAvailable:/ {print $2}' /proc/meminfo)
    (( available >= 4608000 )) && return 0
    echo 'Waiting for 4.5 GiB available RAM; live services take priority (maximum 10 minutes).'
    sleep 20
  done
  echo 'Insufficient host memory; retry later' >&2
  return 2
}
wait_for_memory
mkdir -p "$root/cache/gradle" "$root/cache/home" "$root/tmp" "$root/sources" "$root/out"
repo="$root/repo"
symbian="$root/symbian"
unpacked="$root/sources/unpacked"
source_mount=()
if [[ "$target" == platform || "$target" == portable || "$target" == joint || "$target" == pmb ]]; then
  archives=(platform-inputs.zip platform-sources.zip)
  if [[ "$target" == joint ]]; then archives+=(portable-kit.zip); fi
  if [[ "$target" == portable ]]; then archives=(portable-kit.zip); fi
  if [[ "$target" == pmb ]]; then archives=(pmb-sources.zip); fi
  for name in "${archives[@]}"; do
    archive="$root/sources/$target/$revision/$name"
    [[ -f "$archive" && ! -L "$archive" ]] || { echo "Missing regular file: $archive" >&2; exit 2; }
    if [[ "$target" == pmb && $(sha256sum < "$archive") != "${pins[0]}  -" ]]; then
      echo 'Wrong Siemens archive digest' >&2
      exit 2
    fi
    source_mount+=(-v "$archive:/sources/$name:ro")
  done
  # Neither the normal checkout nor its ignored inputs/outputs enter this build.
  scratch=$(mktemp -d "$root/$target.XXXXXXXX")
  trap 'rm -rf -- "$scratch"' EXIT
  repo="$scratch/repo"
  symbian="$scratch/symbian"
  unpacked="$scratch/unpacked"
fi
if [[ ! -d "$repo/.git" ]]; then
  git init "$repo"
  git -C "$repo" remote add origin https://github.com/EriArk/JavaEmulator.git
fi
test -z "$(git -C "$repo" status --porcelain --untracked-files=normal)" || {
  echo 'Remote checkout has changes; refusing to overwrite them' >&2; exit 2;
}
# A private joint test can reuse the public history without publishing local commits.
# No other target accepts this route. Always work in the fresh scratch checkout.
if [[ -n ${ABYSSME_JOINT_BASE:-} || -n ${ABYSSME_JOINT_SHA256:-} ]]; then
  [[ "$target" == joint && "$mode" == debug && ${ABYSSME_JOINT_BASE:-} =~ ^[0-9a-f]{40}$ &&
     ${ABYSSME_JOINT_SHA256:-} =~ ^[0-9a-f]{64}$ ]] || exit 2
  delta="$root/sources/joint/$revision/app.bundle"
  [[ -f "$delta" && ! -L "$delta" && $(sha256sum < "$delta") == "$ABYSSME_JOINT_SHA256  -" ]] || exit 2
  git -C "$repo" fetch --no-tags --depth=1 origin "$ABYSSME_JOINT_BASE"
  git -C "$repo" -c advice.detachedHead=false checkout --detach "$ABYSSME_JOINT_BASE"
  git -C "$repo" bundle verify "$delta"
  [[ $(git -C "$repo" bundle list-heads "$delta") == "$revision HEAD" ]] || exit 2
  git -C "$repo" bundle unbundle "$delta"
  git -C "$repo" merge-base --is-ancestor "$ABYSSME_JOINT_BASE" "$revision"
else
  git -C "$repo" fetch --depth=1 origin "$revision"
fi
git -C "$repo" -c advice.detachedHead=false checkout --detach "$revision"
[[ $(git -C "$repo" rev-parse HEAD) == "$revision" ]] || exit 2
test ! -e "$repo/keystore.properties" || { echo 'Remove signing configuration from builder' >&2; exit 2; }
if "$warm"; then
  inputs=$(cd "$repo/tools/remote-build" && sha256sum Dockerfile Dockerfile.portable portable-rust.sha256)
  [[ "$inputs" == "$recipe" ]] || { echo 'Changed builder inputs in checkout' >&2; exit 2; }
fi
if [[ "$target" == combined || "$target" == platform || "$target" == joint ]]; then
  version=0.7.0-beta.1
  bundle="$root/sources/symbian.zip"
  digest=2128b3019b5e2c8adbc0c57f4fd71e576b5d2707a18e3715da49aebf258b5c55
  lock=()
  if [[ "$target" == platform || "$target" == joint ]]; then
    version=1.0.0-rc.11
    bundle="$root/sources/symbian-rc11.zip"
    digest=37fc5b31f03739cb0b82764b69387e6bc52d150e74114f110c3062cd9a9731b8
    lock=(--lock "$repo/engines/symbian/source-lock.json")
  fi
  if [[ ! -f "$bundle" ]]; then
    curl --fail --location --retry 3 -o "$bundle.part" \
      "https://github.com/EriArk/JavaEmulator/releases/download/v$version/AbyssME-$version-symbian-sources.zip"
    echo "$digest  $bundle.part" | sha256sum -c -
    mv "$bundle.part" "$bundle"
  fi
  echo "$digest  $bundle" | sha256sum -c -
  if [[ ! -d "$symbian" ]]; then
    mkdir -p "$unpacked"
    unzip -q -o "$bundle" -d "$unpacked"
    python3 "$repo/tools/restore-symbian-sources.py" "$unpacked" "$symbian" "${lock[@]}"
  fi
  test -f "$symbian/ABYSS_REVISION" || {
    echo 'Incomplete source restoration retained; inspect it before retrying' >&2; exit 2;
  }
  python3 "$repo/tools/restore-symbian-sources.py" "$unpacked" "$symbian" "${lock[@]}" --prepare-posix
  source_mount+=(-v "$symbian:/sources/symbian")
fi
if ! "$warm"; then
  image=$base_image
  docker build -t "$image" "$repo/tools/remote-build"
  if [[ "$target" == portable || "$target" == joint ]]; then
    image=$portable_image
    docker build -t "$image" --build-arg "ANDROID_BUILDER=$base_image" \
      -f "$repo/tools/remote-build/Dockerfile.portable" "$repo/tools/remote-build"
  fi
fi
run="$(date -u +%Y%m%dT%H%M%SZ)-${revision:0:12}-$mode-$target"
out="$root/out/$run"
mkdir "$out"
if [[ "$target" == joint && -n ${ABYSSME_JOINT_BASE:-} ]]; then
  printf '%s %s %s\n' "$ABYSSME_JOINT_BASE" "$revision" "$ABYSSME_JOINT_SHA256" > "$out/JOINT-CHECKOUT.txt"
fi
if ! "$warm"; then
  docker image inspect "$image" --format '{{.Id}}' > "$out/IMAGE-ID.txt"
fi
if [[ "$target" == pmb ]]; then
  # Keep the Linux process and all of its build evidence separate from the NDK.
  # The server lock remains held across both serial container invocations.
  wait_for_memory
  work="$root/pmb-work/$run"
  mkdir -p "$root/pmb-work"
  mkdir "$work"
  bash "$repo/tools/remote-build/build-pmb.sh" "$repo" "$archive" "${pins[0]}" "$work" "$out"
  source_mount=(-v "$work/clean/stage:/sources/pmb-stage:ro")
fi
wait_for_memory
if "$warm"; then
  check_warm_images
  printf '%s\n' "$image" > "$out/IMAGE-ID.txt"
fi
docker run --rm --name abyssme-build-run "${pull_options[@]}" "${cpu_limits[@]}" --memory=4g --memory-swap=4g \
  --pids-limit=512 --cap-drop=ALL --security-opt=no-new-privileges --read-only \
  --user "$(id -u):$(id -g)" \
  -v "$repo:/work" "${source_mount[@]}" \
  -v "$root/cache:/cache" -v "$root/tmp:/tmp" -v "$out:/out" \
  "$image" bash tools/remote-build/container-build.sh "$mode" "$target" "${pins[@]}" 2>&1 | tee "$out/build.log"
if [[ "$target" == joint && -n ${ABYSSME_JOINT_BASE:-} ]]; then
  # Bind a retry to these exact receipts even if no file transfer completes.
  summary=$(cd "$out" && sha256sum BUILD-INFO.json IMAGE-ID.txt JOINT-CHECKOUT.txt NDK-LINKS.json SHA256SUMS.txt | sha256sum)
  printf 'Joint receipts: %s\n' "${summary%% *}"
fi
printf 'Artifacts: %s\n' "$out"
