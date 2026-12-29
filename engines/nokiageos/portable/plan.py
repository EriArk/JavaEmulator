# SPDX-License-Identifier: GPL-3.0-only
"""Static inventory of build inputs. This does not run a compiler or resolve C++ symbols."""
from hashlib import sha256
from pathlib import Path
from posixpath import dirname, join, normpath
import re
if __package__:
    from .selection import ARM_CO, DOS, OMITTED_CPP, OMITTED_C
else:
    from selection import ARM_CO, DOS, OMITTED_CPP, OMITTED_C

HERE = Path(__file__).resolve().parent
TARGETS = ('android', 'host')
ADAPTERS = ('devices.cpp', 'front.cpp', 'strings.cpp', 'text.cpp', 'video.cpp', '../native/runner.c')
INCLUDES = ('local/include', 'src/dosbox-svn/src', 'src/libretro-common/include', 'src/dosbox-svn/include')
DEFINES = ('-DNDEBUG', '-D__LIBRETRO__', '-DWITH_FAKE_SDL', '-DDISABLE_DYNAREC', '-DGEOS_PORTABLE',
           '-UANDROID', '-DDB_HAVE_CLOCK_GETTIME=1', '-DRENDER_USE_ADVANCED_SCALERS=1')
SYSTEM = frozenset(('algorithm assert.h cctype cerrno cmath cstdlib cstring ctype.h dirent.h errno.h '
                    'fcntl.h float.h fstream inttypes.h iostream iterator libgen.h limits limits.h '
                    'list malloc.h map math.h memory.h pwd.h sstream stdarg.h stdbool.h stddef.h '
                    'stdint.h stdio.h stdlib.h string string.h strings.h sys/stat.h sys/types.h '
                    'sys/time.h time.h unistd.h vector').split())
# Evaluate only disabled imports at this pin. Unknown conditions contribute both branches.
OFF = {
    'nonlibc.h': 'ANDROID', 'os2.h': 'OS2', 'fpu_instructions_x86.h': 'C_FPU_X86',
    'midi_coremidi.h': 'C_SUPPORTS_COREMIDI', 'midi_coreaudio.h': 'C_SUPPORTS_COREAUDIO',
    'midi_win32.h': 'WIN32', 'midi_alsa.h': 'HAVE_ALSA', 'png.h': 'C_SSHOT',
    '../libs/zmbv/zmbv.cpp': 'C_SRECORD', 'sys/timeb.h': 'else:defined(DB_HAVE_CLOCK_GETTIME)',
    'psp2/io/dirent.h': 'VITA', 'psp2/io/fcntl.h': 'VITA', 'psp2/io/stat.h': 'VITA',
    'pspiofilemgr.h': 'PSP', 'switch.h': 'HAVE_LIBNX',
    **{h: 'WIN32' for h in ('direct.h', 'windows.h', 'io.h', 'mmsystem.h', 'shlobj.h')},
    **{f'render_{name}.h': 'RENDER_USE_ADVANCED_SCALERS>2' for name in
       ('templates_hq', 'templates_hq2x', 'templates_hq3x', 'templates_sai', 'loops')},
}
DIRECTIVE = re.compile(r'^\s*#\s*(include|if|ifdef|ifndef|elif|else|endif)\b(.*)$', re.M)
# Catch reintroduced packed initializers, even when an upstream name changes.
PACKED = re.compile(r'(?:\b0[xX][0-9a-fA-F]{2,8}[\s,]+){12,}|(?:\b[0-9]{1,3}\s*,\s*){20,}')
REPEAT_TIMING = 'src/' + DOS + 'src/hardware/keyboard.cpp'
REGISTRATION = re.compile(r'^(?!\s*//).*?->Add(?:InitFunction|Section_prop|Section_line)\([^&\n]*&(\w+)', re.M)
HANDLER = re.compile(r'^(?:static\s+)?void\s+(\w+)\s*\(\s*Section\s*\*[^);]*\)\s*\{', re.M)
DATA_MARKERS = (
    'int10_font_08[256 * 8] = {', 'video_parameter_table_vga[', 'video_parameter_table_ega[',
    'static Bit8u vga_palette[', 'static Bit8u text_palette[', 'taken from VGABIOS',
    'based on code by reenigne', 'LOADROM.COM', 'co_swap_function', 'mprotect(',
    'VKBD_Present(', 'filestream_vfs_init(', 'filestream_open(', 'libretro_set_core_options(',
    'libretro_core_options.h',
    'TandyConfig', 'SetupTandyBios', 'scan_to_scanascii', 'defaultCursorMask[CURSORY] = {',
    'Ripped some source', 'Took this from bochs', 'const unsigned char t[0x25]',
)


