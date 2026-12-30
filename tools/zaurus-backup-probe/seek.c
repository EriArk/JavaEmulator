// SPDX-License-Identifier: GPL-3.0-only
// Host-only equivalent of the one android.system.Os operation used by the disk writer.
#define _GNU_SOURCE
#define _FILE_OFFSET_BITS 64
#include <errno.h>
#include <jni.h>
#include <sys/stat.h>
#include <unistd.h>

static int descriptor(JNIEnv *env, jobject file) {
    jclass type = (*env)->GetObjectClass(env, file);
    jfieldID fd = (*env)->GetFieldID(env, type, "fd", "I");
    return fd ? (*env)->GetIntField(env, file, fd) : -1;
}

JNIEXPORT jlong JNICALL Java_android_system_Os_seekData(JNIEnv *env, jclass type, jobject file, jlong at) {
    (void)type;
    off_t pos = lseek(descriptor(env, file), at, SEEK_DATA);
    return pos < 0 ? -errno : pos;
}

JNIEXPORT jlong JNICALL Java_android_system_Os_allocated(JNIEnv *env, jclass type, jobject file) {
    (void)type;
    struct stat info;
    return fstat(descriptor(env, file), &info) == 0 ? (jlong)info.st_blocks * 512 : -1;
}
