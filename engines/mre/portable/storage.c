/* SPDX-License-Identifier: GPL-3.0-only */
// The only host paths visible to a VXP are relative to its own fs/c, d or e.
// Resolve one component at a time without following symlinks.
#include "api.h"
#include <dirent.h>
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <sys/stat.h>
#include <time.h>
#include <unistd.h>

enum { HANDLES = 16, PATH_UNITS = 256, NAME_BYTES = 256, FILE_LIMIT = 8 * 1024 * 1024, TOTAL_LIMIT = 16 * 1024 * 1024 };
typedef struct {
    int directory;
    char name[NAME_BYTES];
    char output_path[DRIVE_PATH_BYTES];
    uint8_t *bytes;
    unsigned length, capacity, offset;
    bool open, writable, dirty, write_failed;
} File;

static int root = -1;
static File files[HANDLES];
static File *startup_output;
enum { SEARCHES = 8, SEARCH_LIMIT = 4096, INFO_BYTES = 524, EXT_INFO_BYTES = 592 };
typedef struct {
    DIR *dir;
    uint16_t pattern[PATH_UNITS];
    unsigned remaining;
    bool extended;
    char drive;
} Search;
static Search searches[SEARCHES];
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

// MRE paths are UCS-2. Keep the host encoding independent of the locale
// and never substitute a different character when resolving a file.
static bool path_character(uint16_t c) {
    return c >= 32 && (c < 0x7f || c >= 0xa0) && (c < 0xd800 || c > 0xdfff);
}

