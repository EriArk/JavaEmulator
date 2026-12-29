// SPDX-License-Identifier: GPL-3.0-only
// Only the portable per-title directory is writable. Never mount the old
// engine's database directory or follow a guest path outside the SD root.
#include "zodiac.h"
#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <stdlib.h>
#include <strings.h>
#include <sys/stat.h>
#include <unistd.h>

enum { FILE_ERROR = 0x2a02, BAD_REF = 0x2a03, EXISTS = 0x2a06, AT_END = 0x2a07,
       MISSING = 0x2a08, NO_CARD = 0x2a09, BAD_NAME = 0x2a0e, IS_DIR = 0x2a12,
       MAX_FILES = 32, MAX_FILE = 32 << 20 };
static int ram, card, handles[MAX_FILES];
static bool dirty[MAX_FILES];

// The Palm ScummVM stdio layer deletes, creates and then truncates an sNN
// slot before serializing the new state. Keep the last closed slot visible
// on the host until the guest closes a nonempty replacement successfully.
static struct {
    int parent;
    char name[256], temp[64];
    unsigned op, handle;
    bool failed;
} slot;

static bool slot_name(const char *name) {
    const char *p = strrchr(name, '.');
    return scumm && p && strlen(p) == 4 && (p[1] == 's' || p[1] == 'S') &&
           p[2] >= '0' && p[2] <= '9' && p[3] >= '0' && p[3] <= '9';
}

static void discard_slot(void) {
    if (!slot.op) return;
    if (slot.temp[0]) unlinkat(ram, slot.temp, 0);
    close(slot.parent);
    memset(&slot, 0, sizeof slot);
}

bool slot_busy(void) { return slot.op != 0; }

static bool finish_delete(void) {
    if (slot.op != 219) return true;
    bool ok = !unlinkat(slot.parent, slot.name, 0);
    discard_slot();
    return ok;
}

bool finish_storage(void) {
    return finish_delete() && !slot_busy() && flush_storage();
}

static bool same_slot(int dir, const char *name) {
    struct stat a, b;
    return slot.op && !strcasecmp(slot.name, name) && !fstat(dir, &a) && !fstat(slot.parent, &b) &&
           a.st_dev == b.st_dev && a.st_ino == b.st_ino;
}

static uint32_t slot_operation(int dir, const char *name, unsigned id, const uint32_t *a) {
    struct stat st;
    bool exists = !fstatat(dir, name, &st, AT_SYMLINK_NOFOLLOW);
    if ((!exists && errno != ENOENT) || (exists && (!S_ISREG(st.st_mode) || st.st_nlink != 1)))
        return FILE_ERROR;
    if (slot.op && (!same_slot(dir, name) || slot.op == 223)) return FILE_ERROR;
    if (id == 219 && (!exists || slot.op)) return MISSING;
    if (id == 218 && (slot.op == 218 || (exists && !slot.op))) return EXISTS;
    if (!slot.op) {
        slot.parent = dup(dir);
        if (slot.parent < 0) return FILE_ERROR;
        strcpy(slot.name, name);
    }
    slot.op = id;
    if (id != 223) return 0;
    for (unsigned i = 0; i < MAX_FILES; ++i) {
        if (handles[i] != -1) continue;
        char temp[64];
        snprintf(temp, sizeof temp, ".scummvm-%d.tmp", (int)getpid());
        int fd = openat(ram, temp, O_CREAT | O_RDWR | O_EXCL | O_NOFOLLOW, 0600);
        if (fd < 0) break;
        strcpy(slot.temp, temp);
        handles[i] = fd;
        dirty[i] = false;
        slot.handle = i + 1;
        write32(a[3], i + 1);
        return 0;
    }
    discard_slot();
    return FILE_ERROR;
}
static struct Iterator {
    DIR *stream;
    char next[256];
    uint32_t attr, step;
} iterators[MAX_FILES];

static DIR *contents(int dir) {
    int fd = openat(dir, ".", O_DIRECTORY | O_RDONLY);
    if (fd < 0) return NULL;
    DIR *stream = fdopendir(fd);
    if (!stream) close(fd);
    return stream;
}

