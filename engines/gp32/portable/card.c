/* SPDX-License-Identifier: GPL-3.0-only */
// Small-page NAND. Geometry and GPIO references are listed in NOTICE.txt.
#include "card.h"
#include <errno.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>
#include <zlib.h>

static struct {
    uint8_t *image, *pages, id[3];
    unsigned rows, row_bytes, block, length;
    bool dirty, legacy;
    char path[4096];
} media;

static const uint8_t model[] = {0xe3, 0xe6, 0x73, 0x75, 0x76, 0x79};

static bool geometry(FILE *in, uint8_t *id, unsigned *length, unsigned *rows) {
    if (fseek(in, 0, SEEK_END)) return false;
    long bytes = ftell(in);
    if (bytes <= 0 || fseek(in, 0, SEEK_SET)) return false;
    for (unsigned i = 0; i < sizeof(model); ++i) {
        *rows = 8192u << i;
        long raw = *rows * GP_PAGE;
        if (bytes == raw) {
            id[0] = 0xec;
            id[1] = model[i];
            id[2] = 0;
        } else if (bytes == raw + 1024) {
            if (fread(id, 1, 3, in) != 3 || (id[0] != 0xec && id[0] != 0x98) ||
                id[1] != model[i] || fseek(in, 0, SEEK_SET)) return false;
        } else continue;
        *length = bytes;
        return true;
    }
    return false;
}

void card_close(void) {
    free(media.image);
    memset(&media, 0, sizeof(media));
}

static bool read_pages(FILE *file) {
    media.image = malloc(media.length);
    bool ok = media.image && fread(media.image, 1, media.length, file) == media.length &&
              fgetc(file) == EOF && !ferror(file);
    fclose(file);
    if (!ok) { card_close(); return false; }
    media.pages = media.image + (media.length - media.rows * GP_PAGE);
    media.row_bytes = media.rows > 65536 ? 3 : 2;
    media.block = media.rows <= 16384 ? 16 : 32;
    return true;
}

// Direct boot only mounts an explicitly supplied writable copy in this game's
// save directory. Never infer a card from the firmware or GP32emu save names.
bool card_open_homebrew(const char *saves) {
    card_close();
    if (!saves || snprintf(media.path, sizeof(media.path), "%s/homebrew.portable.smc", saves)
            >= (int)sizeof(media.path)) return false;
    struct stat st;
    if (lstat(media.path, &st)) return errno == ENOENT;
    if (!S_ISREG(st.st_mode)) return false;
    FILE *file = fopen(media.path, "rb");
    if (!file) return false;
    if (!geometry(file, media.id, &media.length, &media.rows)) {
        fclose(file);
        return false;
    }
    return read_pages(file);
}

bool card_open(const char *path, const char *saves) {
    card_close();
    if (!saves || snprintf(media.path, sizeof(media.path), "%s/card.portable.smc", saves)
            >= (int)sizeof(media.path)) return false;
    FILE *file = fopen(path, "rb");
    if (!file) return false;
    bool ok = geometry(file, media.id, &media.length, &media.rows);
    // A damaged saved image must stop loading. Never replace it with a new game.
    const char *names[] = {"card.portable.smc", "card.smc"};
    for (unsigned i = 0; ok && i < 2; ++i) {
        char candidate[4096];
        if (snprintf(candidate, sizeof(candidate), "%s/%s", saves, names[i])
                >= (int)sizeof(candidate)) { ok = false; break; }
        FILE *saved = fopen(candidate, "rb");
        if (!saved) {
            if (errno != ENOENT) ok = false;
            continue;
        }
        fclose(file);
        file = saved;
        unsigned rows, length;
        uint8_t id[3];
        ok = geometry(file, id, &length, &rows) && rows == media.rows &&
             !memcmp(id, media.id, 2);
        if (ok) {
            media.length = length;
            memcpy(media.id, id, 3);
            media.legacy = i == 1;
        }
        break;
    }
    if (ok) return read_pages(file);
    fclose(file);
    card_close();
    return false;
}

bool card_present(void) { return media.image != NULL; }
uint32_t card_crc(void) { return crc32(0, media.image, media.length); }

bool card_flush(void) {
    return !media.dirty || card_checkpoint();
}

