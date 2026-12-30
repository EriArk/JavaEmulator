# Portable source sample delta, 30 December 2026

Local Linux x86-64 evidence for #161. The [archive reader](../../tools/portable-distribution/review.py)
at `9bf60de2bf86286cdb0b8cb1ecc069098d07e5a0` skipped inputs used by tests
it already selected. With the local reader changes, a targeted Git tar of
that same commit contained **150/150** requested files (1,396,178 bytes of
file contents). The reader and its [new tests](../../tools/portable-distribution/test_review.py)
were working copies. No complete sample or source supplement was exported.

To reproduce this sample, use the reader and tests at `96f2831a`.
The [later link inventory](2026-12-30-ndk-indirect.md) requires an
additional launcher file which did not exist in the sampled tree.

## Selection changes

Compared the [586-file sample tree](2026-12-30-distribution-review.md#clean-sample-follow-up)
`a61cb9d642eac4f60c4da115cb3e9c9a8a486188` with `9bf60de2` by tracked
name. Of 240 additions across the repository with rename detection off,
five already matched the source rules. These were GameKing's `early_state.h`
and `gm218_adpcm.h`, GP32's `Gp32SaveCard.java` and `Gp32SaveLock.java`,
and GEOS's `interaction.py`. The [notice follow-up](2026-12-30-source-handoff.md)
with local changes on top of `685f1ca9` covered a different set of files.

The new sample requires 54 more paths for the current matrix. Twenty
were added since the earlier tree. The other 34 already existed there.
The remaining repository additions were outside this focused check.

| Paths | Reason to retain them |
| ---: | --- |
| 15 | [test_prepare_platform.py](../../tools/remote-build/test_prepare_platform.py) imports [iphone_candidate.py](../../tools/remote-build/iphone_candidate.py) on Python 3.11+. Keep the selector and the 14 tracked files in its recipe, including the patches, build scripts and Cargo input list. |
| 6 | [joint.provider_classes](../../tools/remote-build/joint.py) and the [host fixture generator](../../tools/resource-probe/check.py) read `ExternalLibrary.java` and the five classes defining its symbolic shelf numbers. They parse the entire switch, including disabled shelves. |
| 7 | The [joint supplement](2026-12-30-joint-sources.md) tool and test, the Symbian restore script and test used by the build drivers, the debug overlay read by `preview.groovy`, the BlackBerry bridge read by `blackberry.groovy` and the Tamagotchi notice copy rule. |
| 15 | Nine [GP32 probe sources](../../tools/gp32-probe/), the fixture generator, `AppItem`, `ManagedGameLibrary`, `SourceIdentity`, `HandheldBackup` and `SaveCardAction`. This includes the [setup](2026-12-30-gp32-setup.md) and [paired restore](2026-12-30-gp32-restore.md) test sources. |
| 8 | For shelf 62, two Java probes, three assembly sources including [interaction.S](2026-12-30-geos-interaction.md), the setup dialog, package reader and setup strings. |
| 3 | For [separate Siemens shelf 61](2026-12-30-pmb-integration.md), `PhoneTest.java`, [PauseTest.java](2026-12-30-pmb-pause.md) and `test_pmb_build.py`. |

Before the edit, none of the first 21 paths or the two joint supplement
scripts matched the reader. All 14 iPhone recipe files were already
exportable. Their sorted path and content digest using
[the builder algorithm](../../engines/boards/runtime.py) matched
`8710ac0e01c63bef9bdf9f1192c7e332111b53b036d6528c74e4fe0e8e171203`.
The reader compares an explicit path set with the literal `RECIPE_SHA256`
in the archived selector without importing it. This checks internal
consistency. The separate host check below also compared the actual recipe
names. No external source trees or build outputs enter this selection.

## GP32 working copy

The tar included 22 Java, C, header and Python files across the GP32 host,
portable engine and probes. It used the **committed** `Gp32Library.java`.
The local [provider](../../engines/gp32/host/io/github/eriark/abyssme/gp32/Gp32Library.java)
had Git blob ID `755b40b3bb872bec5123155b17c5e6a65bec2816` and the untracked
`tools/gp32-probe/Gp32FolderTest.java` had ID
`4f35f20fc20e41a69c54337e68983e1a3f6c014e` by `git hash-object --no-filters`.
The existing host rule covers the provider. The new rule accepts that
exact test path when present in the selected tree. Neither working copy
was substituted into the tar. The name screen now also flags FXE, FPK
and SMC files.

### After integration

At `11eb735d` both blob IDs above were committed. The reader selected
both from the tracked GP32 paths. An additional **two-file** Git tar
contained the exact two Git blobs, also byte-identical to the checkout.
The provider was 14,319 bytes, SHA-256
`64c537d3b72c236871f035469f6e24bf4c28d3eb4b00d02fee90f55345dd1c74`.
The [test](../../tools/gp32-probe/Gp32FolderTest.java) was 6,834 bytes,
SHA-256 `f133e182c36f27f3f3b0b23869171d9b62d7a00660cbf35d98e5d191b85dcce8`.
The local check is `build/continuation-1229/archive-gp32-pair.py`.
This closes only the working-copy gap in the earlier 150-file check.

## Focused reproduction

Git 2.43.0 and Python 3.12.3. Four new reader tests passed, including
changed recipe bytes, missing, duplicate and computed pins, GP32 path
selection and shelf-specific fixtures. In a temporary directory with only
the 150 files, two provider tests passed. The preparation and supplement
test modules imported successfully. GP32 host fixture generation produced
both flag declarations. The isolated Python step below imports code from
the named local commit. Use the reviewed revision only.

```bash
d=build/continuation-1229
source "$d/environment"
python3 -B "$d/gentle.py" env TMPDIR="$PWD/$d" python3 -E -s -B \
    tools/portable-distribution/test_review.py -v \
    Review.test_joint_source_and_provider_inputs Review.test_candidate_recipe_from_archive \
    Review.test_gp32_tracked_probe_inputs Review.test_separate_probe_inputs
python3 -B "$d/gentle.py" env TMPDIR="$PWD/$d" python3 -E -s -B - <<'PY'
from pathlib import Path
from tempfile import TemporaryDirectory
import ast, subprocess, sys
sys.path.insert(0, 'tools/portable-distribution')
import review as r
rev = '9bf60de2bf86286cdb0b8cb1ecc069098d07e5a0'
tree = 'a61cb9d642eac4f60c4da115cb3e9c9a8a486188'
base = ast.parse(r.git('cat-file', 'blob', rev + ':tools/portable-distribution/review.py'))
old, = [ast.literal_eval(n.value) for n in base.body if isinstance(n, ast.Assign)
        and getattr(n.targets[0], 'id', '') == 'INPUTS']

def paths(table):
    return {d + f for d, names in table.items() for f in names.split()}

delta = paths(r.INPUTS) - paths(old)
delta |= r.IPHONE_RECIPE | {r.IPHONE_CANDIDATE}
chosen = r.inputs({9, 61, 62})
delta |= {n for n in chosen - r.inputs({9}) if n.endswith(('.java', '.S', '.xml', 'test_pmb_build.py'))
          and not n.startswith('engines/')}
added = set(r.git('diff', '--no-renames', '--diff-filter=A', '--name-only', tree, rev).decode().splitlines())
extra = {n for n in added if r.recipe_source(n)}
assert (len(added), len(delta), len(added & delta), len(extra)) == (240, 54, 20, 5)
assert not (added & chosen - delta)
gp32 = {p for p in r.git('ls-tree', '-r', '--name-only', rev, '--', 'engines/gp32/host',
                         'engines/gp32/portable', 'tools/gp32-probe').decode().splitlines()
        if p.endswith(('.java', '.c', '.h', '.py'))}
assert 'tools/gp32-probe/Gp32FolderTest.java' not in gp32
support = {n for n in chosen if n.endswith(('.py', '.sources', '.sha256')) and
           not Path(n).name.startswith('test') and not n.startswith(('tools/wince-probe/', 'tools/portable-distribution/'))}
support |= paths({
    '': 'settings.gradle app/build.gradle engines/symbian/source-lock.json',
    'tools/': 'test_portable_matrix.py',
    'tools/remote-build/': 'test_prepare_platform.py test_verify_platform.py test_joint.py',
    'docs/catalogue/': 'published.json shelves.tsv tester.properties',
    'app/src/main/java/ru/playsoftware/j2meloader/':
        'applist/LibraryQuery.java applist/LibraryNavigation.java catalog/JskyPackages.java catalog/EzplusPackages.java',
    'tools/nokiageos-probe/': 'interaction.py host.py setup.py linked.py',
    'tools/pmb887x-probe/': 'standins.py test.py',
})
requested = delta | gp32 | support | extra
assert all(p in chosen or r.recipe_source(p) for p in requested)
assert not any(r.PAYLOAD.search(p) for p in requested)
tar = r.git('archive', '--format=tar', rev, '--', *sorted(requested))
files = r.read_sample(tar, requested)
assert files.keys() == requested, requested - files.keys()
assert (len(files), len(gp32), sum(map(len, files.values()))) == (150, 22, 1396178)
with TemporaryDirectory() as tmp:
    sample = Path(tmp) / 'source'
    r.save_sample(sample, files)
    code = """
import runpy, sys, unittest
from pathlib import Path
sys.path[:0] = [str(Path('tools') / d) for d in ('remote-build', 'portable-distribution')]
import test_prepare_platform, test_joint_sources, test_joint
assert set(test_prepare_platform.iphone.RECIPE) == """ + repr(r.IPHONE_RECIPE) + """
for m in (test_prepare_platform, test_prepare_platform.iphone, test_joint_sources.joint, test_joint.joint):
    assert Path(m.__file__).resolve().is_relative_to(Path.cwd())
tests = unittest.TestSuite(test_joint.JointInputs(n) for n in (
    'test_config_requires_public_hosts_and_portable_routes',
    'test_provider_routes_allow_shared_implementations_and_reject_missing_cases'))
assert unittest.TextTestRunner(verbosity=2).run(tests).wasSuccessful()
work = Path('../fixtures')
work.mkdir()
runpy.run_path('tools/gp32-probe/setup_host.py')['prepare'](work)
flags = (work / 'src/ru/playsoftware/j2meloader/BuildConfig.java').read_text()
assert 'GP32_PORTABLE' in flags and 'GP32_PROBE' in flags
print('isolated imports, recipe names and GP32 fixture generation passed')
"""
    subprocess.run([sys.executable, '-I', '-S', '-B', '-c', code], cwd=sample, check=True)
PY
```

No Java or native compilation, gameplay, firmware, capture, SDK, APK,
Android, device, network, release or licensing checks. The earlier notice,
source ZIP and Siemens kit results were not rerun. The sample does not
establish complete corresponding source or permission to distribute.
