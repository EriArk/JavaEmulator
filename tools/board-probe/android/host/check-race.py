#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Check a fresh Formula 1 run and a new race after cold launch."""
import argparse
from pathlib import Path
import re


def require(ok, detail):
    if not ok:
        raise ValueError(detail)


def check(log, sector=1019):
    require('test failed' not in log and 'FATAL EXCEPTION' not in log, 'Android failure')
    pattern = r'\s(\d+)\s+\d+\s+I\s+Formula(Card|Screen): (.*)'
    events = re.findall(pattern, log)
    phases = [(pid, phase, count) for pid, name, detail in events if name == 'Card'
              for phase, count in re.findall(r'^(\w+) installed bytes OK, plays=(\d+)$', detail)]
    require([(action, plays) for _, action, plays in phases] ==
            [('install', '0'), ('inspect', '1'), ('restore', '1'), ('inspect', '2')],
            'Expected one install and two launches with no history from inspection')
    require(phases[1][0] != phases[2][0], 'Card process did not restart')
    pages = [detail for _, name, detail in events if name == 'Card' and detail.startswith('sector ')]
    require(len(pages) == 3 and len(set(pages)) == 1 and
            re.fullmatch(f'sector {sector} ' + r'best=[1-9]\d* crc=\d+ sha256=[0-9a-f]{64}', pages[0]),
            'Missing, invalid or changed save before or after cold launch')

    displays = {}
    for pid, name, detail in events:
        if name == 'Screen':
            displays.setdefault(pid, []).append(detail)
    require(len(displays) == 2, 'Expected two player processes')
    races = []
    for pid, output in displays.items():
        require(any(re.fullmatch(r'visible [1-9]\d* FPS', x) for x in output), f'FPS missing in {pid}')
        require(any(x.startswith('paused at ') for x in output), f'No pause in {pid}')
        races.append([pair for line in output for pair in
                      re.findall(r'best=(\w+) score=(\w+)$', line)])
    first, second = races
    require(('zero', 'zero') in first, 'No initial new race')
    high, current = first[-1]
    require(high == current and re.fullmatch('[0-9a-f]{80}', high) and len(set(high)) > 1,
            'No distinct positive final score')
    require((high, 'zero') in second, 'High-score pixels missing next to a new score of zero')
    print(pages[0])
    print('Matching high-score field next to a new zero, player PIDs', *displays)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('log', type=Path, help='threadtime logcat for one private test UID')
    parser.add_argument('--color', action='store_true', help='check the Thumby Color UF2 flash page')
    args = parser.parse_args()
    check(args.log.read_text(), 4094 if args.color else 1019)
