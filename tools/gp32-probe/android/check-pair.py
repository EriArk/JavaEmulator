#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Read one isolated Android GP32 pair session from a UID-filtered threadtime log."""
import argparse
from pathlib import Path
import re


def require(ok, message):
    if not ok:
        raise ValueError(message)


def check(log):
    require(not re.search(r'FATAL EXCEPTION|E Pair(Card|Screen)\s*:', log), 'Player or card failure')
    records = re.findall(r'\s(\d+)\s+\d+\s+I\s+Pair(Card|Screen)\s*: (.*)', log)
    lines = [line for _, kind, line in records if kind == 'Card']
    expected = [('install', 0, 0), ('gxb', 0, 0), ('inspect', 1, 0), ('fxe', 1, 0),
                ('aliases', 1, 1), ('fxe', 1, 1), ('gxb', 1, 2), ('inspect', 2, 2)]
    entries = [match.groups() for line in lines if (match := re.fullmatch(
        r'(\w+) (gxb|fxe) plays=(\d+) media=(none|[0-9a-f]{64}) slot=(none|[0-9a-f]{64})', line))]
    require(len(entries) == 2 * len(expected), 'Incomplete or extra card sessions')
    media = entries[0][3]
    require(media != 'none', 'No private SmartMedia')
    slots = {}
    for i, (phase, first, second) in enumerate(expected):
        for j, (ext, plays) in enumerate([('gxb', first), ('fxe', second)]):
            p, kind, count, card, slot = entries[i * 2 + j]
            require((p, kind, int(count)) == (phase, ext, plays), f'History changed at {phase} {ext}')
            require(card == (media if j == 0 else 'none'), 'Media changed or shared')
            if plays:
                require(slot != 'none' and slot == slots.setdefault(ext, slot), 'Missing or changed slot')
            else:
                require(slot == 'none', 'Unexpected checkpoint')
    require(slots['gxb'] != slots['fxe'], 'Slots aliased')

    players = []
    for pid, kind, line in records:
        if kind != 'Screen':
            continue
        if line.startswith('begin '):
            players.append((pid, line[6:], []))
        require(players and players[-1][0] == pid, 'Unexpected player')
        players[-1][2].append(line)
    require([name for _, name, _ in players] == ['homebrew', 'diagnostic', 'diagnostic', 'homebrew'],
            'Wrong launch order')
    require(players[1][0] != players[2][0], 'No cold launch')
    for _, name, output in players:
        require(any(re.fullmatch(r'visible [1-9]\d* FPS', s) for s in output), f'Missing FPS for {name}')
        require(output[-1].startswith('pause frame='), 'Unfinished session')

    def boxes(lines):
        return [match.groups() for line in lines if (match := re.search(
            r'hash=(\w+) white=400 box=(\d+),(\d+) buttons=(\d+)$', line))]

    old, new = [boxes(players[i][2]) for i in (1, 2)]
    require(len(old) >= 3 and len(new) >= 2 and old[0] == new[0] and old[-1] == new[-1],
            'Diagnostic cold start or restored framebuffer differs')
    require(old[0][1:] == ('150', '110', '0') and int(old[-1][1]) > 150 and int(old[-1][2]) < 110
            and old[-1][3] == '0', 'Expected right then up, with a neutral saved input')
    print('Two independent slots, one memory card, two plays each. Diagnostic restored', *new[-1])
    print('Player PIDs', *(pid for pid, _, _ in players))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('log', type=Path)
    check(parser.parse_args().log.read_text())