static bool advance(struct Iterator *it) {
    struct dirent *entry;
    while ((entry = readdir(it->stream))) {
        const char *name = entry->d_name;
        if (!strcmp(name, ".") || !strcmp(name, "..") || strchr(name, '\\') ||
            strlen(name) >= sizeof it->next) continue;
        struct stat st;
        if (fstatat(dirfd(it->stream), name, &st, AT_SYMLINK_NOFOLLOW)) continue;
        if (S_ISDIR(st.st_mode)) it->attr = 0x10;
        else if (S_ISREG(st.st_mode) && st.st_nlink == 1) it->attr = 0x20;
        else continue;
        strcpy(it->next, name);
        return true;
    }
    return false;
}

static void end_list(unsigned i) {
    if (iterators[i].stream) closedir(iterators[i].stream);
    iterators[i] = (struct Iterator){0};
}

static uint32_t enumerate(unsigned i, uint32_t cursor, uint32_t info) {
    struct Iterator *it = iterators + i;
    uint32_t step = read32(cursor);
    write32(cursor, UINT32_MAX);
    if (!step) {
        end_list(i);
        it->stream = contents(handles[i]);
        if (!it->stream) return FILE_ERROR;
        if (!advance(it)) {
            end_list(i);
            return 0x290d;
        }
    }
    if (!it->stream || step != it->step) return 0x290d;
    uint32_t name = read32(info + 4);
    unsigned capacity = read16(info + 8);
    write32(info, it->attr);
    if (name && capacity) {
        size_t n = strlen(it->next);
        if (n >= capacity) n = capacity - 1;
        char *out = span(name, n + 1);
        memcpy(out, it->next, n);
        out[n] = 0;
    }
    if (advance(it)) write32(cursor, ++it->step);
    else end_list(i);
    return 0;
}

// The card is case insensitive. Prefer an exact match and refuse ambiguous
// aliases on host file systems that allow multiple case variants.
static bool resolve(int dir, const char *name, char out[256]) {
    struct stat st;
    if (strlen(name) >= 256 || !strcmp(name, "..") || !strcmp(name, ".")) return false;
    if (!fstatat(dir, name, &st, AT_SYMLINK_NOFOLLOW)) {
        if (S_ISLNK(st.st_mode)) return false;
        strcpy(out, name);
        return true;
    }
    if (errno != ENOENT) return false;
    DIR *stream = contents(dir);
    if (!stream) return false;
    struct dirent *e;
    bool found = false;
    strcpy(out, name);
    while ((e = readdir(stream))) {
        if (strcasecmp(e->d_name, name)) continue;
        if (found) {
            closedir(stream);
            return false;
        }
        strcpy(out, e->d_name);
        found = true;
    }
    closedir(stream);
    return true;
}

static int directory(const char *path) {
    if (mkdir(path, 0700) && errno != EEXIST) fail("Cannot create Zodiac data directory");
    int fd = open(path, O_RDONLY | O_DIRECTORY | O_NOFOLLOW);
    if (fd < 0) fail("Cannot open Zodiac data directory");
    return fd;
}

void open_storage(const char *path) {
    ram = directory(path);
    card = directory("card");
    for (unsigned i = 0; i < MAX_FILES; ++i) handles[i] = -1;
    if (atexit(discard_slot)) fail("Cannot initialize Zodiac storage");
}

bool flush_storage(void) {
    for (unsigned i = 0; i < MAX_FILES; ++i) {
        if (handles[i] < 0 || !dirty[i]) continue;
        if (fsync(handles[i])) return false;
        dirty[i] = false;
    }
    return true;
}

