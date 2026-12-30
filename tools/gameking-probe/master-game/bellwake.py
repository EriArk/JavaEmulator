# SPDX-License-Identifier: GPL-3.0-only
"""Bellwake 1.0. Original cartridge and reset stub for the portable gmaster probe."""

# Eight columns in RAM. Column 0 doubles as the right guard of the preceding
# row. The LCD shows just columns 1..7. Digits mark independent bell bits.
CHART = (
    '..1#..2',
    '.#.h.#.',
    '...#...',
    '##.#.#.',
    '...l..3',
    'H..#..#',
)
OARS = 32
CELLS = '########' + ''.join('#' + row for row in CHART) + '########'
HOME = CELLS.index('H')
BUOYS = [CELLS.index(digit) for digit in '123']

# 3 x 5 letters, each octal digit is a row, high bit at left.
FONT = dict(zip('0123456789', ('75557', '26227', '71747', '71717', '55711',
                              '74717', '74757', '71111', '75757', '75717')))
FONT.update({
    ' ': '00000', '/': '11244', '!': '22202', 'A': '25755', 'B': '65656',
    'C': '34443', 'D': '65556', 'E': '74647', 'F': '74644', 'G': '34553',
    'H': '55755', 'I': '72227', 'K': '55655', 'L': '44447', 'M': '57755',
    'N': '57775', 'O': '25552', 'P': '65644', 'R': '65655', 'S': '34216',
    'T': '72222', 'U': '55557', 'W': '55572', 'Y': '55222',
})


def columns(rows):
    """Pack vertical strips in LCD order, top dot in the least significant bit."""
    return bytes(sum((dot == '#') << y for y, dot in enumerate(col)) for col in zip(*rows))


def text(label, width):
    line = bytearray()
    for ch in label:
        for bit in (4, 2, 1):
            line.append(sum(bool(int(row) & bit) << y for y, row in enumerate(FONT[ch], 1)))
        line.append(0)
    assert len(line) - 1 <= width
    return line[:-1].center(width, b'\0')


def inverse(line):
    return bytes(b ^ 0xff for b in line)


# All sprites and lettering are drawn here. The outer two dots of the open
# sluice remain visible where the solid bars of the closed one retract.
WATER, REEF, SHUT, OPEN, BELL, PORT, BOAT = range(0, 56, 8)
TILES = (
    ('........', '........', '........', '........', '........', '..##....', '....#...', '........'),
    ('..###...', '.##.##..', '##...##.', '#######.', '.#######', '..######', '...####.', '........'),
    ('#######.', '.#.#.#..', '.#.#.#..', '.#.#.#..', '.#.#.#..', '.#.#.#..', '#######.', '........'),
    ('#######.', '.#...#..', '........', '........', '........', '.#...#..', '#######.', '........'),
    ('...#....', '..###...', '.#...#..', '.#...#..', '.#...#..', '#######.', '...#....', '........'),
    ('..###...', '..#.#...', '...#....', '.#####..', '#..#..#.', '.#.#.#..', '..###...', '........'),
    ('...#....', '..##....', '.###.#..', '####.##.', '...#....', '#######.', '.#####..', '........'),
)
FIND, RING, RETURN, ROCK, LOCK, MISS, EMPTY, WON, NO_UNDO = range(9)
PROMPTS = ('FIND BELLS', 'A RING  B UNDO', 'BACK TO PORT', 'REEF!', 'GATE SHUT',
           'NO BELL', 'DRY! B UNDO', 'WIN!  START', 'NO UNDO')


def heading(score):
    icon = columns(('...#....', '..###...', '..###...', '...#....', '...#....', '..###...',
                    '..###...', '...#....'))
    # Score, tide, paddle and remaining strokes. Last ten columns vary separately.
    return inverse(text(f'{score}/3', 16) + b'\x7e' +
                   text('HIGH' if score % 2 else 'LOW', 25) + b'\x7e' + icon)


# uPD78C11 instructions used below. Immediate data follows the mnemonic.
# Conditional instructions skip the next whole instruction when true.
LDAW, STAW, MVIW, ORIW, DCRW = 0x01, 0x63, 0x71, 0x15, 0x30
NEIW, EQIW, OFFIW = 0x65, 0x75, 0x55
NEI, EQI, OFFI, ANI, XRI, ADI = 0x67, 0x77, 0x57, 0x07, 0x16, 0x46
MVI_A, MVI_B, MVI_C, MVI_H = 0x69, 0x6a, 0x6b, 0x6e
MOV_B_A, MOV_C_A, MOV_L_A, MOV_A_B, MOV_A_C = 0x1a, 0x1b, 0x1f, 0x0a, 0x0b
LXI_H, LXI_D, LDAX_H, LDAX_H_PLUS, LDAX_H_A = 0x34, 0x24, 0x2b, 0x2d, 0xac
STAX_D, MVIX_D, INX_D, DCX_D = 0x3a, 0x4a, 0x22, 0x23
JMP, CALL, RET, DCR_B, DCR_C = 0x54, 0x40, 0xb8, 0x52, 0x53
PORT_C = (0x64, 0x02)
MOV_MC_A, MOV_A_PA, ANA_A_C = (0x4d, 0xd4), (0x4c, 0xc0), (0x60, 0x8b)


