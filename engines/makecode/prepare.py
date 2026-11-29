"""Stage the released MakeCode Arcade compiler and simulator for the offline Android host."""
from hashlib import sha256
from pathlib import Path
from urllib.request import urlopen
from tempfile import NamedTemporaryFile

OUT = Path(__file__).resolve().parents[2] / 'build/makecode/assets/makecode'
RELEASE = 'commit/57c56c8b950589d68aeadd0700886fe4cd902268'
FILES = {
    'target.json': (RELEASE, '83f5c80104ec33503a809ce7d356fce7f9c116bbd971ea84aaa904dafc97d12e'),
    'pxtworker.js': (RELEASE, '8859bb491c443e7500a6efee0c704fab71125108323b63e6b10e47b22efcb67a'),
    'pxtsim.js': ('blob/dae14219306176602e70093f741d0f318bbcc60f', '4976bc55c36d82d692bbbd0d6fe1d1435e8dd8c7dcff76e5aa28e02bf3baf826'),
    'sim.js': ('blob/c93db950932509ff7edc6c10419c96765fd4dcb5', '44fbf8d94d2cd936464475afef3fe7574fc10504fa2f250e104387db8784079e'),
}

def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, (prefix, digest) in FILES.items():
        dest = OUT / name
        if dest.is_file() and sha256(dest.read_bytes()).hexdigest() == digest:
            continue
        with urlopen(f'https://cdn.makecode.com/{prefix}/{name}', timeout=60) as response:
            data = response.read()
        if sha256(data).hexdigest() != digest:
            raise ValueError(f'Unexpected SHA-256 for {name}')
        with NamedTemporaryFile(dir=OUT, delete=False) as tmp:
            tmp.write(data)
        Path(tmp.name).replace(dest)

if __name__ == '__main__':
    main()
