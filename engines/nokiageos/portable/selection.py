# SPDX-License-Identifier: GPL-3.0-only
"""Rules applied to verified upstream text before creating the distributable subset."""
import re

DOS = 'dosbox-svn/'
COMMON = 'libretro-common/'
METADATA = {DOS + name for name in ('.gitmodules', 'libretro/svn', 'libretro/Makefile.common')}
STAMP = '// AbyssME 2026-12-29. See engines/nokiageos/portable/NOTICE.txt.\n'
# Compare the whole upstream unit list, including disabled Makefile branches.
EXCLUDED = {
    'local display and keys': 'libretro/libretro_gfx libretro/libretro_mapper libretro/libretro_vkbd',
    'interpreter only': 'src/cpu/core_dyn_x86 src/cpu/core_dynrec',
    'one disk and US keys': 'src/dos/cdrom_image src/dos/cdrom_audio src/dos/dos_keyboard_layout',
    'Windows only': 'src/dos/cdrom_aspi_win32 src/dos/cdrom_ioctl_win32',
    'no external ports': ('src/hardware/serialport/directserial src/hardware/serialport/libserial '
                          'src/hardware/serialport/misc_util src/hardware/serialport/nullmodem '
                          'src/hardware/serialport/softmodem src/hardware/ipx src/hardware/ipxserver'),
    'PC speaker only': ('src/hardware/adlib src/hardware/dbopl src/hardware/disney '
                        'src/hardware/gameblaster src/hardware/gus src/hardware/sblaster '
                        'src/hardware/tandy_sound src/hardware/mame/fmopl src/hardware/mame/saa1099 '
                        'src/hardware/mame/sn76496 src/hardware/mame/ymf262'),
    'derive parameters from emulated VGA': 'src/ints/int10_vptable',
}
OMITTED_CPP = {DOS + unit + '.cpp' for group in EXCLUDED.values() for unit in group.split()}
# Only the coroutine ABI and the libretro C API are needed. No file stream service.
OMITTED_C = {COMMON + unit + '.c' for unit in (
    'compat/compat_strcasestr compat/compat_strl compat/fopen_utf8 encodings/encoding_utf '
    'file/file_path file/file_path_io streams/file_stream string/stdstring time/rtime '
    'vfs/vfs_implementation libco/libco').split()}
ARM_CO = COMMON + 'libco/aarch64.c'
COMMON_FILES = {ARM_CO} | {COMMON + 'include/' + header + '.h' for header in (
    'libco', 'libretro', 'retro_common_api', 'retro_endianness', 'retro_inline')}


def check_upstream(metadata, files):
    if metadata[DOS + 'libretro/svn'].strip() != b'r4494':
        raise ValueError('Unexpected upstream SVN label')
    modules = metadata[DOS + '.gitmodules'].decode('ascii')
    if not re.search(r'path = libretro/deps/common\s+url = https://github.com/libretro/libretro-common\.git\b',
                     modules):
        raise ValueError('Unexpected common submodule')
    makefile = metadata[DOS + 'libretro/Makefile.common'].decode('ascii')
    listed = re.findall(r'\$\((CORE_DIR|LIBRETRO_COMM_DIR)\)/([^\s]+?\.(?:cpp|c))(?=\s|$)', makefile)
    names = [(COMMON + path if root == 'LIBRETRO_COMM_DIR' else DOS + path)
             .replace('dosbox-svn/libretro/deps/common/', COMMON) for root, path in listed]
    requested = {name for name in files if name.endswith(('.cpp', '.c'))} - {ARM_CO}
    expected = requested | OMITTED_CPP | OMITTED_C
    if len(names) != len(set(names)) or set(names) != expected or requested & (OMITTED_CPP | OMITTED_C):
        raise ValueError(f'Upstream build list mismatch {sorted(set(names) ^ expected)}')
    print(f'Matched {len(names)} Makefile units, {len(requested)} retained, '
          f'{len(OMITTED_CPP)} C++ and {len(OMITTED_C)} C exclusions accounted for')


def once(text, old, new=''):
    if text.count(old) != 1:
        raise ValueError(f'Expected one upstream marker {old!r}')
    return text.replace(old, new)


def span(text, start, end, new=''):
    first = text.index(start)
    last = text.index(end, first) if end else len(text)
    return once(text, text[first:last], new)


