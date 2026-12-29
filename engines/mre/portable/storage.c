/* SPDX-License-Identifier: GPL-3.0-only */
// The only host paths visible to a VXP are relative to its own fs/c, d or e.
// Resolve one component at a time without following symlinks.
#include "api.h"
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>

enum { HANDLES = 16, NAME_BYTES = 256, FILE_LIMIT = 8 * 1024 * 1024, TOTAL_LIMIT = 16 * 1024 * 1024 };
typedef struct {
    int directory;
    char name[NAME_BYTES];
    uint8_t *bytes;
    unsigned length, capacity, offset;
    bool open, writable, dirty, write_failed;
} File;

static int root = -1;
static File files[HANDLES];
static unsigned allocated;
static uint32_t minimum_time, last_time;

// Drive time tracks wall seconds independently of fast-forward and state
// loads. A phone restarted within the same second gets a distinct boot tick.
uint32_t phone_clock(void) {
    uint32_t now = time(NULL);
    if (now < minimum_time) now = minimum_time;
    if (last_time < now) last_time = now;
    return last_time;
}

static int subdir(int parent, const char *name, bool create) {
    if (create && mkdirat(parent, name, 0700) && errno != EEXIST) return -1;
    return openat(parent, name, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
}

bool drives_open(const char *path) {
    if (root != -1) return false;
    int dir = open(path, O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC);
    if (dir < 0) return false;
    root = subdir(dir, "fs", true);
    close(dir);
    if (root < 0) return false;
    minimum_time = last_time = 0;
    int stamp = openat(root, ".rtc", O_RDONLY | O_NONBLOCK | O_NOFOLLOW | O_CLOEXEC);
    if (stamp >= 0) {
        uint32_t previous, now = time(NULL);
        if (read(stamp, &previous, 4) == 4 && previous >= now && previous - now < 300)
            minimum_time = previous + 1;
        close(stamp);
    }
    for (char letter = 'c'; letter <= 'e'; ++letter) {
        int drive = subdir(root, (char[]){letter, 0}, true);
        if (drive < 0) { drives_close(); return false; }
        close(drive);
    }
    return true;
}

static int resolve(uint32_t addr, char *name) {
    char path[NAME_BYTES];
    unsigned n = vm_length(addr, 2);
    if (!n || n >= NAME_BYTES || !range(addr, 2 * n + 2)) return -1;
    for (unsigned i = 0; i < n; ++i) {
        uint16_t c = read16(addr + 2 * i);
        if (c < 32 || c >= 127 || (c == ':' && i != 1)) return -1;
        path[i] = c == '\\' ? '/' : (char)c;
    }
    path[n] = 0;
    char *part = path;
    char drive = 'c';
    if (n >= 2 && path[1] == ':') {
        drive = path[0] | 32;
        if (drive < 'c' || drive > 'e') return -1;
        part += 2;
    }
    if (*part == '/') ++part;
    int dir = subdir(root, (char[]){drive, 0}, false);
    while (dir >= 0) {
        char *slash = strchr(part, '/');
        if (slash) *slash = 0;
        if (!*part || !strcmp(part, ".") || !strcmp(part, "..") || strchr(part, ':') ||
            !strncmp(part, ".mre-save-", 10)) {
            close(dir);
            return -1;
        }
        if (!slash) {
            memcpy(name, part, strlen(part) + 1);
            return dir;
        }
        int next = subdir(dir, part, false);
        close(dir);
        dir = next;
        part = slash + 1;
    }
    return -1;
}

static bool reserve(File *f, unsigned size) {
    if (size <= f->capacity) return true;
    if (size > FILE_LIMIT || size - f->capacity > TOTAL_LIMIT - allocated) return false;
    uint8_t *data = realloc(f->bytes, size);
    if (!data) return false;
    memset(data + f->capacity, 0, size - f->capacity);
    allocated += size - f->capacity;
    f->capacity = size;
    f->bytes = data;
    return true;
}

static void release(File *f) {
    if (!f->open) return;
    close(f->directory);
    allocated -= f->capacity;
    free(f->bytes);
    *f = (File){0};
}

static int open_file(uint32_t address, unsigned mode) {
    if (mode != 1 && mode != 2 && mode != 4 && mode != 8) return -1;
    unsigned index = 0;
    while (index < HANDLES && files[index].open) ++index;
    if (index == HANDLES) return -1;
    File *f = &files[index];
    f->directory = resolve(address, f->name);
    if (f->directory < 0) return -1;
    f->open = true;
    f->writable = mode != 1;
    struct stat st;
    int result = fstatat(f->directory, f->name, &st, AT_SYMLINK_NOFOLLOW);
    if (result) {
        if (errno != ENOENT || mode == 1) goto error;
        f->dirty = true;
    } else if (!S_ISREG(st.st_mode) || st.st_size < 0 || st.st_size > FILE_LIMIT) goto error;
    else if (mode == 4) f->dirty = true;
    else {
        if (!reserve(f, st.st_size)) goto error;
        int fd = openat(f->directory, f->name, O_RDONLY | O_NOFOLLOW | O_CLOEXEC);
        if (fd < 0) goto error;
        while (f->length < f->capacity) {
            ssize_t got = read(fd, f->bytes + f->length, f->capacity - f->length);
            if (got < 0 && errno == EINTR) continue;
            if (got <= 0) break;
            f->length += got;
        }
        close(fd);
        if (f->length != f->capacity) goto error;
        if (mode == 8) f->offset = f->length;
    }
    return index + 1;
error:
    release(f);
    return -1;
}

static bool commit(File *f) {
    if (f->write_failed) return false;
    if (!f->dirty) return true;
    char tmp[64];
    snprintf(tmp, sizeof(tmp), ".mre-save-%ld-%u", (long)getpid(), (unsigned)(f - files));
    int fd = openat(f->directory, tmp, O_CREAT | O_EXCL | O_WRONLY | O_NOFOLLOW | O_CLOEXEC, 0600);
    if (fd < 0) return false;
    unsigned size = 0;
    while (size < f->length) {
        ssize_t wrote = write(fd, f->bytes + size, f->length - size);
        if (wrote < 0 && errno == EINTR) continue;
        if (wrote <= 0) break;
        size += wrote;
    }
    bool ok = size == f->length && !fsync(fd);
    if (close(fd)) ok = false;
    if (!ok || renameat(f->directory, tmp, f->directory, f->name)) {
        unlinkat(f->directory, tmp, 0);
        return false;
    }
    f->dirty = false;
    return true;
}

bool drives_busy(void) {
    for (unsigned i = 0; i < HANDLES; ++i) if (files[i].open) return true;
    return false;
}

bool drives_close(void) {
    bool ok = true;
    for (unsigned i = 0; i < HANDLES; ++i) {
        // Preserve the last commit if guest execution failed during a save.
        if ((files[i].dirty && *mre_error()) || !commit(&files[i])) ok = false;
        release(&files[i]);
    }
    if (root >= 0) {
        if (last_time) {
            int stamp = openat(root, ".rtc", O_WRONLY | O_CREAT | O_NOFOLLOW | O_CLOEXEC | O_NONBLOCK, 0600);
            if (stamp >= 0) {
                if (write(stamp, &last_time, 4) == 4) fsync(stamp);
                close(stamp);
            }
        }
        close(root);
    }
    root = -1;
    return ok;
}

static int path_op(Service id, uint32_t path) {
    char name[NAME_BYTES];
    int dir = resolve(path, name);
    if (dir < 0) return -1;
    int result = -1;
    struct stat st;
    if (id == API_file_mkdir) result = mkdirat(dir, name, 0700);
    else if (!fstatat(dir, name, &st, AT_SYMLINK_NOFOLLOW)) {
        if (id == API_file_get_attributes) {
            if (S_ISREG(st.st_mode)) result = 0x20;
            if (S_ISDIR(st.st_mode)) result = 0x10;
        } else if (S_ISREG(st.st_mode)) result = unlinkat(dir, name, 0);
    }
    close(dir);
    return result;
}

uint32_t storage(Service id, const uint32_t *a) {
    switch (id) {
        case API_get_system_driver: return 'C';
        case API_get_removeable_driver: case API_get_removable_driver: return 'E';
        case API_file_open: return open_file(a[0], a[1]);
        case API_file_mkdir: case API_file_delete: case API_file_get_attributes: return path_op(id, a[0]);
        default: break;
    }
    if (a[0] - 1 >= HANDLES || !files[a[0] - 1].open) return -1;
    File *f = &files[a[0] - 1];
    switch (id) {
        case API_file_commit: return commit(f) ? 0 : -1;
        case API_file_close:
            if (f->write_failed) { release(f); return -1; }
            if (!commit(f)) return -1;
            release(f);
            return 0;
        case API_file_tell: return f->offset;
        case API_file_getfilesize:
            if (!range(a[1], 4)) return -1;
            write32(a[1], f->length);
            return 0;
        case API_file_seek: {
            if (a[2] < 1 || a[2] > 3) return -1;
            int64_t next = (int32_t)a[1];
            next += a[2] == 1 ? 0 : a[2] == 2 ? f->offset : f->length;
            if (next < 0 || next > FILE_LIMIT) return -1;
            f->offset = next;
            return 0;
        }
        case API_file_read: case API_file_write: {
            unsigned size = a[2];
            bool count_valid = range(a[3], 4);
            if (count_valid) write32(a[3], 0);
            if (!size) return 0;
            if (id == API_file_read) {
                if (!count_valid || !range(a[1], size) || f->offset >= f->length) return 0;
                if (size > f->length - f->offset) size = f->length - f->offset;
                memcpy(mem(a[1]), f->bytes + f->offset, size);
            } else {
                if (!f->writable || f->write_failed) return 0;
                if (!count_valid || !range(a[1], size) || !reserve(f, f->offset + size)) {
                    // Neither commit nor shutdown may publish a truncated replacement.
                    f->write_failed = true;
                    return 0;
                }
                memcpy(f->bytes + f->offset, mem(a[1]), size);
                if (f->offset + size > f->length) f->length = f->offset + size;
                f->dirty = true;
            }
            f->offset += size;
            write32(a[3], size);
            return size;
        }
        default: return -1;
    }
}
