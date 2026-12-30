# SPDX-License-Identifier: GPL-3.0-only
"""Read selected OpenType records only after verifying the exact font hashes."""
import re
from struct import iter_unpack, unpack_from


def u16(data, offset):
    return unpack_from('>H', data, offset)[0]


def tables(data):
    directory = data[12:12 + 16 * u16(data, 4)]
    return {tag: data[start:start + size]
            for tag, _, start, size in iter_unpack('>4sIII', directory)}


def names(table):
    """Windows English records in the name table."""
    records = table[6:6 + 12 * u16(table, 2)]
    strings = table[u16(table, 4):]
    return {key: strings[pos:pos + size].decode('utf-16-be')
            for platform, _, lang, key, size, pos in iter_unpack('>6H', records)
            if platform == 3 and lang == 0x409}


def advances(font):
    """Decode the Windows BMP cmap and horizontal advances of these two faces."""
    cmap = font[b'cmap']
    entries = cmap[4:4 + 8 * u16(cmap, 2)]
    offsets = [pos for p, e, pos in iter_unpack('>HHI', entries) if (p, e) == (3, 1)]
    if len(offsets) != 1 or u16(cmap, offsets[0]) != 4:
        raise ValueError('Expected a single Windows Unicode BMP format 4 table')
    data = cmap[offsets[0]:]
    count = u16(data, 6) // 2
    last_metric = u16(font[b'hhea'], 34) - 1
    result = {}
    for i in range(count):
        end = u16(data, 14 + 2 * i)
        start = u16(data, 16 + 2 * (count + i))
        delta = u16(data, 16 + 2 * (2 * count + i))
        # idRangeOffset is relative to the address of its own word.
        index = 16 + 2 * (3 * count + i)
        offset = u16(data, index)
        for code in range(start, end + 1):
            glyph = code
            if offset:
                glyph = u16(data, index + offset + 2 * (code - start))
                if not glyph:
                    continue
            glyph = (glyph + delta) & 0xffff
            if glyph:
                result[code] = u16(font[b'hmtx'], 4 * min(glyph, last_metric))
    return result


def check_wine(ttf, sfd, postscript):
    font = tables(ttf)
    info = names(font[b'name'])
    source = sfd.decode('utf-8')
    grant = info[13].splitlines()[0]
    if (info[6] != postscript or f'FontName: {postscript}\n' not in source or
            'Larry Snyder' not in info[0] or 'Bitstream Vera Sans' not in info[0] or
            'Copyright: ' + info[0] not in source or grant not in source or
            'GNU Lesser General Public License' not in grant or
            'either version 2.1 of the License, or (at your option) any later version' not in grant):
        raise ValueError(f'Unexpected Wine attribution or license for {postscript}')
    # Ignore unencoded glyphs. Bold U+02C9 has AltUni2 between Encoding and Width.
    entries = re.findall(r'^Encoding: \d+ (\d+) \d+\n(?:AltUni2: [^\n]*\n)?Width: (\d+)$',
                         source, re.MULTILINE)
    widths = {int(code): int(width) for code, width in entries}
    if len(widths) != len(entries) or widths != advances(font):
        raise ValueError(f'Unicode coverage or horizontal advance mismatch for {postscript}')
    return len(widths)


def check_liberation(ttf, name):
    info = names(tables(ttf)[b'name'])
    if (info[5] != 'Version 2.1.5' or '2010 Google Corporation' not in info[0] or
            '2012 Red Hat, Inc.' not in info[0] or 'SIL Open Font License, Version 1.1' not in info[13]):
        raise ValueError(f'Unexpected Liberation version, attribution or license for {name}')