// Preference records are versioned, use an independent namespace, and are
// replaced in one rename before reporting success to the guest.
static uint32_t preference(const uint32_t *a, bool save) {
    char name[40], temp[56];
    snprintf(name, sizeof name, "%08x-%04x-%u.pref", a[0], a[1] & 65535, !!(a[save ? 5 : 4] & 255));
    if (save) {
        uint16_t version = a[2], size = a[4];
        const void *src = size ? span(a[3], size) : NULL;
        snprintf(temp, sizeof temp, ".%s.%d", name, (int)getpid());
        int fd = openat(ram, temp, O_CREAT | O_WRONLY | O_EXCL | O_NOFOLLOW, 0600);
        if (fd < 0) fail("Cannot create Zodiac preferences");
        bool ok = write(fd, &version, 2) == 2 && (!size || write(fd, src, size) == size) && !fsync(fd);
        if (close(fd) || !ok || renameat(ram, temp, ram, name)) {
            unlinkat(ram, temp, 0);
            fail("Cannot save Zodiac preferences");
        }
        return 0;
    }
    int fd = openat(ram, name, O_RDONLY | O_NOFOLLOW | O_NONBLOCK);
    if (fd < 0) {
        if (errno != ENOENT) fail("Cannot open Zodiac preferences");
        if (a[3]) write16(a[3], 0);
        return UINT32_MAX;
    }
    struct stat info;
    int16_t version;
    if (fstat(fd, &info) || !S_ISREG(info.st_mode) || info.st_size < 2 || info.st_size > 65537 ||
        read(fd, &version, 2) != 2) fail("Invalid Zodiac preferences");
    uint16_t size = info.st_size - 2;
    if (a[3]) {
        unsigned n = read16(a[3]);
        if (n > size) n = size;
        if (n && a[2] && read(fd, span(a[2], n), n) != (ssize_t)n) fail("Cannot read Zodiac preferences");
        write16(a[3], size);
    }
    close(fd);
    return (int32_t)version;
}

static uint32_t by_name(unsigned id, const uint32_t *a) {
    if ((uint16_t)a[0] != 2) return NO_CARD;
    const char *path = string_at(a[1]);
    if (trace) fprintf(stderr, "card %.256s\n", path);
    if (!*path || strlen(path) >= 1024) return BAD_NAME;
    char copy[1024];
    strcpy(copy, path);
    char *state;
    char *name = strtok_r(copy, "/\\", &state);
    if (!name) {
        if (id != 223 || (a[2] & 0x1c)) return BAD_NAME;
        for (unsigned i = 0; i < MAX_FILES; ++i) {
            if (handles[i] >= 0) continue;
            handles[i] = dup(card);
            if (handles[i] < 0) break;
            dirty[i] = false;
            write32(a[3], i + 1);
            return 0;
        }
        return FILE_ERROR;
    }
    int dir = dup(card);
    if (dir < 0) return FILE_ERROR;
    uint32_t result = BAD_NAME;
    for (;;) {
        char resolved[256];
        if (!resolve(dir, name, resolved)) break;
        name = resolved;
        char *next = strtok_r(NULL, "/\\", &state);
        if (!next) {
            bool replace = id == 223 && (a[2] & 0x14) == 0x14;
            if (slot.op == 219 && (!(id == 218 || replace) || !same_slot(dir, name)) && !finish_delete())
                break;
            if (slot_name(name) && (id == 218 || id == 219 || replace)) {
                result = slot_operation(dir, name, id, a);
            } else if (id == 213) {
                result = mkdirat(dir, name, 0700) == 0 ? 0 : errno == EEXIST ? EXISTS : FILE_ERROR;
            } else if (id == 219) {
                result = unlinkat(dir, name, 0) == 0 ? 0 : errno == ENOENT ? MISSING : FILE_ERROR;
            } else {
                int flags = (a[2] & 4) ? O_RDWR : O_RDONLY;
                if (a[2] & 8) flags |= O_CREAT;
                if (id == 218) flags = O_WRONLY | O_CREAT | O_EXCL;
                int fd = openat(dir, name, flags | O_NOFOLLOW | O_NONBLOCK, 0600);
                if (fd < 0) {
                    result = errno == ENOENT ? MISSING : errno == EEXIST ? EXISTS : FILE_ERROR;
                    break;
                }
                result = FILE_ERROR;
                if (id == 218) result = 0;
                else {
                    struct stat info;
                    if (!fstat(fd, &info) && (S_ISREG(info.st_mode) || S_ISDIR(info.st_mode)) &&
                        (S_ISDIR(info.st_mode) || info.st_nlink == 1)) {
                        for (unsigned i = 0; i < MAX_FILES; ++i) {
                            if (handles[i] != -1) continue;
                            bool truncate_file = (a[2] & 0x14) == 0x14;
                            if (truncate_file && ftruncate(fd, 0)) break;
                            handles[i] = fd;
                            dirty[i] = truncate_file;
                            write32(a[3], i + 1);
                            fd = -1;
                            result = 0;
                            break;
                        }
                    }
                }
                if (fd >= 0) close(fd);
            }
            break;
        }
        int sub = openat(dir, name, O_NOFOLLOW | O_DIRECTORY | O_RDONLY);
        if (sub < 0) {
            result = MISSING;
            break;
        }
        close(dir);
        dir = sub;
        name = next;
    }
    close(dir);
    return result;
}

