// SPDX-License-Identifier: GPL-3.0-only
// Removable MAGX cards used FAT. Retry reads with the stored spelling.
#define _GNU_SOURCE
#include <dirent.h>
#include <dlfcn.h>
#include <errno.h>
#include <limits.h>
#include <stdio.h>
#include <string.h>
#include <unistd.h>

static int card_path(const char *path, char *result) {
    char parts[PATH_MAX], *cursor = NULL;
    if (!path || strlen(path) >= sizeof(parts)) return 0;
    if (*path == '/') {
        if (strncmp(path,"/game/",6) && strncmp(path,"/mmc/",5) && strncmp(path,"/ezxlocal/",10)) return 0;
        strcpy(result,"/");
    } else strcpy(result,".");
    strcpy(parts,path);
    for (char *p = strtok_r(parts,"/",&cursor); p; p = strtok_r(NULL,"/",&cursor)) {
        DIR *dir = opendir(result);
        if (!dir) return 0;
        struct dirent *entry;
        char match[NAME_MAX+1] = "";
        while ((entry = readdir(dir))) {
            if (!strcasecmp(entry->d_name,p)) {
                strcpy(match,entry->d_name);
                if (!strcmp(match,p)) break;
            }
        }
        closedir(dir);
        if (!*match || strlen(result)+strlen(match)+2 > PATH_MAX) return 0;
        strcat(result,"/");
        strcat(result,match);
    }
    return 1;
}

#define WRAP_STREAM(name) \
FILE *name(const char *path, const char *mode) { \
    FILE *(*original)(const char *,const char *) = dlsym(RTLD_NEXT,#name); \
    FILE *file = original(path,mode); \
    if (!file && errno == ENOENT && mode[0] == 'r') { \
        char resolved[PATH_MAX]; \
        if (card_path(path,resolved)) file=original(resolved,mode); \
        else errno=ENOENT; \
    } \
    return file; \
}
WRAP_STREAM(fopen)
WRAP_STREAM(fopen64)