bool card_checkpoint(void) {
    // GP32emu can change card.smc after we save its CRC, even before the
    // first guest write. Keep the exact bytes we opened with this state.
    if (!media.dirty && !media.legacy) return true;
    char tmp[4096];
    if (snprintf(tmp, sizeof(tmp), "%s.tmp", media.path) >= (int)sizeof(tmp)) return false;
    // Discard a stale temporary name without truncating any file it links to.
    if (unlink(tmp) && errno != ENOENT) return false;
    FILE *out = fopen(tmp, "wbx");
    if (!out) return false;
    bool ok = fwrite(media.image, 1, media.length, out) == media.length &&
              !fflush(out) && !fsync(fileno(out));
    if (fclose(out)) ok = false;
    if (!ok || rename(tmp, media.path)) {
        unlink(tmp);
        return false;
    }
    media.dirty = media.legacy = false;
    return true;
}

static bool addressed(const GpNand *n) {
    return n->cycles == media.row_bytes + (n->command != 0x60) && n->row < media.rows;
}

static void command(GpNand *n, uint8_t op) {
    if (op == 0x10 || op == 0xd0) {
        bool program = op == 0x10;
        n->error = n->command != (program ? 0x80 : 0x60) || !addressed(n);
        if (!n->error) {
            if (program) {
                uint8_t *dst = media.pages + n->row * GP_PAGE;
                for (unsigned i = 0; i < GP_PAGE; ++i) {
                    if (dst[i] & ~n->page[i]) media.dirty = true;
                    dst[i] &= n->page[i];
                }
            } else {
                uint32_t first = n->row & ~(media.block - 1);
                memset(media.pages + first * GP_PAGE, 0xff, media.block * GP_PAGE);
                media.dirty = true;
                if (n->area == 256) n->area = 0;
            }
        }
        op = 0x70;
    }
    if (op == 0xff) n->error = 0;
    // Spare selection survives program confirmation and status reads.
    if (op == 0 || op == 0xff) n->area = 0;
    else if (op == 1) n->area = 256;
    else if (op == 0x50) n->area = 512;
    if (op == 0x80) memset(n->page, 0xff, sizeof(n->page));
    n->command = op;
    n->cycles = n->row = n->column = 0;
}

static void address(GpNand *n, uint8_t value) {
    if (n->command == 0x90) {
        n->column = value;
        return;
    }
    unsigned column = n->command != 0x60;
    if (n->cycles >= media.row_bytes + column) {
        n->cycles = 5; // invalidate this command until the next setup
        return;
    }
    if (column && !n->cycles) {
        n->column = n->area + (value & (n->area == 512 ? 15 : 255));
        if (n->area == 256) n->area = 0; // Upper half applies to this column only.
    } else n->row |= (uint32_t)value << (8 * (n->cycles - column));
    ++n->cycles;
}

static uint8_t read_byte(GpNand *n) {
    if (n->command == 0x70) return 0xc0 | n->error;
    if (n->command == 0x90) return n->column < 3 ? media.id[n->column++] : 0xff;
    if (n->command != 0 && n->command != 1 && n->command != 0x50) return 0xff;
    if (!addressed(n) || n->column >= GP_PAGE) return 0xff;
    uint8_t value = media.pages[n->row * GP_PAGE + n->column++];
    if (n->column == GP_PAGE) {
        n->column = n->area == 512 ? 512 : 0;
        ++n->row;
    }
    return value;
}

void card_signal(GpNand *n, const uint32_t *gpio, unsigned word, uint32_t old) {
    if (!media.image || (gpio[9] & 0x80)) return;
    bool output = gpio[2] & 1;
    if (!output && word == 9 && (old & 0x100) && !(gpio[9] & 0x100) && !(gpio[12] & 0x30)) {
        n->rx = read_byte(n);
    } else if (output && word == 12 && (old & 8) && !(gpio[12] & 8)) {
        uint8_t byte = gpio[3];
        if (gpio[12] & 32) command(n, byte);
        else if (gpio[12] & 16) address(n, byte);
        else if (n->command == 0x80 && addressed(n) && n->column < GP_PAGE)
            n->page[n->column++] = byte;
    }
}
