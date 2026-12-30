#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Verify the private Android Donut Clicker and Thumby Color two-game run."""
import argparse
from pathlib import Path
import re


def require(ok, detail):
    if not ok:
        raise ValueError(detail)


def check(log):
    require('test failed' not in log and 'FATAL EXCEPTION' not in log, 'Android failure')
    events = re.findall(r'\s(\d+)\s+\d+\s+I\s+Donut(Card|Screen): (.*)', log)
    cards = [(pid, action, uid, key, int(count)) for pid, name, detail in events if name == 'Card'
             for action, uid, key, count in re.findall(
                 r'^(\w+) id=([a-f0-9]{64}) stableId=(-?\d+) plays=(\d+)$', detail)]
    require([(action, count) for _, action, _, _, count in cards] ==
            [('install', 0), ('archive', 1), ('restore', 1), ('inspect', 2)],
            'Missing card, duplicate play or history changed by reimport')
    require(len({(uid, key) for _, _, uid, key, _ in cards}) == 1, 'Changed save directory or card ID')
    require(cards[1][0] != cards[2][0], 'Card process did not restart')
    snapshots = [s for _, name, s in events if name == 'Card' and s.startswith('marker 1 + backup, ')]
    require(len(snapshots) == 3 and snapshots[0] == snapshots[1],
            'Flash changed between reimport and cold boot')
    digits = {}
    for pid, name, detail in events:
        if name == 'Screen':
            digits.setdefault(pid, []).append(detail)
    require(len(digits) == 2, 'Expected two game processes')
    for events_for_player, expected in zip(digits.values(), ([0, 1], [1])):
        readings = [(i, int(n)) for i, e in enumerate(events_for_player)
                    for n in re.findall(r'^frame=\d+ count=(\d+)$', e)]
        require([n for _, n in readings] == expected, 'Unexpected counter sequence')
        require(any(e.startswith('flash contains 1 and backup at frame=') for e in
                    events_for_player[readings[-1][0] + 1:]), 'Missing flash marker')
        require(any(re.fullmatch(r'visible [1-9]\d* FPS', e) for e in events_for_player),
                'No positive FPS sample')
        require(events_for_player[-1].startswith('paused at '), 'Missing player pause on exit')
    require(any(name == 'Card' and s == 'both shelves OK, original and Color each played twice'
                for _, name, s in events), 'No two-card check after cold launches')
    print('Donut Clicker 0 to 1, ZIP reimport, first observed digit 1 after cold restart')
    print('Player PIDs', *digits, 'card', cards[0][3], 'both shelves preserved')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('log', type=Path, help='threadtime logcat for one private test UID')
    check(parser.parse_args().log.read_text())
