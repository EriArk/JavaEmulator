// SPDX-License-Identifier: GPL-3.0-only
#include <archive.h>
#include <archive_entry.h>
#include <jni.h>
#include <stdint.h>
#include <string.h>
#include <unarr.h>

static int open_zip(struct archive *out, const char *target) {
    return archive_write_set_format_zip(out) == ARCHIVE_OK &&
        archive_write_set_format_option(out, "zip", "compression", "store") == ARCHIVE_OK &&
        archive_write_open_filename(out, target) == ARCHIVE_OK;
}

// Some older RAR encoders produce streams that libarchive fails to decode.
// Retry from byte zero, with an independent CRC-validating RAR decoder.
static int retry_rar(const char *src, const char *dst) {
    ar_stream *stream = ar_open_file(src);
    if (!stream) return 0;
    ar_archive *rar = ar_open_rar_archive(stream);
    struct archive *zip = archive_write_new();
    int success = 0;
    size_t budget = 256U * 1024 * 1024;
    unsigned count = 0;
    if (!rar || !zip || !open_zip(zip, dst)) goto done;
    while (ar_parse_entry(rar)) {
        const char *name = ar_entry_get_name(rar);
        size_t bytes = ar_entry_get_size(rar);
        if (!name || ++count > 8192 || bytes > budget) goto done;
        budget -= bytes;
        struct archive_entry *entry = archive_entry_new();
        if (!entry) goto done;
        archive_entry_set_pathname_utf8(entry, name);
        archive_entry_set_filetype(entry, AE_IFREG);
        archive_entry_set_perm(entry, 0600);
        archive_entry_set_size(entry, (int64_t)bytes);
        int status = archive_write_header(zip, entry);
        archive_entry_free(entry);
        if (status != ARCHIVE_OK) goto done;
        char buffer[32768];
        while (bytes > 0) {
            size_t n = bytes > sizeof(buffer) ? sizeof(buffer) : bytes;
            if (!ar_entry_uncompress(rar, buffer, n) || archive_write_data(zip, buffer, n) != (la_ssize_t)n) goto done;
            bytes -= n;
        }
        if (archive_write_finish_entry(zip) != ARCHIVE_OK) goto done;
    }
    success = count && ar_at_eof(rar) && archive_write_close(zip) == ARCHIVE_OK;
done:
    archive_write_free(zip);
    if (rar) ar_close_archive(rar);
    ar_close(stream);
    return success;
}


// Repack regular RAR entries into a temporary ZIP. The Java importer handles
// pathname validation for both formats before anything reaches the filesystem.
JNIEXPORT void JNICALL Java_io_github_eriark_abyssme_brew_BrewLibrary_convertRar(
        JNIEnv *env, jclass cls, jstring source, jstring target) {
    (void)cls;
    const char *src = (*env)->GetStringUTFChars(env, source, NULL);
    if (!src) return;
    const char *dst = (*env)->GetStringUTFChars(env, target, NULL);
    struct archive *in = archive_read_new(), *out = archive_write_new();
    const char *error = "Cannot open RAR package";
    int retry = 0;
    if (!dst || !in || !out) goto done;
    archive_read_support_format_rar(in);
    archive_read_support_format_rar5(in);
    if (archive_read_open_filename(in, src, 65536) != ARCHIVE_OK ||
        !open_zip(out, dst)) goto done;
    char buffer[32768];
    struct archive_entry *entry;
    unsigned count = 0;
    int64_t total = 0;
    int status;
    error = "Unreadable or oversized RAR package";
    while ((status = archive_read_next_header(in, &entry)) == ARCHIVE_OK) {
        if (++count > 8192) goto done;
        if (archive_entry_filetype(entry) == AE_IFDIR) continue;
        if (archive_entry_filetype(entry) != AE_IFREG || archive_entry_symlink(entry) ||
            archive_entry_hardlink(entry) || archive_write_header(out, entry) != ARCHIVE_OK) goto done;
        la_ssize_t n;
        while ((n = archive_read_data(in, buffer, sizeof(buffer))) > 0) {
            total += n;
            if (total > 256LL * 1024 * 1024 || archive_write_data(out, buffer, n) != n) goto done;
        }
        if (n < 0) {
            const char *detail = archive_error_string(in);
            retry = detail && strstr(detail, "CRC error");
            goto done;
        }
        if (archive_write_finish_entry(out) != ARCHIVE_OK) goto done;
    }
    if (status == ARCHIVE_EOF && archive_write_close(out) == ARCHIVE_OK) error = NULL;
done:
    archive_read_free(in);
    archive_write_free(out);
    if (retry && retry_rar(src, dst)) error = NULL;
    if (dst) (*env)->ReleaseStringUTFChars(env, target, dst);
    (*env)->ReleaseStringUTFChars(env, source, src);
    if (error && !(*env)->ExceptionCheck(env))
        (*env)->ThrowNew(env, (*env)->FindClass(env, "java/io/IOException"), error);
}