def clean(name, data):
    """Drop unneeded assets and APIs at selection time, including from source packages."""
    if not name.startswith(DOS):
        return data
    path = name[len(DOS):]
    # Preserve legacy encodings and line endings outside the replacements.
    text = data.decode('latin-1')
    if path == 'libretro/libretro.cpp':
        text = span(text, '#include <streams/file_stream.h>', '#include "setup.h"',
                    '#include "libretro_dosbox.h"\n#include <sys/stat.h>\n\n')
        text = span(text, 'bool check_blaster_variables(', 'static void start_dosbox(',
                    'void core_autoexec() {}\nstatic void check_variables() {}\n\n')
        text = span(text, '   /* Hand file access over', '    environ_cb = cb;')
        text = once(text, '    libretro_set_core_options(cb);\n')
        text = once(text, 'bool mount_overlay = true;', 'bool mount_overlay = false;')
        text = once(text, 'VKBD_Present(', 'GeosPresent(')
    elif path == 'src/cpu/instructions.h':
        text = span(text, '//Took this from bochs', '#define MULB(', '#include "adjust.h"\n\n')
        text = span(text, "/* let's hope bochs", '#define BSWAPW(')
    elif path == 'src/dos/cdrom.h':
        text = span(text, '#include "SDL_thread.h"', '#define RAW_SECTOR_SIZE')
        text = span(text, 'class CDROM_Interface_SDL :', 'class CDROM_Interface_Fake :')
        text = span(text, 'class CDROM_Interface_Image :', '#endif /* __CDROM_INTERFACE__ */',
                    '#include "no_cd.h"\n')
    elif path == 'src/dos/dos_files.cpp':
        text = span(text, 'char DOS_ToUpper(char c) {', '#define FCB_SEP',
                    'char DOS_ToUpper(char c); // See strings.cpp.\n')
    elif path == 'src/dos/dos_programs.cpp':
        text = span(text, 'class LOADROM : public Program', '#if C_DEBUG\nclass BIOSTEST')
        text = once(text, '\tPROGRAMS_MakeFile("LOADROM.COM", LOADROM_ProgramStart);\n')
        text = re.sub(r'^\tMSG_Add\("PROGRAM_LOADROM_.*\n', '', text, flags=re.M)
    elif path == 'src/gui/render.cpp':
        text = once(text, '#include "render_glsl.h"')
    elif path == 'src/gui/midi.cpp':
        text = once(text, '#include "midi_oss.h"', '// No host MIDI device.')
    elif path == 'src/hardware/serialport/serialport.cpp':
        for header in ('directserial', 'softmodem', 'nullmodem'):
            text = once(text, '#include "' + header + '.h"\n')
    elif path == 'src/hardware/vga_other.cpp':
        text = span(text, 'static void update_cga16_color(void) {', 'static void IncreaseHue(',
                    'static void update_cga16_color(void) {} // No composite output.\n\n')
    elif path == 'src/ints/bios_keyboard.cpp':
        text = span(text, '/* Nice table from BOCHS', 'bool BIOS_AddKeyToBuffer(',
                    '#include "keys.h"\n\n')
        if text.count('scan_to_scanascii[scancode]') != 14:
            raise ValueError('Changed keyboard dispatch')
        text = text.replace('scan_to_scanascii[scancode]', 'GeosBiosKey(scancode)')
    elif path == 'src/ints/int10.cpp':
        text = span(text, 'static void SetupTandyBios(void) {', 'void INT10_Init(')
        text = once(text, '\tif (IS_TANDY_ARCH) SetupTandyBios();\n')
    elif path == 'src/ints/mouse.cpp':
        text = span(text, 'static Bit16u defaultScreenMask[', 'static Bit16u userdefScreenMask[',
                    '#include "pointer.h"\n')
        text = once(text, '\tmouse.screenMask = defaultScreenMask;',
                    '\tGeosPointer();\n\tmouse.screenMask = defaultScreenMask;')
    elif path == 'src/misc/support.cpp':
        text = span(text, 'void upcase(std::string &str) {', 'static char buf[1024];',
                    '// The command-line helpers are provided by strings.cpp.\n')
        text = once(text, 'log_cb(RETRO_LOG_ERROR, buf);', 'log_cb(RETRO_LOG_ERROR, "%s", buf);')
    elif path == 'src/ints/int10_memory.cpp':
        # All five bitmaps follow the checksum routine. Keep the declarations in int10.h.
        text = span(text, 'Bit8u int10_font_08[256 * 8] = {', None)
        text = once(text, 'void INT10_SetupRomMemory(void) {',
                    'void GeosBuildFonts();\nvoid INT10_SetupRomMemory(void) {\n\tGeosBuildFonts();')
        for height in (14, 16):
            text = once(text, f'int10.rom.font_{height}_alternate),0x1d);',
                        f'int10.rom.font_{height}_alternate),0);')
    elif path == 'src/ints/int10_modes.cpp':
        text = span(text, 'static Bit8u text_palette[64][3]', 'VideoModeBlock * CurMode;',
                    '#include "colours.h"\n\n')
        text = once(text, '\t/* Set vga attrib register into defined state */',
                    '\tGeosRecordMode(crtc_base, seq_data, misc_output, att_data, gfx_data);\n\n'
                    '\t/* Set vga attrib register into defined state */')
    elif path == 'src/ints/int10_pal.cpp':
        # Independent, rounded BT.601 luma, saturated at a six-bit DAC.
        text, count = re.subn(r'/\* calculate clamped intensity, taken from VGABIOS \*/\n'
                              r'\s*Bit32u i=.*\n\s*Bit8u ic=.*;',
                              'const unsigned luma = (299u*red + 587u*green + 114u*blue + 500u) / 1000u;\n'
                              '\t\tconst Bit8u ic = luma < 64u ? Bit8u(luma) : 63;', text)
        if count != 3:
            raise ValueError('Unexpected palette implementation')
    else:
        return data
    return (STAMP + text).encode('latin-1')