uint32_t storage(unsigned id, const uint32_t *a) {
    uint32_t i = a[0] - 1, n = a[1];
    switch (id) {
        case 140: case 142: return preference(a, id == 142);
        case 213: case 218: case 219: case 223: return by_name(id, a);
        case 241: {
            bool first = read32(n) == 0;
            write16(a[0], first ? 2 : 0);
            write32(n, UINT32_MAX);
            return first ? 0 : 0x502;
        }
        case 472: {
            char path[80];
            snprintf(path, sizeof path, "/PALM/Programs/%s-%c%c%c%c", title,
                     creator >> 24, creator >> 16 & 255, creator >> 8 & 255, creator & 255);
            if (n) write16(n, 2);
            size_t len = strlen(path) + 1;
            if (len > (uint16_t)a[3]) return 0x2a01;
            if (a[2]) memcpy(span(a[2], len), path, len);
            return 0;
        }
        case 474: return a[0] == 2 ? 2 : 0;
    }
    if (i >= MAX_FILES || handles[i] < 0) return BAD_REF;
    int fd = handles[i];
    struct stat info;
    if (fstat(fd, &info)) return FILE_ERROR;
    switch (id) {
        case 214: return enumerate(i, n, a[2]);
        case 217: {
            end_list(i);
            bool ok = !dirty[i] || !fsync(fd);
            handles[i] = -1;
            if (close(fd)) ok = false;
            if (slot.handle == i + 1) {
                ok = ok && !slot.failed && info.st_size > 0 &&
                     !renameat(ram, slot.temp, slot.parent, slot.name);
                discard_slot();
                if (!ok) fail("Cannot complete ScummVM save. Previous slot retained.");
            }
            return ok ? 0 : FILE_ERROR;
        }
        case 220: return lseek(fd, 0, SEEK_CUR) >= info.st_size ? AT_END : 0;
        case 221: write32(n, S_ISDIR(info.st_mode) ? 0x10 : 0); return 0;
        case 224: case 233: {
            if (S_ISDIR(info.st_mode)) return IS_DIR;
            if (n > MAX_FILE || (id == 233 && lseek(fd, 0, SEEK_CUR) > (off_t)(MAX_FILE - n))) {
                if (slot.handle == i + 1 && id == 233) slot.failed = true;
                return FILE_ERROR;
            }
            void *data = n ? span(a[2], n) : NULL;
            ssize_t done = id == 224 ? read(fd, data, n) : write(fd, data, n);
            if (slot.handle == i + 1 && id == 233 && done != (ssize_t)n) slot.failed = true;
            if (a[3]) write32(a[3], done < 0 ? 0 : (uint32_t)done);
            if (done < 0) return FILE_ERROR;
            if (id == 233) dirty[i] = true;
            return done == n ? 0 : id == 224 ? AT_END : FILE_ERROR;
        }
        case 228: {
            if (n > 2) return FILE_ERROR;
            off_t pos = lseek(fd, (int32_t)a[2], n == 0 ? SEEK_SET : n == 1 ? SEEK_CUR : SEEK_END);
            if (pos < 0) return FILE_ERROR;
            if (pos > info.st_size) lseek(fd, 0, SEEK_END);
            return pos >= info.st_size ? AT_END : 0;
        }
        case 231: write32(n, info.st_size); return 0;
        case 232: write32(n, lseek(fd, 0, SEEK_CUR)); return 0;
        default: return 0x2a10;
    }
}
