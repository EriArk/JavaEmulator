# Direct NDK link failure diagnostics, 30 December 2026

Local Linux work for #161, limited to the [direct Clang link inventory](2026-12-30-ndk-links.md).
The [link helper](../../tools/portable-distribution/ndk.py) now flushes one
diagnostic to stderr before removing the temporary LLD statistics directory
when it cannot read or reconcile the captured data. The command exits with
failure. No strip step or per-product receipt follows that rejection.

The message is limited to 480 printable ASCII characters plus a newline.
It identifies the product, failure and available line counts. Row numbers
start at one and include the statistics header. A rejected row identifies
the first offending input when recognizable. For a count mismatch the
message names the first mismatched archive and shows total extracted and
traced members across repeated searches. Missing objects have separate
direct and startup counts.

Only simple linker basenames up to 80 characters are displayed. Directory
names, command arguments, environment values, raw exceptions and full rows
are omitted. Malformed member paths are represented by their length.
Unavailable counts use `?`. The limit applies to the helper's diagnostic.
It does not filter the compiler's own stderr or limit the trace read by
the parser.

## Host evidence

From the repository root on the shared Linux workstation, run the focused
[synthetic tests](../../tools/portable-distribution/test_ndk.py) with the
local cooling wrapper.

```bash
d=build/continuation-1229
source "$d/environment"
python3 -B "$d/gentle.py" python3 -B tools/portable-distribution/test_ndk.py -v \
    -k diagnostic -k repeated_archive -k trace_and_archive -k wrong_ndk -k only_the_built_didj
```

All nine selected tests passed. Five diagnostic tests used generated
files and mocked subprocess calls. The stderr flush was observed while
the temporary directory still existed. It was gone after the exception.
The checks covered unknown archives, unexpected trace inputs, missing
statistics, malformed or undecodable data, oversized fields, control
characters, repeated counts and missing startup objects. The accepted
fixture remained silent and recorded the digest of the simulated stripped
output. Four existing cases checked repeated archives, rejection of
inconsistent traces, NDK and symlink checks, and the Didj gl4es exception.

No archive allowance, linker flag, receipt format, Gradle configuration
or builder script changed. No real compiler, linker, NDK, APK, server,
device or release check ran. The CMake and Rust links remain outside
this direct-link diagnostic.
