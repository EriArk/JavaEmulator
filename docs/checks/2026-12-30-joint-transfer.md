# Downloading a completed joint build again, 30 December 2026

The [Linux launcher](../../tools/remote-build/test-build.py) preserves
evidence on failure and discards failed work directories. Previously an
interrupted transfer after a successful joint build could require manually
reconstructing the request or invoking another build.

The private [runner](../../tools/remote-build/run.sh) now prints the SHA-256
of five ordered checksum lines, then the final run location. The files are
`BUILD-INFO.json`, `IMAGE-ID.txt`, `JOINT-CHECKOUT.txt`, `NDK-LINKS.json`
and `SHA256SUMS.txt`. The [client](../../tools/remote-build/joint_linux.py)
keeps the builder alias, run, public base, requested revision, input and
bundle digests and that combined digest in `JOINT-TRANSFER.json`. It uses
the same download and verification path on the first attempt and on
[retry](../REMOTE_BUILDS.md#committed-preview-from-linux). Use the original
trusted local record. No account credential, key file,
firmware, game or executable is embedded in the record.

Two focused [tests](../../tools/remote-build/test_joint_linux.py) passed
on Linux with local shell commands, generated receipts and an inert ZIP
carrying test strings in the expected library slots. They use the actual
last lines of the builder script and the existing report and file checks.

- The first transfer wrote partial data and simulated an SSH failure.
  A new invocation of the retry path fetched exactly the five reports
  and the fixture. It never called the build path and left the first
  attempt intact.
- Wrong aliases, an unrelated revision prefix, an invalid run path and
  malformed pins failed before connecting. Replacing the image ID after
  completion stopped the retry before transferring the fixture.

```sh
bash -n tools/remote-build/run.sh
PYTHONPATH=tools:tools/remote-build python3 -B -m unittest -v \
    test_joint_linux.Transport.test_resume_after_an_interrupted_download_needs_no_upload_or_checkout \
    test_joint_linux.Transport.test_resume_binds_host_revision_and_completed_reports
```

No network connection, server job, actual Android package or installation
was involved. The retry starts fresh downloads. It cannot resume a build
that did not report completion or recover a removed remote output.

## Private preview on a shared builder

The Linux SSH invocation now disables agent, X11 and port forwarding
while retaining batch mode and strict host verification. With a private
bundle, [run.sh](../../tools/remote-build/run.sh) creates files under
`umask 077` and limits Docker compilation to one CPU with 128 CPU shares.
The joint container also applies `umask 077`. The account lock, 4 GiB
memory cap with no additional swap, read-only root and capability limits
remain. The script checks the 4.5 GiB available memory threshold twice.
Image setup and checkout are separate from the container limits.

`bash -n` passed on both shell scripts. Four targeted Linux tests passed.
Local shell fixtures ran the option handling and printed the final Docker
arguments. They verified a restrictive new root even under `umask 022`,
one CPU for a private preview, two for the standard route, and rejected
11 redirected paths including the lock, caches, revision inputs and
Symbian archive. Two more cases refused downloads through linked output
directories. A mocked subprocess checked the SSH arguments. See
[test_joint_linux.py](../../tools/remote-build/test_joint_linux.py).
The local log is `build/continuation-1229/logs/joint-machine`.

The authorized host refused batch authentication from the workstation.
No source transfer, remote command, Docker execution or joint build was
verified. The pre-existing SSH trust and access settings were left alone.