class Cartridge:
    """Tiny two-pass emitter. A string operand denotes a 16-bit address."""

    def __init__(self):
        self.data = bytearray()
        self.labels = {}
        self.refs = {}

    def label(self, name):
        assert name not in self.labels, name
        self.labels[name] = 0x8000 + len(self.data)

    def emit(self, *parts):
        for part in parts:
            if isinstance(part, str):
                self.refs[len(self.data)] = part
                self.data.extend(b'\0\0')
            elif isinstance(part, int):
                self.data.append(part)
            else:
                self.data.extend(part)

    def image(self):
        for offset, name in self.refs.items():
            self.data[offset:offset + 2] = self.labels[name].to_bytes(2, 'little')
        assert len(self.data) <= 8192
        return self.data.ljust(8192, b'\xff')


# Low addresses in the V=$ff work page. The chart occupies $00..$3f.
POS, BELLS, LEFT, SCORE, CUE, KEYS, LAST, OLD_BELLS, OLD_LEFT, SOUND = range(0x40, 0x4a)


def game(cart):
    emit, label = cart.emit, cart.label
    # MC=0 makes port C an output. DE stays on the LCD command or data port.
    emit(MVI_A, 0, MOV_MC_A, LXI_D, 0, 0x40, PORT_C, 6, MVIX_D, 0xaf)
    emit(MVIW, KEYS, 0xff)
    label('reset')
    emit(MVIW, POS, HOME, MVIW, BELLS, 0, MVIW, LEFT, OARS,
         MVIW, LAST, 0, MVIW, SOUND, 0)
    for cell, ch in enumerate(CELLS):
        if ch in '#.H':
            emit(MVIW, cell, {'#': REEF, '.': WATER, 'H': PORT}[ch])
    emit(JMP, 'update')

    # Previously released AND currently pressed. Holding a direction while
    # adding A rings once without moving again. Start and undo have priority.
    label('poll')
    emit(MOV_A_PA, MOV_B_A, XRI, 0xff, MOV_C_A, LDAW, KEYS,
         ANA_A_C, MOV_C_A, MOV_A_B, STAW, KEYS, MOV_A_C)
    emit(NEI, 0, JMP, 'poll', OFFI, 0x80, JMP, 'reset')
    emit(NEIW, CUE, WON, JMP, 'poll', OFFI, 0x10, JMP, 'undo')
    emit(NEIW, CUE, EMPTY, JMP, 'poll', OFFI, 0x20, JMP, 'ring')
    emit(ANI, 15)
    directions = {1: 1, 2: -1, 4: 8, 8: -8}
    for key in directions:
        emit(NEI, key, JMP, f'move{key}')
    emit(JMP, 'poll')
    for key, offset in directions.items():
        label(f'move{key}')
        emit(LDAW, POS, ADI, offset & 255, JMP, 'sail')

    label('sail')
    emit(MOV_C_A, MOV_L_A, MVI_H, 0xff, LDAX_H)
    emit(NEI, REEF, JMP, 'reef', NEI, SHUT, JMP, 'shut')
    emit(CALL, 'remember', MOV_A_C, STAW, POS, DCRW, LEFT, JMP, 'update')

    label('ring')
    emit(LDAW, POS)
    for bit, cell in enumerate(BUOYS):
        emit(NEI, cell, JMP, f'bell{bit}')
    emit(JMP, 'miss')
    for bit in range(3):
        label(f'bell{bit}')
        emit(OFFIW, BELLS, 1 << bit, JMP, 'miss', CALL, 'remember',
             ORIW, BELLS, 1 << bit, MVIW, SOUND, 1, JMP, 'update')

    label('remember')
    for src, dst in ((POS, LAST), (BELLS, OLD_BELLS), (LEFT, OLD_LEFT)):
        emit(LDAW, src, STAW, dst)
    emit(RET)
    label('undo')
    emit(NEIW, LAST, 0, JMP, 'nothing')
    for src, dst in ((LAST, POS), (OLD_BELLS, BELLS), (OLD_LEFT, LEFT)):
        emit(LDAW, src, STAW, dst)
    emit(MVIW, LAST, 0, JMP, 'update')
    for name, message in (('nothing', NO_UNDO), ('reef', ROCK), ('shut', LOCK), ('miss', MISS)):
        label(name)
        emit(MVIW, CUE, message, MVIW, SOUND, 2, JMP, 'draw')

    label('update')
    emit(LXI_H, 'counts', LDAW, BELLS, LDAX_H_A, STAW, SCORE)
    for bit, cell in enumerate(BUOYS):
        emit(MVIW, cell, BELL, OFFIW, BELLS, 1 << bit, MVIW, cell, WATER)
    for cell, low, high in ((CELLS.index('h'), SHUT, OPEN), (CELLS.index('l'), OPEN, SHUT)):
        emit(MVIW, cell, low, OFFIW, SCORE, 1, MVIW, cell, high)
    emit(MVIW, CUE, FIND, LDAW, POS, MOV_L_A, MVI_H, 0xff, LDAX_H,
         NEI, BELL, MVIW, CUE, RING)
    emit(EQIW, SCORE, 3, JMP, 'budget', MVIW, CUE, RETURN)
    emit(EQIW, POS, HOME, JMP, 'budget', MVIW, CUE, WON, MVIW, SOUND, 3, JMP, 'draw')
    label('budget')
    emit(NEIW, LEFT, 0, MVIW, CUE, EMPTY)


