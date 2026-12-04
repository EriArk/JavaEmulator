"""Install the AbyssME host into a dedicated checkout of Firebird f75e590."""
from pathlib import Path
import shutil
import sys

root = Path(sys.argv[1])
lcd = root / 'core/lcd.c'
original = lcd.read_text()
if 'abyss_lcd_frame();' not in original:
    anchor = '    gif_new_frame();'
    if original.count(anchor) != 1:
        raise SystemExit('Unexpected lcd_event implementation')
    lcd.write_text(original.replace(anchor, '    extern void abyss_lcd_frame(void);\n'
                                   '    abyss_lcd_frame();\n' + anchor))
shutil.copyfile(Path(__file__).with_name('main.cpp'), root / 'headless/main.cpp')
# The upstream headless benchmark switches on unthrottled execution at reset.
makefile = root / 'headless/Makefile'
flags = makefile.read_text()
if ' -DBENCHMARK' in flags:
    makefile.write_text(flags.replace(' -DBENCHMARK', ''))
