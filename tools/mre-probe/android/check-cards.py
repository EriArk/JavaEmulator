#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Verify the two MRE walkthroughs from separate UID-filtered Android logs."""
import argparse
from pathlib import Path
import re


def require(ok, msg):
    if not ok:
        raise ValueError(msg)


def observe(path, phases):
    text = path.read_text()
    require(not re.search(r'FATAL EXCEPTION| E (VxpCard|VxpScreen|AbyssHandheld|AbyssMRE|AAudio)', text),
            'Check the player error log')
    names = ['flappybird.vxp', 'Calculator.vxp', 'LittleDues.vxp']
    plays = [0, 0, 0]
    cards, sessions = [], []
    for pid, tag, payload in re.findall(r'\s(\d+)\s+\d+\s+I\s+Vxp(Card|Screen)\s*: (.*)', text):
        if tag == 'Card':
            record = re.fullmatch(r'(\S+) (\S+) plays=(\d+)(?: pad=(\d+))? state=(\S+) pet=(\S+)', payload)
            if record:
                cards.append(record.groups())
        elif payload.startswith('begin '):
            sessions.append((pid, payload[6:] + '.vxp', []))
        elif payload.startswith('frame='):
            require(sessions and pid == sessions[-1][0], 'Wrong frame producer')
            sessions[-1][2].append(int(payload.split('crc=')[1], 16))
    require(len(cards) == len(phases) * 3, 'Missing or extra card groups')
    require([s[1] for s in sessions] == [p for p in phases if p in names], 'Unexpected player order')
    require(len(re.findall(r'VxpScreen:\s+visible [1-9]\d* FPS\b', text)) == len(sessions),
            'Missing a positive FPS reading')
    for n, phase in enumerate(phases):
        for i, title in enumerate(names):
            p, name, count, _, slot, pet = cards[3*n+i]
            require((p, name, int(count)) == (phase, title, plays[i]), 'Unexpected history or card order')
            if i or not plays[0]:
                require(slot == 'none', 'Unexpected player state')
            if i != 2 or not plays[2]:
                require(pet == 'none', 'Unexpected guest file')
        if phase in names:
            plays[names.index(phase)] += 1
    print(path.name, 'final history', plays)
    return cards, sessions


def check(player, controls):
    f, c, p = 'flappybird.vxp', 'Calculator.vxp', 'LittleDues.vxp'
    cards, sessions = observe(player, ['install', f, 'inspect', f, c, c, 'inspect'])
    slots = [s[4] for s in cards[6::3]]
    require(len(set(slots)) == 1 and re.fullmatch(r'11374096/[a-f0-9]{64}', slots[0]),
            'Flappy Bird slot changed or absent')
    first, second, arithmetic, cold = sessions
    require(first[0] != second[0] and arithmetic[0] != cold[0], 'Expected new player processes')
    over = 0xd504af7c
    require(over in first[2] and first[2][-1] != over, 'No restart after Game Over')
    require(second[2][-1] == over and second[2].count(over) >= 2 and second[2][-2] != over,
            'Missing return to the captured Game Over screen')
    frames = arithmetic[2]
    require(frames[0] == cold[2][0] == 0xb9ede572 and 0xd6d2b129 in frames
            and 0x16379f9b in frames[frames.index(0xd6d2b129)+1:], 'Calculator readings')
    cards, sessions = observe(controls, ['install', c, p, 'inspect', p, 'inspect'])
    require([s[3] for s in cards] == ['1', '2', '2'] * 6, 'Unexpected touch preferences')
    pets = [s[5] for s in cards[11::3]]
    require(all(re.fullmatch(r'34/[a-f0-9]{64}', item) for item in pets)
            and pets[0] == pets[1] != pets[2], 'LittleDues did not preserve and update its guest save')
    _, first, second = sessions
    require(first[0] != second[0] and all(0x2a5ef5f8 in s[2] for s in (first, second)),
            'Missing inventory across player processes')
    print('Stable machine slot, settled answers, per-game touch settings and guest file verified')


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('player', type=Path)
    cli.add_argument('controls', type=Path)
    args = cli.parse_args()
    check(args.player, args.controls)
