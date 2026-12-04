// SPDX-License-Identifier: GPL-3.0-only
// Built in one translation unit with the pinned private gm0 backend.
#define SDL_MAIN_HANDLED
#define main gm0_desktop_main
#include "gm0.c"
#undef main
#include <fcntl.h>

#ifdef ABYSS_TINY_ARCADE
#define GAME_OFFSET 0x10000
#else
#define GAME_OFFSET 0x4000
#endif

static int card_fd = -1;
static char flash_path[PATH_MAX];
static uint8_t flash_saved[FLASH_SIZE];
static bool card_error;

static bool write_at(int fd, const void *buffer, size_t len, off_t pos) {
    const uint8_t *bytes = buffer;
    while (len) {
        ssize_t n = pwrite(fd, bytes, len, pos);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) return false;
        bytes += n; len -= n; pos += n;
    }
    return true;
}
static bool replace_file(const char *path, const uint8_t *data, size_t len) {
    char tmp[PATH_MAX];
    if (snprintf(tmp, sizeof(tmp), "%s.tmp", path) >= (int)sizeof(tmp)) return false;
    int fd = open(tmp, O_CREAT | O_TRUNC | O_WRONLY, 0600);
    if (fd < 0) return false;
    bool ok = write_at(fd, data, len, 0) && fsync(fd) == 0;
    if (close(fd) || !ok || rename(tmp, path)) { unlink(tmp); return false; }
    return true;
}
static bool read_exact(FILE *fp, uint8_t *buffer, size_t size) {
    return fread(buffer, 1, size, fp) == size && fgetc(fp) == EOF && !ferror(fp);
}
static void meta_store_sector(uint32_t lba, const uint8_t *data) {
    if (!write_at(card_fd, data, 512, (off_t)lba * 512)) card_error = true;
    sdDirty = 1;
}
bool meta_open(const char *game, const char *saves) {
    char root[PATH_MAX], card[PATH_MAX];
    if (snprintf(card,sizeof(card),"%s/sd.img",saves) >= (int)sizeof(card) ||
        snprintf(flash_path,sizeof(flash_path),"%s/flash.bin",saves) >= (int)sizeof(flash_path) ||
        snprintf(root,sizeof(root),"%s",game) >= (int)sizeof(root)) return false;
    char *slash = strrchr(root, '/');
    if (!slash) return false;
    strcpy(slash + 1, "sd");
    reset_machine();
#ifdef ABYSS_TINY_ARCADE
    tiny_reset();
#endif

    FILE *fp = fopen(game, "rb");
    if (!fp) return false;
    memset(flash, 0xff, sizeof(flash));
    size_t length = fread(flash+GAME_OFFSET, 1, sizeof(flash)-GAME_OFFSET, fp);
    bool valid = length >= 96 && fgetc(fp) == EOF && !ferror(fp);
    fclose(fp);
    if (!valid) return false;
    fp = fopen(flash_path, "rb");
    if (fp) { valid = read_exact(fp, flash, sizeof(flash)); fclose(fp); if (!valid) return false; }
    else if (errno != ENOENT) return false;
    memcpy(flash_saved,flash,sizeof(flash));
    fp = fopen(card, "rb");
    if (fp) {
        struct stat st;
        valid = fstat(fileno(fp), &st) == 0 && st.st_size > 0 && st.st_size <= 128*1024*1024;
        if (valid) { sd_size = st.st_size; sd_image = malloc(sd_size); valid = sd_image && read_exact(fp,sd_image,sd_size); }
        fclose(fp);
        if (!valid) return false;
    } else {
        if (errno != ENOENT) return false;
        fat_build_from_dir(root);
        if (!sd_card_data() || !replace_file(card,sd_card_data(),sd_card_size())) return false;
        fatFileCount = 0;
    }
    card_fd = open(card, O_RDWR);
    if (card_fd < 0) return false;
    card_error = false; buttonData = 0xff;
    memset(&aqP,0,sizeof(aqP)); memset(&aqC,0,sizeof(aqC)); aqC.refill = 1;
    boot_vectors();
    return true;
}
bool meta_flush(void) {
    if (card_error || (sdDirty && fsync(card_fd))) return false;
    sdDirty = 0;
    if (memcmp(flash_saved, flash, sizeof(flash))) {
        if (!replace_file(flash_path,flash,sizeof(flash))) return false;
        memcpy(flash_saved,flash,sizeof(flash));
    }
    return true;
}
void meta_close(void) {
    if (card_fd >= 0) close(card_fd);
    card_fd = -1;
    sd_unload();
}
const uint16_t *meta_frame(uint8_t held, int16_t *mono) {
    unsigned previous = meta_pixels;
    buttonData = (uint8_t)~held;
    step_batch_meta(emu_nextFrameTick);
    emu_nextFrameTick = tickCount + frame_ticks();
    audio_frame();
    audio_cb(NULL,(uint8_t *)mono,804 * sizeof(*mono));
    return meta_pixels != previous ? pix : NULL;
}
