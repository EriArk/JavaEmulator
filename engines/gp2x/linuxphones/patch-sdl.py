"""Prepare a scratch tree of SDL 1.2.15 for the Linux handset guest."""
from pathlib import Path
import shutil
import sys

root = Path(sys.argv[1])
video = root / 'src/video/dummy/SDL_nullvideo.c'
audio = root / 'src/audio/disk/SDL_diskaudio.c'
shutil.copyfile(Path(__file__).with_name('sdl-display.inc'), video.with_name('sdl-display.inc'))
def replace(path, old, new):
    source = path.read_text()
    if source.count(old) != 1:
        raise ValueError(f'Unexpected SDL source in {path}: {old}')
    path.write_text(source.replace(old, new))

replace(video, '#define DUMMYVID_DRIVER_NAME', '#include "sdl-display.inc"\nstatic void phone_events(_THIS) { phone_pump(this->screen); }\n#define DUMMYVID_DRIVER_NAME')
replace(video, '= DUMMY_PumpEvents;', '= phone_events;')
# The dummy display has no hardware palette. Give SDL a true-color target so
# it converts indexed pixels with the current game palette before presentation.
allocation = 'this->hidden->buffer = SDL_malloc(width * height * (bpp / 8));'
replace(video, allocation, """/* SDL performs the indexed-to-RGB blit with the active display palette. */
	if (bpp == 8 && (flags & SDL_HWPALETTE)) {
		bpp = 16;
	}
	""" + allocation)
replace(video, '/* do nothing. */', 'redraw = 1; phone_present(this->screen);')
replace(video, '/* do nothing of note. */', 'redraw = 1;')
replace(video, 'if (this->screen->pixels != NULL)', 'phone_close();\n\tif (this->screen->pixels != NULL)')
replace(audio, 'written = SDL_RWwrite(this->hidden->output,\n                        this->hidden->mixbuf, 1,\n                        this->hidden->mixlen);', '''written = 0;
    while (written < this->hidden->mixlen) {
        Uint32 n = this->hidden->mixlen - written;
        if (n > 4096) n = 4096;
        Uint32 header[4] = {n, this->spec.freq, this->spec.channels, (this->spec.format & 255)};
        if (SDL_RWwrite(this->hidden->output, header, 4, 4) != 4 ||
            SDL_RWwrite(this->hidden->output, this->hidden->mixbuf + written, 1, n) != n) break;
        written += n;
    }''')
replace(audio,'this->hidden->mixlen = spec->size;', '''spec->format = AUDIO_S16LSB;
    SDL_CalculateAudioSpec(spec);
    this->hidden->write_delay = (1000 * spec->samples + spec->freq / 2) / spec->freq;
    this->hidden->mixlen = spec->size;''')
