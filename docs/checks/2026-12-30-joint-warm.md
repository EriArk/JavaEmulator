# Existing images for a private Linux ARM64 preview, 30 December 2026

Local #161 tooling only. The optional
[`--require-warm-images RECORD` argument](../REMOTE_BUILDS.md#committed-preview-from-linux)
applies to a new private debug joint run. It needs the committed
[runner](../../tools/remote-build/run.sh) with this option and the
[Linux client](../../tools/remote-build/joint_linux.py). The existing
[transfer and retry checks](2026-12-30-joint-transfer.md) remain separate.

## Image identity

The three local input hashes on this date were

```text
80b0fba8fe1c36b22b81d690c127d43ba57ee4210592578c5507a19389896147  Dockerfile
191cb298d734570dd84252b1c89fc936df490061e147901c61d3c2fbebbdfb1e  Dockerfile.portable
28122afb424346c8b5eaec8024ed898cfa229d7d83d600c0ff1b3ddbc988f2f7  portable-rust.sha256
```

The record must link these inputs to both full image IDs from a trusted
build or staging of that pair. The Dockerfiles supply no provenance
labels. Reading the current tags alone cannot establish that link.
No actual image IDs or server inventory were available for this check.

The client compares the record with Git blobs. The runner holds the
account lock while it inspects the two Linux amd64 tags, requests missing
files and runs the build. It checks the three files again after checkout.
After the memory check it reinspects both tags and uses the observed
portable ID for `IMAGE-ID.txt` and `docker run --pull=never`. The client
also checks that ID on initial download and retry. A later failure can
leave already verified inputs for reuse. The lock coordinates cooperating
jobs only. Checkout, source restoration and transfer remain outside the
container limits. The usual mode can still build images.

## Linux host checks

Shell syntax and 17 focused tests passed. The command-line test accepted
the option for a new build and rejected it with `--resume`. Seven
[image and transfer tests](../../tools/remote-build/test_joint_linux.py)
used generated ZIPs, inert bundle bytes, the repository builder files,
local Bash in place of SSH and simulated Git, restoration and Docker
commands. They checked the lock during inspection, transfer and launch.
An occupied lock, missing image, invalid ID, wrong architecture,
different ID or wrong version tag prevented source requests. A conflicting input
survived unchanged. A changed Rust lock in the checkout or retagged
portable image after transfer stopped the run. The matching case reused
one file, sent three and selected the full ID with one CPU, 128 shares,
4 GiB memory and swap combined, 512 PIDs and the existing restrictions.

Four transport tests covered the original paths, limits and SSH arguments.
Three retry tests used generated reports and an inert ZIP, including a
wrong image ID rejected before the package request. Two argument tests
covered existing joint and isolated options. Run from the checkout root
with the workstation's shared low-priority test wrapper.

```bash
d=build/continuation-1229
source "$d/environment"
python3 -B "$d/gentle.py" bash -ec 'cd tools/remote-build && bash -n run.sh && sha256sum Dockerfile Dockerfile.portable portable-rust.sha256'
python3 -B "$d/gentle.py" env PYTHONPATH=tools:tools/remote-build python3 -B -m unittest -v test_joint_linux.WarmImages
python3 -B "$d/gentle.py" env PYTHONPATH=tools:tools/remote-build python3 -B -m unittest -v \
  test_joint_linux.Transport.test_service_host_private_paths_and_cpu_budget \
  test_joint_linux.Transport.test_batch_ssh_uses_only_the_build_channel \
  test_joint_linux.Transport.test_failed_upload_never_changes_inputs \
  test_joint_linux.Transport.test_configured_build_root_for_both_directions
python3 -B "$d/gentle.py" env PYTHONPATH=tools:tools/remote-build python3 -B -m unittest -v \
  test_joint_linux.Transport.test_resume_checks_the_reviewed_warm_id_before_requesting_the_package \
  test_joint_linux.Transport.test_resume_after_an_interrupted_download_needs_no_upload_or_checkout \
  test_joint_linux.Transport.test_resume_binds_host_revision_and_completed_reports
python3 -B "$d/gentle.py" env PYTHONPATH=tools:tools/remote-build python3 -B -m unittest -v \
  test_joint_driver.Driver.test_joint_and_isolated_arguments \
  test_joint_driver.Driver.test_rejects_unsigned_and_bad_pins
```

No server, network, Docker daemon, SDK, Gradle, real APK, device, game
service or release was exercised. Live load and availability remain unknown.