def imports(content):
    stack = []
    for directive, rest in DIRECTIVE.findall(content):
        field = ''.join(rest.split())
        if directive in ('if', 'ifdef', 'ifndef'):
            stack.append(('!' if directive == 'ifndef' else '') + field)
        elif directive == 'elif':
            stack[-1] = field
        elif directive == 'else':
            stack[-1] = 'else:' + stack[-1]
        elif directive == 'endif':
            stack.pop()
        else:
            match = re.match(r'\s*([<"])([^>"]+)[>"]', rest)
            if not match:
                raise ValueError(f'Non-literal include {rest}')
            yield match[1], match[2], stack
    if stack:
        raise ValueError('Unclosed source conditional')


def build_plan(source, files, target):
    if target not in TARGETS:
        raise ValueError('Unknown Communicator target')
    cpp = sorted(name for name in files if name.endswith('.cpp'))
    if (len(cpp) != 87 or any(not n.startswith(DOS) for n in cpp)
            or set(files) & (OMITTED_CPP | OMITTED_C) or {n for n in files if n.endswith('.c')} != {ARM_CO}):
        raise ValueError('Recheck the complete upstream build inventory')
    units = ['src/' + name for name in cpp]
    units.append('src/' + ARM_CO if target == 'android' else 'local/host-co.c')
    units.extend('local/' + name for name in ADAPTERS)
    headers = {'src/' + name for name in files if name.endswith('.h')}
    headers.update('local/include/' + name for name in
                   ('SDL.h', 'adjust.h', 'colours.h', 'keys.h', 'libretro_dosbox.h', 'no_cd.h', 'pointer.h'))
    inputs = set(units) | headers
    if len(units) != len(set(units)):
        raise ValueError('Duplicate compile unit')
    pending = units + ['src/libretro-common/include/retro_endianness.h']
    seen, system, skipped = set(), set(), set()
    registered, handlers = set(), {}
    errors = []
    while pending:
        name = pending.pop()
        if name in seen:
            continue
        seen.add(name)
        kind, path = name.split('/', 1)
        item = (source if kind == 'src' else HERE) / path
        if item.is_symlink() or not item.is_file():
            raise ValueError(f'Missing or linked build input {item}')
        data = item.read_text('latin-1')
        if name == 'src/' + DOS + 'src/dosbox.cpp':
            registered = set(REGISTRATION.findall(data)) - {'DEBUG_Init', 'IPX_Init'}
        if name.endswith('.cpp'):
            for hook in HANDLER.findall(data):
                handlers.setdefault(hook, []).append(name)
        for match in PACKED.finditer(data):
            values = match[0].strip().strip(',').split(',')
            if all(value.strip() == '0' for value in values):
                continue  # Invalid ModR/M addressing slots.
            if name == REPEAT_TIMING and len(values) == 31 and 'static const int repeat[]' in data:
                continue  # The 32 AT auto-repeat timings. The last has no trailing comma.
            errors.append(f'Review packed initializer in {name} at offset {match.start()}')
        for marker in DATA_MARKERS:
            if marker in data:
                errors.append(f'Review {marker} in {name}')
        for delim, header, conditions in imports(data):
            roots = ((dirname(name),) if delim == '"' else ()) + INCLUDES
            candidates = {normpath(join(root, header)) for root in roots} & inputs
            if len(candidates) == 1:
                pending.extend(candidates)
            elif candidates:
                raise ValueError(f'Ambiguous header {header} in {name}')
            elif header in SYSTEM or header == ('aaudio/AAudio.h' if target == 'android' else 'ucontext.h'):
                system.add(header)
            elif header == 'aaudio/AAudio.h' and '!GEOS_HOST' in conditions:
                skipped.add(header)
            elif header in ('direct.h', 'io.h') and any('_MSC_VER' in c for c in conditions):
                skipped.add(header)
            elif header in OFF and any(OFF[header] in c for c in conditions):
                skipped.add(header)
            else:
                errors.append(f'Unexpected include {header} in {name} under {conditions}')
    if seen != inputs:
        errors.append(f'Unreferenced source inputs {sorted(inputs - seen)}')
    if not {'CDROM_Image_Init', 'DOS_KeyboardLayout_Init', 'SBLASTER_Init'} <= registered:
        errors.append('Check the DOSBOX_Init section registrations')
    for hook in sorted(registered):
        if len(handlers.get(hook, [])) != 1:
            errors.append(f'Expected one Section handler for {hook}, found {handlers.get(hook, [])}')
    if errors:
        raise ValueError('\n'.join(errors))
    lines = ''.join(f'{name}\n' for name in units)
    print(f'{target} plan {sha256(lines.encode()).hexdigest()}, {len(units)} units, {len(headers)} headers, '
          f'{len(system)} system imports, {len(skipped)} inactive imports, {len(registered)} section handlers')
    return lines


def write_plans(source, files):
    for target in TARGETS:
        lines = build_plan(source, files, target)
        (source / (target + '.list')).write_text(lines, encoding='ascii')
    (source / 'defines.list').write_text('\n'.join(DEFINES) + '\n', encoding='ascii')
    (source / 'includes.list').write_text('\n'.join(INCLUDES) + '\n', encoding='ascii')