def display(cart):
    emit, label = cart.emit, cart.label

    def page(y):
        # Select top or bottom LCD, page and column zero, then stream data.
        emit(PORT_C, 2 if y < 4 else 4, MVIX_D, 0xb8 + y % 4, MVIX_D, 0, INX_D)

    def strip(var, count, width, name):
        for i in range(count):
            emit(NEIW, var, i, LXI_H, f'{name}{i}')
        emit(MVI_B, width - 1, CALL, 'copy')

    label('draw')
    page(0)
    strip(SCORE, 4, 51, 'head')
    strip(LEFT, OARS + 1, 10, 'left')
    emit(DCX_D)
    for y in range(1, 7):
        page(y)
        emit(MVIX_D, 0xff, MVIX_D, 0, MVI_H, 0x90)
        for x in range(1, 8):
            cell = y * 8 + x
            emit(LDAW, cell, NEIW, POS, cell, MVI_A, BOAT, MOV_L_A, CALL, 'tile')
        emit(MVIX_D, 0, MVIX_D, 0, MVIX_D, 0xff, DCX_D)
    page(7)
    strip(CUE, len(PROMPTS), 61, 'prompt')
    emit(DCX_D, PORT_C, 0, JMP, 'audio')
    label('tile')
    emit([LDAX_H_PLUS, STAX_D] * 8, RET)
    label('copy')
    # DCR skips the following jump on underflow, hence the width minus one.
    emit(LDAX_H_PLUS, STAX_D, DCR_B, JMP, 'copy', RET)


def audio(cart):
    emit, label = cart.emit, cart.label
    label('audio')
    emit(LDAW, SOUND, MVIW, SOUND, 0, NEI, 0, JMP, 'poll')
    emit(NEI, 2, JMP, 'knock', NEI, 3, JMP, 'fanfare')
    for i in range(1, 4):
        emit(NEIW, SCORE, i, JMP, f'note{i}')
    label('knock')
    emit(MVI_C, 7, CALL, 'low', JMP, 'poll')
    for i, cycles in enumerate((24, 30, 36), 1):
        label(f'note{i}')
        emit(MVI_C, cycles - 1, CALL, f'tone{i}', JMP, 'poll')
    label('fanfare')
    emit(MVI_C, 16, CALL, 'tone1', MVI_C, 20, CALL, 'tone2',
         MVI_C, 39, CALL, 'tone3', JMP, 'poll')
    # Short, blocking square waves on port C bit 4. No host audio synthesis.
    for name, delay in (('low', 240), ('tone1', 165), ('tone2', 132), ('tone3', 110)):
        label(name)
        for level in (16, 0):
            emit(PORT_C, level, MVI_B, delay)
            label(f'{name}.{level}')
            emit(DCR_B, JMP, f'{name}.{level}')
        emit(DCR_C, JMP, name, RET)


def images():
    # Reset stub only. Set SP=$fff0 and V=$ff (internal RAM), jump to $8000.
    boot = bytes((0x04, 0xf0, 0xff, 0x68, 0xff, JMP, 0, 0x80)).ljust(4096, b'\xff')
    cart = Cartridge()
    game(cart)
    display(cart)
    audio(cart)
    cart.label('counts')
    cart.emit(0, 1, 1, 2, 1, 2, 2, 3)
    assert len(cart.data) <= 0x1000
    cart.data.extend(b'\xff' * (0x1000 - len(cart.data)))
    for tile in TILES:
        cart.emit(columns(tile))
    for i in range(4):
        cart.label(f'head{i}')
        cart.emit(heading(i))
    for i in range(OARS + 1):
        cart.label(f'left{i}')
        cart.emit(inverse(text(f'{i:02}', 10)))
    for i, prompt in enumerate(PROMPTS):
        cart.label(f'prompt{i}')
        cart.emit(inverse(text(prompt, 61)))
    return boot, bytes(cart.image())
