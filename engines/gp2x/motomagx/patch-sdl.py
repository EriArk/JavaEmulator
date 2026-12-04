"""Apply the handset SDL transport and advertise the MAGX physical RGB565 LCD."""
from pathlib import Path
import subprocess
import sys

tree = Path(sys.argv[1])
shared = Path(__file__).resolve().parents[1] / 'linuxphones/patch-sdl.py'
subprocess.run([sys.executable, shared, tree], check=True)
video = tree / 'src/video/dummy/SDL_nullvideo.c'
source = video.read_text()
# SDL maintains the game's indexed shadow surface and applies its physical palette
# when presenting to the 16-bit LCD. A native 8-bit dummy surface skips that step.
for old, new in (
        ('vformat->BitsPerPixel = 8;', 'vformat->BitsPerPixel = 16;'),
        ('vformat->BytesPerPixel = 1;', 'vformat->BytesPerPixel = 2;'),
        ('return (SDL_Rect **) -1;', 'return format->BitsPerPixel == 16 ? (SDL_Rect **)-1 : NULL;')):
    if source.count(old) != 1:
        raise ValueError('Unexpected SDL 1.2.15 video backend: ' + old)
    source = source.replace(old, new)
video.write_text(source)
