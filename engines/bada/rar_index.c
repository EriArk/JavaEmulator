/* SPDX-License-Identifier: GPL-3.0-only */
#include <archive.h>
#include <archive_entry.h>
#include <jni.h>
#include <string.h>

JNIEXPORT jboolean JNICALL Java_ru_playsoftware_j2meloader_catalog_BadaPackage_hasBadaManifest(
        JNIEnv *env, jclass type, jstring source) {
    const char *path = (*env)->GetStringUTFChars(env, source, NULL);
    if (!path) return JNI_FALSE;
    struct archive *a = archive_read_new();
    int found = 0;
    if (a) {
        archive_read_support_format_rar(a);
        archive_read_support_format_rar5(a);
        struct archive_entry *e;
        if (archive_read_open_filename(a, path, 65536) == ARCHIVE_OK) {
            while (archive_read_next_header(a, &e) == ARCHIVE_OK) {
                const char *name = archive_entry_pathname(e);
                const char *suffix = "Info/application.xml";
                size_t n = name ? strlen(name) : 0, m = strlen(suffix);
                if (n >= m && !strcmp(name+n-m, suffix) && (n == m || name[n-m-1] == '/')) {
                    found = 1;
                    break;
                }
            }
        }
        archive_read_free(a);
    }
    (*env)->ReleaseStringUTFChars(env, source, path);
    return found;
}
