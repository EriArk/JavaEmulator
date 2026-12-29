#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Install the focused kernel example and the full HLE example in a prepared workspace."""
from pathlib import Path
import shutil
import sys

from run import coredll

HERE = Path(__file__).resolve().parent


def install(root):
    for crate in ('kernel', 'core'):
        package = root / 'crates' / ('pocket-' + crate)
        examples = package / 'examples'
        examples.mkdir(exist_ok=False)
        shutil.copyfile(HERE / (crate + '.rs'), examples / 'sky_guest.rs')
        shutil.copyfile(HERE / 'checks.rs', package / 'sky_checks.rs')
    sources = ['crates/pocket-winceapi/src/' + f for f in ('lib.rs', 'coredll.rs')]
    handlers = coredll({name: (root / name).read_text() for name in sources})
    (root / 'crates/pocket-kernel/sky_handlers.rs').write_text(handlers)


if __name__ == '__main__':
    install(Path(sys.argv[1]))
