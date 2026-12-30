# Source notices for the joint and Siemens checks, 30 December 2026

Local Linux evidence for #161 on `main` at
`685f1ca9be1f244d8443e38a37ab9be5e9e9bf91` with local changes to
[review.py](../../tools/portable-distribution/review.py) and
[test_review.py](../../tools/portable-distribution/test_review.py).

## Four missing inputs in the review sample

A Git tar of seven named paths contained all seven. Before the change,
`inputs()` and `recipe_source()` selected only the two manifests and the
Siemens notice. The [sample](2026-12-30-distribution-review.md) omitted
both Tamagotchi texts and both webOS files. The
[receipt test](../../tools/remote-build/test_joint_driver.py) reads both
webOS files from the checkout. A sample without them cannot supply that pair.

| Git input | Comparison in the revised sample |
| --- | --- |
| [TamaLIB license](../../engines/gameking/tama/vendor/LICENSE) | The [bridge](../../engines/tamagotchi/bridge/build.gradle) renames it to `assets/licenses/TamaLIB-GPL.txt` in the [joint inventory](../../tools/remote-build/joint-public.sha256). |
| [Tamagotchi notice](../../engines/tamagotchi/bridge/src/main/assets/licenses/Tamagotchi.txt) | Same inventory, exact entry `assets/licenses/Tamagotchi.txt`. |
| [Palm Pre credit](../../engines/webos/bridge/src/main/assets/licenses/webos-art.txt) and [Mojo adapter](../../engines/webos/bridge/src/main/assets/webos/mojo.js) | The credit must match the SHA-256 in the [prior comparison](2026-12-30-joint-contents.md). The adapter must be present and nonempty. The [joint bridge check](../../tools/remote-build/joint_apk.py) reads both. |
| [Siemens notice](../../engines/pmb887x/portable/NOTICE.txt) | The [separate recipe](../../engines/pmb887x/portable/sources.py) copies it unchanged. Its [asset inventory](../../engines/pmb887x/portable/assets.sha256) uses `licenses/pmb887x/NOTICE.txt` relative to `assets/`. |

The checker reads the manifests and source bytes from the same Git tar.
The Siemens text was already selected for shelf 61. Before the change,
a generated same-length replacement passed the archive reader. Both new
tests failed on the original code. All six tests passed after the fix,
including negative cases for changed text, a matching hash under another
path, duplicate or malformed entries and a stale webOS credit.

## Focused host reproduction

Run from the repository root with the local low-priority guard. The first
tar comparison checked the seven paths above and the saved webOS pair
against an in-memory two-entry ZIP. A second, one-off comparison of ten
paths matched both GPL copies and seven pins in
[portable_cores.py](../../tools/portable_cores.py). These cover WP7,
portable GameKing art, the MRE font terms, ExEn, PicoSystem and both
SAMD21 notices. The second comparison is separate from the new checks.

```bash
d=build/continuation-1229
source "$d/environment"
python3 -B "$d/gentle.py" env TMPDIR="$PWD/$d" python3 -B tools/portable-distribution/test_review.py -v
python3 -B "$d/gentle.py" env TMPDIR="$PWD/$d" python3 -B - <<'PY'
import ast, sys
from hashlib import sha256
from io import BytesIO
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZipFile
sys.path[:0] = ['tools/portable-distribution', 'tools/remote-build']
import review, joint_apk
rev = '685f1ca9be1f244d8443e38a37ab9be5e9e9bf91'

def sample(paths):
    assert paths <= review.inputs({61})
    tar = review.git('archive', '--format=tar', rev, '--', *sorted(paths))
    files = review.read_sample(tar, paths)
    assert files.keys() == paths
    return files

assets = joint_apk.WEBOS_ASSETS.relative_to(review.ROOT)
pair = ['webos/mojo.js', 'licenses/webos-art.txt']
paths = {str(assets / name) for name in pair}
for manifest, sources in review.NOTICE_SOURCES.items():
    paths.update([manifest, *sources])
assert len(paths) == 7
files = sample(paths)
with TemporaryDirectory() as tmp:
    root = Path(tmp) / 'sample'
    review.save_sample(root, files)
    fixture = BytesIO()
    with ZipFile(fixture, 'w') as z:
        for name in pair:
            z.writestr('assets/' + name, files[str(assets / name)])
    joint_apk.check_webos(fixture, root / assets)
print('7 paths, 3 manifest matches and both webOS inputs passed')

tool = 'tools/portable_cores.py'
gpl = 'app/src/main/assets/licenses/GPL-3.0.txt'
direct = {
    'WP7_CREDIT': 'winphone/bridge/src/portable/assets/licenses/wp7-portable.txt',
    'GAMEKING_ART': 'gameking/bridge/src/portable/assets/licenses/gameking-art.txt',
    'UNIFONT_TERMS': 'mre/bridge/src/main/assets/licenses/mre-unifont.txt',
}
copies = {'exen': 'exen/portable/notice.txt', 'picosystem': 'picosystem/portable/NOTICE.txt',
          'gamebuinometa': 'samd21/gamebuinometa.txt', 'tinyarcade': 'samd21/tinyarcade.txt'}
files = sample({tool, 'LICENSE', gpl} | {'engines/' + p for p in [*direct.values(), *copies.values()]})
assert files[gpl] == files['LICENSE']
pins = {t.id: ast.literal_eval(n.value) for n in ast.parse(files[tool]).body
        if isinstance(n, ast.Assign) for t in n.targets if isinstance(t, ast.Name)
        and t.id in {'NOTICES', *direct}}
for key, path in direct.items():
    assert sha256(files['engines/' + path]).hexdigest() == pins[key]
for core, path in copies.items():
    name = 'picosystem.txt' if core == 'picosystem' else core + '-portable.txt'
    assert sha256(files['engines/' + path]).hexdigest() == pins['NOTICES'][core][name]
print('10 paths, 7 portable pins and matching GPL copies passed')
PY
```

Only the named Git paths and generated fixtures were checked. No full
sample export, source supplement rebuild, external fetch, review of
generated third-party notices or Debian packages, SDK, APK, device or
live release check. The [joint supplement](2026-12-30-joint-sources.md)
and [separate Siemens kit](2026-12-30-pmb-integration.md) were untouched.
No grant, packaging recipe or distribution decision changed.