static int resolve(uint32_t addr, char *name, bool directory, char *letter, char *output_path) {
    char path[3 * PATH_UNITS];
    unsigned units = vm_length(addr, 2), n = 0;
    if (!units || units >= PATH_UNITS || !range(addr, 2 * units + 2)) return -1;
    for (unsigned i = 0; i < units; ++i) {
        uint16_t c = read16(addr + 2 * i);
        if (!path_character(c) || (c == ':' && i != 1)) return -1;
        if (c < 0x80) path[n++] = c == '\\' ? '/' : c;
        else {
            if (c < 0x800) path[n++] = 0xc0 | (c >> 6);
            else {
                path[n++] = 0xe0 | (c >> 12);
                path[n++] = 0x80 | ((c >> 6) & 63);
            }
            path[n++] = 0x80 | (c & 63);
        }
    }
    if (directory && path[n - 1] == '/') --n;
    path[n] = 0;
    // A longer UTF-8 path can still be opened, but cannot identify a
    // live output in the fixed-size checkpoint record. Never truncate it.
    if (output_path && n < DRIVE_PATH_BYTES) memcpy(output_path, path, n + 1);
    char *part = path;
    char drive = 'c';
    if (n >= 2 && path[1] == ':') {
        drive = path[0] | 32;
        if (drive < 'c' || drive > 'e') return -1;
        part += 2;
    }
    if (*part == '/') ++part;
    if (letter) *letter = drive - 'a' + 'A';
    int dir = subdir(root, (char[]){drive, 0}, false);
    while (dir >= 0) {
        char *slash = strchr(part, '/');
        if (slash) *slash = 0;
        if (!*part || strlen(part) >= NAME_BYTES || !strcmp(part, ".") || !strcmp(part, "..") || strchr(part, ':') ||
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

static int get_path(uint32_t src, uint32_t dst) {
    unsigned n = vm_length(src, 2);
    if (!n || n >= 260 || !range(src, 2 * (n + 1))) return -1;
    while (n && read16(src + 2 * (n - 1)) != '\\' && read16(src + 2 * (n - 1)) != '/') --n;
    if (!n || !range(dst, 2 * (n + 1))) return -1;
    memmove(mem(dst), mem(src), 2 * n);
    write16(dst + 2 * n, 0);
    return 0;
}

// Decode only canonical one-, two- or three-byte sequences. A malformed
// name or a supplementary character has no reversible UCS-2 spelling.
static unsigned decode_name(const char *name, uint16_t *out) {
    const unsigned char *p = (const unsigned char *)name;
    unsigned n = 0;
    while (*p) {
        unsigned c = *p++;
        if (c >= 0x80) {
            if (c < 0xc2 || c > 0xef || (*p & 0xc0) != 0x80) return 0;
            if (c >= 0xe0) {
                c = ((c & 15) << 6) | (*p++ & 63);
                if (c < 32 || (*p & 0xc0) != 0x80) return 0;
            } else c &= 31;
            c = (c << 6) | (*p++ & 63);
        }
        if (!path_character(c) || n >= PATH_UNITS - 1) return 0;
        out[n++] = c;
    }
    out[n] = 0;
    return n;
}

static uint16_t uppercase(uint16_t c) { return c >= 'a' && c <= 'z' ? c - 'a' + 'A' : c; }

static bool same_name(const char *a, const char *b) {
    // Folding ASCII bytes leaves every multibyte UTF-8 sequence intact.
    while (*a && uppercase((uint8_t)*a) == uppercase((uint8_t)*b)) {
        ++a;
        ++b;
    }
    return !*a && !*b;
}

// Guests may derive a companion filename instead of using the spelling
// returned by find_first. Only a read can use a unique alternate spelling
// of a regular file. Never redirect writes, deletes or directory traversal.
static int entry_stat(int dir, char *name, struct stat *st, bool read_only) {
    int result = fstatat(dir, name, st, AT_SYMLINK_NOFOLLOW);
    if (!result || !read_only || errno != ENOENT || name[0] == '.') return result;

    int fd = subdir(dir, ".", false);
    if (fd < 0) return -1;
    DIR *entries = fdopendir(fd);
    if (!entries) { close(fd); return -1; }
    char match[NAME_BYTES] = {0};
    for (unsigned i = 0; i < SEARCH_LIMIT; ++i) {
        errno = 0;
        struct dirent *entry = readdir(entries);
        if (!entry) {
            // Require a complete scan. A second match could be past the limit.
            if (!errno && *match && !fstatat(dir, match, st, AT_SYMLINK_NOFOLLOW) && S_ISREG(st->st_mode)) {
                memcpy(name, match, strlen(match) + 1);
                result = 0;
            }
            break;
        }
        if (!same_name(entry->d_name, name)) continue;
        if (*match) break;
        memcpy(match, entry->d_name, strlen(name) + 1);
    }
    closedir(entries);
    return result;
}

// DOS-style wildcards apply only to the final component. A phone's *.*
// also finds directories and filenames without an extension.
static bool matches(const uint16_t *pattern, const uint16_t *name) {
    if (pattern[0] == '*' && pattern[1] == '.' && pattern[2] == '*' && !pattern[3]) return true;
    const uint16_t *star = NULL, *retry = NULL;
    while (*name) {
        if (*pattern == '*') {
            star = ++pattern;
            retry = name;
        } else if (*pattern == '?' || uppercase(*pattern) == uppercase(*name)) {
            ++pattern;
            ++name;
        } else if (star) {
            pattern = star;
            name = ++retry;
        } else return false;
    }
    while (*pattern == '*') ++pattern;
    return !*pattern;
}

static void close_search(Search *s) {
    if (s->dir) closedir(s->dir);
    *s = (Search){0};
}

static int next_entry(Search *s, uint32_t out) {
    unsigned bytes = s->extended ? EXT_INFO_BYTES : INFO_BYTES;
    if (!range(out, bytes)) return -1;
    while (s->remaining) {
        --s->remaining;
        struct dirent *entry = readdir(s->dir);
        if (!entry) break;
        const char *name = entry->d_name;
        if (name[0] == '.' || strlen(name) >= NAME_BYTES || strpbrk(name, "\\/:*?")) continue;
        uint16_t wide[PATH_UNITS];
        unsigned units = decode_name(name, wide);
        if (!units || !matches(s->pattern, wide)) continue;
        struct stat st;
        if (fstatat(dirfd(s->dir), name, &st, AT_SYMLINK_NOFOLLOW)) continue;
        bool directory = S_ISDIR(st.st_mode);
        if (!directory && (!S_ISREG(st.st_mode) || st.st_size < 0 || st.st_size > FILE_LIMIT)) continue;

        // ARM vm_fileinfo_t and vm_fileinfo_ext both begin with 260 UCS2
        // code units. Never expose a host path, inode or native structure.
        memset(mem(out), 0, bytes);
        memcpy(mem(out), wide, units * 2);
        write32(out + (s->extended ? 580 : 520), directory ? 0 : st.st_size);
        if (s->extended) {
            const char *dot = strrchr(name, '.');
            unsigned base = dot ? (unsigned)(dot - name) : strlen(name);
            if (units == strlen(name) && base <= 8 && (!dot || strlen(dot + 1) <= 3)) {
                for (unsigned i = 0; i < base; ++i) mem(out)[520 + i] = uppercase(name[i]);
                if (dot) for (unsigned i = 0; dot[i + 1]; ++i) mem(out)[528 + i] = uppercase(dot[i + 1]);
            }
            mem(out)[531] = directory ? 0x10 : 0x20;
            write32(out + 584, s->drive);
        }
        return 0;
    }
    s->remaining = 0;
    return -1;
}

static int find_file(Service id, uint32_t value, uint32_t out) {
    bool extended = id == API_find_first_ext || id == API_find_next_ext || id == API_find_close_ext;
    if (id == API_find_first || id == API_find_first_ext) {
        unsigned i = 0;
        while (i < SEARCHES && searches[i].dir) ++i;
        if (i == SEARCHES) return -1;
        Search *s = searches + i;
        char pattern[NAME_BYTES];
        int fd = resolve(value, pattern, false, &s->drive, NULL);
        if (fd < 0) return -1;
        if (!decode_name(pattern, s->pattern)) { close(fd); return -1; }
        s->dir = fdopendir(fd);
        if (!s->dir) { close(fd); return -1; }
        s->extended = extended;
        s->remaining = SEARCH_LIMIT;
        if (next_entry(s, out)) { close_search(s); return -1; }
        return HANDLES + i + 1;
    }
    unsigned index = value - HANDLES - 1;
    if (index >= SEARCHES) return -1;
    Search *s = searches + index;
    if (!s->dir || s->extended != extended) return -1;
    if (id == API_find_next || id == API_find_next_ext) return next_entry(s, out);
    close_search(s);
    return 0;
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
    if (f == startup_output) startup_output = NULL;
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
    f->directory = resolve(address, f->name, false, NULL, mode == 4 ? f->output_path : NULL);
    if (f->directory < 0) {
        *f = (File){0};
        return -1;
    }
    f->open = true;
    f->writable = mode != 1;
    struct stat st;
    int result = entry_stat(f->directory, f->name, &st, mode == 1);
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

// Transfer the bounded read-only buffer to the decoder. No file handle
// or host pointer survives the service call or enters a checkpoint.
uint8_t *read_drive_file(uint32_t path, unsigned *length) {
    int handle = open_file(path, 1);
    if (handle < 0) return NULL;
    File *f = &files[handle - 1];
    uint8_t *data = f->bytes;
    *length = f->length;
    f->bytes = NULL;
    release(f);
    return data;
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
    for (unsigned i = 0; i < SEARCHES; ++i) if (searches[i].dir) return true;
    for (unsigned i = 0; i < HANDLES; ++i) if (files[i].open) return true;
    return false;
}

// Only create-always handles retain an output path, and only until the
// guest reads, seeks or queries the cursor. The shared drive quota bounds
// the sum. Rewriting the same bytes cannot keep startup running.
unsigned drives_created_bytes(void) {
    unsigned bytes = 0;
    for (unsigned i = 0; i < HANDLES; ++i) {
        const File *f = files + i;
        if (f->open && f->output_path[0] && !f->write_failed) bytes += f->length;
    }
    return bytes;
}

// Some programs create a log at launch, commit each line and never close it.
// Only a committed, sequential output already present at the end of startup
// can continue at its live end after a cold load.
void drives_started(void) {
    startup_output = NULL;
    for (unsigned i = 0; i < HANDLES; ++i) {
        File *f = files + i;
        if (!f->open) continue;
        if (startup_output || !f->output_path[0] || !f->length || f->dirty || f->write_failed) {
            startup_output = NULL;
            return;
        }
        startup_output = f;
    }
}

bool drives_checkpoint(DriveOutput *output) {
    *output = (DriveOutput){0};
    for (unsigned i = 0; i < SEARCHES; ++i) if (searches[i].dir) return false;
    for (unsigned i = 0; i < HANDLES; ++i) {
        const File *f = files + i;
        if (!f->open) continue;
        if (f != startup_output || !f->output_path[0] || f->dirty || f->write_failed ||
            f->offset != f->length) return false;
        output->handle = i + 1;
        memcpy(output->path, f->output_path, sizeof(output->path));
    }
    return true;
}

bool drives_close(void) {
    bool ok = true;
    for (unsigned i = 0; i < SEARCHES; ++i) close_search(searches + i);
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
    int dir = resolve(path, name, id == API_file_mkdir, NULL, NULL);
    if (dir < 0) return -1;
    int result = -1;
    struct stat st;
    if (id == API_file_mkdir) result = mkdirat(dir, name, 0700);
    else if (!entry_stat(dir, name, &st, id == API_file_get_attributes)) {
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
        case API_get_exec_filename: {
            // MreLibrary installs each title as game.vxp in its own sandbox.
            static const uint16_t path[] = u"C:\\game.vxp";
            if (!range(a[0], sizeof(path))) return -1;
            memcpy(mem(a[0]), path, sizeof(path));
            return 0;
        }
        case API_get_path: return get_path(a[0], a[1]);
        case API_find_first: case API_find_first_ext: case API_find_next: case API_find_next_ext:
            return find_file(id, a[0], a[1]);
        case API_find_close: case API_find_close_ext: return find_file(id, a[0], 0);
        case API_get_system_driver: return 'C';
        case API_get_removeable_driver: case API_get_removable_driver: return 'E';
        case API_file_open: return open_file(a[0], a[1]);
        case API_file_mkdir: case API_file_delete: case API_file_get_attributes: return path_op(id, a[0]);
        default: break;
    }
    if (a[0] - 1 >= HANDLES || !files[a[0] - 1].open) return -1;
    File *f = &files[a[0] - 1];
    // Observing the contents, length or cursor makes the stream position significant.
    if (id == API_file_read || id == API_file_getfilesize || id == API_file_seek ||
        id == API_file_tell) f->output_path[0] = 0;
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
